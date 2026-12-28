package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType(val code: String, val arabicLabel: String, val shortLabel: String) {
    DEBIT("DEBIT", "عليه (مدين)", "عليه"),
    CREDIT("CREDIT", "له (دائن)", "له");
    companion object {
        fun fromCode(code: String): TransactionType = entries.firstOrNull { it.code == code } ?: DEBIT
    }
}

enum class PaymentMethod(val code: String, val arabicLabel: String) {
    CASH("CASH", "نقداً"),
    DEFERRED("DEFERRED", "آجل");
    companion object {
        fun fromCode(code: String): PaymentMethod = entries.firstOrNull { it.code == code } ?: CASH
    }
}

enum class ExportFormat(val code: String, val arabicName: String, val extension: String, val mimeType: String) {
    PDF("PDF", "ملف PDF", "pdf", "application/pdf"),
    EXCEL("EXCEL", "ملف Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    WORD("WORD", "ملف Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    companion object {
        fun fromCode(code: String): ExportFormat = entries.firstOrNull { it.code == code } ?: PDF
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
    foreignKeys = [ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("customerId"), Index("timestamp")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val subject: String,
    val amount: Double,
    val type: String,
    val paymentMethod: String,
    val notes: String = "",
    val isVoiceEntry: Boolean = false,
    val rawTranscript: String = "",
    val currencyCode: String = "YER",
    val exchangeRateToBase: Double = 1.0,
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
    val format: String,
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

/** One currency unit in the target currency per one unit in the source currency. */
@Entity(tableName = "currency_rates", primaryKeys = ["fromCurrency", "toCurrency"])
data class CurrencyRateEntity(
    val fromCurrency: String,
    val toCurrency: String,
    val rate: Double,
    val updatedAt: Long = System.currentTimeMillis(),
    val source: String = "USER",
)

/** Chart of accounts. Account balances are derived from posted journal lines. */
@Entity(tableName = "accounts", indices = [Index(value = ["code"], unique = true)])
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val name: String,
    /** ASSET, LIABILITY, EQUITY, REVENUE, EXPENSE */
    val category: String,
    /** DEBIT or CREDIT */
    val normalBalance: String,
    val currencyCode: String = "YER",
    val isSystem: Boolean = false,
    val isActive: Boolean = true,
)

/** A journal header. A posted entry is immutable; corrections use a reversing entry. */
@Entity(
    tableName = "journal_entries",
    foreignKeys = [ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["transactionId"], unique = true), Index("entryDate")],
)
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryNumber: String,
    val transactionId: Long?,
    val description: String,
    val entryDate: Long,
    val status: String = "POSTED",
    val reversesEntryId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Amounts are stored in the journal's base currency and original currency for audit. */
@Entity(
    tableName = "journal_lines",
    foreignKeys = [
        ForeignKey(entity = JournalEntryEntity::class, parentColumns = ["id"], childColumns = ["journalEntryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("journalEntryId"), Index("accountId"), Index("customerId")],
)
data class JournalLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val journalEntryId: Long,
    val accountId: Long,
    val customerId: Long? = null,
    val debitBase: Double = 0.0,
    val creditBase: Double = 0.0,
    val currencyCode: String = "YER",
    val originalAmount: Double = 0.0,
    val exchangeRateToBase: Double = 1.0,
    val memo: String = "",
)

data class JournalEntryWithTotals(
    val entry: JournalEntryEntity,
    val debitTotal: Double,
    val creditTotal: Double,
) {
    val isBalanced: Boolean get() = kotlin.math.abs(debitTotal - creditTotal) < 0.000001
}


@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "supplier_transactions", foreignKeys = [ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.CASCADE)], indices = [Index("supplierId"), Index("timestamp")])
data class SupplierTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val subject: String,
    val amount: Double,
    val type: String,
    val paymentMethod: String,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
) {
    val transactionType: TransactionType get() = TransactionType.fromCode(type)
    val payment: PaymentMethod get() = PaymentMethod.fromCode(paymentMethod)
}
