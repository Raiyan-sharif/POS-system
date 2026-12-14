package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.PrinterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PrinterDao {

    @Upsert
    suspend fun upsertPrinter(printer: PrinterEntity)

    @Query("SELECT * FROM printers WHERE branchId = :branchId ORDER BY isDefaultReceipt DESC, name ASC")
    fun observePrinters(branchId: String): Flow<List<PrinterEntity>>

    @Query("SELECT * FROM printers WHERE branchId = :branchId AND isDefaultReceipt = 1 LIMIT 1")
    suspend fun getDefaultReceiptPrinter(branchId: String): PrinterEntity?

    @Query("SELECT * FROM printers WHERE branchId = :branchId AND isKitchenPrinter = 1 LIMIT 1")
    suspend fun getKitchenPrinter(branchId: String): PrinterEntity?

    @Query("SELECT * FROM printers WHERE id = :id LIMIT 1")
    suspend fun getPrinter(id: String): PrinterEntity?

    @Query("UPDATE printers SET isDefaultReceipt = 0 WHERE branchId = :branchId AND id != :exceptPrinterId")
    suspend fun clearDefaultReceiptExcept(branchId: String, exceptPrinterId: String)

    @Query("DELETE FROM printers WHERE id = :id")
    suspend fun deletePrinter(id: String)
}
