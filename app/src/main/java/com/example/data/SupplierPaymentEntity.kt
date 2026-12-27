package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "supplier_payments",
    foreignKeys = [
        ForeignKey(entity = SupplierPurchaseEntity::class, parentColumns = ["id"], childColumns = ["supplierPurchaseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index(value = ["supplierPurchaseId"]), Index(value = ["supplierId"]), Index(value = ["paymentDate"])],
)
data class SupplierPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierPurchaseId: Long,
    val supplierId: Long,
    val amount: Double,
    @ColumnInfo(defaultValue = "'YER'") val currencyCode: String = "YER",
    val paymentDate: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''") val notes: String = "",
)
