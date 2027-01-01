package com.example.subscription

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class SubscriptionReminderWorker(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {
    override fun doWork(): Result {
        return try {
            if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
                return Result.success()
            }
            val state = SubscriptionApi.status()
            val expiry = when (state.status) {
                "trialing" -> state.trialEndsAt
                "active" -> state.expiresAt
                "expired" -> state.expiresAt ?: state.trialEndsAt
                else -> null
            } ?: return Result.success()

            val now = System.currentTimeMillis() / 1000L
            val remaining = expiry - now
            val noticeType = when {
                state.status == "expired" || remaining <= 0L -> "expired"
                remaining in 1..(3L * 24L * 60L * 60L) -> "soon"
                else -> return Result.success()
            }
            val prefs = applicationContext.getSharedPreferences("subscription_reminders", Context.MODE_PRIVATE)
            val key = "notice_" + state.status + "_" + expiry + "_" + noticeType
            if (!prefs.getBoolean(key, false)) {
                showNotice(noticeType, remaining)
                prefs.edit().putBoolean(key, true).apply()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun showNotice(type: String, remainingSeconds: Long) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "تنبيهات الاشتراك", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val title: String
        val body: String
        if (type == "expired") {
            title = "انتهى اشتراك التحويل الصوتي"
            body = "انتهت صلاحية التحويل الصوتي. افتح التطبيق لتجديد الاشتراك."
        } else {
            val days = ((remainingSeconds + 86_399L) / 86_400L).coerceAtLeast(1L)
            title = "اقتراب انتهاء الاشتراك"
            body = "تبقى نحو $days يوم على انتهاء صلاحية التحويل الصوتي. جدّد الاشتراك لتجنب توقف الخدمة."
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        private const val CHANNEL_ID = "subscription_reminders"
        private const val NOTIFICATION_ID = 4102
    }
}

object SubscriptionReminderScheduler {
    private const val WORK_NAME = "voiceledger_subscription_reminder"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SubscriptionReminderWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
