package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiState(
    val isListening: Boolean = false,
    val partialText: String = "",
    val finalText: String = "",
    val errorMessage: String? = null,
    val isTtsReady: Boolean = false
)

/**
 * Consent-gated Push-to-Talk SpeechRecognizer & TextToSpeech controller.
 * Never listens continuously or in the background.
 */
class VoiceController(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                _state.value = _state.value.copy(isTtsReady = status == TextToSpeech.SUCCESS)
            }
        } catch (_: Exception) {
            _state.value = _state.value.copy(isTtsReady = false)
        }
    }

    fun startListening(language: AppLanguage, onFinalResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.value = _state.value.copy(
                isListening = false,
                errorMessage = "Speech recognition service is not installed on this device."
            )
            return
        }
        stopListening()
        val localeTag = when (language) {
            AppLanguage.ENGLISH -> "en-US"
            AppLanguage.URDU -> "ur-PK"
            AppLanguage.PASHTO -> "ps-AF"
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(isListening = true, errorMessage = null, partialText = "")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false)
                }
                override fun onError(error: Int) {
                    _state.value = _state.value.copy(
                        isListening = false,
                        errorMessage = "Voice recognition ended (code $error). You can type your command instead."
                    )
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(isListening = false, finalText = text, partialText = "")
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
        }
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isListening = false,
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
        _state.value = _state.value.copy(isListening = false, partialText = "")
    }

    fun speak(text: String, language: AppLanguage) {
        val engine = tts ?: return
        if (!_state.value.isTtsReady) return
        val locale = when (language) {
            AppLanguage.ENGLISH -> Locale.US
            AppLanguage.URDU -> Locale("ur", "PK")
            AppLanguage.PASHTO -> Locale("ps", "AF")
        }
        try {
            engine.language = locale
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aior_tts_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun release() {
        stopListening()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
