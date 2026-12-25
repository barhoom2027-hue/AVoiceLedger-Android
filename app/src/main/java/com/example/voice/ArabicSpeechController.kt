package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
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
    private var usingOnDeviceRecognizer = false
    private var attemptedOfflineFallback = false
    private var activeLanguageTag = "ar"

    private val _state = MutableStateFlow<SpeechUiState>(SpeechUiState.Idle)
    val state: StateFlow<SpeechUiState> = _state.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    private fun hasOnDeviceRecognizer(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun startListening(languageTag: String = "ar") {
        stop()
        activeLanguageTag = languageTag.ifBlank { "ar" }
        attemptedOfflineFallback = false

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = SpeechUiState.Error(
                message = "لا توجد خدمة تعرّف صوتي مثبتة أو مفعّلة على الهاتف. فعّل تطبيق Google أو خدمة Speech Services by Google، ثم أعد المحاولة. ويمكنك كتابة العملية يدوياً.",
                serviceUnavailable = true,
            )
            return
        }
        startRecognizer(onDevice = false)
    }

    private fun startRecognizer(onDevice: Boolean) {
        _state.value = SpeechUiState.Starting
        try {
            val sr = if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            recognizer = sr
            usingOnDeviceRecognizer = onDevice

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = SpeechUiState.Listening()
                }

                override fun onBeginningOfSpeech() {
                    if (_state.value !is SpeechUiState.Listening) {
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
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if ((error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) &&
                        !usingOnDeviceRecognizer && !attemptedOfflineFallback && hasOnDeviceRecognizer()
                    ) {
                        attemptedOfflineFallback = true
                        releaseRecognizer()
                        startRecognizer(onDevice = true)
                        return
                    }

                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "تعذر التقاط الصوت من الميكروفون. تحقق من إذن الميكروفون."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "إذن الميكروفون غير ممنوح. اسمح للتطبيق باستخدام الميكروفون من إعدادات الهاتف."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> if (usingOnDeviceRecognizer) {
                            "تعذر التعرف دون إنترنت: لا توجد حزمة عربية محلية متاحة لمحرك الصوت. اتصل بالإنترنت أو ثبّت حزمة العربية لخدمة التعرف الصوتي في الهاتف."
                        } else {
                            "تعذر الاتصال بخدمة التعرف الصوتي. تحقق من الإنترنت، ثم حدّث تطبيق Google وخدمة Speech Services by Google."
                        }
                        SpeechRecognizer.ERROR_NO_MATCH -> "لم يتعرف محرك الهاتف على الكلمات. تحدث بجملة أقصر وبصوت واضح، أو اختر العربية العامة من إعدادات التطبيق."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم يُسمع كلام. اضغط الميكروفون ثم ابدأ التحدث."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة الصوت مشغولة. انتظر لحظة ثم أعد المحاولة."
                        SpeechRecognizer.ERROR_CLIENT -> "توقفت جلسة التعرف الصوتي. أعد المحاولة."
                        else -> "حدث خطأ في التعرف الصوتي (رمز $error). يمكنك كتابة العملية يدوياً."
                    }
                    _state.value = SpeechUiState.Error(message, serviceUnavailable = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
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
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotEmpty()) {
                        val rms = (_state.value as? SpeechUiState.Listening)?.rmsDb ?: 0f
                        _state.value = SpeechUiState.Listening(partial, rms)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLanguageTag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            releaseRecognizer()
            _state.value = SpeechUiState.Error(
                message = "تعذر تشغيل محرك التعرف الصوتي. تحقق من تثبيت خدمة التعرف الصوتي وتحديثها.",
                serviceUnavailable = true,
            )
        }
    }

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