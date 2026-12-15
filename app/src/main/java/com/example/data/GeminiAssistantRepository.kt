package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiScriptResult
import com.example.model.CaptionSegment
import com.example.model.NvnCommandResult
import com.example.model.StoryboardScene
import com.example.model.StudioTool
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "GeminiAssistantRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class GeminiAssistantRepository {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "intentAction" to Schema.enumeration(
                values = listOf(
                    "CREATE_FROM_PHOTO",
                    "TEXT_TO_VIDEO",
                    "VOICE_TO_VIDEO",
                    "CREATE_SHORTS",
                    "TALKING_AVATAR",
                    "DUB_CHINESE_TO_HINDI",
                    "DUB_CHINESE_TO_ENGLISH",
                    "ADD_SUBTITLES",
                    "ADD_MUSIC",
                    "APPLY_CINEMATIC",
                    "SCRIPT_WRITER",
                    "THUMBNAIL",
                    "OPEN_PROJECTS",
                    "OPEN_TOOL",
                    "GENERAL_REPLY"
                ),
                description = "Detected creative action intent"
            ),
            "spokenReply" to Schema.string(
                description = "Natural, concise response from NVN AI in the user's language (Hindi/Hinglish if user spoke Hindi, English if user spoke English)"
            ),
            "replyLanguage" to Schema.enumeration(
                values = listOf("hi-IN", "en-IN"),
                description = "TTS locale matching the spokenReply language"
            ),
            "projectTitle" to Schema.string(description = "Short catchy video title"),
            "promptSummary" to Schema.string(description = "Refined creative brief for the workflow"),
            "durationSeconds" to Schema.integer(description = "Target duration in seconds between 5 and 180"),
            "aspectRatio" to Schema.enumeration(values = listOf("9:16", "16:9", "1:1")),
            "subtitleLanguage" to Schema.string(description = "e.g. Hindi, English, Hinglish"),
            "musicMood" to Schema.string(description = "e.g. Epic Ambient, Phonk Pulse, Lo-Fi Chill, Bollywood Acoustic"),
            "visualStyle" to Schema.string(description = "e.g. Cinematic Neon, Purple Noir, Dramatic Studio, Documentary"),
            "targetToolId" to Schema.enumeration(
                values = StudioTool.entries.map { it.id },
                description = "Best matching tool ID"
            )
        )
    )

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Project title"),
            "hook" to Schema.string(description = "Opening 3-second viral hook line"),
            "fullScript" to Schema.string(description = "Complete spoken narration script in requested language"),
            "subtitleLanguage" to Schema.string(description = "Subtitle language"),
            "musicMood" to Schema.string(description = "Suggested background music mood"),
            "hashtags" to Schema.array(items = Schema.string()),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short scene label"),
                        "narration" to Schema.string(description = "Spoken line & subtitle text for this scene"),
                        "visualPrompt" to Schema.string(description = "Detailed visual prompt for image/video generation"),
                        "cameraMotion" to Schema.enumeration(
                            values = listOf("Ken Burns Zoom", "Pan Left", "Dolly In", "Orbit", "Cinematic Push")
                        ),
                        "durationSeconds" to Schema.integer(description = "Scene length in seconds (3 to 15)")
                    )
                ),
                description = "3 to 6 storyboard scenes"
            )
        )
    )

    private val captionChunkSchema = Schema.obj(
        properties = mapOf(
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startOffsetMs" to Schema.integer(description = "Start offset inside this chunk in milliseconds (>= 0)"),
                        "endOffsetMs" to Schema.integer(description = "End offset inside this chunk in milliseconds (> startOffsetMs)"),
                        "originalChinese" to Schema.string(description = "Transcribed Mandarin/Chinese speech for this cue"),
                        "translatedText" to Schema.string(description = "Natural expressive translation in target language (Hindi or English)")
                    )
                ),
                description = "Time-aligned subtitle cues extracted from the audio or text chunk"
            )
        )
    )

    private fun commandConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = commandSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun scriptConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scriptSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun captionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionChunkSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = commandConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = commandConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = scriptConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = scriptConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryCaptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = captionConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCaptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = captionConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun understandVoiceCommand(
        utterance: String,
        activeProjectTitle: String?,
        photoCount: Int
    ): NvnCommandResult {
        val systemPrompt = buildString {
            appendLine("You are NVN AI, the bilingual Hindi & English voice-controlled creative director inside Voxora Motion AI (by NVN Creator).")
            appendLine("Understand natural Hindi, Hinglish, and English voice commands.")
            appendLine("Active project: ${activeProjectTitle ?: "None"}, Uploaded photos: $photoCount.")
            appendLine("Examples:")
            appendLine("- 'NVN, meri Chinese video ko Hindi mein dub karo.' -> intentAction=DUB_CHINESE_TO_HINDI, targetToolId=VIDEO_TRANSLATE_DUB, subtitleLanguage=Hindi, replyLanguage=hi-IN")
            appendLine("- 'Translate my Chinese video to English' -> intentAction=DUB_CHINESE_TO_ENGLISH, targetToolId=VIDEO_TRANSLATE_DUB, subtitleLanguage=English, replyLanguage=en-IN")
            appendLine("- 'NVN, meri photo se 30 second ki cinematic video banao.' -> intentAction=CREATE_FROM_PHOTO, durationSeconds=30, visualStyle=Cinematic Neon, targetToolId=PHOTO_TO_VIDEO_PRO, replyLanguage=hi-IN")
            appendLine("- 'NVN, is video mein Hindi captions laga do.' -> intentAction=ADD_SUBTITLES, subtitleLanguage=Hindi, replyLanguage=hi-IN")
            appendLine("- '30 second ki motivational video banao.' -> intentAction=TEXT_TO_VIDEO, durationSeconds=30, targetToolId=TEXT_TO_VIDEO, replyLanguage=hi-IN")
            appendLine("- 'Background music add karo.' -> intentAction=ADD_MUSIC, targetToolId=AI_MUSIC_SFX")
            appendLine("- 'Video ko cinematic banao.' -> intentAction=APPLY_CINEMATIC, visualStyle=Cinematic Neon")
            appendLine("- 'YouTube Shorts bana do.' -> intentAction=CREATE_SHORTS, aspectRatio=9:16, targetToolId=AI_REELS_SHORTS")
            appendLine("- 'Is photo ko talking avatar banao.' -> intentAction=TALKING_AVATAR, targetToolId=TALKING_AVATAR")
            appendLine("- 'Open my saved projects' -> intentAction=OPEN_PROJECTS, targetToolId=CLOUD_PROJECT_BACKUP")
            appendLine("Respond naturally in the user's language in spokenReply (max 2 sentences).")
            appendLine("User command: $utterance")
        }

        val jsonString = runWithFallback(primaryCommandModel, fallbackCommandModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(systemPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        return NvnCommandResult(
            intentAction = json.optString("intentAction", "GENERAL_REPLY"),
            spokenReply = json.optString("spokenReply", "Samajh gaya! Aapka studio workflow taiyar hai."),
            replyLanguage = json.optString("replyLanguage", "hi-IN"),
            projectTitle = json.optString("projectTitle", "NVN Creator Motion"),
            promptSummary = json.optString("promptSummary", utterance),
            durationSeconds = json.optInt("durationSeconds", 30).coerceIn(5, 180),
            aspectRatio = json.optString("aspectRatio", "9:16"),
            subtitleLanguage = json.optString("subtitleLanguage", "Hindi"),
            musicMood = json.optString("musicMood", "Epic Ambient"),
            visualStyle = json.optString("visualStyle", "Cinematic Neon"),
            targetToolId = json.optString("targetToolId", StudioTool.TEXT_TO_VIDEO.id)
        )
    }

    suspend fun generateScriptAndStoryboard(
        prompt: String,
        tool: StudioTool,
        durationSeconds: Int,
        aspectRatio: String,
        language: String,
        referenceImage: Bitmap? = null
    ): AiScriptResult {
        val textInstruction = buildString {
            appendLine("You are NVN Creator's lead film director & viral script writer inside Voxora Motion AI.")
            appendLine("Tool mode: ${tool.title} (${tool.subtitle})")
            appendLine("User prompt: $prompt")
            appendLine("Target duration: $durationSeconds seconds | Aspect ratio: $aspectRatio | Language: $language")
            appendLine("Create a complete production script and 3 to 5 visually rich storyboard scenes whose durations roughly sum to $durationSeconds seconds.")
            appendLine("If language is Hindi or Hinglish, write engaging natural Hindi/Hinglish narration and English visual prompts for image synthesis.")
        }

        val inputContent = if (referenceImage != null) {
            content {
                image(referenceImage)
                text(textInstruction)
            }
        } else {
            content {
                text(textInstruction)
            }
        }

        val jsonString = runWithFallback(primaryScriptModel, fallbackScriptModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val hashtagsArr = json.optJSONArray("hashtags")
        val hashtags = buildList {
            if (hashtagsArr != null) {
                for (i in 0 until hashtagsArr.length()) {
                    add(hashtagsArr.optString(i))
                }
            }
        }

        val scenesArr = json.optJSONArray("scenes")
        val scenes = buildList {
            if (scenesArr != null) {
                for (i in 0 until scenesArr.length()) {
                    val obj = scenesArr.optJSONObject(i) ?: continue
                    add(
                        StoryboardScene(
                            id = UUID.randomUUID().toString(),
                            index = i + 1,
                            title = obj.optString("title", "Scene ${i + 1}"),
                            narration = obj.optString("narration", ""),
                            visualPrompt = obj.optString("visualPrompt", prompt),
                            cameraMotion = obj.optString("cameraMotion", "Ken Burns Zoom"),
                            durationSeconds = obj.optInt("durationSeconds", 6).coerceIn(3, 20)
                        )
                    )
                }
            }
        }

        return AiScriptResult(
            title = json.optString("title", "NVN Motion Project"),
            hook = json.optString("hook", ""),
            fullScript = json.optString("fullScript", ""),
            subtitleLanguage = json.optString("subtitleLanguage", language),
            musicMood = json.optString("musicMood", "Epic Ambient"),
            hashtags = hashtags,
            scenes = scenes
        )
    }

    /**
     * Real multimodal Chinese -> Hindi or Chinese -> English transcription, translation,
     * and time-aligned caption generation via Firebase AI Logic.
     */
    suspend fun translateAndCaptionChunk(
        audioChunkFile: File?,
        rawChineseText: String?,
        targetLanguage: String,
        chunkIndex: Int,
        chunkStartMs: Long,
        chunkDurationMs: Long,
        startingOrderIndex: Int
    ): List<CaptionSegment> {
        val instruction = buildString {
            appendLine("You are an expert Mandarin Chinese to $targetLanguage audiovisual translator and subtitle timer.")
            appendLine("Chunk #$chunkIndex covers $chunkDurationMs ms starting at ${chunkStartMs}ms in the video.")
            if (audioChunkFile != null) {
                appendLine("Listen carefully to the Chinese speech in the attached audio chunk.")
                appendLine("Transcribe each spoken sentence in originalChinese and provide natural, expressive $targetLanguage dubbing/subtitle lines in translatedText.")
                appendLine("Ensure startOffsetMs and endOffsetMs are accurate relative to 0..$chunkDurationMs ms.")
                appendLine("If the chunk contains no clear speech, return an empty segments array [].")
            } else {
                appendLine("Translate the following Chinese text into natural, expressive $targetLanguage subtitle segments:")
                appendLine(rawChineseText.orEmpty())
                appendLine("Split into concise readable caption cues across 0..$chunkDurationMs ms.")
            }
        }

        val inputContent = if (audioChunkFile != null) {
            require(audioChunkFile.exists()) { "Audio chunk file missing: ${audioChunkFile.name}" }
            require(audioChunkFile.length() <= MAX_INLINE_AUDIO_BYTES) {
                "Audio chunk exceeds 18MB limit; split into shorter chunks."
            }
            val bytes = audioChunkFile.readBytes()
            content {
                inlineData(bytes, "audio/mp4")
                text(instruction)
            }
        } else {
            require(!rawChineseText.isNullOrBlank()) { "Provide a Chinese video/audio file or Chinese text." }
            content {
                text(instruction)
            }
        }

        val jsonString = runWithFallback(primaryCaptionModel, fallbackCaptionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        return parseCaptionChunkJson(
            jsonString = jsonString,
            targetLanguage = targetLanguage,
            chunkStartMs = chunkStartMs,
            chunkDurationMs = chunkDurationMs,
            startingOrderIndex = startingOrderIndex
        )
    }

    suspend fun generateOrEditImage(
        prompt: String,
        inputBitmap: Bitmap? = null,
        aspectRatio: String = "16:9",
        highRes2K: Boolean = false
    ): Bitmap {
        val ratio = when (aspectRatio) {
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "1:1" -> AspectRatio.SQUARE_1x1
            else -> AspectRatio.LANDSCAPE_16x9
        }

        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(if (highRes2K) ImageSize.SIZE_2K else ImageSize.SIZE_1K)
                .build()
        }

        val model = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (inputBitmap != null) {
                model.generateContent(
                    content {
                        image(inputBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Gemini image model returned no image output.")
        }
    }

    companion object {
        internal fun parseCaptionChunkJson(
            jsonString: String,
            targetLanguage: String,
            chunkStartMs: Long,
            chunkDurationMs: Long,
            startingOrderIndex: Int
        ): List<CaptionSegment> {
            val json = JSONObject(jsonString)
            val arr = json.optJSONArray("segments") ?: return emptyList()
            val safeChunkDur = chunkDurationMs.coerceAtLeast(1_000L)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val startOffset = obj.optLong("startOffsetMs", i * 2_000L).coerceIn(0L, safeChunkDur)
                    val endOffset = obj.optLong("endOffsetMs", startOffset + 2_500L)
                        .coerceIn(startOffset + 300L, safeChunkDur + 500L)
                    val original = obj.optString("originalChinese", "").trim()
                    val translated = obj.optString("translatedText", "").trim()
                    if (original.isNotBlank() || translated.isNotBlank()) {
                        add(
                            CaptionSegment(
                                id = UUID.randomUUID().toString(),
                                orderIndex = (startingOrderIndex + size).toLong(),
                                startMs = chunkStartMs + startOffset,
                                endMs = chunkStartMs + endOffset,
                                sourceLanguage = "Chinese",
                                targetLanguage = targetLanguage,
                                originalText = original,
                                translatedText = translated.ifBlank { original }
                            )
                        )
                    }
                }
            }
        }
    }
}
