package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AmbientMusic
import com.example.model.VoiceLanguage
import com.example.model.VoiceTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.sin

private const val TAG = "VoiceoverEngine"

class VoiceoverEngine(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    private val _ttsAvailable = MutableStateFlow(true)
    val ttsAvailable: StateFlow<Boolean> = _ttsAvailable.asStateFlow()

    private var onCompleteCallback: (() -> Unit)? = null

    private var ambientJob: Job? = null
    private var ambientTrack: AudioTrack? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                _ttsAvailable.value = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        _speakingId.value = null
                        onCompleteCallback?.invoke()
                        onCompleteCallback = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _speakingId.value = null
                        onCompleteCallback?.invoke()
                        onCompleteCallback = null
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                _ttsAvailable.value = false
            }
        }
    }

    fun speak(
        text: String,
        language: VoiceLanguage,
        tone: VoiceTone,
        speed: Float,
        itemId: String,
        onComplete: (() -> Unit)? = null
    ) {
        val engine = tts
        if (!isReady || engine == null || text.isBlank()) {
            onComplete?.invoke()
            return
        }
        val locale = Locale.forLanguageTag(language.code)
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.US
        }
        engine.setPitch(tone.pitch)
        engine.setSpeechRate((speed * tone.rateFactor).coerceIn(0.5f, 2.2f))

        onCompleteCallback = onComplete
        _speakingId.value = itemId
        val utteranceId = "${itemId}_${UUID.randomUUID()}"
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        onCompleteCallback = null
        _speakingId.value = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun startAmbientPad(music: AmbientMusic, scope: CoroutineScope) {
        stopAmbientPad()
        if (music == AmbientMusic.NONE) return
        ambientJob = scope.launch(Dispatchers.Default) {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to create ambient AudioTrack", e)
                return@launch
            }
            ambientTrack = track
            try {
                track.play()
                val chunk = ShortArray(1024)
                var sampleIdx = 0L
                val f1 = music.baseHz
                val f2 = f1 * 1.5
                val f3 = f1 * 2.0
                val pulseHz = when (music) {
                    AmbientMusic.EPIC_PULSE -> 2.0
                    AmbientMusic.LOFI_CHILL -> 0.5
                    else -> 0.2
                }
                while (isActive) {
                    for (i in chunk.indices) {
                        val t = (sampleIdx + i).toDouble() / sampleRate
                        val envelope = 0.6 + 0.4 * sin(2.0 * PI * pulseHz * t)
                        val wave = (
                            0.55 * sin(2.0 * PI * f1 * t) +
                                0.30 * sin(2.0 * PI * f2 * t) +
                                0.15 * sin(2.0 * PI * f3 * t)
                            ) * envelope
                        chunk[i] = (wave * 1100.0).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    sampleIdx += chunk.size
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopAmbientPad() {
        ambientJob?.cancel()
        ambientJob = null
        try {
            ambientTrack?.pause()
            ambientTrack?.flush()
            ambientTrack?.release()
        } catch (_: Exception) {
        }
        ambientTrack = null
    }

    fun release() {
        stopSpeaking()
        stopAmbientPad()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
