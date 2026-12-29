package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiState(
    val isListening: Boolean = false,
    val isProcessing: Boolean = false,
    val isSpeaking: Boolean = false,
    val permissionDenied: Boolean = false,
    val speechServiceAvailable: Boolean = true,
    val partialText: String = "",
    val finalText: String = "",
    val errorMessage: String? = null,
    val isTtsReady: Boolean = false,
    val ttsUnavailableReason: String? = null,
    val lastLanguageTag: String = "en-US"
)

/**
 * Consent-gated Push-to-Talk SpeechRecognizer & TextToSpeech controller.
 * - Never listens continuously or in the background.
 * - Never records or stores raw audio files.
 * - Supports English, Urdu, and Pashto via BCP-47 tags with honest fallback states.
 */
class VoiceController(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    private val _state = MutableStateFlow(
        VoiceUiState(
            speechServiceAvailable = runCatching {
                SpeechRecognizer.isRecognitionAvailable(appContext)
            }.getOrDefault(false)
        )
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                val ready = status == TextToSpeech.SUCCESS
                _state.value = _state.value.copy(
                    isTtsReady = ready,
                    ttsUnavailableReason = if (ready) null else "Text-to-Speech engine unavailable on this device."
                )
                if (ready) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.value = _state.value.copy(isSpeaking = true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.value = _state.value.copy(isSpeaking = false)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.value = _state.value.copy(isSpeaking = false)
                        }
                    })
                }
            }
        } catch (_: Exception) {
            _state.value = _state.value.copy(
                isTtsReady = false,
                ttsUnavailableReason = "Text-to-Speech could not initialize."
            )
        }
    }

    fun reportPermissionDenied() {
        _state.value = _state.value.copy(
            isListening = false,
            isProcessing = false,
            permissionDenied = true,
            errorMessage = "Microphone permission was denied. Grant it on demand to use voice, or type your command."
        )
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null, permissionDenied = false)
    }

    fun startListening(language: AppLanguage, onFinalResult: (String) -> Unit) {
        val available = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
        if (!available) {
            _state.value = _state.value.copy(
                isListening = false,
                isProcessing = false,
                speechServiceAvailable = false,
                errorMessage = "Speech recognition service is not installed or unavailable. You can type commands instead."
            )
            return
        }
        stopListening()
        stopSpeaking()
        val localeTag = localeTagFor(language)
        _state.value = _state.value.copy(
            permissionDenied = false,
            speechServiceAvailable = true,
            isProcessing = false,
            errorMessage = null,
            lastLanguageTag = localeTag
        )
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(
                        isListening = true,
                        isProcessing = false,
                        errorMessage = null,
                        partialText = ""
                    )
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false, isProcessing = true)
                }
                override fun onError(error: Int) {
                    _state.value = _state.value.copy(
                        isListening = false,
                        isProcessing = false,
                        permissionDenied = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                        errorMessage = describeSpeechError(error)
                    )
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(
                        isListening = false,
                        isProcessing = false,
                        finalText = text,
                        partialText = ""
                    )
                    if (text.isNotBlank()) onFinalResult(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(partialText = partial)
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        try {
            recognizer?.startListening(intent)
        } catch (e: SecurityException) {
            reportPermissionDenied()
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isListening = false,
                isProcessing = false,
                errorMessage = "Unable to start microphone: ${e.localizedMessage ?: "Permission missing"}"
            )
        }
    }

    fun stopListening() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        _state.value = _state.value.copy(isListening = false, isProcessing = false, partialText = "")
    }

    fun speak(text: String, language: AppLanguage) {
        val engine = tts ?: run {
            _state.value = _state.value.copy(ttsUnavailableReason = "Text-to-Speech unavailable.")
            return
        }
        if (!_state.value.isTtsReady || text.isBlank()) return
        val localeTag = localeTagFor(language)
        val locale = Locale.forLanguageTag(localeTag)
        try {
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
                _state.value = _state.value.copy(
                    ttsUnavailableReason = "Voice pack for ${language.label} not installed; falling back to English TTS."
                )
            } else {
                _state.value = _state.value.copy(ttsUnavailableReason = null, lastLanguageTag = localeTag)
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aior_tts_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            _state.value = _state.value.copy(
                isSpeaking = false,
                ttsUnavailableReason = "Could not speak reply with device TTS."
            )
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun cancelAll() {
        stopListening()
        stopSpeaking()
        clearError()
    }

    fun release() {
        cancelAll()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    companion object {
        fun localeTagFor(language: AppLanguage): String = when (language) {
            AppLanguage.ENGLISH -> "en-US"
            AppLanguage.URDU -> "ur-PK"
            AppLanguage.PASHTO -> "ps-AF"
        }

        fun describeSpeechError(errorCode: Int): String = when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio capture error. Check microphone availability."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Voice recognition needs network access on this device. You can type commands offline."
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched. Try speaking clearly or type your command."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and try again."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected before timeout."
            SpeechRecognizer.ERROR_CLIENT -> "Voice capture was cancelled."
            else -> "Voice recognition stopped (code $errorCode). You can type your command instead."
        }
    }
}
