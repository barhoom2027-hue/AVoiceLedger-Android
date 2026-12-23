package com.example.export

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.ExportFormat
import com.example.data.LedgerRepository
import com.example.data.PreferencesStore
import java.util.concurrent.TimeUnit

class PeriodicStatementWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = runCatching {
        val prefs = PreferencesStore(applicationContext)
        if (!prefs.configured.value || !prefs.automaticBackupEnabled.value || prefs.statementSchedule.value == "OFF" || prefs.backupFolderUri.value.isBlank()) return Result.success()
        val repository = LedgerRepository(AppDatabase.getInstance(applicationContext).ledgerDao())
        val report = ExportReportBuilder.buildForAll(
            businessName = prefs.businessName.value.ifBlank { "متجري" },
            currency = prefs.currency.value,
            customers = repository.getAllCustomersOnce(),
            transactions = repository.getAllTransactionsOnce(),
        )
        val file = ExportManager.generateFile(
            context = applicationContext,
            report = report,
            format = ExportFormat.PDF,
            baseNameHint = "كشف_دوري_${prefs.businessName.value}",
        )
        val destination = DocumentsContract.createDocument(
            applicationContext.contentResolver, Uri.parse(prefs.backupFolderUri.value),
            ExportFormat.PDF.mimeType, file.name
        ) ?: error("تعذر إنشاء النسخة في المجلد المختار")
        val copied = ExportManager.copyFileToUri(applicationContext, file, destination)
        file.delete()
        if (!copied) error("تعذر حفظ النسخة في المجلد المختار")
        Unit
    }.fold(
        onSuccess = { Result.success() },
        onFailure = { Result.retry() },
    )
}

object PeriodicStatementScheduler {
    private const val UNIQUE_NAME = "voiceledger_periodic_statement"

    fun configure(context: Context, schedule: String) {
        val manager = WorkManager.getInstance(context.applicationContext)
        if (schedule == "OFF") {
            manager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val intervalDays = when (schedule) {
            "DAILY" -> 1L
            "WEEKLY" -> 7L
            "MONTHLY" -> 30L
            else -> return
        }
        val request = PeriodicWorkRequestBuilder<PeriodicStatementWorker>(
            intervalDays, TimeUnit.DAYS,
        ).setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()
        ).build()
        manager.enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
