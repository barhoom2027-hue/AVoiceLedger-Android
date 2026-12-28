package com.example.independent

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "independent_parties", indices = [Index("name")])
data class IndependentPartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "independent_entries",
    foreignKeys = [ForeignKey(
        entity = IndependentPartyEntity::class,
        parentColumns = ["id"],
        childColumns = ["partyId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("partyId"), Index("createdAt")]
)
data class IndependentEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long,
    val description: String,
    val amount: Double,
    // DEBIT means the party owes the user; CREDIT means the user owes the party.
    val type: String,
    val currencyCode: String = "YER",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface IndependentLedgerDao {
    @Query("SELECT * FROM independent_parties ORDER BY name COLLATE NOCASE")
    fun observeParties(): Flow<List<IndependentPartyEntity>>

    @Query("SELECT * FROM independent_entries ORDER BY createdAt DESC")
    fun observeEntries(): Flow<List<IndependentEntryEntity>>

    @Insert
    suspend fun insertParty(party: IndependentPartyEntity): Long

    @Insert
    suspend fun insertEntry(entry: IndependentEntryEntity): Long

    @Delete
    suspend fun deleteParty(party: IndependentPartyEntity)

    @Delete
    suspend fun deleteEntry(entry: IndependentEntryEntity)
}

/**
 * A physically separate Room file. It intentionally does not reference any
 * entities, DAO, repository, IDs, or migrations from the primary ledger.
 */
@Database(entities = [IndependentPartyEntity::class, IndependentEntryEntity::class], version = 1, exportSchema = false)
abstract class IndependentLedgerDatabase : RoomDatabase() {
    abstract fun independentDao(): IndependentLedgerDao

    companion object {
        @Volatile private var INSTANCE: IndependentLedgerDatabase? = null

        fun getInstance(context: Context): IndependentLedgerDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IndependentLedgerDatabase::class.java,
                    "voice_ledger_independent.db"
                ).build().also { INSTANCE = it }
            }
    }
}
