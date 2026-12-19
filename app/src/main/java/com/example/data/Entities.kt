package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType(val code: String, val arabicLabel: String, val shortLabel: String) {
    DEBIT("DEBIT", "عليه (مدين)", "عليه"),
    CREDIT("CREDIT", "له (دائن)", "له");

    companion object {
        fun fromCode(code: String): TransactionType =
            entries.firstOrNull { it.code == code } ?: DEBIT
    }
}

enum class PaymentMethod(val code: String, val arabicLabel: String) {
    CASH("CASH", "نقداً"),
    DEFERRED("DEFERRED", "آجل");

    companion object {
        fun fromCode(code: String): PaymentMethod =
            entries.firstOrNull { it.code == code } ?: CASH
    }
}

enum class ExportFormat(val code: String, val arabicName: String, val extension: String, val mimeType: String) {
    PDF("PDF", "ملف PDF", "pdf", "application/pdf"),
    EXCEL(
        "EXCEL",
        "ملف Excel",
        "xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    ),
    WORD(
        "WORD",
        "ملف Word",
        "docx",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    );

    companion object {
        fun fromCode(code: String): ExportFormat =
            entries.firstOrNull { it.code == code } ?: PDF
    }
}

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("customerId"), Index("timestamp")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val subject: String,
    val amount: Double,
    val type: String, // TransactionType.code
    val paymentMethod: String, // PaymentMethod.code
    val notes: String = "",
    val isVoiceEntry: Boolean = false,
    val rawTranscript: String = "",
    /** ISO-4217 currency code used for the original transaction amount. */
    val currencyCode: String = "YER",
    /** Units of base currency per one unit of transaction currency at entry time. */
    val exchangeRateToBase: Double = 1.0,
    /** Converted amount captured at entry time; historical values never float with new rates. */
    val amountInBaseCurrency: Double = amount,
    val timestamp: Long = System.currentTimeMillis(),
) {
    val transactionType: TransactionType get() = TransactionType.fromCode(type)
    val payment: PaymentMethod get() = PaymentMethod.fromCode(paymentMethod)
}

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val format: String, // ExportFormat.code
    val scopeLabel: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val exportFormat: ExportFormat get() = ExportFormat.fromCode(format)
}

data class CustomerSummary(
    val customer: CustomerEntity,
    val totalCredit: Double,
    val totalDebit: Double,
    val cashTotal: Double,
    val deferredTotal: Double,
    val transactionCount: Int,
    val lastTransaction: TransactionEntity?,
) {
    /**
     * Positive => له (دائن) / Customer has credit balance
     * Negative => عليه (مدين) / Customer owes balance
     * Zero => متوازن
     */
    val netBalance: Double get() = totalCredit - totalDebit
    val lastActivityTimestamp: Long get() = lastTransaction?.timestamp ?: customer.updatedAt
}

data class DashboardStats(
    val totalCredit: Double = 0.0,
    val totalDebit: Double = 0.0,
    val totalCash: Double = 0.0,
    val totalDeferred: Double = 0.0,
    val customerCount: Int = 0,
    val transactionCount: Int = 0,
) {
    val netBalance: Double get() = totalCredit - totalDebit
}


@Entity(tableName = "currency_rates", primaryKeys = ["fromCurrency", "toCurrency"])
data class CurrencyRateEntity(
    val fromCurrency: String,
    val toCurrency: String,
    /** Number of target-currency units equal to one source-currency unit. */
    val rate: Double,
    val updatedAt: Long = System.currentTimeMillis(),
)
