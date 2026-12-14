package com.supperpos.core.data.sales

import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.entity.InvoiceSequenceEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class GenerateInvoiceNumberUseCase @Inject constructor(
    private val salesDao: SalesDao,
    private val transactionRunner: TransactionRunner
) {

    suspend operator fun invoke(
        branchId: String,
        branchCode: String,
        deviceCode: String,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = transactionRunner.runInTransaction {
        nextInActiveTransaction(branchId, branchCode, deviceCode, nowMillis, zoneId)
    }

    suspend fun nextInActiveTransaction(
        branchId: String,
        branchCode: String,
        deviceCode: String,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val cleanBranchCode = branchCode.trim().uppercase().ifEmpty { "BR1" }
        val cleanDeviceCode = deviceCode.trim().uppercase().ifEmpty { "D01" }
        val dateKey = Instant.ofEpochMilli(nowMillis)
            .atZone(zoneId)
            .toLocalDate()
            .format(DATE_FORMATTER)

        val compositeKey = "${branchId}_${cleanDeviceCode}_$dateKey"
        val current = salesDao.getInvoiceSequence(compositeKey)
        val nextSeq = (current?.lastSequence ?: 0) + 1
        salesDao.upsertInvoiceSequence(
            InvoiceSequenceEntity(
                compositeKey = compositeKey,
                branchId = branchId,
                deviceCode = cleanDeviceCode,
                dateKey = dateKey,
                lastSequence = nextSeq
            )
        )
        val seqStr = nextSeq.toString().padStart(SEQUENCE_PAD_WIDTH, '0')
        return "$cleanBranchCode-$cleanDeviceCode-$dateKey-$seqStr"
    }

    companion object {
        private const val SEQUENCE_PAD_WIDTH = 4
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyMMdd")
    }
}
