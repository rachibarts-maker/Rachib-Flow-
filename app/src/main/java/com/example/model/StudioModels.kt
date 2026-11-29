package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VisualStyle(val label: String, val promptHint: String) {
    CINEMATIC("Cinematic", "cinematic film lighting, anamorphic lens, rich color grading, 35mm depth of field"),
    REALISTIC("Realistic", "photorealistic ultra-detailed photography, natural daylight, crisp textures"),
    ANIME("Anime", "high-budget Japanese anime film frame, Makoto Shinkai inspired lighting, expressive detail"),
    THREE_D("3D Render", "Pixar and Unreal Engine 5 stylized 3D render, volumetric global illumination"),
    DOCUMENTARY("Documentary", "editorial documentary cinematography, authentic atmosphere, natural framing"),
    CYBERPUNK("Cyberpunk", "neon-lit cyberpunk metropolis, wet asphalt reflections, cyan and amber rim lights");

    companion object {
        fun fromRaw(raw: String?): VisualStyle =
            entries.firstOrNull { it.name == raw } ?: CINEMATIC
    }
}

enum class FlowAspectRatio(val label: String, val widthPx: Int, val heightPx: Int) {
    RATIO_16_9("16:9", 1280, 720),
    RATIO_9_16("9:16", 720, 1280),
    RATIO_1_1("1:1", 1024, 1024);

    companion object {
        fun fromRaw(raw: String?): FlowAspectRatio =
            entries.firstOrNull { it.name == raw } ?: RATIO_16_9
    }
}

enum class VoiceTone(val label: String, val pitch: Float, val rateFactor: Float, val promptTone: String) {
    STORYTELLING("Storytelling", 0.96f, 0.94f, "evocative, narrative storytelling cadence"),
    NARRATION("Narration", 1.00f, 1.00f, "clear, authoritative documentary narration"),
    ENERGETIC("Energetic", 1.10f, 1.12f, "upbeat, dynamic, high-energy presenter"),
    CALM("Calm", 0.90f, 0.88f, "soothing, meditative, calm voiceover");

    companion object {
        fun fromRaw(raw: String?): VoiceTone =
            entries.firstOrNull { it.name == raw } ?: STORYTELLING
    }
}

enum class VoiceLanguage(val code: String, val label: String) {
    EN_US("en-US", "English"),
    BN_BD("bn-BD", "বাংলা (Bangla)"),
    HI_IN("hi-IN", "हिन्दी (Hindi)"),
    ES_ES("es-ES", "Español"),
    JA_JP("ja-JP", "日本語");

    companion object {
        fun fromCode(code: String?): VoiceLanguage =
            entries.firstOrNull { it.code == code } ?: EN_US
    }
}

enum class AmbientMusic(val label: String, val baseHz: Double) {
    NONE("No Music", 0.0),
    CINEMATIC_DRONE("Cinematic Drone", 110.0),
    LOFI_CHILL("Lo-Fi Chill", 146.83),
    EPIC_PULSE("Epic Pulse", 130.81);

    companion object {
        fun fromRaw(raw: String?): AmbientMusic =
            entries.firstOrNull { it.name == raw } ?: CINEMATIC_DRONE
    }
}

enum class CameraMotion(val label: String) {
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    STATIC("Static Hold");

    companion object {
        fun fromRaw(raw: String?): CameraMotion =
            entries.firstOrNull { it.name == raw } ?: ZOOM_IN
    }
}

enum class AgeStatus {
    UNVERIFIED,
    VERIFIED_18_PLUS,
    UNDER_18_BLOCKED;

    companion object {
        fun fromRaw(raw: String?): AgeStatus =
            entries.firstOrNull { it.name == raw } ?: UNVERIFIED
    }
}

enum class QueueStatus(val label: String) {
    DRAFT("Draft"),
    QUEUED("Queued"),
    GENERATING("Generating"),
    READY("Ready"),
    EXPORTED("Exported");

    companion object {
        fun fromRaw(raw: String?): QueueStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class SceneStatus(val label: String) {
    SCRIPTED("Scripted"),
    GENERATING_IMAGE("Rendering"),
    IMAGE_READY("Ready"),
    ERROR("Needs Retry");

    companion object {
        fun fromRaw(raw: String?): SceneStatus =
            entries.firstOrNull { it.name == raw } ?: SCRIPTED
    }
}

enum class PhotoStatus(val label: String) {
    QUEUED("Queued"),
    READY("Ready"),
    ERROR("Failed");

    companion object {
        fun fromRaw(raw: String?): PhotoStatus =
            entries.firstOrNull { it.name == raw } ?: QUEUED
    }
}

enum class NotificationStatus {
    SUCCESS,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): NotificationStatus =
            entries.firstOrNull { it.name == raw } ?: SUCCESS
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val birthYear: Long? = null,
    val birthMonth: Long? = null,
    val birthDay: Long? = null,
    val ageStatus: String = AgeStatus.UNVERIFIED.name,
    val credits: Long = 50L,
    val preferredLanguage: String = VoiceLanguage.EN_US.code,
    val visibleWatermark: Boolean = true,
    val autoSubtitles: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedAgeStatus(): AgeStatus = AgeStatus.fromRaw(ageStatus)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName.ifBlank { "Creator" }.take(80))
        birthYear?.let { put("birthYear", it) }
        birthMonth?.let { put("birthMonth", it) }
        birthDay?.let { put("birthDay", it) }
        put("ageStatus", ageStatus)
        put("credits", credits.coerceIn(0L, 50L))
        put("preferredLanguage", preferredLanguage)
        put("visibleWatermark", visibleWatermark)
        put("autoSubtitles", autoSubtitles)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FlowNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val status: String = NotificationStatus.SUCCESS.name,
    val projectId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedStatus(): NotificationStatus = NotificationStatus.fromRaw(status)

    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "title" to title.take(120).ifBlank { "Status update" },
            "message" to message.take(2000).ifBlank { "Generation update" },
            "status" to status,
            "projectId" to projectId?.take(128)?.takeIf { it.isNotBlank() },
            "createdAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class FlowProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val style: String = VisualStyle.CINEMATIC.name,
    val aspectRatio: String = FlowAspectRatio.RATIO_16_9.name,
    val voiceTone: String = VoiceTone.STORYTELLING.name,
    val voiceLanguage: String = VoiceLanguage.EN_US.code,
    val voiceSpeed: Double = 1.0,
    val subtitlesEnabled: Boolean = true,
    val ambientMusic: String = AmbientMusic.CINEMATIC_DRONE.name,
    val queueStatus: String = QueueStatus.DRAFT.name,
    val sceneCount: Long = 0L,
    val totalDurationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStyle(): VisualStyle = VisualStyle.fromRaw(style)
    fun resolvedAspectRatio(): FlowAspectRatio = FlowAspectRatio.fromRaw(aspectRatio)
    fun resolvedVoiceTone(): VoiceTone = VoiceTone.fromRaw(voiceTone)
    fun resolvedVoiceLanguage(): VoiceLanguage = VoiceLanguage.fromCode(voiceLanguage)
    fun resolvedAmbientMusic(): AmbientMusic = AmbientMusic.fromRaw(ambientMusic)
    fun resolvedQueueStatus(): QueueStatus = QueueStatus.fromRaw(queueStatus)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "title" to title.take(120).ifBlank { "Untitled Flow" },
        "prompt" to prompt.take(2000).ifBlank { "Untitled prompt" },
        "style" to style,
        "aspectRatio" to aspectRatio,
        "voiceTone" to voiceTone,
        "voiceLanguage" to voiceLanguage,
        "voiceSpeed" to voiceSpeed.coerceIn(0.5, 2.0),
        "subtitlesEnabled" to subtitlesEnabled,
        "ambientMusic" to ambientMusic,
        "queueStatus" to queueStatus,
        "sceneCount" to sceneCount.coerceIn(0L, 20L),
        "totalDurationSec" to totalDurationSec.coerceIn(0L, 600L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FlowScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "",
    val narration: String = "",
    val visualPrompt: String = "",
    val subtitleText: String = "",
    val cameraMotion: String = CameraMotion.ZOOM_IN.name,
    val durationSec: Long = 6L,
    val localImagePath: String? = null,
    val sceneStatus: String = SceneStatus.SCRIPTED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMotion(): CameraMotion = CameraMotion.fromRaw(cameraMotion)
    fun resolvedStatus(): SceneStatus = SceneStatus.fromRaw(sceneStatus)

    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "projectId" to projectId,
            "orderIndex" to orderIndex.coerceIn(0L, 50L),
            "title" to title.take(120).ifBlank { "Scene ${orderIndex + 1}" },
            "narration" to narration.take(1500).ifBlank { title.ifBlank { "Scene narration" } },
            "visualPrompt" to visualPrompt.take(1500).ifBlank { title.ifBlank { "Cinematic scene" } },
            "subtitleText" to subtitleText.take(400),
            "cameraMotion" to cameraMotion,
            "durationSec" to durationSec.coerceIn(2L, 30L),
            "localImagePath" to localImagePath?.take(500),
            "sceneStatus" to sceneStatus,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class FlowPhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val style: String = VisualStyle.CINEMATIC.name,
    val aspectRatio: String = FlowAspectRatio.RATIO_1_1.name,
    val localImagePath: String? = null,
    val photoStatus: String = PhotoStatus.QUEUED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStyle(): VisualStyle = VisualStyle.fromRaw(style)
    fun resolvedAspectRatio(): FlowAspectRatio = FlowAspectRatio.fromRaw(aspectRatio)
    fun resolvedStatus(): PhotoStatus = PhotoStatus.fromRaw(photoStatus)

    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "prompt" to prompt.take(1500).ifBlank { "AI Artwork" },
            "style" to style,
            "aspectRatio" to aspectRatio,
            "localImagePath" to localImagePath?.take(500),
            "photoStatus" to photoStatus,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}
