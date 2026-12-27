package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM suppliers ORDER BY updatedAt DESC, name ASC")
    fun observeAllSuppliers(): Flow<List<SupplierEntity>>
    @Query("SELECT * FROM suppliers WHERE id = :supplierId LIMIT 1")
    suspend fun getSupplierById(supplierId: Long): SupplierEntity?
    @Query("SELECT * FROM suppliers WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findSupplierByExactName(name: String): SupplierEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplier(supplier: SupplierEntity): Long
    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)
    @Delete
    suspend fun deleteSupplier(supplier: SupplierEntity)

    @Query("SELECT * FROM supplier_purchases ORDER BY purchaseDate DESC, id DESC")
    fun observeAllSupplierPurchases(): Flow<List<SupplierPurchaseEntity>>
    @Query("SELECT * FROM supplier_purchases WHERE supplierId = :supplierId ORDER BY purchaseDate DESC, id DESC")
    fun observeSupplierPurchases(supplierId: Long): Flow<List<SupplierPurchaseEntity>>
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplierPurchase(purchase: SupplierPurchaseEntity): Long
    @Update
    suspend fun updateSupplierPurchase(purchase: SupplierPurchaseEntity)
    @Delete
    suspend fun deleteSupplierPurchase(purchase: SupplierPurchaseEntity)
    @Query("SELECT * FROM supplier_purchases WHERE id = :purchaseId LIMIT 1")
    suspend fun getSupplierPurchaseById(purchaseId: Long): SupplierPurchaseEntity?
    @Query("SELECT * FROM supplier_payments ORDER BY paymentDate DESC, id DESC")
    fun observeSupplierPayments(): Flow<List<SupplierPaymentEntity>>
    @Query("SELECT COALESCE(SUM(amount),0) FROM supplier_payments WHERE supplierPurchaseId = :purchaseId")
    suspend fun getPaymentsTotal(purchaseId: Long): Double
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplierPayment(payment: SupplierPaymentEntity): Long
    @Query("UPDATE supplier_purchases SET paidAmount = paidAmount + :amount WHERE id = :purchaseId")
    suspend fun addPaidAmount(purchaseId: Long, amount: Double)

    @Query("SELECT COUNT(*) FROM supplier_purchases WHERE supplierId = :supplierId")
    suspend fun countSupplierPurchases(supplierId: Long): Int

    @Query("SELECT * FROM customers ORDER BY updatedAt DESC")
    fun observeAllCustomers(): Flow<List<CustomerEntity>>
    @Query("SELECT * FROM customers WHERE id = :customerId LIMIT 1")
    fun observeCustomerById(customerId: Long): Flow<CustomerEntity?>
    @Query("SELECT * FROM customers WHERE id = :customerId LIMIT 1")
    suspend fun getCustomerById(customerId: Long): CustomerEntity?
    @Query("SELECT * FROM customers WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findCustomerByExactName(name: String): CustomerEntity?
    @Query("SELECT * FROM customers ORDER BY name ASC")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomer(customer: CustomerEntity): Long
    @Update suspend fun updateCustomer(customer: CustomerEntity)
    @Delete suspend fun deleteCustomer(customer: CustomerEntity)
    @Query("UPDATE customers SET updatedAt = :timestamp WHERE id = :customerId")
    suspend fun touchCustomer(customerId: Long, timestamp: Long)

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions WHERE customerId = :customerId ORDER BY timestamp DESC, id DESC")
    fun observeTransactionsForCustomer(customerId: Long): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions WHERE customerId = :customerId ORDER BY timestamp ASC, id ASC")
    suspend fun getTransactionsForCustomerOnce(customerId: Long): List<TransactionEntity>
    @Query("SELECT * FROM transactions ORDER BY timestamp ASC, id ASC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long
    @Update suspend fun updateTransaction(transaction: TransactionEntity)
    @Delete suspend fun deleteTransaction(transaction: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :transactionId")
    suspend fun deleteTransactionById(transactionId: Long)

    @Query("SELECT * FROM export_history ORDER BY createdAt DESC LIMIT 30")
    fun observeExportHistory(): Flow<List<ExportHistoryEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportHistory(entry: ExportHistoryEntity): Long
    @Delete suspend fun deleteExportHistory(entry: ExportHistoryEntity)

    @Query("SELECT * FROM currency_rates ORDER BY fromCurrency, toCurrency")
    fun observeCurrencyRates(): Flow<List<CurrencyRateEntity>>
    @Query("SELECT * FROM currency_rates WHERE fromCurrency = :from AND toCurrency = :to LIMIT 1")
    suspend fun getCurrencyRate(from: String, to: String): CurrencyRateEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCurrencyRate(rate: CurrencyRateEntity)
    @Query("DELETE FROM currency_rates WHERE fromCurrency = :from AND toCurrency = :to")
    suspend fun deleteCurrencyRate(from: String, to: String)

    @Query("SELECT * FROM accounts WHERE isActive = 1 ORDER BY code")
    fun observeAccounts(): Flow<List<AccountEntity>>
    @Query("SELECT * FROM accounts WHERE code = :code LIMIT 1")
    suspend fun getAccountByCode(code: String): AccountEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccount(account: AccountEntity): Long

    @Query("SELECT * FROM journal_entries ORDER BY entryDate DESC, id DESC")
    fun observeJournalEntries(): Flow<List<JournalEntryEntity>>
    @Query("SELECT * FROM journal_entries WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getJournalEntryForTransaction(transactionId: Long): JournalEntryEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalEntry(entry: JournalEntryEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalLines(lines: List<JournalLineEntity>)
    @Query("SELECT COALESCE(SUM(debitBase),0) FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun getJournalDebitTotal(entryId: Long): Double
    @Query("SELECT COALESCE(SUM(creditBase),0) FROM journal_lines WHERE journalEntryId = :entryId")
    suspend fun getJournalCreditTotal(entryId: Long): Double
    @Query("SELECT * FROM journal_lines WHERE journalEntryId = :entryId ORDER BY id")
    suspend fun getJournalLines(entryId: Long): List<JournalLineEntity>
}
