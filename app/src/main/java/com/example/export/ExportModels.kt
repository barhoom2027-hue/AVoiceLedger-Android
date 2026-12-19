package com.example.export

import com.example.data.CustomerEntity
import com.example.data.PaymentMethod
import com.example.data.TransactionEntity
import com.example.data.TransactionType
import com.example.voice.ArabicVoiceParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportRow(
    val index: Int,
    val dateFormatted: String,
    val customerName: String,
    val subject: String,
    val type: TransactionType,
    val paymentMethod: PaymentMethod,
    val amount: Double,
    val notes: String,
    val isVoice: Boolean,
)

data class ExportCustomerTotals(
    val customerName: String,
    val phone: String,
    val totalCredit: Double,
    val totalDebit: Double,
    val count: Int,
) {
    val netBalance: Double get() = totalCredit - totalDebit
}

data class ExportReportData(
    val businessName: String,
    val title: String,
    val scopeLabel: String,
    val currency: String,
    val generatedAtLabel: String,
    val includeCustomerColumn: Boolean,
    val customerPhone: String = "",
    val rows: List<ExportRow>,
    val customerTotals: List<ExportCustomerTotals>,
    val totalCredit: Double,
    val totalDebit: Double,
    val totalCash: Double,
    val totalDeferred: Double,
) {
    val netBalance: Double get() = totalCredit - totalDebit
    val balanceLabel: String
        get() = when {
            netBalance > 0.005 -> "له ${ArabicVoiceParser.formatDisplayAmount(netBalance)} $currency"
            netBalance < -0.005 -> "عليه ${ArabicVoiceParser.formatDisplayAmount(-netBalance)} $currency"
            else -> "متوازن (0 $currency)"
        }
}

object ExportReportBuilder {
    private val dateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
    private val shortDateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))
    fun formatShortDate(millis: Long): String = shortDateFormat.format(Date(millis))
    fun fileTimestamp(): String = fileStampFormat.format(Date())

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
        return cleaned.take(40).ifEmpty { "ledger" }
    }

    fun buildForCustomer(
        businessName: String,
        currency: String,
        customer: CustomerEntity,
        transactions: List<TransactionEntity>,
    ): ExportReportData {
        var credit = 0.0
        var debit = 0.0
        var cash = 0.0
        var deferred = 0.0
        val rows = transactions.mapIndexed { idx, tx ->
            when (tx.transactionType) {
                TransactionType.CREDIT -> credit += tx.amount
                TransactionType.DEBIT -> debit += tx.amount
            }
            when (tx.payment) {
                PaymentMethod.CASH -> cash += tx.amount
                PaymentMethod.DEFERRED -> deferred += tx.amount
            }
            ExportRow(
                index = idx + 1,
                dateFormatted = formatShortDate(tx.timestamp),
                customerName = customer.name,
                subject = tx.subject,
                type = tx.transactionType,
                paymentMethod = tx.payment,
                amount = tx.amount,
                notes = tx.notes,
                isVoice = tx.isVoiceEntry,
            )
        }
        return ExportReportData(
            businessName = businessName,
            title = "كشف حساب عميل",
            scopeLabel = customer.name,
            currency = currency,
            generatedAtLabel = formatDate(System.currentTimeMillis()),
            includeCustomerColumn = false,
            customerPhone = customer.phone,
            rows = rows,
            customerTotals = listOf(
                ExportCustomerTotals(
                    customerName = customer.name,
                    phone = customer.phone,
                    totalCredit = credit,
                    totalDebit = debit,
                    count = rows.size,
                )
            ),
            totalCredit = credit,
            totalDebit = debit,
            totalCash = cash,
            totalDeferred = deferred,
        )
    }

    fun buildForAll(
        businessName: String,
        currency: String,
        customers: List<CustomerEntity>,
        transactions: List<TransactionEntity>,
    ): ExportReportData {
        val customerMap = customers.associateBy { it.id }
        var credit = 0.0
        var debit = 0.0
        var cash = 0.0
        var deferred = 0.0
        val rows = transactions.mapIndexed { idx, tx ->
            when (tx.transactionType) {
                TransactionType.CREDIT -> credit += tx.amount
                TransactionType.DEBIT -> debit += tx.amount
            }
            when (tx.payment) {
                PaymentMethod.CASH -> cash += tx.amount
                PaymentMethod.DEFERRED -> deferred += tx.amount
            }
            ExportRow(
                index = idx + 1,
                dateFormatted = formatShortDate(tx.timestamp),
                customerName = customerMap[tx.customerId]?.name ?: "غير محدد",
                subject = tx.subject,
                type = tx.transactionType,
                paymentMethod = tx.payment,
                amount = tx.amount,
                notes = tx.notes,
                isVoice = tx.isVoiceEntry,
            )
        }

        val grouped = transactions.groupBy { it.customerId }
        val totals = customers.map { cust ->
            val items = grouped[cust.id].orEmpty()
            ExportCustomerTotals(
                customerName = cust.name,
                phone = cust.phone,
                totalCredit = items.filter { it.transactionType == TransactionType.CREDIT }.sumOf { it.amount },
                totalDebit = items.filter { it.transactionType == TransactionType.DEBIT }.sumOf { it.amount },
                count = items.size,
            )
        }.sortedByDescending { it.count }

        return ExportReportData(
            businessName = businessName,
            title = "تقرير جميع الحسابات والعملاء",
            scopeLabel = "جميع العملاء (${customers.size})",
            currency = currency,
            generatedAtLabel = formatDate(System.currentTimeMillis()),
            includeCustomerColumn = true,
            rows = rows,
            customerTotals = totals,
            totalCredit = credit,
            totalDebit = debit,
            totalCash = cash,
            totalDeferred = deferred,
        )
    }

    fun buildTextStatement(report: ExportReportData): String {
        val sb = StringBuilder()
        sb.appendLine("📋 ${report.businessName} — ${report.title}")
        sb.appendLine("العميل / النطاق: ${report.scopeLabel}")
        if (report.customerPhone.isNotBlank()) {
            sb.appendLine("الهاتف: ${report.customerPhone}")
        }
        sb.appendLine("التاريخ: ${report.generatedAtLabel}")
        sb.appendLine("────────────────────")
        sb.appendLine("• إجمالي له (دائن): ${ArabicVoiceParser.formatDisplayAmount(report.totalCredit)} ${report.currency}")
        sb.appendLine("• إجمالي عليه (مدين): ${ArabicVoiceParser.formatDisplayAmount(report.totalDebit)} ${report.currency}")
        sb.appendLine("• الصافي: ${report.balanceLabel}")
        sb.appendLine("• نقداً: ${ArabicVoiceParser.formatDisplayAmount(report.totalCash)} | آجل: ${ArabicVoiceParser.formatDisplayAmount(report.totalDeferred)} ${report.currency}")
        sb.appendLine("────────────────────")
        if (report.rows.isEmpty()) {
            sb.appendLine("لا توجد عمليات مسجلة.")
        } else {
            sb.appendLine("العمليات (${report.rows.size}):")
            report.rows.forEach { row ->
                val prefix = if (report.includeCustomerColumn) "[${row.customerName}] " else ""
                val amt = ArabicVoiceParser.formatDisplayAmount(row.amount)
                sb.appendLine("${row.index}. $prefix${row.subject} — $amt ${report.currency} (${row.type.shortLabel} | ${row.paymentMethod.arabicLabel}) ${row.dateFormatted}")
                if (row.notes.isNotBlank()) {
                    sb.appendLine("   ملاحظة: ${row.notes}")
                }
            }
        }
        sb.appendLine("────────────────────")
        sb.append("تم الإنشاء بواسطة دفتر الصوت")
        return sb.toString()
    }
}

fun xmlEscape(value: String): String {
    return buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
