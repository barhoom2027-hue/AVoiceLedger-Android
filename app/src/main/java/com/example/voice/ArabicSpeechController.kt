package com.example.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SpeechUiState {
    data object Idle : SpeechUiState
    data object Starting : SpeechUiState
    data object AudioReady : SpeechUiState
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : SpeechUiState
    data class Success(val finalText: String) : SpeechUiState
    data class Error(val message: String, val serviceUnavailable: Boolean = false) : SpeechUiState
}

class ArabicSpeechController(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private val _state = MutableStateFlow<SpeechUiState>(SpeechUiState.Idle)
    val state: StateFlow<SpeechUiState> = _state.asStateFlow()

    fun startListening(languageTag: String = "ar") {
        stop()
        _state.value = SpeechUiState.Starting
        try {
            val file = File(context.cacheDir, "voiceledger-" + System.currentTimeMillis() + ".m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioEncodingBitRate(128000)
            mediaRecorder.setAudioSamplingRate(44100)
            mediaRecorder.setMaxDuration(60000)
            mediaRecorder.setOutputFile(file.absolutePath)
            mediaRecorder.setOnErrorListener { _, what, extra ->
                _state.value = SpeechUiState.Error("حدث خطأ أثناء تسجيل الصوت (رمز " + what + "/" + extra + ").")
                releaseRecorder()
            }
            mediaRecorder.prepare()
            mediaRecorder.start()
            recorder = mediaRecorder
            outputFile = file
            _state.value = SpeechUiState.Listening()
        } catch (_: Exception) {
            releaseRecorder()
            _state.value = SpeechUiState.Error("تعذر بدء تسجيل الصوت. تحقق من إذن الميكروفون وإغلاق أي تطبيق يستخدمه.", true)
        }
    }

    fun stopRecording(): File? {
        val active = recorder ?: return null
        val file = outputFile
        return try {
            active.stop()
            active.reset()
            active.release()
            recorder = null
            outputFile = null
            if (file != null && file.exists() && file.length() > 1000L) file else {
                file?.delete()
                _state.value = SpeechUiState.Error("التسجيل قصير جداً أو لم يتم التقاط صوت. حاول مرة أخرى.")
                null
            }
        } catch (_: Exception) {
            releaseRecorder()
            file?.delete()
            _state.value = SpeechUiState.Error("تعذر إنهاء التسجيل الصوتي. أعد المحاولة.")
            null
        }
    }

    private fun releaseRecorder() {
        val active = recorder ?: return
        recorder = null
        runCatching { active.reset() }
        runCatching { active.release() }
        outputFile?.delete()
        outputFile = null
    }

    fun publishAudioReady() { _state.value = SpeechUiState.AudioReady }

    fun publishTranscript(text: String) { _state.value = SpeechUiState.Success(text) }

    fun publishError(message: String) { _state.value = SpeechUiState.Error(message) }

    fun stop() { releaseRecorder() }

    fun reset() {
        stop()
        _state.value = SpeechUiState.Idle
    }
}
