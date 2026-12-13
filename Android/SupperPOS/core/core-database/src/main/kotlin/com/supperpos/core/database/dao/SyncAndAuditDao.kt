package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.supperpos.core.database.entity.AuditLogEntity
import com.supperpos.core.database.entity.SyncConflictEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs WHERE branchId = :branchId ORDER BY createdAt DESC LIMIT :limit")
    fun observeByBranch(branchId: String, limit: Int = 200): Flow<List<AuditLogEntity>>
}

@Dao
interface SyncConflictDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(conflict: SyncConflictEntity)

    @Query("SELECT * FROM sync_conflicts WHERE resolved = 0 ORDER BY createdAt DESC")
    fun observeUnresolved(): Flow<List<SyncConflictEntity>>

    @Query("UPDATE sync_conflicts SET resolved = 1, resolutionNote = :note WHERE id = :id")
    suspend fun markResolved(id: String, note: String)
}
