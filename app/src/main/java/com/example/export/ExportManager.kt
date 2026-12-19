package com.example.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ExportManager {

    private fun exportsDir(context: Context): File =
        File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun generateFile(
        context: Context,
        report: ExportReportData,
        format: ExportFormat,
        baseNameHint: String,
    ): File = withContext(Dispatchers.IO) {
        val safeName = ExportReportBuilder.sanitizeFileName(baseNameHint)
        val fileName = "${safeName}_${ExportReportBuilder.fileTimestamp()}.${format.extension}"
        val outFile = File(exportsDir(context), fileName)

        when (format) {
            ExportFormat.PDF -> PdfExporter.export(context, report, outFile)
            ExportFormat.EXCEL -> ExcelExporter.export(report, outFile)
            ExportFormat.WORD -> WordExporter.export(report, outFile)
        }
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun shareFile(context: Context, file: File, format: ExportFormat, subject: String) {
        val uri = getShareUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "مشاركة ${format.arabicName}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun openFile(context: Context, file: File, format: ExportFormat): Boolean {
        return runCatching {
            val uri = getShareUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, format.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareText(context: Context, text: String, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "مشاركة كشف الحساب")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun copyFileToUri(context: Context, source: File, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destination)?.use { out ->
                    source.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: return@withContext false
                true
            }.getOrDefault(false)
        }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes بايت"
            bytes < 1024 * 1024 -> "${bytes / 1024} ك.ب"
            else -> String.format("%.1f م.ب", bytes / (1024.0 * 1024.0))
        }
    }
}
