package com.example.subscription

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SubscriptionSnapshot(
    val status: String,
    val trialStartedAt: Long?,
    val trialEndsAt: Long?,
    val expiresAt: Long?,
    val pendingPayment: PendingPayment? = null,
)

data class PendingPayment(
    val id: String,
    val method: String,
    val amount: Double,
    val currency: String,
    val transactionRef: String,
    val createdAt: Long,
)

data class AdminPaymentRequest(
    val id: String,
    val uid: String,
    val method: String,
    val amount: Double,
    val currency: String,
    val transactionRef: String,
    val note: String,
    val createdAt: Long,
)

object SubscriptionApi {
    private const val BASE_URL = "https://voiceledger-ai.barhoom-voiceledger.workers.dev"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    private fun authorizedRequest(path: String, method: String = "GET", json: JSONObject? = null): Request {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        val token = Tasks.await(user.getIdToken(false)).token
            ?: throw IllegalStateException("تعذر التحقق من جلسة الحساب. أعد تسجيل الدخول.")
        val builder = Request.Builder()
            .url(BASE_URL + path)
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/json")
        if (method == "POST") {
            val body = (json ?: JSONObject()).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            builder.post(body)
        } else {
            builder.get()
        }
        return builder.build()
    }

    private fun execute(path: String, method: String = "GET", json: JSONObject? = null): JSONObject {
        client.newCall(authorizedRequest(path, method, json)).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val root = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful || !root.optBoolean("success", false)) {
                val message = root.optString("error").ifBlank { "تعذر الاتصال بخدمة الاشتراكات (HTTP ${response.code})" }
                throw IllegalStateException(message)
            }
            return root
        }
    }

    fun status(): SubscriptionSnapshot {
        val row = execute("/subscription/status").getJSONObject("subscription")
        val pending = row.optJSONObject("pendingPayment")?.let {
            PendingPayment(
                id = it.optString("id"),
                method = it.optString("method"),
                amount = it.optDouble("amount"),
                currency = it.optString("currency"),
                transactionRef = it.optString("transaction_ref"),
                createdAt = it.optLong("created_at"),
            )
        }
        return SubscriptionSnapshot(
            status = row.optString("status", "unknown"),
            trialStartedAt = row.optLongOrNull("trialStartedAt"),
            trialEndsAt = row.optLongOrNull("trialEndsAt"),
            expiresAt = row.optLongOrNull("expiresAt"),
            pendingPayment = pending,
        )
    }

    fun submitPayment(method: String, amount: Double, currency: String, transactionRef: String, note: String) {
        execute(
            "/subscription/request",
            "POST",
            JSONObject()
                .put("method", method)
                .put("amount", amount)
                .put("currency", currency)
                .put("transactionRef", transactionRef)
                .put("note", note),
        )
    }

    fun adminRequests(): List<AdminPaymentRequest> {
        val rows: JSONArray = execute("/admin/payments").optJSONArray("requests") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            AdminPaymentRequest(
                id = row.optString("id"),
                uid = row.optString("uid"),
                method = row.optString("method"),
                amount = row.optDouble("amount"),
                currency = row.optString("currency"),
                transactionRef = row.optString("transaction_ref"),
                note = row.optString("note"),
                createdAt = row.optLong("created_at"),
            )
        }
    }

    fun approve(id: String) {
        execute("/admin/approve", "POST", JSONObject().put("id", id))
    }

    fun reject(id: String, reason: String = "") {
        execute("/admin/reject", "POST", JSONObject().put("id", id).put("reason", reason))
    }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key).takeIf { it > 0L }
}
