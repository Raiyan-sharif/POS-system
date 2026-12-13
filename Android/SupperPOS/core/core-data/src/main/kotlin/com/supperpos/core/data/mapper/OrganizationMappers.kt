package com.supperpos.core.data.mapper

import com.supperpos.core.database.entity.AuditLogEntity
import com.supperpos.core.database.entity.BranchEntity
import com.supperpos.core.database.entity.BusinessEntity
import com.supperpos.core.database.entity.DeviceEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.RoleEntity
import com.supperpos.core.database.entity.UserEntity
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Business
import com.supperpos.core.model.Device
import com.supperpos.core.model.OutboxItem
import com.supperpos.core.model.Role
import com.supperpos.core.model.StaffUser

fun BusinessEntity.toDomain(): Business = Business(
    id = id,
    name = name,
    ownerName = ownerName,
    phone = phone,
    email = email,
    businessType = businessType,
    currencySymbol = currencySymbol,
    currencyCode = currencyCode,
    taxMode = taxMode,
    costingMethod = costingMethod,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun Business.toEntity(deviceId: String, userId: String, version: Long = 1L): BusinessEntity = BusinessEntity(
    id = id,
    name = name,
    ownerName = ownerName,
    phone = phone,
    email = email,
    businessType = businessType,
    currencySymbol = currencySymbol,
    currencyCode = currencyCode,
    taxMode = taxMode,
    costingMethod = costingMethod,
    createdAt = createdAt,
    updatedAt = updatedAt,
    version = version,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun BranchEntity.toDomain(): Branch = Branch(
    id = id,
    businessId = businessId,
    name = name,
    code = code,
    address = address,
    phone = phone,
    receiptHeader = receiptHeader,
    receiptFooter = receiptFooter,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun Branch.toEntity(deviceId: String, userId: String, version: Long = 1L): BranchEntity = BranchEntity(
    id = id,
    businessId = businessId,
    name = name,
    code = code,
    address = address,
    phone = phone,
    receiptHeader = receiptHeader,
    receiptFooter = receiptFooter,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    version = version,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun DeviceEntity.toDomain(): Device = Device(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    deviceCode = deviceCode,
    registeredAt = registeredAt,
    lastSeenAt = lastSeenAt,
    isActive = isActive,
    syncStatus = syncStatus
)

fun Device.toEntity(userId: String, nowMillis: Long): DeviceEntity = DeviceEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    deviceCode = deviceCode,
    registeredAt = registeredAt,
    lastSeenAt = lastSeenAt,
    isActive = isActive,
    createdAt = registeredAt,
    updatedAt = nowMillis,
    syncStatus = syncStatus,
    deviceId = id,
    createdBy = userId,
    updatedBy = userId
)

fun RoleEntity.toDomain(): Role = Role(
    id = id,
    businessId = businessId,
    name = name,
    baseRole = baseRole,
    permissions = permissions,
    maxDiscountPercent = maxDiscountPercent,
    isSystem = isSystem,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun Role.toEntity(branchId: String, deviceId: String, userId: String): RoleEntity = RoleEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    baseRole = baseRole,
    permissions = permissions,
    maxDiscountPercent = maxDiscountPercent,
    isSystem = isSystem,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun UserEntity.toDomain(): StaffUser = StaffUser(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    phone = phone,
    roleId = roleId,
    roleType = roleType,
    pinHash = pinHash,
    pinSalt = pinSalt,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun StaffUser.toEntity(deviceId: String, actorUserId: String): UserEntity = UserEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    phone = phone,
    roleId = roleId,
    roleType = roleType,
    pinHash = pinHash,
    pinSalt = pinSalt,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = actorUserId,
    updatedBy = actorUserId
)

fun OutboxEntity.toDomain(): OutboxItem = OutboxItem(
    id = id,
    entityType = entityType,
    entityId = entityId,
    operation = operation,
    payloadJson = payloadJson,
    attempts = attempts,
    lastError = lastError,
    createdAt = createdAt
)

fun AuditLogEntity.toDomain(): AuditLog = AuditLog(
    id = id,
    businessId = businessId,
    branchId = branchId,
    userId = userId,
    deviceId = deviceId,
    action = action,
    entityType = entityType,
    entityId = entityId,
    beforeJson = beforeJson,
    afterJson = afterJson,
    approvedByUserId = approvedByUserId,
    createdAt = createdAt
)

fun AuditLog.toEntity(): AuditLogEntity = AuditLogEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    userId = userId,
    deviceId = deviceId,
    action = action,
    entityType = entityType,
    entityId = entityId,
    beforeJson = beforeJson,
    afterJson = afterJson,
    approvedByUserId = approvedByUserId,
    createdAt = createdAt
)
