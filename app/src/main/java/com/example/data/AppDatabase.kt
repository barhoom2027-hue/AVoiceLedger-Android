package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CustomerEntity::class,
        TransactionEntity::class,
        ExportHistoryEntity::class,
        CurrencyRateEntity::class,
        AccountEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'YER'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN exchangeRateToBase REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN amountInBaseCurrency REAL NOT NULL DEFAULT 0.0")
                db.execSQL("UPDATE transactions SET amountInBaseCurrency = amount")
                db.execSQL("CREATE TABLE IF NOT EXISTS currency_rates (fromCurrency TEXT NOT NULL, toCurrency TEXT NOT NULL, rate REAL NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(fromCurrency, toCurrency))")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE currency_rates ADD COLUMN source TEXT NOT NULL DEFAULT 'USER'")
                db.execSQL("CREATE TABLE IF NOT EXISTS accounts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, code TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, normalBalance TEXT NOT NULL, currencyCode TEXT NOT NULL DEFAULT 'YER', isSystem INTEGER NOT NULL DEFAULT 0, isActive INTEGER NOT NULL DEFAULT 1)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_accounts_code ON accounts(code)")
                db.execSQL("CREATE TABLE IF NOT EXISTS journal_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entryNumber TEXT NOT NULL, transactionId INTEGER, description TEXT NOT NULL, entryDate INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'POSTED', reversesEntryId INTEGER, createdAt INTEGER NOT NULL, FOREIGN KEY(transactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_journal_entries_transactionId ON journal_entries(transactionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_entryDate ON journal_entries(entryDate)")
                db.execSQL("CREATE TABLE IF NOT EXISTS journal_lines (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalEntryId INTEGER NOT NULL, accountId INTEGER NOT NULL, customerId INTEGER, debitBase REAL NOT NULL DEFAULT 0.0, creditBase REAL NOT NULL DEFAULT 0.0, currencyCode TEXT NOT NULL DEFAULT 'YER', originalAmount REAL NOT NULL DEFAULT 0.0, exchangeRateToBase REAL NOT NULL DEFAULT 1.0, memo TEXT NOT NULL DEFAULT '', FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(customerId) REFERENCES customers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_journalEntryId ON journal_lines(journalEntryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_accountId ON journal_lines(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_customerId ON journal_lines(customerId)")
                db.execSQL("INSERT OR IGNORE INTO accounts(code,name,category,normalBalance,currencyCode,isSystem,isActive) VALUES ('1100','الصندوق','ASSET','DEBIT','YER',1,1),('1200','العملاء - الذمم المدينة','ASSET','DEBIT','YER',1,1),('2100','التزامات العملاء','LIABILITY','CREDIT','YER',1,1),('4100','إيرادات المبيعات والخدمات','REVENUE','CREDIT','YER',1,1),('5100','مصروفات تشغيلية','EXPENSE','DEBIT','YER',1,1)")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS suppliers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '', address TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_suppliers_name ON suppliers(name)")
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS supplier_purchases (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, supplierId INTEGER NOT NULL, itemName TEXT NOT NULL, quantity REAL NOT NULL, unitPrice REAL NOT NULL, totalAmount REAL NOT NULL, paidAmount REAL NOT NULL, currencyCode TEXT NOT NULL DEFAULT 'YER', purchaseDate INTEGER NOT NULL, notes TEXT NOT NULL DEFAULT '', FOREIGN KEY(supplierId) REFERENCES suppliers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_purchases_supplierId ON supplier_purchases(supplierId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_purchases_purchaseDate ON supplier_purchases(purchaseDate)")
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS supplier_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, supplierPurchaseId INTEGER NOT NULL, supplierId INTEGER NOT NULL, amount REAL NOT NULL, currencyCode TEXT NOT NULL DEFAULT 'YER', paymentDate INTEGER NOT NULL, notes TEXT NOT NULL DEFAULT '', FOREIGN KEY(supplierPurchaseId) REFERENCES supplier_purchases(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(supplierId) REFERENCES suppliers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_payments_supplierPurchaseId ON supplier_payments(supplierPurchaseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_payments_supplierId ON supplier_payments(supplierId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_payments_paymentDate ON supplier_payments(paymentDate)")
                db.execSQL("INSERT INTO supplier_payments(supplierPurchaseId,supplierId,amount,currencyCode,paymentDate,notes) SELECT id,supplierId,paidAmount,currencyCode,purchaseDate,'دفعة مسجلة عند إنشاء الفاتورة' FROM supplier_purchases WHERE paidAmount > 0")
            }
        }

        private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS supplier_payments")
                db.execSQL("DROP TABLE IF EXISTS supplier_purchases")
                db.execSQL("DROP TABLE IF EXISTS suppliers")
            }
        }

        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "voice_ledger_local.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { INSTANCE = it }
            }
    }
}
