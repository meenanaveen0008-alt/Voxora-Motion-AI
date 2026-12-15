package com.example.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.CaptionSegment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "NvnVoiceEngine"

class NvnVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _handsFreeActive = MutableStateFlow(false)
    val handsFreeActive: StateFlow<Boolean> = _handsFreeActive.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceLevel = MutableStateFlow(0f)
    val voiceLevel: StateFlow<Float> = _voiceLevel.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var onTtsBatchDone: (() -> Unit)? = null
    private var pendingUtterances: Int = 0

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                _ttsReady.value = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        val remaining = (pendingUtterances - 1).coerceAtLeast(0)
                        pendingUtterances = remaining
                        if (remaining == 0) {
                            _isSpeaking.value = false
                            val cb = onTtsBatchDone
                            onTtsBatchDone = null
                            if (cb != null) {
                                mainHandler.post { cb() }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        pendingUtterances = 0
                        _isSpeaking.value = false
                        onTtsBatchDone = null
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech init failed with status $status")
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun setHandsFreeActive(active: Boolean) {
        _handsFreeActive.value = active
        if (!active) {
            stopListening()
        }
    }

    /**
     * Immediately stops all active microphone recording and hands-free loops.
     * Called on lifecycle ON_PAUSE so the app never secretly listens in background.
     */
    fun onAppPaused() {
        _handsFreeActive.value = false
        stopListening()
        stopSpeaking()
    }

    fun startListening(
        languageTag: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isSpeechRecognitionAvailable()) {
            _handsFreeActive.value = false
            onError("Speech recognition service is unavailable on this device. You can type or tap a command below.")
            return
        }

        stopListeningInternal()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _partialTranscript.value = ""
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                _voiceLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _voiceLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _voiceLevel.value = 0f
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network unavailable for speech recognition."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Kuch samajh nahi aaya — please speak clearly again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap mic and try again."
                    else -> "Voice input error ($error)."
                }
                onError(msg)
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _voiceLevel.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                _partialTranscript.value = text
                if (text.isNotEmpty()) {
                    onResult(text)
                } else {
                    onError("No speech recognized. Please try again.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            _handsFreeActive.value = false
            onError(e.localizedMessage ?: "Failed to start microphone listening.")
        }
    }

    fun stopListening() {
        stopListeningInternal()
    }

    private fun stopListeningInternal() {
        _isListening.value = false
        _voiceLevel.value = 0f
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun speak(
        text: String,
        localeTag: String = "hi-IN",
        voiceProfile: String = "NVN Hindi Male",
        onCompleted: (() -> Unit)? = null
    ) {
        val engine = tts
        if (engine == null || !_ttsReady.value || text.isBlank()) {
            onCompleted?.invoke()
            return
        }

        val locale = if (localeTag.startsWith("hi", ignoreCase = true)) {
            Locale.Builder().setLanguage("hi").setRegion("IN").build()
        } else {
            Locale.Builder().setLanguage("en").setRegion("IN").build()
        }

        val langRes = engine.setLanguage(locale)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }

        val (pitch, rate) = when (voiceProfile) {
            "NVN Hindi Female" -> 1.16f to 1.01f
            "Energetic Shorts Voice" -> 1.08f to 1.14f
            "Cinematic Narrator" -> 0.84f to 0.90f
            "NVN Studio English" -> 1.00f to 1.00f
            else -> 0.94f to 0.99f
        }
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)
        pendingUtterances = 1
        onTtsBatchDone = onCompleted
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nvn_${System.currentTimeMillis()}")
    }

    fun speakDubbedCaptions(
        captions: List<CaptionSegment>,
        targetLanguage: String,
        voiceProfile: String,
        onCompleted: (() -> Unit)? = null
    ) {
        val engine = tts
        val lines = captions.map { it.translatedText.trim() }.filter { it.isNotBlank() }
        if (engine == null || !_ttsReady.value || lines.isEmpty()) {
            onCompleted?.invoke()
            return
        }
        val locale = if (targetLanguage.contains("Hindi", ignoreCase = true)) {
            Locale.Builder().setLanguage("hi").setRegion("IN").build()
        } else {
            Locale.Builder().setLanguage("en").setRegion("IN").build()
        }
        val langRes = engine.setLanguage(locale)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        val (pitch, rate) = when (voiceProfile) {
            "NVN Hindi Female" -> 1.16f to 1.01f
            "Energetic Shorts Voice" -> 1.08f to 1.14f
            "Cinematic Narrator" -> 0.84f to 0.90f
            "NVN Studio English" -> 1.00f to 1.00f
            else -> 0.95f to 1.00f
        }
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)

        pendingUtterances = lines.size
        onTtsBatchDone = onCompleted
        lines.forEachIndexed { idx, line ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(line, mode, null, "dub_${idx}_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        pendingUtterances = 0
        onTtsBatchDone = null
        _isSpeaking.value = false
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        _handsFreeActive.value = false
        stopListeningInternal()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
