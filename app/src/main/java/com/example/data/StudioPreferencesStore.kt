package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CaptionSegment
import com.example.model.ChunkCheckpoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "voxora_studio_prefs")

data class AutosaveDraft(
    val userId: String,
    val activeProjectId: String?,
    val toolId: String,
    val title: String,
    val prompt: String,
    val aspectRatio: String,
    val durationSeconds: Int,
    val language: String,
    val voiceProfile: String,
    val subtitleLanguage: String,
    val musicMood: String,
    val colorGrade: String,
    val playbackSpeed: Double,
    val resolution: String,
    val fps: Int,
    val audioBitrateKbps: Int,
    val importedFontPath: String,
    val importedAudioPath: String,
    val savedAtMs: Long
)

class StudioPreferencesStore(private val context: Context) {

    private val keyBackendProxyUrl = stringPreferencesKey("backend_proxy_url")
    private val keyHandsFreeConsent = booleanPreferencesKey("hands_free_consent_granted")
    private val keyAutosaveDraft = stringPreferencesKey("autosave_draft_json")
    private val keyChunkCheckpoint = stringPreferencesKey("chunk_checkpoint_json")

    val backendProxyUrl: Flow<String> = context.studioDataStore.data.map { prefs ->
        prefs[keyBackendProxyUrl].orEmpty()
    }

    val handsFreeConsentGranted: Flow<Boolean> = context.studioDataStore.data.map { prefs ->
        prefs[keyHandsFreeConsent] ?: false
    }

    suspend fun setBackendProxyUrl(url: String) {
        context.studioDataStore.edit { prefs ->
            prefs[keyBackendProxyUrl] = url.trim()
        }
    }

    suspend fun setHandsFreeConsent(granted: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[keyHandsFreeConsent] = granted
        }
    }

    suspend fun saveAutosaveDraft(draft: AutosaveDraft) {
        val json = JSONObject().apply {
            put("userId", draft.userId)
            put("activeProjectId", draft.activeProjectId ?: "")
            put("toolId", draft.toolId)
            put("title", draft.title)
            put("prompt", draft.prompt)
            put("aspectRatio", draft.aspectRatio)
            put("durationSeconds", draft.durationSeconds)
            put("language", draft.language)
            put("voiceProfile", draft.voiceProfile)
            put("subtitleLanguage", draft.subtitleLanguage)
            put("musicMood", draft.musicMood)
            put("colorGrade", draft.colorGrade)
            put("playbackSpeed", draft.playbackSpeed)
            put("resolution", draft.resolution)
            put("fps", draft.fps)
            put("audioBitrateKbps", draft.audioBitrateKbps)
            put("importedFontPath", draft.importedFontPath)
            put("importedAudioPath", draft.importedAudioPath)
            put("savedAtMs", draft.savedAtMs)
        }.toString()
        context.studioDataStore.edit { prefs ->
            prefs[keyAutosaveDraft] = json
        }
    }

    suspend fun loadAutosaveDraft(userId: String): AutosaveDraft? {
        val raw = context.studioDataStore.data.first()[keyAutosaveDraft].orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val json = JSONObject(raw)
            if (json.optString("userId") != userId) return null
            AutosaveDraft(
                userId = userId,
                activeProjectId = json.optString("activeProjectId").ifBlank { null },
                toolId = json.optString("toolId", "PHOTO_TO_VIDEO_PRO"),
                title = json.optString("title", "NVN Cinematic Motion"),
                prompt = json.optString("prompt", ""),
                aspectRatio = json.optString("aspectRatio", "9:16"),
                durationSeconds = json.optInt("durationSeconds", 30),
                language = json.optString("language", "Hindi"),
                voiceProfile = json.optString("voiceProfile", "NVN Hindi Male"),
                subtitleLanguage = json.optString("subtitleLanguage", "Hindi"),
                musicMood = json.optString("musicMood", "Epic Ambient"),
                colorGrade = json.optString("colorGrade", "Purple Noir"),
                playbackSpeed = json.optDouble("playbackSpeed", 1.0),
                resolution = json.optString("resolution", "1080p"),
                fps = json.optInt("fps", 30),
                audioBitrateKbps = json.optInt("audioBitrateKbps", 192),
                importedFontPath = json.optString("importedFontPath", ""),
                importedAudioPath = json.optString("importedAudioPath", ""),
                savedAtMs = json.optLong("savedAtMs", 0L)
            )
        }.getOrNull()
    }

    suspend fun saveChunkCheckpoint(checkpoint: ChunkCheckpoint?) {
        context.studioDataStore.edit { prefs ->
            if (checkpoint == null) {
                prefs.remove(keyChunkCheckpoint)
            } else {
                val captionsJson = JSONArray().apply {
                    checkpoint.captions.forEach { seg ->
                        put(
                            JSONObject().apply {
                                put("id", seg.id)
                                put("userId", seg.userId)
                                put("orderIndex", seg.orderIndex)
                                put("startMs", seg.startMs)
                                put("endMs", seg.endMs)
                                put("sourceLanguage", seg.sourceLanguage)
                                put("targetLanguage", seg.targetLanguage)
                                put("originalText", seg.originalText)
                                put("translatedText", seg.translatedText)
                            }
                        )
                    }
                }
                val root = JSONObject().apply {
                    put("sourceUri", checkpoint.sourceUri)
                    put("sourceName", checkpoint.sourceName)
                    put("targetLanguage", checkpoint.targetLanguage)
                    put("totalDurationMs", checkpoint.totalDurationMs)
                    put("chunkDurationMs", checkpoint.chunkDurationMs)
                    put("totalChunks", checkpoint.totalChunks)
                    put("completedChunks", checkpoint.completedChunks)
                    put("captions", captionsJson)
                }
                prefs[keyChunkCheckpoint] = root.toString()
            }
        }
    }

    suspend fun loadChunkCheckpoint(): ChunkCheckpoint? {
        val raw = context.studioDataStore.data.first()[keyChunkCheckpoint].orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("captions") ?: JSONArray()
            val captions = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        CaptionSegment(
                            id = obj.optString("id"),
                            userId = obj.optString("userId"),
                            orderIndex = obj.optLong("orderIndex", i.toLong()),
                            startMs = obj.optLong("startMs", 0L),
                            endMs = obj.optLong("endMs", 2500L),
                            sourceLanguage = obj.optString("sourceLanguage", "Chinese"),
                            targetLanguage = obj.optString("targetLanguage", "Hindi"),
                            originalText = obj.optString("originalText"),
                            translatedText = obj.optString("translatedText")
                        )
                    )
                }
            }
            ChunkCheckpoint(
                sourceUri = root.optString("sourceUri"),
                sourceName = root.optString("sourceName", "Imported Video"),
                targetLanguage = root.optString("targetLanguage", "Hindi"),
                totalDurationMs = root.optLong("totalDurationMs", 0L),
                chunkDurationMs = root.optLong("chunkDurationMs", 20_000L),
                totalChunks = root.optInt("totalChunks", 1),
                completedChunks = root.optInt("completedChunks", 0),
                captions = captions
            )
        }.getOrNull()
    }
}
