package com.example.voice

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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

    fun analyze(transcript: String, customers: List<String>): AiTransactionResult {
        val requestBody = JSONObject()
            .put("transcript", transcript)
            .put("customers", JSONArray(customers))
            .toString()

        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        return try {
            connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (status !in 200..299) {
                val message = runCatching { JSONObject(responseText).optString("details").ifBlank { JSONObject(responseText).optString("error") } }.getOrDefault("HTTP $status")
                throw IllegalStateException(message.ifBlank { "HTTP $status" })
            }
            val root = JSONObject(responseText)
            if (!root.optBoolean("success")) throw IllegalStateException(root.optString("error", "AI analysis failed"))
            val data = root.getJSONObject("data")
            val amount = if (data.isNull("amount")) null else data.optDouble("amount").takeIf { it > 0.0 }
            val confirmations = data.optJSONArray("needsConfirmation") ?: JSONArray()
            AiTransactionResult(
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
        } finally {
            connection.disconnect()
        }
    }
}
