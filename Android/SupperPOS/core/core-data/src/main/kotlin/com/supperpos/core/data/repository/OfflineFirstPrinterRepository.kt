package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.PrinterDao
import com.supperpos.core.database.entity.PrinterEntity
import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.PrinterTransportType
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface PrinterRepository {
    fun observePrinters(branchId: String): Flow<List<PrinterConfig>>
    suspend fun getDefaultReceiptPrinter(branchId: String): PrinterConfig?
    suspend fun getKitchenPrinter(branchId: String): PrinterConfig?
    suspend fun savePrinter(printer: PrinterConfig)
    suspend fun setDefaultReceiptPrinter(branchId: String, printerId: String)
    suspend fun deletePrinter(printerId: String)
}

class OfflineFirstPrinterRepository @Inject constructor(
    private val printerDao: PrinterDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : PrinterRepository {

    override fun observePrinters(branchId: String): Flow<List<PrinterConfig>> =
        printerDao.observePrinters(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getDefaultReceiptPrinter(branchId: String): PrinterConfig? =
        printerDao.getDefaultReceiptPrinter(branchId)?.toDomain()

    override suspend fun getKitchenPrinter(branchId: String): PrinterConfig? =
        printerDao.getKitchenPrinter(branchId)?.toDomain()
            ?: printerDao.getDefaultReceiptPrinter(branchId)?.toDomain()

    override suspend fun savePrinter(printer: PrinterConfig) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val entity = printer.copy(updatedAt = now).toEntity()
            printerDao.upsertPrinter(entity)
            if (printer.isDefaultReceipt) {
                printerDao.clearDefaultReceiptExcept(printer.branchId, printer.id)
            }
        }
    }

    override suspend fun setDefaultReceiptPrinter(branchId: String, printerId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val target = printerDao.getPrinter(printerId) ?: return@runInTransaction
            printerDao.clearDefaultReceiptExcept(branchId, printerId)
            printerDao.upsertPrinter(target.copy(isDefaultReceipt = true, updatedAt = now))
        }
    }

    override suspend fun deletePrinter(printerId: String) {
        printerDao.deletePrinter(printerId)
    }

    private fun PrinterEntity.toDomain(): PrinterConfig = PrinterConfig(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        transportType = runCatching { PrinterTransportType.valueOf(transportType) }
            .getOrDefault(PrinterTransportType.BLUETOOTH),
        address = address,
        paperWidthMm = paperWidthMm,
        printAsImage = printAsImage,
        isDefaultReceipt = isDefaultReceipt,
        isKitchenPrinter = isKitchenPrinter,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun PrinterConfig.toEntity(): PrinterEntity = PrinterEntity(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        transportType = transportType.name,
        address = address,
        paperWidthMm = paperWidthMm,
        printAsImage = printAsImage,
        isDefaultReceipt = isDefaultReceipt,
        isKitchenPrinter = isKitchenPrinter,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
