package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import java.io.File

data class CurrencyOption(val code: String, val symbol: String, val name: String)

val SupportedCurrencies = listOf(
    CurrencyOption("YER", "ر.ي", "ريال يمني"),
    CurrencyOption("SAR", "ر.س", "ريال سعودي"),
    CurrencyOption("USD", "$", "دولار أمريكي"),
    CurrencyOption("EUR", "€", "يورو"),
)

fun currencyCodeForSymbol(symbol: String): String =
    SupportedCurrencies.firstOrNull { it.symbol == symbol }?.code
        ?: SupportedCurrencies.firstOrNull { it.code == symbol }?.code
        ?: "YER"

fun currencySymbolForCode(code: String): String =
    SupportedCurrencies.firstOrNull { it.code == code.uppercase() }?.symbol ?: code

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("voice_ledger_prefs", Context.MODE_PRIVATE)
    private val _currency = MutableStateFlow(prefs.getString(KEY_CURRENCY, "") ?: "")
    val currency: StateFlow<String> = _currency.asStateFlow()
    private val _businessName = MutableStateFlow(prefs.getString(KEY_BUSINESS_NAME, "") ?: "")
    val businessName: StateFlow<String> = _businessName.asStateFlow()
    private val _statementSchedule = MutableStateFlow(prefs.getString(KEY_STATEMENT_SCHEDULE, "OFF") ?: "OFF")
    val statementSchedule: StateFlow<String> = _statementSchedule.asStateFlow()

    private val _backupFolderUri = MutableStateFlow(prefs.getString(KEY_BACKUP_FOLDER_URI, "") ?: "")
    val backupFolderUri: StateFlow<String> = _backupFolderUri.asStateFlow()
    private val _automaticBackupEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_BACKUP, false))
    val automaticBackupEnabled: StateFlow<Boolean> = _automaticBackupEnabled.asStateFlow()

    private val _speechLocale = MutableStateFlow(prefs.getString(KEY_SPEECH_LOCALE, "ar-SA") ?: "ar-SA")
    val speechLocale: StateFlow<String> = _speechLocale.asStateFlow()
    private val _configured = MutableStateFlow(prefs.getBoolean(KEY_CONFIGURED, false))
    val configured: StateFlow<Boolean> = _configured.asStateFlow()

    fun setCurrency(value: String) {
        val clean = value.trim()
        prefs.edit().putString(KEY_CURRENCY, clean).apply()
        _currency.value = clean
    }
    fun setBusinessName(value: String) {
        val clean = value.trim()
        prefs.edit().putString(KEY_BUSINESS_NAME, clean).apply()
        _businessName.value = clean
    }
    fun setStatementSchedule(value: String) {
        prefs.edit().putString(KEY_STATEMENT_SCHEDULE, value).apply()
        _statementSchedule.value = value
    }
    fun setSpeechLocale(value: String) {
        prefs.edit().putString(KEY_SPEECH_LOCALE, value).apply()
        _speechLocale.value = value
    }
    fun setBackupFolderUri(value: String) { prefs.edit().putString(KEY_BACKUP_FOLDER_URI, value).apply(); _backupFolderUri.value = value }
    fun setAutomaticBackupEnabled(value: Boolean) { prefs.edit().putBoolean(KEY_AUTO_BACKUP, value).apply(); _automaticBackupEnabled.value = value }
    fun setConfigured(value: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIGURED, value).apply()
        _configured.value = value
    }
    companion object {
        private const val KEY_CURRENCY = "currency"
        private const val KEY_BUSINESS_NAME = "business_name"
        private const val KEY_SPEECH_LOCALE = "speech_locale"
        private const val KEY_STATEMENT_SCHEDULE = "statement_schedule"
        private const val KEY_CONFIGURED = "store_configured"
        private const val KEY_BACKUP_FOLDER_URI = "backup_folder_uri"
        private const val KEY_AUTO_BACKUP = "automatic_backup_enabled"
    }
}

class LedgerRepository(private val dao: LedgerDao) {
    val allCustomers: Flow<List<CustomerEntity>> = dao.observeAllCustomers()
    val allTransactions: Flow<List<TransactionEntity>> = dao.observeAllTransactions()
    val exportHistory: Flow<List<ExportHistoryEntity>> = dao.observeExportHistory()
    val allSuppliers: Flow<List<SupplierEntity>> = dao.observeAllSuppliers()
    val currencyRates: Flow<List<CurrencyRateEntity>> = dao.observeCurrencyRates()
    val supplierPurchases: Flow<List<SupplierPurchaseEntity>> = dao.observeAllSupplierPurchases()
    val supplierPayments: Flow<List<SupplierPaymentEntity>> = dao.observeSupplierPayments()

    suspend fun recordSupplierPayment(purchaseId: Long, amount: Double, notes: String): Long {
        require(amount > 0.0 && amount.isFinite()) { "قيمة التسديد يجب أن تكون أكبر من صفر" }
        val purchase = dao.getSupplierPurchaseById(purchaseId) ?: error("فاتورة التوريد غير موجودة")
        val alreadyPaid = dao.getPaymentsTotal(purchaseId)
        require(alreadyPaid + amount <= purchase.totalAmount + 0.000001) { "قيمة التسديد تتجاوز المبلغ المتبقي" }
        val payment = SupplierPaymentEntity(
            supplierPurchaseId = purchaseId,
            supplierId = purchase.supplierId,
            amount = amount,
            currencyCode = purchase.currencyCode,
            notes = notes.trim(),
        )
        return dao.insertSupplierPayment(payment).also { dao.addPaidAmount(purchaseId, amount) }
    }

    fun observeSupplierPurchases(supplierId: Long): Flow<List<SupplierPurchaseEntity>> = dao.observeSupplierPurchases(supplierId)

    suspend fun createSupplierPurchase(supplierId: Long, itemName: String, quantity: Double, unitPrice: Double, paidAmount: Double, currencyCode: String, notes: String, timestamp: Long = System.currentTimeMillis()): Long {
        require(dao.getSupplierById(supplierId) != null) { "المورد غير موجود" }
        require(itemName.isNotBlank()) { "اسم البضاعة مطلوب" }
        require(quantity > 0.0 && quantity.isFinite()) { "الكمية غير صحيحة" }
        require(unitPrice >= 0.0 && unitPrice.isFinite()) { "سعر الوحدة غير صحيح" }
        val total = quantity * unitPrice
        require(total.isFinite() && total > 0.0) { "إجمالي الفاتورة غير صحيح" }
        require(paidAmount >= 0.0 && paidAmount <= total && paidAmount.isFinite()) { "المبلغ المدفوع يجب ألا يتجاوز الإجمالي" }
        return dao.insertSupplierPurchase(SupplierPurchaseEntity(supplierId=supplierId, itemName=itemName.trim(), quantity=quantity, unitPrice=unitPrice, totalAmount=total, paidAmount=paidAmount, currencyCode=currencyCode.uppercase(), purchaseDate=timestamp, notes=notes.trim()))
    }

    suspend fun deleteSupplierPurchase(purchase: SupplierPurchaseEntity) = dao.deleteSupplierPurchase(purchase)

    suspend fun createSupplier(name: String, phone: String, address: String, notes: String): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "اسم المورد مطلوب" }
        require(dao.findSupplierByExactName(clean) == null) { "المورد مسجل مسبقاً" }
        val now = System.currentTimeMillis()
        return dao.insertSupplier(SupplierEntity(name = clean, phone = phone.trim(), address = address.trim(), notes = notes.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun updateSupplier(supplier: SupplierEntity, name: String, phone: String, address: String, notes: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "اسم المورد مطلوب" }
        val duplicate = dao.findSupplierByExactName(clean)
        require(duplicate == null || duplicate.id == supplier.id) { "يوجد مورد آخر بالاسم نفسه" }
        dao.updateSupplier(supplier.copy(name = clean, phone = phone.trim(), address = address.trim(), notes = notes.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSupplier(supplier: SupplierEntity) {
        require(dao.countSupplierPurchases(supplier.id) == 0) { "لا يمكن حذف مورد لديه فواتير توريد؛ احذف أو سوِّ السجلات المالية أولاً" }
        dao.deleteSupplier(supplier)
    }

    suspend fun saveCurrencyRate(from: String, to: String, rate: Double) {
        require(from != to) { "اختر عملتين مختلفتين" }
        require(rate > 0.0 && rate.isFinite()) { "سعر الصرف يجب أن يكون أكبر من صفر" }
        dao.saveCurrencyRate(CurrencyRateEntity(fromCurrency = from.uppercase(), toCurrency = to.uppercase(), rate = rate))
    }

    val customerSummaries: Flow<List<CustomerSummary>> = combine(
        dao.observeAllCustomers(),
        dao.observeAllTransactions(),
    ) { customers, transactions ->
        val grouped = transactions.groupBy { it.customerId }
        customers.map { customer ->
            val items = grouped[customer.id].orEmpty()
            var credit = 0.0
            var debit = 0.0
            var cash = 0.0
            var deferred = 0.0
            for (tx in items) {
                when (tx.transactionType) {
                    TransactionType.CREDIT -> credit += tx.amount
                    TransactionType.DEBIT -> debit += tx.amount
                }
                when (tx.payment) {
                    PaymentMethod.CASH -> cash += tx.amount
                    PaymentMethod.DEFERRED -> deferred += tx.amount
                }
            }
            CustomerSummary(
                customer = customer,
                totalCredit = credit,
                totalDebit = debit,
                cashTotal = cash,
                deferredTotal = deferred,
                transactionCount = items.size,
                lastTransaction = items.firstOrNull(),
            )
        }.sortedByDescending { it.lastActivityTimestamp }
    }

    val dashboardStats: Flow<DashboardStats> = combine(
        dao.observeAllCustomers(),
        dao.observeAllTransactions(),
    ) { customers, transactions ->
        var credit = 0.0
        var debit = 0.0
        var cash = 0.0
        var deferred = 0.0
        for (tx in transactions) {
            when (tx.transactionType) {
                TransactionType.CREDIT -> credit += tx.amount
                TransactionType.DEBIT -> debit += tx.amount
            }
            when (tx.payment) {
                PaymentMethod.CASH -> cash += tx.amount
                PaymentMethod.DEFERRED -> deferred += tx.amount
            }
        }
        DashboardStats(
            totalCredit = credit,
            totalDebit = debit,
            totalCash = cash,
            totalDeferred = deferred,
            customerCount = customers.size,
            transactionCount = transactions.size,
        )
    }

    fun observeCustomer(customerId: Long): Flow<CustomerEntity?> =
        dao.observeCustomerById(customerId)

    fun observeTransactionsForCustomer(customerId: Long): Flow<List<TransactionEntity>> =
        dao.observeTransactionsForCustomer(customerId)

    suspend fun saveApprovedTransaction(
        editingTransactionId: Long?,
        customerIdHint: Long?,
        customerName: String,
        customerPhone: String,
        subject: String,
        amount: Double,
        type: TransactionType,
        paymentMethod: PaymentMethod,
        notes: String,
        isVoiceEntry: Boolean,
        rawTranscript: String,
        timestamp: Long,
        currencyCode: String = "YER",
        exchangeRateToBase: Double = 1.0,
    ): Long {
        val now = System.currentTimeMillis()
        val trimmedName = customerName.trim()
        val trimmedPhone = customerPhone.trim()

        val resolvedCustomerId = when {
            customerIdHint != null -> {
                val existing = dao.getCustomerById(customerIdHint)
                if (existing != null) {
                    if (existing.name != trimmedName || (trimmedPhone.isNotEmpty() && existing.phone != trimmedPhone)) {
                        dao.updateCustomer(
                            existing.copy(
                                name = trimmedName,
                                phone = trimmedPhone.ifEmpty { existing.phone },
                                updatedAt = now,
                            )
                        )
                    } else {
                        dao.touchCustomer(existing.id, now)
                    }
                    existing.id
                } else {
                    getOrCreateCustomerByName(trimmedName, trimmedPhone, now)
                }
            }
            else -> getOrCreateCustomerByName(trimmedName, trimmedPhone, now)
        }

        val cleanSubject = subject.trim().ifEmpty {
            if (type == TransactionType.CREDIT) "دفعة / له" else "عملية / عليه"
        }

        val entity = TransactionEntity(
            id = editingTransactionId ?: 0L,
            customerId = resolvedCustomerId,
            subject = cleanSubject,
            amount = amount,
            type = type.code,
            paymentMethod = paymentMethod.code,
            notes = notes.trim(),
            isVoiceEntry = isVoiceEntry,
            rawTranscript = rawTranscript.trim(),
            currencyCode = currencyCode.uppercase().trim().ifEmpty { "YER" },
            exchangeRateToBase = exchangeRateToBase.takeIf { it > 0.0 && it.isFinite() } ?: 1.0,
            amountInBaseCurrency = amount * (exchangeRateToBase.takeIf { it > 0.0 && it.isFinite() } ?: 1.0),
            timestamp = timestamp,
        )

        if (editingTransactionId != null && editingTransactionId > 0L) {
            dao.updateTransaction(entity)
        } else {
            dao.insertTransaction(entity)
        }
        dao.touchCustomer(resolvedCustomerId, now)
        return resolvedCustomerId
    }

    private suspend fun getOrCreateCustomerByName(name: String, phone: String, now: Long): Long {
        val existing = dao.findCustomerByExactName(name)
        return if (existing != null) {
            if (phone.isNotEmpty() && existing.phone.isEmpty()) {
                dao.updateCustomer(existing.copy(phone = phone, updatedAt = now))
            } else {
                dao.touchCustomer(existing.id, now)
            }
            existing.id
        } else {
            dao.insertCustomer(
                CustomerEntity(
                    name = name,
                    phone = phone,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
    }

    suspend fun restoreTransaction(tx: TransactionEntity) {
        dao.insertTransaction(tx.copy(id = 0))
        dao.touchCustomer(tx.customerId, System.currentTimeMillis())
    }

    suspend fun createCustomer(name: String, phone: String, notes: String): Long {
        val now = System.currentTimeMillis()
        val existing = dao.findCustomerByExactName(name.trim())
        if (existing != null) return existing.id
        return dao.insertCustomer(
            CustomerEntity(
                name = name.trim(),
                phone = phone.trim(),
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateCustomer(customer: CustomerEntity) {
        dao.updateCustomer(customer.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCustomer(customer: CustomerEntity) {
        dao.deleteCustomer(customer)
    }

    suspend fun deleteTransaction(transaction: TransactionEntity) {
        dao.deleteTransaction(transaction)
    }

    suspend fun getCustomerOnce(customerId: Long): CustomerEntity? =
        dao.getCustomerById(customerId)

    suspend fun getAllCustomersOnce(): List<CustomerEntity> =
        dao.getAllCustomersOnce()

    suspend fun getTransactionsForCustomerOnce(customerId: Long): List<TransactionEntity> =
        dao.getTransactionsForCustomerOnce(customerId)

    suspend fun getAllTransactionsOnce(): List<TransactionEntity> =
        dao.getAllTransactionsOnce()

    suspend fun recordExport(
        file: File,
        format: ExportFormat,
        scopeLabel: String,
    ): ExportHistoryEntity {
        val entry = ExportHistoryEntity(
            fileName = file.name,
            format = format.code,
            scopeLabel = scopeLabel,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
            createdAt = System.currentTimeMillis(),
        )
        val id = dao.insertExportHistory(entry)
        return entry.copy(id = id)
    }

    suspend fun deleteExportEntry(entry: ExportHistoryEntity) {
        runCatching { File(entry.filePath).delete() }
        dao.deleteExportHistory(entry)
    }
}
