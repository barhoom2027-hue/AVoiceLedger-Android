package com.example.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object VoiceConversionNotifier {
    private const val CHANNEL_ID = "voice_conversion"
    private const val NOTIFICATION_ID = 8701

    private fun notificationId(taskId: String?): Int =
        if (taskId.isNullOrBlank()) NOTIFICATION_ID
        else NOTIFICATION_ID + 1 + (taskId.hashCode() and 0x0000FFFF)

    private fun manager(context: Context): NotificationManager {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "تحويل التسجيلات الصوتية", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "حالة رفع وتحليل التسجيلات الصوتية"
                }
            )
        }
        return manager
    }

    private fun notify(context: Context, notification: Notification, taskId: String? = null) {
        try { manager(context).notify(notificationId(taskId), notification) } catch (_: SecurityException) { }
    }

    fun showProgress(context: Context, percent: Int, status: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("VoiceLedger — تحويل صوتي")
            .setContentText("$status ($percent%)")
            .setProgress(100, percent.coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        notify(context, notification)
    }

    fun showProcessing(context: Context, status: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("VoiceLedger — تحليل الكلام")
            .setContentText(status)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        notify(context, notification)
    }

    fun showFinished(context: Context, success: Boolean, message: String, taskId: String? = null) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(if (success) android.R.drawable.stat_sys_upload_done else android.R.drawable.stat_notify_error)
            .setContentTitle(if (success) "اكتمل تحويل الصوت" else "تعذر تحويل الصوت")
            .setContentText(message)
            .setProgress(0, 0, false)
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notify(context, notification, taskId)
    }
}
