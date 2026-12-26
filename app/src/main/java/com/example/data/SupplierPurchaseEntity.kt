package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "supplier_purchases",
    foreignKeys = [ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplierId"],
        onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index("supplierId"), Index("purchaseDate")],
)
data class SupplierPurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val itemName: String,
    val quantity: Double,
    val unitPrice: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val currencyCode: String = "YER",
    val purchaseDate: Long = System.currentTimeMillis(),
    val notes: String = "",
) {
    val remainingAmount: Double get() = (totalAmount - paidAmount).coerceAtLeast(0.0)
}
