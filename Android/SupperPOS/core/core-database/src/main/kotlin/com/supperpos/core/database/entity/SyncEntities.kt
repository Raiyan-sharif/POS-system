package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.OutboxOperation

@Entity(
    tableName = "outbox",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["entityType"])
    ]
)
data class OutboxEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val operation: OutboxOperation,
    val payloadJson: String,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long
)

@Entity(
    tableName = "sync_conflicts",
    indices = [
        Index(value = ["resolved"]),
        Index(value = ["createdAt"])
    ]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val localPayloadJson: String,
    val serverPayloadJson: String,
    val localUpdatedAt: Long,
    val serverUpdatedAt: Long,
    val resolved: Boolean = false,
    val resolutionNote: String? = null,
    val createdAt: Long
)

@Entity(tableName = "sync_cursors")
data class SyncCursorEntity(@PrimaryKey val collectionName: String, val lastServerUpdatedAt: Long, val updatedAt: Long)

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["userId"]),
        Index(value = ["createdAt"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val userId: String,
    val deviceId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val beforeJson: String? = null,
    val afterJson: String? = null,
    val approvedByUserId: String? = null,
    val createdAt: Long
)
