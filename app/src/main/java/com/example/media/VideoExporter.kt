package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.CameraMotion
import com.example.model.FlowAspectRatio
import com.example.model.FlowProject
import com.example.model.FlowScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.max

data class ExportedVideoResult(
    val shareUri: Uri,
    val fileName: String,
    val savedToGallery: Boolean
)

object VideoExporter {

    suspend fun exportStoryboardMp4(
        context: Context,
        project: FlowProject,
        scenes: List<FlowScene>,
        visibleWatermark: Boolean = true,
        onProgress: (Float) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.Default) {
        require(scenes.isNotEmpty()) { "At least one scene is required to export video." }

        val aspect = project.resolvedAspectRatio()
        val (videoWidth, videoHeight) = when (aspect) {
            FlowAspectRatio.RATIO_16_9 -> 960 to 544
            FlowAspectRatio.RATIO_9_16 -> 544 to 960
            FlowAspectRatio.RATIO_1_1 -> 720 to 720
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = project.title
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(32)
            .ifBlank { "rachib_flow" }
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        val fps = 24
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, videoWidth, videoHeight).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val totalFrames = scenes.sumOf { (it.durationSec.coerceIn(2L, 15L) * fps).toInt() }
        var renderedFrames = 0
        var muxedFrames = 0L

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val subtitleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 10, 14, 22)
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (videoWidth * 0.036f).coerceIn(22f, 38f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 34, 211, 238)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        try {
            for (scene in scenes) {
                val sceneBitmap = loadSceneBitmap(scene.localImagePath)
                val framesInScene = (scene.durationSec.coerceIn(2L, 15L) * fps).toInt()
                val motion = scene.resolvedMotion()

                for (f in 0 until framesInScene) {
                    val t = if (framesInScene <= 1) 0f else f.toFloat() / (framesInScene - 1)
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawSceneFrame(
                            canvas = canvas,
                            width = videoWidth,
                            height = videoHeight,
                            bitmap = sceneBitmap,
                            motion = motion,
                            progress = t,
                            subtitle = if (project.subtitlesEnabled) scene.subtitleText else "",
                            sceneTitle = scene.title,
                            visibleWatermark = visibleWatermark,
                            bgPaint = bgPaint,
                            bitmapPaint = bitmapPaint,
                            subtitleBgPaint = subtitleBgPaint,
                            textPaint = textPaint,
                            badgePaint = badgePaint
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    muxedFrames = drainEncoder(
                        encoder = encoder,
                        muxer = muxer,
                        bufferInfo = bufferInfo,
                        endOfStream = false,
                        fps = fps,
                        muxedFramesStart = muxedFrames,
                        trackIndexRef = { trackIndex },
                        onTrackIndex = { trackIndex = it },
                        muxerStartedRef = { muxerStarted },
                        onMuxerStarted = { muxerStarted = true }
                    )

                    renderedFrames++
                    if (renderedFrames % 6 == 0 || renderedFrames == totalFrames) {
                        onProgress((renderedFrames.toFloat() / totalFrames.coerceAtLeast(1)).coerceIn(0f, 1f))
                    }
                }
                sceneBitmap?.recycle()
            }

            encoder.signalEndOfInputStream()
            muxedFrames = drainEncoder(
                encoder = encoder,
                muxer = muxer,
                bufferInfo = bufferInfo,
                endOfStream = true,
                fps = fps,
                muxedFramesStart = muxedFrames,
                trackIndexRef = { trackIndex },
                onTrackIndex = { trackIndex = it },
                muxerStartedRef = { muxerStarted },
                onMuxerStarted = { muxerStarted = true }
            )
        } finally {
            try {
                encoder.stop()
            } catch (_: Exception) {
            }
            encoder.release()
            inputSurface.release()
            try {
                if (muxerStarted) {
                    muxer.stop()
                }
            } catch (_: Exception) {
            }
            muxer.release()
        }

        val savedToGallery = saveVideoToMediaStore(context, outFile, fileName)
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        ExportedVideoResult(
            shareUri = shareUri,
            fileName = fileName,
            savedToGallery = savedToGallery
        )
    }

    suspend fun savePhotoToGalleryAndGetShareUri(
        context: Context,
        localPath: String
    ): Pair<Uri, Boolean> = withContext(Dispatchers.IO) {
        val file = File(localPath)
        require(file.exists()) { "Image file not found on device." }
        var saved = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            var itemUri: Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RachibFlow")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(file).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    saved = true
                }
            } catch (_: Exception) {
                itemUri?.let { uri ->
                    try {
                        resolver.delete(uri, null, null)
                    } catch (_: Exception) {
                    }
                }
                saved = false
            }
        }
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        shareUri to saved
    }

    private fun saveVideoToMediaStore(context: Context, file: File, fileName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RachibFlow")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun loadSceneBitmap(localImagePath: String?): Bitmap? {
        if (localImagePath.isNullOrBlank()) return null
        val file = File(localImagePath)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap?,
        motion: CameraMotion,
        progress: Float,
        subtitle: String,
        sceneTitle: String,
        visibleWatermark: Boolean,
        bgPaint: Paint,
        bitmapPaint: Paint,
        subtitleBgPaint: Paint,
        textPaint: TextPaint,
        badgePaint: Paint
    ) {
        if (bitmap != null) {
            val baseScale = max(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
            val zoom = when (motion) {
                CameraMotion.ZOOM_IN -> 1.0f + 0.14f * progress
                CameraMotion.ZOOM_OUT -> 1.14f - 0.14f * progress
                CameraMotion.PAN_LEFT, CameraMotion.PAN_RIGHT -> 1.12f
                CameraMotion.STATIC -> 1.02f
            }
            val scale = baseScale * zoom
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val panOffsetX = when (motion) {
                CameraMotion.PAN_LEFT -> (width - drawW) * progress
                CameraMotion.PAN_RIGHT -> (width - drawW) * (1f - progress)
                else -> (width - drawW) / 2f
            }
            val panOffsetY = (height - drawH) / 2f
            val dst = RectF(panOffsetX, panOffsetY, panOffsetX + drawW, panOffsetY + drawH)
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, bitmapPaint)
        } else {
            bgPaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(12, 18, 32), Color.rgb(18, 42, 58), Color.rgb(16, 20, 34)),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            canvas.drawText(sceneTitle.take(40), 48f, height * 0.48f, textPaint)
        }

        if (visibleWatermark) {
            canvas.drawText("RACHIB FLOW", 32f, 44f, badgePaint)
        }

        if (subtitle.isNotBlank()) {
            val paddingH = (width * 0.08f).toInt()
            val maxTextWidth = (width - paddingH * 2).coerceAtLeast(160)
            val layout = StaticLayout.Builder.obtain(subtitle, 0, subtitle.length, textPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.1f)
                .build()
            val boxTop = height - layout.height - 72f
            val boxRect = RectF(
                paddingH - 24f,
                boxTop - 16f,
                width - paddingH + 24f,
                height - 40f
            )
            canvas.drawRoundRect(boxRect, 20f, 20f, subtitleBgPaint)
            canvas.save()
            canvas.translate(paddingH.toFloat(), boxTop)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        fps: Int,
        muxedFramesStart: Long,
        trackIndexRef: () -> Int,
        onTrackIndex: (Int) -> Unit,
        muxerStartedRef: () -> Boolean,
        onMuxerStarted: () -> Unit
    ): Long {
        var muxedCount = muxedFramesStart
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStartedRef()) {
                        val newTrack = muxer.addTrack(encoder.outputFormat)
                        onTrackIndex(newTrack)
                        muxer.start()
                        onMuxerStarted()
                    }
                }
                outputIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outputIndex)
                        ?: throw RuntimeException("Encoder output buffer $outputIndex was null")
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size > 0 && muxerStartedRef()) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        bufferInfo.presentationTimeUs = (muxedCount * 1_000_000L) / fps
                        muxer.writeSampleData(trackIndexRef(), encodedData, bufferInfo)
                        muxedCount++
                    }
                    encoder.releaseOutputBuffer(outputIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }
                }
            }
        }
        return muxedCount
    }
}
