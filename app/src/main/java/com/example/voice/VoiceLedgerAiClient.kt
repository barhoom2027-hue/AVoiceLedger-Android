package com.example.voice

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.Dispatcher
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.MultipartBody
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.concurrent.TimeUnit
import okio.Buffer
import okio.buffer
import okio.BufferedSink
import okio.ForwardingSink
import okhttp3.RequestBody
import com.google.firebase.auth.FirebaseAuth
import com.google.android.gms.tasks.Tasks

data class AiLineItem(
    val name: String,
    val quantity: Double?,
    val unitPrice: Double?,
    val total: Double?,
)

data class AiVoiceOperation(
    val description: String,
    val amount: Double?,
    val direction: String?,
    val paymentType: String?,
    val items: List<AiLineItem> = emptyList(),
)

data class AiTransactionResult(
    val operations: List<AiVoiceOperation>,
    val transcript: String,
    val customerName: String?,
    val amount: Double?,
    val items: List<AiLineItem>,
    val direction: String?,
    val paymentType: String?,
    val description: String?,
    val confidence: String,
    val needsConfirmation: List<String>,
    val model: String,
)

object VoiceLedgerAiClient {
    private const val ENDPOINT = "https://voiceledger-ai.barhoom-vledger-2027.workers.dev/"

    private val secureDns: Dns by lazy {
        val bootstrap = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
        val google = DnsOverHttps.Builder().client(bootstrap)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            .includeIPv6(true).build()
        val cloudflare = DnsOverHttps.Builder().client(bootstrap)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            .includeIPv6(true).build()
        object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                try { return Dns.SYSTEM.lookup(hostname) }
                catch (_: UnknownHostException) {
                    try { return google.lookup(hostname) } catch (_: Exception) { return cloudflare.lookup(hostname) }
                }
            }
        }
    }

    private val httpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 10
            maxRequestsPerHost = 10
        }
        OkHttpClient.Builder().dns(secureDns).dispatcher(dispatcher)
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS).build()
    }

    fun transcribeAudio(audioFile: File, customers: List<String>, onUploadProgress: (Int) -> Unit = {}): AiTransactionResult {
        require(audioFile.exists() && audioFile.length() in 1001..(12L * 1024 * 1024)) {
            "ملف التسجيل غير موجود أو حجمه غير صالح"
        }
        // Stream from disk instead of loading the entire recording into memory.
        val audioBody = audioFile.asRequestBody("audio/mp4".toMediaType())
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("audio", audioFile.name, audioBody)
            .addFormDataPart("transcript", "")
            .addFormDataPart("customers", customers.joinToString("،"))
            .build()
        val progressBody = ProgressRequestBody(multipart) { percent -> onUploadProgress((percent * 0.9).toInt()) }
        return execute(Request.Builder().url(ENDPOINT).post(progressBody).build(), "")
    }

    fun analyze(transcript: String, customers: List<String>): AiTransactionResult {
        val body = JSONObject().put("transcript", transcript).put("customers", JSONArray(customers))
            .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        return execute(Request.Builder().url(ENDPOINT).post(body).build(), transcript)
    }


    private class ProgressRequestBody(
        private val delegate: RequestBody,
        private val onProgress: (Int) -> Unit,
    ) : RequestBody() {
        override fun contentType() = delegate.contentType()
        override fun contentLength() = delegate.contentLength()
        override fun writeTo(sink: BufferedSink) {
            val total = contentLength()
            var written = 0L
            val countingSink = object : ForwardingSink(sink) {
                override fun write(source: Buffer, byteCount: Long) {
                    super.write(source, byteCount)
                    written += byteCount
                    if (total > 0L) onProgress(((written * 100L) / total).toInt().coerceIn(0, 100))
                }
            }
            val buffered = countingSink.buffer()
            delegate.writeTo(buffered)
            buffered.flush()
        }
    }

    private fun execute(request: Request, fallbackTranscript: String): AiTransactionResult {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("يلزم تسجيل الدخول لاستخدام التحويل الصوتي")
        val idToken = Tasks.await(user.getIdToken(false)).token
            ?: throw IllegalStateException("تعذر التحقق من جلسة الحساب. أعد تسجيل الدخول.")
        val authenticatedRequest = request.newBuilder()
            .header("Authorization", "Bearer " + idToken)
            .build()
        httpClient.newCall(authenticatedRequest).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    JSONObject(responseText).optString("details").ifBlank { JSONObject(responseText).optString("error") }
                }.getOrDefault("HTTP " + response.code)
                throw IllegalStateException(message.ifBlank { "HTTP " + response.code })
            }
            val root = JSONObject(responseText)
            if (!root.optBoolean("success")) throw IllegalStateException(root.optString("error", "AI analysis failed"))
            val data = root.getJSONObject("data")
            val amount = if (data.isNull("amount")) null else data.optDouble("amount").takeIf { it > 0.0 }
            val confirmations = data.optJSONArray("needsConfirmation") ?: JSONArray()
            val rawItems = data.optJSONArray("items") ?: JSONArray()
            fun parseItems(rows: JSONArray?): List<AiLineItem> {
                val array = rows ?: JSONArray()
                return (0 until array.length()).mapNotNull { index ->
                    val row = array.optJSONObject(index) ?: return@mapNotNull null
                    val name = row.optString("name").trim()
                    if (name.isBlank()) return@mapNotNull null
                    fun number(key: String): Double? = if (!row.has(key) || row.isNull(key)) null
                        else row.optDouble(key).takeIf { it.isFinite() && it >= 0.0 }
                    val quantity = number("quantity")?.takeIf { it > 0.0 }
                    val unitPrice = number("unitPrice")
                    val total = if (quantity != null && unitPrice != null) quantity * unitPrice else number("total")
                    AiLineItem(name, quantity, unitPrice, total)
                }
            }
            val rawOperations = data.optJSONArray("operations") ?: JSONArray()
            val operations = (0 until rawOperations.length()).mapNotNull { index ->
                val row = rawOperations.optJSONObject(index) ?: return@mapNotNull null
                val opItems = parseItems(row.optJSONArray("items"))
                val rawAmount = if (row.isNull("amount")) null else row.optDouble("amount").takeIf { it.isFinite() && it > 0.0 }
                AiVoiceOperation(
                    description = row.optString("description").takeUnless { it.isBlank() || it == "null" }.orEmpty(),
                    amount = if (opItems.isNotEmpty() && opItems.all { it.total != null }) opItems.sumOf { it.total!! } else rawAmount,
                    direction = row.optString("direction").takeUnless { it.isBlank() || it == "null" },
                    paymentType = row.optString("paymentType").takeUnless { it.isBlank() || it == "null" },
                    items = opItems,
                )
            }
            val items = parseItems(rawItems)
            val compatibleOperations = if (operations.isNotEmpty()) operations else listOf(
                AiVoiceOperation(
                    description = data.optString("description").takeUnless { it.isBlank() || it == "null" }.orEmpty(),
                    amount = if (items.isNotEmpty() && items.all { it.total != null }) items.sumOf { it.total!! } else amount,
                    direction = data.optString("direction").takeUnless { it.isBlank() || it == "null" },
                    paymentType = data.optString("paymentType").takeUnless { it.isBlank() || it == "null" },
                    items = items,
                )
            )
            return AiTransactionResult(
                operations = compatibleOperations,
                transcript = data.optString("transcript", fallbackTranscript).ifBlank { fallbackTranscript },
                customerName = data.optString("customerName").takeUnless { it.isBlank() || it == "null" },
                amount = if (items.isNotEmpty() && items.all { it.total != null }) items.sumOf { it.total!! } else amount,
                items = items,
                direction = data.optString("direction").takeUnless { it.isBlank() || it == "null" },
                paymentType = data.optString("paymentType").takeUnless { it.isBlank() || it == "null" },
                description = data.optString("description").takeUnless { it.isBlank() || it == "null" },
                confidence = data.optString("confidence", "low"),
                needsConfirmation = (0 until confirmations.length()).map { confirmations.optString(it) },
                model = root.optString("model", "Gemini API").ifBlank { "Gemini API" },
            )
        }
    }
}
