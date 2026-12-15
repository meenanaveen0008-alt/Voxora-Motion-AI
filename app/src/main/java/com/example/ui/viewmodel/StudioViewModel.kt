package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AutosaveDraft
import com.example.data.ExternalProviderResult
import com.example.data.ExternalVideoProviderClient
import com.example.data.FirestoreStudioRepository
import com.example.data.GeminiAssistantRepository
import com.example.data.StudioPreferencesStore
import com.example.media.BeatAnalysisResult
import com.example.media.NvnVoiceEngine
import com.example.media.OnDeviceAudioEngine
import com.example.media.OnDeviceVideoEngine
import com.example.media.SfxPreset
import com.example.media.VoiceEffectPreset
import com.example.model.AiScriptResult
import com.example.model.CaptionSegment
import com.example.model.ChunkCheckpoint
import com.example.model.DestructiveConfirmation
import com.example.model.ExportCapabilities
import com.example.model.ExportRecord
import com.example.model.NvnCommandResult
import com.example.model.StoryboardScene
import com.example.model.StudioTool
import com.example.model.VideoProject
import com.example.model.VoiceCommandLog
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class Working(val progress: Int, val stage: String) : GenerationStatus
    data class Completed(val file: File, val providerLabel: String) : GenerationStatus
    data class ProviderUnavailable(val message: String) : GenerationStatus
    data class Failed(val message: String) : GenerationStatus
}

data class WorkflowState(
    val activeProjectId: String? = null,
    val selectedTool: StudioTool = StudioTool.PHOTO_TO_VIDEO_PRO,
    val title: String = "NVN Cinematic Motion",
    val prompt: String = "",
    val aspectRatio: String = "9:16",
    val durationSeconds: Int = 30,
    val language: String = "Hindi",
    val visualStyle: String = "Cinematic Neon",
    val voiceProfile: String = "NVN Hindi Male",
    val subtitleLanguage: String = "Hindi",
    val musicMood: String = "Epic Ambient",
    val colorGrade: String = "Purple Noir",
    val playbackSpeed: Double = 1.0,
    val resolution: String = "1080p",
    val fps: Int = 30,
    val audioBitrateKbps: Int = 192,
    val showSubtitles: Boolean = true,
    val selectedMotionStyle: String = "Ken Burns Zoom",
    val useExternalProvider: Boolean = false,
    val uploadedPhotoUris: List<Uri> = emptyList(),
    val uploadedBitmaps: List<Bitmap> = emptyList(),
    val importedFontPath: String = "",
    val importedFontName: String = "",
    val importedAudioPath: String = "",
    val importedAudioName: String = "",
    val captions: List<CaptionSegment> = emptyList(),
    val scriptResult: AiScriptResult? = null,
    val scenes: List<StoryboardScene> = emptyList(),
    val isGeneratingScript: Boolean = false,
    val isGeneratingKeyframes: Boolean = false,
    val scriptError: String? = null,
    val generationStatus: GenerationStatus = GenerationStatus.Idle,
    val outputVideoFile: File? = null
)

data class NvnAssistantState(
    val selectedLanguageTag: String = "hi-IN",
    val autoSpeakReply: Boolean = true,
    val handsFreeConsentGranted: Boolean = false,
    val showHandsFreeConsentDialog: Boolean = false,
    val showPrivacySheet: Boolean = false,
    val isThinking: Boolean = false,
    val lastTranscript: String = "",
    val lastCommandResult: NvnCommandResult? = null,
    val statusMessage: String = "Bolkar ya likhkar poochein — Hindi ya English mein!",
    val errorMessage: String? = null
)

data class TranslationDubState(
    val sourceUri: Uri? = null,
    val sourceName: String = "",
    val totalDurationMs: Long = 0L,
    val rawChineseInput: String = "",
    val targetLanguage: String = "Hindi",
    val isTranslating: Boolean = false,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val stageMessage: String = "",
    val savedCheckpoint: ChunkCheckpoint? = null,
    val errorMessage: String? = null
)

data class ImageToolState(
    val inputUri: Uri? = null,
    val inputBitmap: Bitmap? = null,
    val outputBitmap: Bitmap? = null,
    val prompt: String = "",
    val aspectRatio: String = "16:9",
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val savedMessage: String? = null
)

data class LongToShortsState(
    val sourceUri: Uri? = null,
    val totalDurationMs: Long = 0L,
    val previewFrames: List<Bitmap> = emptyList(),
    val startMs: Long = 0L,
    val endMs: Long = 15_000L,
    val isTrimming: Boolean = false,
    val progress: Int = 0,
    val outputFile: File? = null,
    val errorMessage: String? = null
)

data class AudioStudioState(
    val recordedSamples: ShortArray? = null,
    val processedSamples: ShortArray? = null,
    val selectedVoiceEffect: VoiceEffectPreset = VoiceEffectPreset.DEEP_TRAILER,
    val selectedSfxPreset: SfxPreset = SfxPreset.PURPLE_PULSE,
    val sfxSamples: ShortArray? = null,
    val beatResult: BeatAnalysisResult? = null,
    val isProcessing: Boolean = false,
    val exportedWavFile: File? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class StudioViewModel(
    private val currentUserId: String,
    private val displayName: String,
    private val firestoreRepo: FirestoreStudioRepository,
    private val geminiRepo: GeminiAssistantRepository,
    private val externalVideoClient: ExternalVideoProviderClient,
    private val prefsStore: StudioPreferencesStore,
    val voiceEngine: NvnVoiceEngine,
    val videoEngine: OnDeviceVideoEngine,
    val audioEngine: OnDeviceAudioEngine
) : ViewModel() {

    val projectsState: StateFlow<CloudUiState<List<VideoProject>>> =
        firestoreRepo.observeProjects(currentUserId)
            .map<List<VideoProject>, CloudUiState<List<VideoProject>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud projects", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync cloud projects"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    val voiceLogsState: StateFlow<CloudUiState<List<VoiceCommandLog>>> =
        firestoreRepo.observeVoiceLogs(currentUserId)
            .map<List<VoiceCommandLog>, CloudUiState<List<VoiceCommandLog>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Failed to load voice logs"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    val exportsState: StateFlow<CloudUiState<List<ExportRecord>>> =
        firestoreRepo.observeExports(currentUserId)
            .map<List<ExportRecord>, CloudUiState<List<ExportRecord>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Failed to load export history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    val backendProxyUrl: StateFlow<String> = prefsStore.backendProxyUrl.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ""
    )

    val exportCapabilities: ExportCapabilities = videoEngine.probeExportCapabilities()

    private val _workflow = MutableStateFlow(
        WorkflowState(
            resolution = if ("1080p" in exportCapabilities.supportedResolutions) "1080p" else "720p",
            fps = if (30 in exportCapabilities.supportedFps) 30 else 24
        )
    )
    val workflow: StateFlow<WorkflowState> = _workflow.asStateFlow()

    private val _assistant = MutableStateFlow(NvnAssistantState())
    val assistant: StateFlow<NvnAssistantState> = _assistant.asStateFlow()

    private val _translation = MutableStateFlow(TranslationDubState())
    val translation: StateFlow<TranslationDubState> = _translation.asStateFlow()

    private val _imageTool = MutableStateFlow(ImageToolState())
    val imageTool: StateFlow<ImageToolState> = _imageTool.asStateFlow()

    private val _longToShorts = MutableStateFlow(LongToShortsState())
    val longToShorts: StateFlow<LongToShortsState> = _longToShorts.asStateFlow()

    private val _audioStudio = MutableStateFlow(AudioStudioState())
    val audioStudio: StateFlow<AudioStudioState> = _audioStudio.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<DestructiveConfirmation?>(null)
    val pendingConfirmation: StateFlow<DestructiveConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingAutosaveRestore = MutableStateFlow<AutosaveDraft?>(null)
    val pendingAutosaveRestore: StateFlow<AutosaveDraft?> = _pendingAutosaveRestore.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private var renderJob: Job? = null
    private var translationJob: Job? = null
    private var autosaveJob: Job? = null
    private var captionObserverJob: Job? = null

    val isExternalVideoApiConfigured: Boolean
        get() = externalVideoClient.isValidProxyUrl(backendProxyUrl.value)

    val externalVideoHost: String
        get() = externalVideoClient.getEndpointHost(backendProxyUrl.value)

    init {
        viewModelScope.launch {
            firestoreRepo.ensureCreatorProfile(displayName)
        }
        viewModelScope.launch {
            prefsStore.handsFreeConsentGranted.collect { granted ->
                _assistant.update { it.copy(handsFreeConsentGranted = granted) }
            }
        }
        viewModelScope.launch {
            val savedCheckpoint = prefsStore.loadChunkCheckpoint()
            if (savedCheckpoint != null) {
                _translation.update {
                    it.copy(
                        savedCheckpoint = savedCheckpoint,
                        targetLanguage = savedCheckpoint.targetLanguage,
                        sourceName = savedCheckpoint.sourceName,
                        totalDurationMs = savedCheckpoint.totalDurationMs,
                        currentChunk = savedCheckpoint.completedChunks,
                        totalChunks = savedCheckpoint.totalChunks
                    )
                }
                if (savedCheckpoint.captions.isNotEmpty() && _workflow.value.captions.isEmpty()) {
                    _workflow.update { it.copy(captions = savedCheckpoint.captions) }
                }
            }
            val draft = prefsStore.loadAutosaveDraft(currentUserId)
            if (draft != null && draft.prompt.isNotBlank()) {
                _pendingAutosaveRestore.value = draft
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun confirmAction() {
        val req = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        req.onConfirm()
    }

    fun restoreAutosaveDraft() {
        val draft = _pendingAutosaveRestore.value ?: return
        _pendingAutosaveRestore.value = null
        _workflow.update {
            it.copy(
                activeProjectId = draft.activeProjectId,
                selectedTool = StudioTool.fromId(draft.toolId),
                title = draft.title,
                prompt = draft.prompt,
                aspectRatio = draft.aspectRatio,
                durationSeconds = draft.durationSeconds,
                language = draft.language,
                voiceProfile = draft.voiceProfile,
                subtitleLanguage = draft.subtitleLanguage,
                musicMood = draft.musicMood,
                colorGrade = draft.colorGrade,
                playbackSpeed = draft.playbackSpeed,
                resolution = draft.resolution,
                fps = draft.fps,
                audioBitrateKbps = draft.audioBitrateKbps,
                importedFontPath = draft.importedFontPath,
                importedFontName = File(draft.importedFontPath).name.takeIf { draft.importedFontPath.isNotBlank() }.orEmpty(),
                importedAudioPath = draft.importedAudioPath,
                importedAudioName = File(draft.importedAudioPath).name.takeIf { draft.importedAudioPath.isNotBlank() }.orEmpty()
            )
        }
        _bannerMessage.value = "Restored autosaved draft '${draft.title}'"
    }

    fun dismissAutosaveDraft() {
        _pendingAutosaveRestore.value = null
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(800L)
            val s = _workflow.value
            prefsStore.saveAutosaveDraft(
                AutosaveDraft(
                    userId = currentUserId,
                    activeProjectId = s.activeProjectId,
                    toolId = s.selectedTool.id,
                    title = s.title,
                    prompt = s.prompt,
                    aspectRatio = s.aspectRatio,
                    durationSeconds = s.durationSeconds,
                    language = s.language,
                    voiceProfile = s.voiceProfile,
                    subtitleLanguage = s.subtitleLanguage,
                    musicMood = s.musicMood,
                    colorGrade = s.colorGrade,
                    playbackSpeed = s.playbackSpeed,
                    resolution = s.resolution,
                    fps = s.fps,
                    audioBitrateKbps = s.audioBitrateKbps,
                    importedFontPath = s.importedFontPath,
                    importedAudioPath = s.importedAudioPath,
                    savedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun saveBackendProxyUrl(url: String) {
        viewModelScope.launch {
            prefsStore.setBackendProxyUrl(url)
            _bannerMessage.value = if (url.trim().startsWith("https://")) {
                "Secure backend URL saved (no keys stored in APK)"
            } else {
                "Backend proxy cleared"
            }
        }
    }

    // --- Voice Assistant, Hands-Free Mode & Privacy Controls ---

    fun setAssistantLanguage(tag: String) {
        _assistant.update { it.copy(selectedLanguageTag = tag, errorMessage = null) }
    }

    fun toggleAutoSpeak() {
        _assistant.update { it.copy(autoSpeakReply = !it.autoSpeakReply) }
    }

    fun openPrivacySheet() {
        _assistant.update { it.copy(showPrivacySheet = true) }
    }

    fun closePrivacySheet() {
        _assistant.update { it.copy(showPrivacySheet = false) }
    }

    fun requestToggleHandsFree(
        hasMicPermission: Boolean,
        onRequestPermission: () -> Unit,
        onNavigateToTool: (StudioTool) -> Unit,
        onNavigateToWorkflow: () -> Unit
    ) {
        if (voiceEngine.handsFreeActive.value) {
            voiceEngine.setHandsFreeActive(false)
            _assistant.update { it.copy(statusMessage = "Hands-free paused. Mic off.") }
            return
        }
        if (!hasMicPermission) {
            onRequestPermission()
            return
        }
        if (!_assistant.value.handsFreeConsentGranted) {
            _assistant.update { it.copy(showHandsFreeConsentDialog = true) }
        } else {
            voiceEngine.setHandsFreeActive(true)
            startVoiceListening(onNavigateToTool, onNavigateToWorkflow)
        }
    }

    fun acceptHandsFreeConsent(
        onNavigateToTool: (StudioTool) -> Unit,
        onNavigateToWorkflow: () -> Unit
    ) {
        viewModelScope.launch {
            prefsStore.setHandsFreeConsent(true)
            _assistant.update { it.copy(showHandsFreeConsentDialog = false, handsFreeConsentGranted = true) }
            voiceEngine.setHandsFreeActive(true)
            startVoiceListening(onNavigateToTool, onNavigateToWorkflow)
        }
    }

    fun declineHandsFreeConsent() {
        voiceEngine.setHandsFreeActive(false)
        _assistant.update { it.copy(showHandsFreeConsentDialog = false) }
    }

    fun onAppPaused() {
        voiceEngine.onAppPaused()
        audioEngine.stopMicRecording()
    }

    fun requestClearVoiceHistory() {
        _pendingConfirmation.value = DestructiveConfirmation(
            title = "Clear Voice Command History?",
            message = "This permanently deletes all stored NVN AI voice transcripts from your Cloud Privacy log.",
            confirmLabel = "Delete Logs",
            onConfirm = {
                viewModelScope.launch {
                    firestoreRepo.clearAllVoiceLogs()
                        .onSuccess { count ->
                            _assistant.update { it.copy(lastTranscript = "", statusMessage = "Voice history cleared.") }
                            _bannerMessage.value = "Cleared $count voice transcript(s)"
                        }
                        .onFailure { err ->
                            _bannerMessage.value = "Failed to clear logs: ${err.localizedMessage}"
                        }
                }
            }
        )
    }

    fun startVoiceListening(onNavigateToTool: (StudioTool) -> Unit, onNavigateToWorkflow: () -> Unit) {
        _assistant.update { it.copy(errorMessage = null, statusMessage = "Listening... (Hindi / English)") }
        voiceEngine.startListening(
            languageTag = _assistant.value.selectedLanguageTag,
            onResult = { transcript ->
                processVoiceCommand(transcript, onNavigateToTool, onNavigateToWorkflow)
            },
            onError = { err ->
                voiceEngine.setHandsFreeActive(false)
                _assistant.update { it.copy(errorMessage = err, statusMessage = "Tap mic or try an example command") }
            }
        )
    }

    fun stopVoiceListening() {
        voiceEngine.setHandsFreeActive(false)
        voiceEngine.stopListening()
    }

    fun processVoiceCommand(
        utterance: String,
        onNavigateToTool: ((StudioTool) -> Unit)? = null,
        onNavigateToWorkflow: (() -> Unit)? = null,
        onNavigateToProjects: (() -> Unit)? = null
    ) {
        val clean = utterance.trim()
        if (clean.isEmpty()) return

        viewModelScope.launch {
            _assistant.update {
                it.copy(
                    isThinking = true,
                    lastTranscript = clean,
                    errorMessage = null,
                    statusMessage = "NVN AI command samajh raha hai..."
                )
            }
            try {
                val cmd = geminiRepo.understandVoiceCommand(
                    utterance = clean,
                    activeProjectTitle = _workflow.value.title,
                    photoCount = _workflow.value.uploadedBitmaps.size
                )
                _assistant.update {
                    it.copy(
                        isThinking = false,
                        lastCommandResult = cmd,
                        statusMessage = cmd.spokenReply
                    )
                }

                firestoreRepo.logVoiceCommand(
                    transcript = clean,
                    language = cmd.replyLanguage,
                    intentAction = cmd.intentAction,
                    assistantReply = cmd.spokenReply
                )

                val resumeHandsFree = {
                    if (voiceEngine.handsFreeActive.value && onNavigateToTool != null && onNavigateToWorkflow != null) {
                        startVoiceListening(onNavigateToTool, onNavigateToWorkflow)
                    }
                }

                if (_assistant.value.autoSpeakReply) {
                    voiceEngine.speak(cmd.spokenReply, cmd.replyLanguage, _workflow.value.voiceProfile) {
                        resumeHandsFree()
                    }
                } else {
                    resumeHandsFree()
                }

                applyCommandToStudio(cmd, onNavigateToTool, onNavigateToWorkflow, onNavigateToProjects)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice command understanding failed", e)
                voiceEngine.setHandsFreeActive(false)
                _assistant.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = e.localizedMessage ?: "NVN AI could not process command."
                    )
                }
            }
        }
    }

    private fun applyCommandToStudio(
        cmd: NvnCommandResult,
        onNavigateToTool: ((StudioTool) -> Unit)?,
        onNavigateToWorkflow: (() -> Unit)?,
        onNavigateToProjects: (() -> Unit)?
    ) {
        val targetTool = StudioTool.fromId(cmd.targetToolId)
        val applyNewCreation = {
            _workflow.update {
                it.copy(
                    selectedTool = targetTool,
                    title = cmd.projectTitle.ifBlank { it.title },
                    prompt = cmd.promptSummary,
                    durationSeconds = cmd.durationSeconds,
                    aspectRatio = cmd.aspectRatio,
                    subtitleLanguage = cmd.subtitleLanguage,
                    musicMood = cmd.musicMood,
                    visualStyle = cmd.visualStyle,
                    scriptError = null
                )
            }
            scheduleAutosave()
            onNavigateToWorkflow?.invoke()
            Unit
        }

        when (cmd.intentAction) {
            "DUB_CHINESE_TO_HINDI" -> {
                _translation.update { it.copy(targetLanguage = "Hindi") }
                selectTool(StudioTool.VIDEO_TRANSLATE_DUB, prefillPrompt = cmd.promptSummary)
                onNavigateToTool?.invoke(StudioTool.VIDEO_TRANSLATE_DUB)
            }
            "DUB_CHINESE_TO_ENGLISH" -> {
                _translation.update { it.copy(targetLanguage = "English") }
                selectTool(StudioTool.VIDEO_TRANSLATE_DUB, prefillPrompt = cmd.promptSummary)
                onNavigateToTool?.invoke(StudioTool.VIDEO_TRANSLATE_DUB)
            }
            "ADD_SUBTITLES" -> {
                _workflow.update {
                    it.copy(
                        subtitleLanguage = cmd.subtitleLanguage,
                        showSubtitles = true
                    )
                }
                scheduleAutosave()
                _bannerMessage.value = "Captions enabled in ${cmd.subtitleLanguage}"
            }
            "ADD_MUSIC" -> {
                _workflow.update { it.copy(musicMood = cmd.musicMood) }
                scheduleAutosave()
                _bannerMessage.value = "Music mood updated: ${cmd.musicMood}"
            }
            "APPLY_CINEMATIC" -> {
                _workflow.update {
                    it.copy(
                        visualStyle = cmd.visualStyle,
                        colorGrade = "Purple Noir",
                        selectedMotionStyle = "Cinematic Push"
                    )
                }
                scheduleAutosave()
                _bannerMessage.value = "Cinematic Purple Noir grade applied"
            }
            "OPEN_PROJECTS" -> {
                if (onNavigateToProjects != null) {
                    onNavigateToProjects()
                } else {
                    onNavigateToTool?.invoke(StudioTool.CLOUD_PROJECT_BACKUP)
                }
            }
            "SCRIPT_WRITER", "THUMBNAIL", "TALKING_AVATAR" -> {
                selectTool(targetTool, prefillPrompt = cmd.promptSummary)
                onNavigateToTool?.invoke(targetTool)
            }
            else -> {
                val hasUnsavedWork = _workflow.value.scenes.isNotEmpty() || _workflow.value.captions.isNotEmpty()
                if (hasUnsavedWork && cmd.promptSummary.isNotBlank()) {
                    _pendingConfirmation.value = DestructiveConfirmation(
                        title = "Start New Project From Voice?",
                        message = "NVN AI wants to launch '${cmd.projectTitle}'. Replace current scenes in workspace?",
                        confirmLabel = "Replace & Launch",
                        onConfirm = applyNewCreation
                    )
                } else {
                    applyNewCreation()
                }
            }
        }
    }

    fun selectTool(tool: StudioTool, prefillPrompt: String? = null) {
        _workflow.update {
            it.copy(
                selectedTool = tool,
                prompt = prefillPrompt ?: it.prompt.ifBlank { tool.defaultPrompt },
                aspectRatio = if (tool == StudioTool.AI_REELS_SHORTS || tool == StudioTool.LONG_VIDEO_TO_SHORTS) "9:16" else it.aspectRatio,
                useExternalProvider = tool.badge.requiresExternalApi,
                scriptError = null,
                generationStatus = GenerationStatus.Idle
            )
        }
        _imageTool.update {
            it.copy(
                prompt = prefillPrompt ?: tool.defaultPrompt,
                errorMessage = null,
                savedMessage = null
            )
        }
        scheduleAutosave()
    }

    fun updateWorkflowFields(
        title: String = _workflow.value.title,
        prompt: String = _workflow.value.prompt,
        aspectRatio: String = _workflow.value.aspectRatio,
        durationSeconds: Int = _workflow.value.durationSeconds,
        language: String = _workflow.value.language,
        voiceProfile: String = _workflow.value.voiceProfile,
        subtitleLanguage: String = _workflow.value.subtitleLanguage,
        musicMood: String = _workflow.value.musicMood,
        colorGrade: String = _workflow.value.colorGrade,
        playbackSpeed: Double = _workflow.value.playbackSpeed,
        resolution: String = _workflow.value.resolution,
        fps: Int = _workflow.value.fps,
        audioBitrateKbps: Int = _workflow.value.audioBitrateKbps,
        showSubtitles: Boolean = _workflow.value.showSubtitles,
        motionStyle: String = _workflow.value.selectedMotionStyle,
        useExternalProvider: Boolean = _workflow.value.useExternalProvider
    ) {
        _workflow.update {
            it.copy(
                title = title,
                prompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                language = language,
                voiceProfile = voiceProfile,
                subtitleLanguage = subtitleLanguage,
                musicMood = musicMood,
                colorGrade = colorGrade,
                playbackSpeed = playbackSpeed,
                resolution = resolution,
                fps = fps,
                audioBitrateKbps = audioBitrateKbps,
                showSubtitles = showSubtitles,
                selectedMotionStyle = motionStyle,
                useExternalProvider = useExternalProvider
            )
        }
        scheduleAutosave()
    }

    fun addUploadedPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val loaded = uris.mapNotNull { uri -> videoEngine.loadBitmapFromUri(uri, 1280) }
            _workflow.update { current ->
                current.copy(
                    uploadedPhotoUris = (current.uploadedPhotoUris + uris).take(8),
                    uploadedBitmaps = (current.uploadedBitmaps + loaded).take(8)
                )
            }
        }
    }

    fun requestClearUploadedPhotos() {
        if (_workflow.value.uploadedBitmaps.isEmpty()) return
        _pendingConfirmation.value = DestructiveConfirmation(
            title = "Remove All Uploaded Photos?",
            message = "Remove ${_workflow.value.uploadedBitmaps.size} photo(s) from this project?",
            confirmLabel = "Remove",
            onConfirm = {
                _workflow.update { it.copy(uploadedPhotoUris = emptyList(), uploadedBitmaps = emptyList()) }
            }
        )
    }

    fun importCustomFont(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            runCatching {
                videoEngine.copyDocumentToAppStorage(uri, "imported_fonts", "custom_font.ttf")
            }.onSuccess { (file, name) ->
                _workflow.update { it.copy(importedFontPath = file.absolutePath, importedFontName = name) }
                scheduleAutosave()
                _bannerMessage.value = "Imported font: $name"
            }.onFailure { err ->
                _bannerMessage.value = "Font import failed: ${err.localizedMessage}"
            }
        }
    }

    fun importCustomAudio(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            runCatching {
                videoEngine.copyDocumentToAppStorage(uri, "imported_audio", "custom_audio.mp3")
            }.onSuccess { (file, name) ->
                _workflow.update { it.copy(importedAudioPath = file.absolutePath, importedAudioName = name) }
                scheduleAutosave()
                _bannerMessage.value = "Imported audio: $name"
            }.onFailure { err ->
                _bannerMessage.value = "Audio import failed: ${err.localizedMessage}"
            }
        }
    }

    // --- Chinese -> Hindi / English Video Translation, Auto Captions & Long-Video Chunk Resume ---

    fun selectChineseSourceVideo(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            try {
                val (durMs, _) = videoEngine.getVideoDurationAndFrames(uri)
                val name = videoEngine.resolveDisplayName(uri) ?: "chinese_video.mp4"
                _translation.update {
                    it.copy(
                        sourceUri = uri,
                        sourceName = name,
                        totalDurationMs = durMs,
                        errorMessage = null,
                        stageMessage = "Loaded '$name' (${durMs / 1000L}s). Ready for chunked translation."
                    )
                }
            } catch (e: Exception) {
                _translation.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to inspect video.") }
            }
        }
    }

    fun updateTranslationInputs(rawChineseText: String? = null, targetLanguage: String? = null) {
        _translation.update {
            it.copy(
                rawChineseInput = rawChineseText ?: it.rawChineseInput,
                targetLanguage = targetLanguage ?: it.targetLanguage,
                errorMessage = null
            )
        }
        if (targetLanguage != null) {
            _workflow.update { it.copy(subtitleLanguage = targetLanguage) }
        }
    }

    fun startOrResumeChineseTranslation(resumeFromCheckpoint: Boolean) {
        val state = _translation.value
        val checkpoint = state.savedCheckpoint

        if (state.sourceUri == null && state.rawChineseInput.isBlank() && !(resumeFromCheckpoint && checkpoint != null)) {
            _translation.update { it.copy(errorMessage = "Select a Chinese video/audio file or paste Chinese speech text.") }
            return
        }

        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            _translation.update { it.copy(isTranslating = true, errorMessage = null, stageMessage = "Preparing chunk pipeline...") }
            try {
                val targetLang = if (resumeFromCheckpoint && checkpoint != null) checkpoint.targetLanguage else state.targetLanguage
                val chunkDurationMs = 20_000L

                if (state.sourceUri != null || (resumeFromCheckpoint && checkpoint != null && checkpoint.sourceUri.isNotBlank())) {
                    val activeUri = state.sourceUri ?: Uri.parse(checkpoint!!.sourceUri)
                    val activeName = state.sourceName.ifBlank { checkpoint?.sourceName ?: "Chinese Video" }

                    _translation.update { it.copy(stageMessage = "Splitting audio into 20s chunks via MediaExtractor...") }
                    val (totalMs, chunkFiles) = videoEngine.splitVideoIntoAudioChunks(activeUri, chunkDurationMs)
                    val startChunk = if (resumeFromCheckpoint && checkpoint != null && checkpoint.sourceUri == activeUri.toString()) {
                        checkpoint.completedChunks.coerceIn(0, chunkFiles.size)
                    } else 0
                    val accumulatedCaptions = if (startChunk > 0 && checkpoint != null) {
                        checkpoint.captions.toMutableList()
                    } else {
                        mutableListOf()
                    }

                    _translation.update {
                        it.copy(
                            sourceUri = activeUri,
                            sourceName = activeName,
                            totalDurationMs = totalMs,
                            currentChunk = startChunk,
                            totalChunks = chunkFiles.size
                        )
                    }

                    for (idx in startChunk until chunkFiles.size) {
                        val file = chunkFiles[idx]
                        val chunkStartMs = idx * chunkDurationMs
                        _translation.update {
                            it.copy(
                                currentChunk = idx + 1,
                                stageMessage = "Translating chunk ${idx + 1}/${chunkFiles.size} (Chinese -> $targetLang)..."
                            )
                        }
                        val cues = geminiRepo.translateAndCaptionChunk(
                            audioChunkFile = file,
                            rawChineseText = null,
                            targetLanguage = targetLang,
                            chunkIndex = idx,
                            chunkStartMs = chunkStartMs,
                            chunkDurationMs = chunkDurationMs,
                            startingOrderIndex = accumulatedCaptions.size
                        )
                        accumulatedCaptions.addAll(cues)

                        val newCheckpoint = ChunkCheckpoint(
                            sourceUri = activeUri.toString(),
                            sourceName = activeName,
                            targetLanguage = targetLang,
                            totalDurationMs = totalMs,
                            chunkDurationMs = chunkDurationMs,
                            totalChunks = chunkFiles.size,
                            completedChunks = idx + 1,
                            captions = accumulatedCaptions.toList()
                        )
                        prefsStore.saveChunkCheckpoint(newCheckpoint)
                        _translation.update { it.copy(savedCheckpoint = newCheckpoint) }
                        _workflow.update { it.copy(captions = accumulatedCaptions.toList(), subtitleLanguage = targetLang, showSubtitles = true) }
                    }

                    prefsStore.saveChunkCheckpoint(null)
                    _translation.update {
                        it.copy(
                            isTranslating = false,
                            savedCheckpoint = null,
                            stageMessage = "Completed ${accumulatedCaptions.size} $targetLang captions across ${chunkFiles.size} chunk(s)!"
                        )
                    }
                } else {
                    _translation.update {
                        it.copy(currentChunk = 1, totalChunks = 1, stageMessage = "Translating Chinese dialogue to $targetLang...")
                    }
                    val cues = geminiRepo.translateAndCaptionChunk(
                        audioChunkFile = null,
                        rawChineseText = state.rawChineseInput,
                        targetLanguage = targetLang,
                        chunkIndex = 0,
                        chunkStartMs = 0L,
                        chunkDurationMs = (_workflow.value.durationSeconds * 1000L).coerceAtLeast(10_000L),
                        startingOrderIndex = 0
                    )
                    _workflow.update { it.copy(captions = cues, subtitleLanguage = targetLang, showSubtitles = true) }
                    _translation.update {
                        it.copy(
                            isTranslating = false,
                            stageMessage = "Generated ${cues.size} time-aligned $targetLang subtitle cues."
                        )
                    }
                }

                _workflow.value.activeProjectId?.let { projId ->
                    firestoreRepo.saveCaptionsBatch(projId, _workflow.value.captions)
                }
            } catch (e: CancellationException) {
                _translation.update {
                    it.copy(
                        isTranslating = false,
                        stageMessage = "Translation paused. Progress checkpoint saved for Resume."
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chinese translation failed", e)
                _translation.update {
                    it.copy(
                        isTranslating = false,
                        errorMessage = e.localizedMessage ?: "Translation failed. Checkpoint kept for retry."
                    )
                }
            }
        }
    }

    fun pauseChineseTranslation() {
        translationJob?.cancel()
    }

    fun speakDubbedCaptions() {
        val caps = _workflow.value.captions
        if (caps.isEmpty()) {
            _bannerMessage.value = "Generate or add captions first."
            return
        }
        voiceEngine.speakDubbedCaptions(
            captions = caps,
            targetLanguage = _workflow.value.subtitleLanguage,
            voiceProfile = _workflow.value.voiceProfile
        )
    }

    fun updateCaptionText(captionId: String, newTranslatedText: String) {
        _workflow.update { state ->
            state.copy(
                captions = state.captions.map {
                    if (it.id == captionId) it.copy(translatedText = newTranslatedText) else it
                }
            )
        }
        scheduleAutosave()
    }

    fun addManualCaption(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val existing = _workflow.value.captions
        val start = existing.lastOrNull()?.endMs ?: 0L
        val seg = CaptionSegment(
            id = UUID.randomUUID().toString(),
            userId = currentUserId,
            orderIndex = existing.size.toLong(),
            startMs = start,
            endMs = start + 3_000L,
            sourceLanguage = _workflow.value.language,
            targetLanguage = _workflow.value.subtitleLanguage,
            originalText = clean,
            translatedText = clean
        )
        _workflow.update { it.copy(captions = it.captions + seg, showSubtitles = true) }
    }

    fun deleteCaption(captionId: String) {
        _workflow.update { state ->
            state.copy(captions = state.captions.filterNot { it.id == captionId })
        }
    }

    fun shareSrtSubtitles(context: Context) {
        val caps = _workflow.value.captions
        if (caps.isEmpty()) {
            _bannerMessage.value = "No captions available to export as .SRT"
            return
        }
        val file = videoEngine.saveSrtFile(caps, _workflow.value.title)
        val intent = videoEngine.createShareIntent(file, "application/x-subrip", "${_workflow.value.title} Subtitles")
        context.startActivity(android.content.Intent.createChooser(intent, "Export .SRT Subtitles"))
    }

    // --- Storyboard & Script ---

    fun generateScriptAndStoryboard() {
        val state = _workflow.value
        val effectivePrompt = state.prompt.trim().ifBlank { state.selectedTool.defaultPrompt }

        viewModelScope.launch {
            _workflow.update { it.copy(isGeneratingScript = true, scriptError = null) }
            try {
                val result = geminiRepo.generateScriptAndStoryboard(
                    prompt = effectivePrompt,
                    tool = state.selectedTool,
                    durationSeconds = state.durationSeconds,
                    aspectRatio = state.aspectRatio,
                    language = state.language,
                    referenceImage = state.uploadedBitmaps.firstOrNull()
                )
                val mergedScenes = result.scenes.mapIndexed { index, scene ->
                    val photoUri = state.uploadedPhotoUris.getOrNull(index)
                    val photoBmp = state.uploadedBitmaps.getOrNull(index)
                    scene.copy(
                        photoUri = photoUri,
                        generatedBitmap = photoBmp
                    )
                }
                var cursorMs = 0L
                val generatedCaptions = mergedScenes.mapIndexed { idx, scene ->
                    val durMs = scene.durationSeconds * 1000L
                    val seg = CaptionSegment(
                        id = UUID.randomUUID().toString(),
                        userId = currentUserId,
                        orderIndex = idx.toLong(),
                        startMs = cursorMs,
                        endMs = cursorMs + durMs,
                        sourceLanguage = state.language,
                        targetLanguage = state.subtitleLanguage,
                        originalText = scene.narration,
                        translatedText = scene.narration
                    )
                    cursorMs += durMs
                    seg
                }

                _workflow.update {
                    it.copy(
                        title = result.title.ifBlank { it.title },
                        prompt = effectivePrompt,
                        musicMood = result.musicMood.ifBlank { it.musicMood },
                        subtitleLanguage = result.subtitleLanguage.ifBlank { it.subtitleLanguage },
                        scriptResult = result,
                        scenes = mergedScenes,
                        captions = if (it.captions.isEmpty()) generatedCaptions else it.captions,
                        isGeneratingScript = false
                    )
                }
                scheduleAutosave()
                saveCurrentProjectToCloud()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script/storyboard generation failed", e)
                _workflow.update {
                    it.copy(
                        isGeneratingScript = false,
                        scriptError = e.localizedMessage ?: "Failed to generate script and storyboard."
                    )
                }
            }
        }
    }

    fun toggleSceneSelected(sceneId: String) {
        _workflow.update { state ->
            state.copy(
                scenes = state.scenes.map {
                    if (it.id == sceneId) it.copy(selected = !it.selected) else it
                }
            )
        }
    }

    fun updateSceneMotion(sceneId: String, motion: String) {
        _workflow.update { state ->
            state.copy(
                scenes = state.scenes.map {
                    if (it.id == sceneId) it.copy(cameraMotion = motion) else it
                }
            )
        }
    }

    fun updateSceneNarration(sceneId: String, narration: String) {
        _workflow.update { state ->
            state.copy(
                scenes = state.scenes.map {
                    if (it.id == sceneId) it.copy(narration = narration) else it
                }
            )
        }
    }

    fun previewVoiceProfile() {
        val state = _workflow.value
        val sampleText = state.captions.firstOrNull()?.translatedText
            ?: state.scenes.firstOrNull { it.selected }?.narration
            ?: state.scriptResult?.hook
            ?: if (state.language.equals("Hindi", ignoreCase = true)) {
                "Namaste! Main NVN AI hoon, aapka video studio taiyar hai."
            } else {
                "Welcome to Voxora Motion AI by NVN Creator. Your video is ready to render."
            }
        val localeTag = if (state.language.equals("English", ignoreCase = true)) "en-IN" else "hi-IN"
        voiceEngine.speak(sampleText, localeTag, state.voiceProfile)
    }

    fun generateStoryboardKeyframes() {
        val currentScenes = _workflow.value.scenes
        if (currentScenes.isEmpty()) return

        viewModelScope.launch {
            _workflow.update { it.copy(isGeneratingKeyframes = true, scriptError = null) }
            try {
                val updated = currentScenes.toMutableList()
                for (i in updated.indices) {
                    val scene = updated[i]
                    if (scene.generatedBitmap == null && scene.selected) {
                        val bmp = geminiRepo.generateOrEditImage(
                            prompt = "${scene.visualPrompt}, ${_workflow.value.visualStyle}, ultra detailed cinematic lighting",
                            aspectRatio = _workflow.value.aspectRatio
                        )
                        updated[i] = scene.copy(generatedBitmap = bmp)
                        _workflow.update { it.copy(scenes = updated.toList()) }
                    }
                }
                _workflow.update { it.copy(isGeneratingKeyframes = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Keyframe image generation failed", e)
                _workflow.update {
                    it.copy(
                        isGeneratingKeyframes = false,
                        scriptError = "Keyframe AI image generation failed: ${e.localizedMessage ?: "Check Firebase Blaze/App Check status"}"
                    )
                }
            }
        }
    }

    fun cancelVideoExport() {
        renderJob?.cancel()
        renderJob = null
        _workflow.update { it.copy(generationStatus = GenerationStatus.Idle) }
        _bannerMessage.value = "Export cancelled"
    }

    fun startVideoGeneration(onReadyForEditor: () -> Unit) {
        val state = _workflow.value
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (state.useExternalProvider) {
                _workflow.update {
                    it.copy(generationStatus = GenerationStatus.Working(5, "Checking secure backend configuration..."))
                }
                val prompt = state.scenes.filter { it.selected }.joinToString(". ") { it.visualPrompt }
                    .ifBlank { state.prompt }
                val res = externalVideoClient.generateVideo(
                    proxyUrl = backendProxyUrl.value,
                    prompt = prompt,
                    aspectRatio = state.aspectRatio,
                    durationSeconds = state.durationSeconds,
                    onProgress = { pct, stage ->
                        _workflow.update { it.copy(generationStatus = GenerationStatus.Working(pct, stage)) }
                    }
                )
                when (res) {
                    is ExternalProviderResult.NotConfigured -> {
                        _workflow.update {
                            it.copy(generationStatus = GenerationStatus.ProviderUnavailable(res.reason))
                        }
                    }
                    is ExternalProviderResult.Failure -> {
                        _workflow.update {
                            it.copy(generationStatus = GenerationStatus.Failed(res.errorMessage))
                        }
                    }
                    is ExternalProviderResult.Success -> {
                        _workflow.update {
                            it.copy(
                                generationStatus = GenerationStatus.Completed(res.videoFile, res.providerLabel),
                                outputVideoFile = res.videoFile
                            )
                        }
                        state.activeProjectId?.let { id ->
                            firestoreRepo.markProjectRendered(id, "READY", "EXTERNAL_PROVIDER", res.videoFile.absolutePath)
                        }
                        onReadyForEditor()
                    }
                    is ExternalProviderResult.Progress -> Unit
                }
            } else {
                if (state.resolution !in exportCapabilities.supportedResolutions) {
                    _workflow.update {
                        it.copy(
                            generationStatus = GenerationStatus.Failed(
                                "Selected resolution ${state.resolution} is not supported by ${exportCapabilities.encoderName} on this device."
                            )
                        )
                    }
                    return@launch
                }
                try {
                    _workflow.update {
                        it.copy(generationStatus = GenerationStatus.Working(5, "Initializing MediaCodec ${state.resolution} ${state.fps}fps encoder..."))
                    }
                    val activeScenes = state.scenes.ifEmpty {
                        listOf(
                            StoryboardScene(
                                id = UUID.randomUUID().toString(),
                                index = 1,
                                title = state.title,
                                narration = state.prompt.ifBlank { state.title },
                                visualPrompt = state.prompt,
                                cameraMotion = state.selectedMotionStyle,
                                durationSeconds = state.durationSeconds.coerceIn(4, 15),
                                generatedBitmap = state.uploadedBitmaps.firstOrNull()
                            )
                        )
                    }
                    val file = videoEngine.renderStoryboardMp4(
                        projectTitle = state.title,
                        scenes = activeScenes,
                        fallbackPhotos = state.uploadedBitmaps,
                        aspectRatio = state.aspectRatio,
                        colorGrade = state.colorGrade,
                        playbackSpeed = state.playbackSpeed,
                        showSubtitles = state.showSubtitles,
                        motionStyle = state.selectedMotionStyle,
                        resolution = state.resolution,
                        fps = state.fps,
                        audioBitrateKbps = state.audioBitrateKbps,
                        captions = state.captions,
                        customFontPath = state.importedFontPath,
                        onProgress = { pct, stage ->
                            _workflow.update { it.copy(generationStatus = GenerationStatus.Working(pct, stage)) }
                        }
                    )
                    _workflow.update {
                        it.copy(
                            scenes = activeScenes,
                            generationStatus = GenerationStatus.Completed(file, "MediaCodec ${state.resolution} · ${state.fps}fps"),
                            outputVideoFile = file
                        )
                    }
                    val projId = state.activeProjectId
                    if (projId != null) {
                        firestoreRepo.markProjectRendered(projId, "READY", "ON_DEVICE_MEDIACODEC", file.absolutePath)
                    } else {
                        saveCurrentProjectToCloud(overridePath = file.absolutePath, overrideStatus = "READY")
                    }
                    onReadyForEditor()
                } catch (e: CancellationException) {
                    _workflow.update { it.copy(generationStatus = GenerationStatus.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "On-device MP4 render failed", e)
                    _workflow.update {
                        it.copy(
                            generationStatus = GenerationStatus.Failed(
                                e.localizedMessage ?: "Video encoding failed."
                            )
                        )
                    }
                }
            }
        }
    }

    // --- Cloud Project Management (Save, Rename, Duplicate, Delete, Reopen, Export History) ---

    fun saveCurrentProjectToCloud(
        overridePath: String? = null,
        overrideStatus: String? = null
    ) {
        val state = _workflow.value
        val scriptText = state.scriptResult?.fullScript
            ?: state.scenes.joinToString("\n") { "${it.title}: ${it.narration}" }
        val sceneSummaries = state.scenes.take(12).map { "${it.title} (${it.durationSeconds}s) - ${it.narration}" }

        viewModelScope.launch {
            val project = VideoProject(
                id = state.activeProjectId.orEmpty(),
                userId = currentUserId,
                title = state.title.ifBlank { "NVN Motion Project" },
                toolType = state.selectedTool.id,
                prompt = state.prompt,
                script = scriptText,
                aspectRatio = state.aspectRatio,
                durationSeconds = state.durationSeconds.toLong().coerceIn(1L, 3600L),
                visualStyle = state.visualStyle,
                voiceProfile = state.voiceProfile,
                subtitleLanguage = state.subtitleLanguage,
                musicMood = state.musicMood,
                colorGrade = state.colorGrade,
                playbackSpeed = state.playbackSpeed,
                resolution = state.resolution,
                fps = state.fps.toLong(),
                audioBitrateKbps = state.audioBitrateKbps.toLong(),
                status = overrideStatus ?: if (state.outputVideoFile != null) "READY" else "DRAFT",
                providerMode = if (state.useExternalProvider) "EXTERNAL_PROVIDER" else "ON_DEVICE_MEDIACODEC",
                sceneLines = sceneSummaries,
                localOutputPath = overridePath ?: state.outputVideoFile?.absolutePath.orEmpty()
            )
            if (state.activeProjectId.isNullOrBlank()) {
                val res = firestoreRepo.saveNewProject(project)
                res.onSuccess { newId ->
                    _workflow.update { it.copy(activeProjectId = newId) }
                    if (state.captions.isNotEmpty()) {
                        firestoreRepo.saveCaptionsBatch(newId, state.captions)
                    }
                    _bannerMessage.value = "Project backed up to Cloud"
                }.onFailure { err ->
                    _bannerMessage.value = "Cloud save error: ${err.localizedMessage}"
                }
            } else {
                val res = firestoreRepo.updateProjectEdits(state.activeProjectId, project)
                res.onSuccess {
                    if (state.captions.isNotEmpty()) {
                        firestoreRepo.saveCaptionsBatch(state.activeProjectId, state.captions)
                    }
                    _bannerMessage.value = "Cloud project synced"
                }.onFailure { err ->
                    _bannerMessage.value = "Cloud sync error: ${err.localizedMessage}"
                }
            }
        }
    }

    fun loadProjectFromCloud(project: VideoProject) {
        val scenes = project.sceneLines.mapIndexed { idx, line ->
            val parts = line.split(" - ", limit = 2)
            StoryboardScene(
                id = UUID.randomUUID().toString(),
                index = idx + 1,
                title = parts.getOrNull(0)?.substringBefore(" (") ?: "Scene ${idx + 1}",
                narration = parts.getOrNull(1) ?: line,
                visualPrompt = project.prompt,
                cameraMotion = "Ken Burns Zoom",
                durationSeconds = 6
            )
        }
        val existingFile = project.localOutputPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        _workflow.update {
            WorkflowState(
                activeProjectId = project.id,
                selectedTool = StudioTool.fromId(project.toolType),
                title = project.title,
                prompt = project.prompt,
                aspectRatio = project.aspectRatio,
                durationSeconds = project.durationSeconds.toInt(),
                visualStyle = project.visualStyle,
                voiceProfile = project.voiceProfile,
                subtitleLanguage = project.subtitleLanguage,
                musicMood = project.musicMood,
                colorGrade = project.colorGrade,
                playbackSpeed = project.playbackSpeed,
                resolution = project.resolution.ifBlank { "1080p" },
                fps = project.fps.toInt().coerceIn(24, 60),
                audioBitrateKbps = project.audioBitrateKbps.toInt().coerceIn(128, 320),
                scenes = scenes,
                outputVideoFile = existingFile,
                generationStatus = if (existingFile != null) {
                    GenerationStatus.Completed(existingFile, project.providerMode)
                } else GenerationStatus.Idle
            )
        }
        captionObserverJob?.cancel()
        if (project.id.isNotBlank()) {
            captionObserverJob = viewModelScope.launch {
                firestoreRepo.observeCaptions(currentUserId, project.id)
                    .catch { /* logged by repository */ }
                    .collect { cloudCaptions ->
                        if (cloudCaptions.isNotEmpty()) {
                            _workflow.update { it.copy(captions = cloudCaptions) }
                        }
                    }
            }
        }
        _bannerMessage.value = "Loaded '${project.title}' from Cloud Backup"
    }

    fun renameCloudProject(projectId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            firestoreRepo.renameProject(projectId, clean)
                .onSuccess {
                    if (_workflow.value.activeProjectId == projectId) {
                        _workflow.update { it.copy(title = clean) }
                    }
                    _bannerMessage.value = "Renamed project to '$clean'"
                }
                .onFailure { err ->
                    _bannerMessage.value = "Rename failed: ${err.localizedMessage}"
                }
        }
    }

    fun duplicateCloudProject(project: VideoProject) {
        viewModelScope.launch {
            firestoreRepo.duplicateProject(project)
                .onSuccess { _bannerMessage.value = "Duplicated '${project.title}'" }
                .onFailure { err -> _bannerMessage.value = "Duplicate failed: ${err.localizedMessage}" }
        }
    }

    fun requestDeleteProject(project: VideoProject) {
        _pendingConfirmation.value = DestructiveConfirmation(
            title = "Delete '${project.title}'?",
            message = "This permanently deletes this project and its cloud captions from Firestore.",
            confirmLabel = "Delete Project",
            onConfirm = {
                deleteCloudProject(project.id)
            }
        )
    }

    fun deleteCloudProject(projectId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteProject(projectId)
                .onSuccess {
                    if (_workflow.value.activeProjectId == projectId) {
                        _workflow.update { it.copy(activeProjectId = null) }
                    }
                    _bannerMessage.value = "Deleted project from Cloud Backup"
                }
                .onFailure { _bannerMessage.value = "Delete failed: ${it.localizedMessage}" }
        }
    }

    fun exportCurrentVideoToGallery(context: Context) {
        val state = _workflow.value
        val file = state.outputVideoFile ?: return
        viewModelScope.launch {
            try {
                videoEngine.exportVideoToMediaStore(file, state.title)
                state.activeProjectId?.let { id ->
                    firestoreRepo.markProjectRendered(id, "EXPORTED", "ON_DEVICE_MEDIACODEC", file.absolutePath)
                }
                firestoreRepo.logExportRecord(
                    ExportRecord(
                        userId = currentUserId,
                        projectId = state.activeProjectId.orEmpty(),
                        projectTitle = state.title,
                        resolution = state.resolution,
                        fps = state.fps.toLong(),
                        audioBitrateKbps = state.audioBitrateKbps.toLong(),
                        aspectRatio = state.aspectRatio,
                        fileName = file.name,
                        localPath = file.absolutePath,
                        status = "EXPORTED"
                    )
                )
                _bannerMessage.value = "Saved ${state.resolution} MP4 to Movies/VoxoraMotionAI"
            } catch (e: Exception) {
                _bannerMessage.value = "Export failed: ${e.localizedMessage}"
            }
        }
    }

    fun shareCurrentVideo(context: Context) {
        val state = _workflow.value
        val file = state.outputVideoFile ?: return
        viewModelScope.launch {
            firestoreRepo.logExportRecord(
                ExportRecord(
                    userId = currentUserId,
                    projectId = state.activeProjectId.orEmpty(),
                    projectTitle = state.title,
                    resolution = state.resolution,
                    fps = state.fps.toLong(),
                    audioBitrateKbps = state.audioBitrateKbps.toLong(),
                    aspectRatio = state.aspectRatio,
                    fileName = file.name,
                    localPath = file.absolutePath,
                    status = "SHARED"
                )
            )
        }
        val intent = videoEngine.createShareIntent(file, "video/mp4", state.title)
        context.startActivity(android.content.Intent.createChooser(intent, "Share Voxora Video"))
    }

    // --- Image Tools (Thumbnails, BG Removal, Object Removal, Upscaling) ---

    fun setImageToolInput(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val bmp = videoEngine.loadBitmapFromUri(uri, 1280)
            _imageTool.update { it.copy(inputUri = uri, inputBitmap = bmp, outputBitmap = null, errorMessage = null) }
        }
    }

    fun updateImageToolPrompt(prompt: String) {
        _imageTool.update { it.copy(prompt = prompt) }
    }

    fun updateImageToolAspect(aspect: String) {
        _imageTool.update { it.copy(aspectRatio = aspect) }
    }

    fun runGeminiImageTool(tool: StudioTool) {
        val state = _imageTool.value
        val instruction = when (tool) {
            StudioTool.AI_BACKGROUND_REMOVAL ->
                "Isolate the main foreground subject cleanly and place it on a pure solid obsidian black #07050C studio backdrop with crisp edges. Keep subject unchanged."
            StudioTool.AI_OBJECT_REMOVAL ->
                "Edit this image to cleanly remove: ${state.prompt.ifBlank { "unwanted background distractions" }}. Fill background naturally."
            StudioTool.AI_UPSCALING ->
                "Enhance this image to sharp 2K studio quality with crisp textures, balanced dynamic range, and clean denoising while preserving exact subject identity."
            else ->
                state.prompt.ifBlank { tool.defaultPrompt }
        }

        if (tool != StudioTool.AI_THUMBNAIL_GENERATOR && state.inputBitmap == null) {
            _imageTool.update { it.copy(errorMessage = "Please select an image first.") }
            return
        }

        viewModelScope.launch {
            _imageTool.update { it.copy(isProcessing = true, errorMessage = null, savedMessage = null) }
            try {
                val outBmp = geminiRepo.generateOrEditImage(
                    prompt = instruction,
                    inputBitmap = state.inputBitmap,
                    aspectRatio = state.aspectRatio,
                    highRes2K = (tool == StudioTool.AI_UPSCALING)
                )
                _imageTool.update { it.copy(isProcessing = false, outputBitmap = outBmp) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini image tool failed", e)
                _imageTool.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Image generation failed."
                    )
                }
            }
        }
    }

    fun saveImageToolResultToGallery() {
        val bmp = _imageTool.value.outputBitmap ?: return
        viewModelScope.launch {
            try {
                videoEngine.exportBitmapToMediaStore(bmp, "voxora_image_${System.currentTimeMillis()}")
                _imageTool.update { it.copy(savedMessage = "Saved PNG to Pictures/VoxoraMotionAI") }
            } catch (e: Exception) {
                _imageTool.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save image.") }
            }
        }
    }

    fun sendImageOutputToVideoWorkflow() {
        val bmp = _imageTool.value.outputBitmap ?: _imageTool.value.inputBitmap ?: return
        _workflow.update {
            it.copy(
                selectedTool = StudioTool.PHOTO_TO_VIDEO_PRO,
                uploadedBitmaps = (listOf(bmp) + it.uploadedBitmaps).take(8)
            )
        }
        _bannerMessage.value = "Image added to Photo to Video Pro workflow"
    }

    // --- Long Video to Shorts ---

    fun setLongVideoSource(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            try {
                val (durMs, frames) = videoEngine.getVideoDurationAndFrames(uri)
                val end = minOf(durMs, 15_000L).coerceAtLeast(3_000L)
                _longToShorts.update {
                    LongToShortsState(
                        sourceUri = uri,
                        totalDurationMs = durMs,
                        previewFrames = frames,
                        startMs = 0L,
                        endMs = end
                    )
                }
            } catch (e: Exception) {
                _longToShorts.update { it.copy(errorMessage = e.localizedMessage ?: "Unable to read video.") }
            }
        }
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        _longToShorts.update { it.copy(startMs = startMs, endMs = endMs) }
    }

    fun trimShortClip(onOpenInEditor: () -> Unit) {
        val state = _longToShorts.value
        val uri = state.sourceUri ?: return
        viewModelScope.launch {
            _longToShorts.update { it.copy(isTrimming = true, progress = 5, errorMessage = null) }
            try {
                val outFile = videoEngine.trimVideoToShort(uri, state.startMs, state.endMs) { pct, _ ->
                    _longToShorts.update { it.copy(progress = pct) }
                }
                _longToShorts.update { it.copy(isTrimming = false, outputFile = outFile) }
                _workflow.update {
                    it.copy(
                        selectedTool = StudioTool.LONG_VIDEO_TO_SHORTS,
                        title = "Trimmed Short Clip",
                        aspectRatio = "9:16",
                        outputVideoFile = outFile,
                        generationStatus = GenerationStatus.Completed(outFile, "On-Device MediaMuxer Trimmer")
                    )
                }
                onOpenInEditor()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _longToShorts.update {
                    it.copy(isTrimming = false, errorMessage = e.localizedMessage ?: "Video trimming failed.")
                }
            }
        }
    }

    // --- Audio Studio (Voice Changer, Beat Sync, SFX) ---

    fun startVoiceChangerRecording() {
        _audioStudio.update { it.copy(errorMessage = null, statusMessage = "Recording mic audio...") }
        audioEngine.startMicRecording(
            onBufferReady = { samples ->
                val processed = audioEngine.applyVoiceEffect(samples, _audioStudio.value.selectedVoiceEffect)
                _audioStudio.update {
                    it.copy(
                        recordedSamples = samples,
                        processedSamples = processed,
                        statusMessage = "Recorded ${(samples.size / 16000f).format1()}s · Effect applied"
                    )
                }
            },
            onError = { msg ->
                _audioStudio.update { it.copy(errorMessage = msg) }
            }
        )
    }

    fun stopVoiceChangerRecording() {
        audioEngine.stopMicRecording()
    }

    fun selectVoiceEffect(preset: VoiceEffectPreset) {
        val raw = _audioStudio.value.recordedSamples
        val processed = raw?.let { audioEngine.applyVoiceEffect(it, preset) }
        _audioStudio.update {
            it.copy(
                selectedVoiceEffect = preset,
                processedSamples = processed,
                statusMessage = if (processed != null) "Applied ${preset.label}" else null
            )
        }
    }

    fun playProcessedVoice() {
        val samples = _audioStudio.value.processedSamples ?: return
        viewModelScope.launch {
            audioEngine.playPcm(samples)
        }
    }

    fun exportProcessedVoiceWav(context: Context) {
        val samples = _audioStudio.value.processedSamples ?: return
        viewModelScope.launch {
            val wav = audioEngine.saveWavFile(samples, "nvn_voice")
            _audioStudio.update { it.copy(exportedWavFile = wav, statusMessage = "Saved WAV: ${wav.name}") }
            val intent = videoEngine.createShareIntent(wav, "audio/wav", "NVN Voice FX")
            context.startActivity(android.content.Intent.createChooser(intent, "Share Voice FX WAV"))
        }
    }

    fun generateAndPlaySfx(preset: SfxPreset) {
        viewModelScope.launch {
            _audioStudio.update { it.copy(selectedSfxPreset = preset, isProcessing = true, errorMessage = null) }
            val pcm = audioEngine.synthesizeSfx(preset)
            _audioStudio.update {
                it.copy(
                    sfxSamples = pcm,
                    isProcessing = false,
                    statusMessage = "Synthesized ${preset.label}"
                )
            }
            audioEngine.playPcm(pcm)
        }
    }

    fun analyzeBeats(audioUri: Uri?) {
        viewModelScope.launch {
            _audioStudio.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val res = audioEngine.analyzeAudioBeats(audioUri)
                _audioStudio.update {
                    it.copy(
                        beatResult = res,
                        isProcessing = false,
                        statusMessage = "Detected ${res.estimatedBpm} BPM (${res.beatTimesSec.size} cut points)"
                    )
                }
            } catch (e: Exception) {
                _audioStudio.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Beat analysis failed.")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        audioEngine.stopMicRecording()
    }

    companion object {
        fun provideFactory(
            context: Context,
            currentUserId: String,
            displayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val dbId = appCtx.getString(com.example.R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                StudioViewModel(
                    currentUserId = currentUserId,
                    displayName = displayName,
                    firestoreRepo = FirestoreStudioRepository(db),
                    geminiRepo = GeminiAssistantRepository(),
                    externalVideoClient = ExternalVideoProviderClient(appCtx),
                    prefsStore = StudioPreferencesStore(appCtx),
                    voiceEngine = NvnVoiceEngine(appCtx),
                    videoEngine = OnDeviceVideoEngine(appCtx),
                    audioEngine = OnDeviceAudioEngine(appCtx)
                )
            }
        }
    }
}

private fun Float.format1(): String = String.format(java.util.Locale.US, "%.1f", this)
