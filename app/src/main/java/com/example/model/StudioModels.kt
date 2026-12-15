package com.example.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CreatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "NVN Creator",
    val preferredLanguage: String = "HINGLISH",
    val defaultVoice: String = "NVN Hindi Male",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Project",
    val toolType: String = "TEXT_TO_VIDEO",
    val prompt: String = "",
    val script: String = "",
    val aspectRatio: String = "9:16",
    val durationSeconds: Long = 30L,
    val visualStyle: String = "Cinematic Neon",
    val voiceProfile: String = "NVN Hindi Male",
    val subtitleLanguage: String = "Hindi",
    val musicMood: String = "Epic Ambient",
    val colorGrade: String = "Purple Noir",
    val playbackSpeed: Double = 1.0,
    val resolution: String = "1080p",
    val fps: Long = 30L,
    val audioBitrateKbps: Long = 192L,
    val status: String = "DRAFT",
    val providerMode: String = "ON_DEVICE_MEDIACODEC",
    val sceneLines: List<String> = emptyList(),
    val localOutputPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CaptionSegment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderIndex: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 2500L,
    val sourceLanguage: String = "Chinese",
    val targetLanguage: String = "Hindi",
    val originalText: String = "",
    val translatedText: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val resolution: String = "1080p",
    val fps: Long = 30L,
    val audioBitrateKbps: Long = 192L,
    val aspectRatio: String = "9:16",
    val fileName: String = "",
    val localPath: String = "",
    val status: String = "EXPORTED",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceCommandLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transcript: String = "",
    val language: String = "HINGLISH",
    val intentAction: String = "GENERAL_REPLY",
    val assistantReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class StoryboardScene(
    val id: String,
    val index: Int,
    val title: String,
    val narration: String,
    val visualPrompt: String,
    val cameraMotion: String,
    val durationSeconds: Int,
    val selected: Boolean = true,
    val generatedBitmap: Bitmap? = null,
    val photoUri: Uri? = null
)

data class AiScriptResult(
    val title: String,
    val hook: String,
    val fullScript: String,
    val subtitleLanguage: String,
    val musicMood: String,
    val hashtags: List<String>,
    val scenes: List<StoryboardScene>
)

data class NvnCommandResult(
    val intentAction: String,
    val spokenReply: String,
    val replyLanguage: String,
    val projectTitle: String,
    val promptSummary: String,
    val durationSeconds: Int,
    val aspectRatio: String,
    val subtitleLanguage: String,
    val musicMood: String,
    val visualStyle: String,
    val targetToolId: String
)

data class ExportCapabilities(
    val supportedResolutions: Set<String> = setOf("720p", "1080p"),
    val supportedFps: Set<Int> = setOf(24, 30),
    val supportedAudioBitrates: Set<Int> = setOf(128, 192, 320),
    val maxSupportedWidth: Int = 1920,
    val maxSupportedHeight: Int = 1080,
    val encoderName: String = "H.264/AVC"
)

data class ChunkCheckpoint(
    val sourceUri: String,
    val sourceName: String,
    val targetLanguage: String,
    val totalDurationMs: Long,
    val chunkDurationMs: Long,
    val totalChunks: Int,
    val completedChunks: Int,
    val captions: List<CaptionSegment>
)

data class DestructiveConfirmation(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

enum class ToolCategory(val label: String) {
    ALL("All Tools"),
    VIDEO("Video Engines"),
    AVATAR("Avatar & Face"),
    VISUAL("Visual AI"),
    AUDIO("Audio & Voice"),
    GROWTH("Creator & Cloud")
}

enum class CapabilityBadge(val label: String, val requiresExternalApi: Boolean) {
    ON_DEVICE_AND_GEMINI("Real On-Device + Gemini", false),
    GEMINI_IMAGE_AI("Gemini Image AI", false),
    ON_DEVICE_DSP("Real On-Device Engine", false),
    CLOUD_FIRESTORE("Cloud Firestore Sync", false),
    EXTERNAL_VIDEO_API("Requires Secure Backend", true),
    EXTERNAL_AUDIO_API("Requires Secure Backend", true)
}

enum class StudioTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: ToolCategory,
    val badge: CapabilityBadge,
    val defaultPrompt: String
) {
    PHOTO_TO_VIDEO_PRO(
        id = "PHOTO_TO_VIDEO_PRO",
        title = "Photo to Video Pro",
        subtitle = "Animate photos with Ken Burns motion, script & subtitles",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "NVN, meri photo se 30 second ki cinematic video banao."
    ),
    TEXT_TO_VIDEO(
        id = "TEXT_TO_VIDEO",
        title = "Text to Video",
        subtitle = "Script, storyboard + Secure Backend or Motion Render",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.EXTERNAL_VIDEO_API,
        defaultPrompt = "30 second ki motivational video banao"
    ),
    VOICE_TO_VIDEO(
        id = "VOICE_TO_VIDEO",
        title = "Voice to Video",
        subtitle = "Speak in Hindi/English to generate full video project",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "Meri aawaz se ek tech reel banao"
    ),
    VIDEO_TRANSLATE_DUB(
        id = "VIDEO_TRANSLATE_DUB",
        title = "Chinese Video Translate & Dub",
        subtitle = "Chinese to Hindi/English translation, captions & chunk resume",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "NVN, meri Chinese video ko Hindi mein dub karo."
    ),
    STORY_TO_MOVIE(
        id = "STORY_TO_MOVIE",
        title = "Story to Movie",
        subtitle = "Multi-chapter cinematic storyboard & scene builder",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "Ek short sci-fi kahani ko 4 scenes mein banao"
    ),
    TALKING_AVATAR(
        id = "TALKING_AVATAR",
        title = "Talking Avatar",
        subtitle = "Portrait voiceover prep + Secure Backend Lip-Sync API",
        category = ToolCategory.AVATAR,
        badge = CapabilityBadge.EXTERNAL_VIDEO_API,
        defaultPrompt = "Is photo ko talking avatar banao"
    ),
    AI_FACE_ANIMATION(
        id = "AI_FACE_ANIMATION",
        title = "AI Face Animation",
        subtitle = "Facial expression rig + Secure Backend Face Motion API",
        category = ToolCategory.AVATAR,
        badge = CapabilityBadge.EXTERNAL_VIDEO_API,
        defaultPrompt = "Portrait par subtle smile aur gaze animation lagao"
    ),
    AI_MOTION_EFFECTS(
        id = "AI_MOTION_EFFECTS",
        title = "AI Motion Effects",
        subtitle = "Real 3D zoom, glitch beat, neon pulse & film shake",
        category = ToolCategory.VISUAL,
        badge = CapabilityBadge.ON_DEVICE_DSP,
        defaultPrompt = "Cinematic zoom aur purple neon pulse effect lagao"
    ),
    AI_BACKGROUND_REMOVAL(
        id = "AI_BACKGROUND_REMOVAL",
        title = "AI Background Removal",
        subtitle = "Isolate photo subject on clean studio backdrop",
        category = ToolCategory.VISUAL,
        badge = CapabilityBadge.GEMINI_IMAGE_AI,
        defaultPrompt = "Remove background and place subject on pure obsidian studio backdrop"
    ),
    AI_OBJECT_REMOVAL(
        id = "AI_OBJECT_REMOVAL",
        title = "AI Object Removal",
        subtitle = "Erase unwanted objects from photos cleanly",
        category = ToolCategory.VISUAL,
        badge = CapabilityBadge.GEMINI_IMAGE_AI,
        defaultPrompt = "Remove unwanted background distractions cleanly"
    ),
    AI_UPSCALING(
        id = "AI_UPSCALING",
        title = "AI Upscaling",
        subtitle = "2K photo crisp enhancer (4K video needs backend GPU)",
        category = ToolCategory.VISUAL,
        badge = CapabilityBadge.GEMINI_IMAGE_AI,
        defaultPrompt = "Enhance sharpness, lighting clarity, and 2K detail"
    ),
    AI_REELS_SHORTS(
        id = "AI_REELS_SHORTS",
        title = "AI Reels & Shorts",
        subtitle = "9:16 viral hook, Hindi/English captions & fast-cut MP4",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "YouTube Shorts bana do trending motivation par"
    ),
    LONG_VIDEO_TO_SHORTS(
        id = "LONG_VIDEO_TO_SHORTS",
        title = "Long Video to Shorts",
        subtitle = "Real on-device video trimmer & highlight cutter",
        category = ToolCategory.VIDEO,
        badge = CapabilityBadge.ON_DEVICE_DSP,
        defaultPrompt = "Cut best 15-second highlight clip from long video"
    ),
    AUTO_BEAT_SYNC(
        id = "AUTO_BEAT_SYNC",
        title = "Auto Beat Sync",
        subtitle = "Real PCM beat-onset detector & cut-point sync",
        category = ToolCategory.AUDIO,
        badge = CapabilityBadge.ON_DEVICE_DSP,
        defaultPrompt = "Detect audio beats and align scene cuts"
    ),
    AI_MUSIC_SFX(
        id = "AI_MUSIC_SFX",
        title = "AI Music & SFX",
        subtitle = "Real synth SFX generator + Secure Backend Song API",
        category = ToolCategory.AUDIO,
        badge = CapabilityBadge.EXTERNAL_AUDIO_API,
        defaultPrompt = "Background music add karo dramatic purple cyber vibe"
    ),
    VOICE_CHANGER(
        id = "VOICE_CHANGER",
        title = "Voice Changer",
        subtitle = "Real mic recording + PCM pitch/robot/radio DSP",
        category = ToolCategory.AUDIO,
        badge = CapabilityBadge.ON_DEVICE_DSP,
        defaultPrompt = "Record voice and apply Deep Trailer or Cyber Robot"
    ),
    AI_SCRIPT_WRITER(
        id = "AI_SCRIPT_WRITER",
        title = "AI Script Writer",
        subtitle = "Hindi, English & Hinglish viral scripts with hooks",
        category = ToolCategory.GROWTH,
        badge = CapabilityBadge.ON_DEVICE_AND_GEMINI,
        defaultPrompt = "AI productivity par ek 45 second Hindi Reel script likho"
    ),
    AI_THUMBNAIL_GENERATOR(
        id = "AI_THUMBNAIL_GENERATOR",
        title = "AI Thumbnail Generator",
        subtitle = "16:9 / 9:16 high-CTR creator thumbnails with Gemini",
        category = ToolCategory.GROWTH,
        badge = CapabilityBadge.GEMINI_IMAGE_AI,
        defaultPrompt = "Futuristic purple and black YouTube thumbnail for AI video editing tutorial"
    ),
    CLOUD_PROJECT_BACKUP(
        id = "CLOUD_PROJECT_BACKUP",
        title = "Cloud Project Backup",
        subtitle = "Sync, rename, duplicate & restore NVN Creator projects",
        category = ToolCategory.GROWTH,
        badge = CapabilityBadge.CLOUD_FIRESTORE,
        defaultPrompt = "Backup and manage saved video projects in cloud"
    );

    companion object {
        fun fromId(id: String): StudioTool =
            entries.firstOrNull { it.id == id } ?: TEXT_TO_VIDEO
    }
}
