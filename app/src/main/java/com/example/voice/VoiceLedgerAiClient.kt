package com.example.voice

import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.concurrent.TimeUnit

data class AiTransactionResult(
    val transcript: String,
    val customerName: String?,
    val amount: Double?,
    val direction: String?,
    val paymentType: String?,
    val description: String?,
    val confidence: String,
    val needsConfirmation: List<String>,
    val model: String,
)

object VoiceLedgerAiClient {
    private const val ENDPOINT = "https://voiceledger-ai.barhoom-voiceledger.workers.dev/"

    // Prefer Android DNS, then retry with public DNS-over-HTTPS when workers.dev is unresolved.
    private val secureDns: Dns by lazy {
        val bootstrap = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val google = DnsOverHttps.Builder()
            .client(bootstrap)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            .includeIPv6(true)
            .build()
        val cloudflare = DnsOverHttps.Builder()
            .client(bootstrap)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            .includeIPv6(true)
            .build()
        object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                try {
                    return Dns.SYSTEM.lookup(hostname)
                } catch (_: UnknownHostException) {
                    try { return google.lookup(hostname) }
                    catch (_: Exception) { return cloudflare.lookup(hostname) }
                }
            }
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(secureDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun analyze(transcript: String, customers: List<String>): AiTransactionResult {
        val body = JSONObject()
            .put("transcript", transcript)
            .put("customers", JSONArray(customers))
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url(ENDPOINT).post(body).build()

        httpClient.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    JSONObject(responseText).optString("details")
                        .ifBlank { JSONObject(responseText).optString("error") }
                }.getOrDefault("HTTP ${response.code}")
                throw IllegalStateException(message.ifBlank { "HTTP ${response.code}" })
            }
            val root = JSONObject(responseText)
            if (!root.optBoolean("success")) throw IllegalStateException(root.optString("error", "AI analysis failed"))
            val data = root.getJSONObject("data")
            val amount = if (data.isNull("amount")) null else data.optDouble("amount").takeIf { it > 0.0 }
            val confirmations = data.optJSONArray("needsConfirmation") ?: JSONArray()
            return AiTransactionResult(
                transcript = data.optString("transcript", transcript).ifBlank { transcript },
                customerName = data.optString("customerName").takeUnless { it.isBlank() || it == "null" },
                amount = amount,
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
