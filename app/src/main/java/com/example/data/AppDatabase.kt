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
    ],
    version = 2,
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

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "voice_ledger_local.db",
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
