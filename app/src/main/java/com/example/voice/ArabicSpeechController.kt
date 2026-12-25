package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SpeechUiState {
    data object Idle : SpeechUiState
    data object Starting : SpeechUiState
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : SpeechUiState
    data class Success(val finalText: String) : SpeechUiState
    data class Error(val message: String, val serviceUnavailable: Boolean = false) : SpeechUiState
}

class ArabicSpeechController(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<SpeechUiState>(SpeechUiState.Idle)
    val state: StateFlow<SpeechUiState> = _state.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String = "ar-SA") {
        stop()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = SpeechUiState.Error(
                message = "خدمة التعرف الصوتي غير متوفرة حالياً على هذا الجهاز. يمكنك كتابة الجملة مباشرة أو لصقها ثم الضغط على تحليل.",
                serviceUnavailable = true,
            )
            return
        }

        _state.value = SpeechUiState.Starting
        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = SpeechUiState.Listening()
                }

                override fun onBeginningOfSpeech() {
                    val current = _state.value
                    if (current !is SpeechUiState.Listening) {
                        _state.value = SpeechUiState.Listening()
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val current = _state.value
                    if (current is SpeechUiState.Listening) {
                        _state.value = current.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    // Keep showing last partial text while processing final result
                }

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "تعذر التقاط الصوت من الميكروفون. حاول مرة أخرى."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "يرجى منح إذن الميكروفون للمتابعة."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "التعرف الصوتي يحتاج اتصالاً أو حزمة اللغة العربية المحلية."
                        SpeechRecognizer.ERROR_NO_MATCH -> "لم يتعرف محرك الهاتف على الكلمات. جرّب اختيار «العربية (عام)» من الإعدادات، وتأكد من اتصال الإنترنت وتفعيل خدمة التعرف الصوتي."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم يُسمع أي صوت. اضغط الميكروفون وتحدث مباشرة."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "محرك الصوت مشغول، انتظر لحظة وأعد المحاولة."
                        SpeechRecognizer.ERROR_CLIENT -> "تم إيقاف الاستماع."
                        else -> "حدث خطأ أثناء التعرف الصوتي (رمز $error). يمكنك الكتابة المباشرة بالأسفل."
                    }
                    _state.value = SpeechUiState.Error(message = message)
                    releaseRecognizer()
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    if (best.isNotEmpty()) {
                        _state.value = SpeechUiState.Success(best)
                    } else {
                        _state.value = SpeechUiState.Error("لم يتم التقاط نص مفهوم. حاول مرة أخرى.")
                    }
                    releaseRecognizer()
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotEmpty()) {
                        val currentRms = (_state.value as? SpeechUiState.Listening)?.rmsDb ?: 0f
                        _state.value = SpeechUiState.Listening(partialText = partial, rmsDb = currentRms)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                // Prefer the network recognizer when available; many Android devices
                // do not ship an Arabic offline speech model.
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            _state.value = SpeechUiState.Error(
                message = "تعذر تشغيل الميكروفون: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                serviceUnavailable = true,
            )
        }
    }

    // Request final recognition results without cancelling the active session.
    fun stopListening() {
        val active = recognizer ?: return
        runCatching { active.stopListening() }.onFailure {
            _state.value = SpeechUiState.Error("تعذر إنهاء التسجيل الصوتي. حاول مرة أخرى.")
            releaseRecognizer()
        }
    }

    private fun releaseRecognizer() {
        val active = recognizer ?: return
        recognizer = null
        runCatching { active.cancel() }
        runCatching { active.destroy() }
    }

    fun stop() {
        releaseRecognizer()
    }

    fun reset() {
        stop()
        _state.value = SpeechUiState.Idle
    }
}
