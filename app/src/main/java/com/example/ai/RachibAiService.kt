package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.CameraMotion
import com.example.model.FlowAspectRatio
import com.example.model.VisualStyle
import com.example.model.VoiceLanguage
import com.example.model.VoiceTone
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "RachibAiService"

data class GeneratedSceneDraft(
    val title: String,
    val narration: String,
    val visualPrompt: String,
    val subtitleText: String,
    val cameraMotion: CameraMotion,
    val durationSec: Long
)

data class GeneratedStoryboard(
    val projectTitle: String,
    val scenes: List<GeneratedSceneDraft>
)

class RachibAiService(private val appContext: Context) {

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "projectTitle" to Schema.string(description = "Concise evocative title for the video project (max 6 words)"),
            "scenes" to Schema.array(
                description = "Sequential list of 3 to 5 cinematic scenes forming a complete story arc",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short scene heading, e.g. Opening Horizon"),
                        "narration" to Schema.string(description = "Voiceover script in the requested language and tone (1-2 natural sentences)"),
                        "visualPrompt" to Schema.string(description = "Rich English visual description for image generation (subject, lighting, lens, mood)"),
                        "subtitleText" to Schema.string(description = "Short clean subtitle text matching the narration"),
                        "cameraMotion" to Schema.enumeration(
                            values = listOf("ZOOM_IN", "ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "STATIC"),
                            description = "Camera movement style for video assembly"
                        ),
                        "durationSec" to Schema.integer(description = "Scene clip duration in seconds between 4 and 10")
                    )
                )
            )
        )
    )

    private fun buildScriptModel(modelName: String, useSchema: Boolean) = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            if (useSchema) {
                responseSchema = storyboardSchema
            }
        }
    )

    private data class ScriptAttempt(
        val modelName: String,
        val useSchema: Boolean,
        val label: String
    )

    suspend fun generateStoryboard(
        prompt: String,
        style: VisualStyle,
        aspectRatio: FlowAspectRatio,
        voiceTone: VoiceTone,
        voiceLanguage: VoiceLanguage,
        sceneCountTarget: Int = 4,
        referenceBitmap: Bitmap? = null,
        onStatusUpdate: (String) -> Unit = {}
    ): GeneratedStoryboard {
        val baseInstruction = buildString {
            appendLine("You are an award-winning film director and scriptwriter for Rachib Flow.")
            appendLine("Break the user's idea into $sceneCountTarget cohesive, visually distinct scenes for a long-form narrated video.")
            appendLine("User Prompt: $prompt")
            appendLine("Visual Style: ${style.label} (${style.promptHint})")
            appendLine("Aspect Ratio: ${aspectRatio.label}")
            appendLine("Voiceover Tone: ${voiceTone.label} (${voiceTone.promptTone})")
            appendLine("Narration & Subtitle Language: ${voiceLanguage.label} (${voiceLanguage.code}). Write narration and subtitleText strictly in ${voiceLanguage.label}.")
            appendLine("Write visualPrompt strictly in vivid, detailed English suitable for an AI image generator, avoiding any on-image text or watermarks.")
        }

        val jsonContractInstruction = baseInstruction + "\nReturn valid JSON only with keys: projectTitle (string) and scenes (array of objects with title, narration, visualPrompt, subtitleText, cameraMotion in [ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT, STATIC], durationSec integer 4..10)."

        val attempts = listOf(
            ScriptAttempt("gemini-3.8-flash", true, "gemini-3.8-flash"),
            ScriptAttempt("gemini-3.5-flash-lite", true, "gemini-3.5-flash-lite"),
            ScriptAttempt("gemini-4-argon", true, "gemini-4-argon"),
            ScriptAttempt("gemini-3.5-flash-lite", false, "gemini-3.5-flash-lite (JSON)"),
            ScriptAttempt("gemini-3.8-flash", false, "gemini-3.8-flash (JSON)"),
            ScriptAttempt("gemini-3.8-flash", true, "gemini-3.8-flash (retry)")
        )
        val backoffMs = listOf(600L, 800L, 1000L, 1400L, 2000L)

        var primaryError: Exception? = null
        var lastError: Exception? = null

        for ((index, attempt) in attempts.withIndex()) {
            if (index > 0) {
                onStatusUpdate("Primary model busy — trying ${attempt.label}...")
            } else {
                onStatusUpdate("Directing scenes with ${attempt.label}...")
            }

            val model = buildScriptModel(attempt.modelName, attempt.useSchema)
            val instructionText = if (attempt.useSchema) baseInstruction else jsonContractInstruction

            try {
                val response = withTimeout(35_000L) {
                    if (referenceBitmap != null) {
                        model.generateContent(
                            content {
                                image(referenceBitmap)
                                text(instructionText)
                            }
                        )
                    } else {
                        model.generateContent(instructionText)
                    }
                }
                val rawText = response.text?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Gemini returned an empty storyboard response.")
                return parseStoryboardResponse(
                    rawText = rawText,
                    prompt = prompt,
                    style = style,
                    allowFenceTrim = !attempt.useSchema
                )
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Storyboard attempt ${index + 1} (${attempt.label}) timed out", e)
                if (primaryError == null) primaryError = e
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Storyboard attempt ${index + 1} (${attempt.label}) failed: ${e.message}", e)
                if (primaryError == null) primaryError = e
                lastError = e
            }

            if (index < attempts.lastIndex) {
                delay(backoffMs.getOrElse(index) { 1500L })
            }
        }

        val finalError = primaryError ?: lastError ?: IllegalStateException("Failed to generate storyboard.")
        Log.e(TAG, "All storyboard attempts failed", finalError)
        throw finalError
    }

    private fun parseStoryboardResponse(
        rawText: String,
        prompt: String,
        style: VisualStyle,
        allowFenceTrim: Boolean
    ): GeneratedStoryboard {
        val jsonPayload = if (allowFenceTrim) {
            val startIdx = rawText.indexOf('{')
            val endIdx = rawText.lastIndexOf('}')
            if (startIdx >= 0 && endIdx > startIdx) rawText.substring(startIdx, endIdx + 1) else rawText
        } else {
            rawText
        }
        val root = JSONObject(jsonPayload)
        val title = root.optString("projectTitle", "Rachib Flow Story").take(120)
        val scenesArr = root.getJSONArray("scenes")
        val drafts = (0 until scenesArr.length()).map { idx ->
            val obj = scenesArr.getJSONObject(idx)
            GeneratedSceneDraft(
                title = obj.optString("title", "Scene ${idx + 1}").take(120),
                narration = obj.optString("narration", prompt).take(1500),
                visualPrompt = obj.optString("visualPrompt", "$prompt, ${style.promptHint}").take(1500),
                subtitleText = obj.optString("subtitleText", obj.optString("narration", "")).take(400),
                cameraMotion = CameraMotion.fromRaw(obj.optString("cameraMotion")),
                durationSec = obj.optLong("durationSec", 6L).coerceIn(4L, 12L)
            )
        }
        if (drafts.isEmpty()) {
            throw IllegalStateException("No scenes were generated for this prompt.")
        }
        return GeneratedStoryboard(projectTitle = title, scenes = drafts)
    }

    suspend fun generateVisualAndSave(
        visualPrompt: String,
        style: VisualStyle,
        aspectRatio: FlowAspectRatio,
        referenceBitmap: Bitmap? = null
    ): Pair<String, Bitmap> {
        val sdkAspectRatio = when (aspectRatio) {
            FlowAspectRatio.RATIO_16_9 -> AspectRatio.LANDSCAPE_16x9
            FlowAspectRatio.RATIO_9_16 -> AspectRatio.PORTRAIT_9x16
            FlowAspectRatio.RATIO_1_1 -> AspectRatio.SQUARE_1x1
        }

        val enrichedPrompt = "$visualPrompt, ${style.promptHint}, high resolution, clean composition, no text overlay, no watermark"
        val candidateModels = listOf(
            "gemini-nano-banana-2.1" to true,
            "gemini-3.1-flash-lite-image" to true,
            "gemini-3-pro-image" to true,
            "gemini-3.1-flash-lite-image" to false,
            "gemini-nano-banana-2.1" to false
        )
        val backoffMs = listOf(700L, 1000L, 1200L, 1500L)

        var primaryError: Exception? = null
        var lastError: Exception? = null
        for ((index, entry) in candidateModels.withIndex()) {
            val (modelName, useImageConfig) = entry
            val imageModel = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.IMAGE)
                    if (useImageConfig) {
                        imageConfig = ImageConfig.builder()
                            .setAspectRatio(sdkAspectRatio)
                            .setImageSize(ImageSize.SIZE_1K)
                            .build()
                    }
                }
            )

            try {
                val response = withTimeout(50_000L) {
                    if (referenceBitmap != null) {
                        imageModel.generateContent(
                            content {
                                image(referenceBitmap)
                                text("Using the visual aesthetic and subject reference from the attached image, render: $enrichedPrompt")
                            }
                        )
                    } else {
                        imageModel.generateContent(enrichedPrompt)
                    }
                }
                val bitmap = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
                    ?: throw IllegalStateException("No image was returned by $modelName.")

                val savedPath = saveBitmapToAppStorage(bitmap)
                return savedPath to bitmap
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Image attempt ${index + 1} ($modelName) timed out", e)
                if (primaryError == null) primaryError = e
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Image attempt ${index + 1} ($modelName) failed: ${e.message}", e)
                if (primaryError == null) primaryError = e
                lastError = e
            }

            if (index < candidateModels.lastIndex) {
                delay(backoffMs.getOrElse(index) { 1200L })
            }
        }

        val finalError = primaryError ?: lastError ?: IllegalStateException("Image generation failed.")
        Log.e(TAG, "All image generation attempts failed", finalError)
        throw finalError
    }

    suspend fun saveBitmapToAppStorage(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, "studio_media").apply { mkdirs() }
        val file = File(dir, "rf_${UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        file.absolutePath
    }

    suspend fun decodeScaledBitmapFromUri(uri: Uri, maxDim: Int = 1024): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                var sampleSize = 1
                while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode reference image URI", e)
                null
            }
        }
}
