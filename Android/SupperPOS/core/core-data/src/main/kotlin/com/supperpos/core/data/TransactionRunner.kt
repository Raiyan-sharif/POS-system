package com.supperpos.core.data

import androidx.room.withTransaction
import com.supperpos.core.database.SupperPosDatabase
import javax.inject.Inject

interface TransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

class RoomTransactionRunner @Inject constructor(private val database: SupperPosDatabase) : TransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T = database.withTransaction { block() }
}
