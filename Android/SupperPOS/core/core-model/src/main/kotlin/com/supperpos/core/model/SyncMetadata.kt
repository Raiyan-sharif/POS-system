package com.supperpos.core.model

data class SyncMetadata(
    val id: String,
    val businessId: String,
    val branchId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val serverUpdatedAt: Long? = null,
    val version: Long = 1L,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val deviceId: String = "",
    val createdBy: String = "",
    val updatedBy: String = ""
)

data class OutboxItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val operation: OutboxOperation,
    val payloadJson: String,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long
)

data class SyncConflictRecord(
    val id: String,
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

data class AuditLog(
    val id: String,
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
