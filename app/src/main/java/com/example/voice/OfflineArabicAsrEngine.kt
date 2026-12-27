package com.example.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * On-device Arabic ASR. Downloads the multilingual Whisper tiny model once,
 * then decodes M4A/AAC recordings locally using Android MediaCodec.
 */
class OfflineArabicAsrEngine(private val context: Context) {
    companion object {
        private const val SAMPLE_RATE = 16000
        private const val MODEL_DIR = "offline-whisper-tiny"
        private const val BASE_URL =
            "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/65176e2deb88badc814a94058666cadccc29b61c/"
        private val FILE_HASHES = linkedMapOf(
            "tiny-encoder.int8.onnx" to "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
            "tiny-decoder.int8.onnx" to "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
            "tiny-tokens.txt" to "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126",
        )
        private val FILE_SIZES = mapOf(
            "tiny-encoder.int8.onnx" to 12_937_772L,
            "tiny-decoder.int8.onnx" to 89_855_401L,
            "tiny-tokens.txt" to 816_730L,
        )
        private val FILES = FILE_HASHES.keys.toList()
        private val TOTAL_MODEL_BYTES = FILE_SIZES.values.sum()
    }

    private val modelDir = File(context.filesDir, MODEL_DIR)
    private val downloading = AtomicBoolean(false)

    fun isModelReady(): Boolean = FILES.all { name ->
        val file = File(modelDir, name)
        file.isFile && file.length() > 1024L &&
            runCatching { sha256(file) == FILE_HASHES.getValue(name) }.getOrDefault(false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun ensureModel(onProgress: (Int) -> Unit = {}): Boolean {
        if (isModelReady()) return true
        check(downloading.compareAndSet(false, true)) { "تنزيل نموذج التعرف جارٍ بالفعل" }
        try {
            modelDir.mkdirs()
            var completedBytes = 0L
            FILES.forEach { name ->
                val target = File(modelDir, name)
                if (target.exists() && target.length() > 1024L &&
                    runCatching { sha256(target) == FILE_HASHES.getValue(name) }.getOrDefault(false)
                ) {
                    completedBytes += FILE_SIZES.getValue(name)
                    onProgress(((completedBytes * 100L) / TOTAL_MODEL_BYTES).toInt().coerceIn(0, 99))
                    return@forEach
                }
                if (target.exists()) target.delete()
                val temp = File(modelDir, "$name.part")
                val connection = (URL(BASE_URL + name).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 180000
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                }
                try {
                    check(connection.responseCode in 200..299) { "فشل تنزيل ملف النموذج: HTTP ${connection.responseCode}" }
                    var received = 0L
                    BufferedInputStream(connection.inputStream).use { input ->
                        FileOutputStream(temp).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                received += count
                                onProgress(((completedBytes + received) * 100L / TOTAL_MODEL_BYTES).toInt().coerceIn(0, 99))
                            }
                            output.fd.sync()
                        }
                    }
                    check(temp.length() == FILE_SIZES.getValue(name)) { "حجم ملف النموذج غير صحيح: $name" }
                    check(sha256(temp) == FILE_HASHES.getValue(name)) {
                        "فشل التحقق من سلامة ملف النموذج: $name. أعد التنزيل."
                    }
                    if (target.exists()) target.delete()
                    check(temp.renameTo(target)) { "تعذر تثبيت ملف النموذج: $name" }
                    completedBytes += FILE_SIZES.getValue(name)
                } finally {
                    connection.disconnect()
                    if (temp.exists()) temp.delete()
                }
            }
            onProgress(100)
            return isModelReady()
        } finally {
            downloading.set(false)
        }
    }

    fun transcribe(audioFile: File): String {
        check(isModelReady()) { "نموذج التعرف العربي غير مثبت. اتصل بالإنترنت لتنزيله أول مرة." }
        val encoder = File(modelDir, FILES[0])
        val decoder = File(modelDir, FILES[1])
        val tokens = File(modelDir, FILES[2])
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    language = "ar",
                    task = "transcribe",
                ),
                tokens = tokens.absolutePath,
                numThreads = 2,
                provider = "cpu",
                modelType = "whisper",
            ),
        )
        val samples = decodeToMono16k(audioFile)
        require(samples.isNotEmpty()) { "لم يتم استخراج صوت صالح من التسجيل" }
        val recognizer = OfflineRecognizer(config = config)
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                recognizer.decode(stream)
                return recognizer.getResult(stream).text.trim()
            } finally {
                stream.release()
            }
        } finally {
            recognizer.release()
        }
    }

    private fun decodeToMono16k(file: File): FloatArray {
        val extractor = MediaExtractor()
        val pcm = ArrayList<Float>(SAMPLE_RATE * 30)
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) { track = i; inputFormat = format; break }
            }
            require(track >= 0 && inputFormat != null) { "ملف التسجيل لا يحتوي على مسار صوت" }
            extractor.selectTrack(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var sourceRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(10000)
                    if (inputIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val outputIndex = decoder.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = decoder.outputFormat
                        sourceRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        val buffer = decoder.getOutputBuffer(outputIndex)!!
                        if (info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcmBuffer = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val frames = info.size / 2 / channels
                            val mono = FloatArray(frames)
                            for (frame in 0 until frames) {
                                var sum = 0f
                                repeat(channels) { sum += pcmBuffer.short / 32768f }
                                mono[frame] = sum / channels
                            }
                            if (sourceRate == SAMPLE_RATE) pcm.addAll(mono.toList())
                            else {
                                val ratio = sourceRate.toDouble() / SAMPLE_RATE
                                val outCount = (frames / ratio).roundToInt().coerceAtLeast(0)
                                for (i in 0 until outCount) {
                                    val pos = i * ratio
                                    val left = pos.toInt().coerceIn(0, frames - 1)
                                    val right = (left + 1).coerceAtMost(frames - 1)
                                    val fraction = (pos - left).toFloat()
                                    pcm.add(mono[left] * (1f - fraction) + mono[right] * fraction)
                                }
                            }
                        }
                        outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
        return pcm.toFloatArray()
    }
}
