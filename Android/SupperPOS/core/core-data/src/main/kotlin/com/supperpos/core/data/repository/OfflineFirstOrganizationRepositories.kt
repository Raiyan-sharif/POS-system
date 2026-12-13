package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.AuditLogDao
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OrganizationDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Business
import com.supperpos.core.model.Device
import com.supperpos.core.model.OutboxItem
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Role
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.StoreSetting
import com.supperpos.core.model.SyncStatus
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OfflineFirstBusinessRepository @Inject constructor(
    private val organizationDao: OrganizationDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : BusinessRepository {

    override fun observePrimaryBusiness(): Flow<Business?> =
        organizationDao.observePrimaryBusiness().map { it?.toDomain() }

    override fun observeBranches(businessId: String): Flow<List<Branch>> =
        organizationDao.observeBranches(businessId).map { list -> list.map { it.toDomain() } }

    override suspend fun getBranch(branchId: String): Branch? = organizationDao.getBranch(branchId)?.toDomain()

    override suspend fun saveBusiness(business: Business, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = organizationDao.getBusiness(business.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val version = (existing?.version ?: 0L) + 1L
            val entity = business.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(deviceId = deviceId, userId = userId, version = version)
            organizationDao.upsertBusiness(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "businesses",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "businessType" to entity.businessType.name)
                )
            )
        }
    }

    override suspend fun saveBranch(branch: Branch, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = organizationDao.getBranch(branch.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val version = (existing?.version ?: 0L) + 1L
            val entity = branch.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(deviceId = deviceId, userId = userId, version = version)
            organizationDao.upsertBranch(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "branches",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "code" to entity.code)
                )
            )
        }
    }

    override suspend fun saveDevice(device: Device, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = organizationDao.getDevice(device.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = device.copy(syncStatus = SyncStatus.PENDING).toEntity(userId = userId, nowMillis = now)
            organizationDao.upsertDevice(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "devices",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("deviceCode" to entity.deviceCode, "branchId" to entity.branchId)
                )
            )
        }
    }
}

class OfflineFirstStaffRepository @Inject constructor(
    private val organizationDao: OrganizationDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : StaffRepository {

    override fun observeRoles(businessId: String): Flow<List<Role>> =
        organizationDao.observeRoles(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeUsers(branchId: String): Flow<List<StaffUser>> =
        organizationDao.observeUsers(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getRole(roleId: String): Role? = organizationDao.getRole(roleId)?.toDomain()

    override suspend fun getUser(userId: String): StaffUser? = organizationDao.getUser(userId)?.toDomain()

    override suspend fun getActiveUsers(branchId: String): List<StaffUser> =
        organizationDao.getActiveUsers(branchId).map { it.toDomain() }

    override suspend fun saveRole(role: Role, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = organizationDao.getRole(role.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = role.copy(updatedAt = now).toEntity(branchId, deviceId, userId)
            organizationDao.upsertRole(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "roles",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "baseRole" to entity.baseRole.name)
                )
            )
        }
    }

    override suspend fun saveUser(staffUser: StaffUser, deviceId: String, actorUserId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = organizationDao.getUser(staffUser.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = staffUser.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(deviceId, actorUserId)
            organizationDao.upsertUser(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "users",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "roleId" to entity.roleId)
                )
            )
        }
    }
}

class OfflineFirstSettingRepository @Inject constructor(
    private val catalogMetadataDao: CatalogMetadataDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : SettingRepository {

    override fun observeSettings(branchId: String): Flow<List<StoreSetting>> =
        catalogMetadataDao.observeSettings(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getSetting(branchId: String, key: String): StoreSetting? =
        catalogMetadataDao.getSetting(branchId, key)?.toDomain()

    override suspend fun saveSetting(setting: StoreSetting, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getSetting(setting.branchId, setting.key)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = setting.copy(updatedAt = now, syncStatus = SyncStatus.PENDING).toEntity(deviceId, userId)
            catalogMetadataDao.upsertSetting(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "settings",
                    entityId = entity.compositeKey,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("key" to entity.key, "value" to entity.value)
                )
            )
        }
    }
}

class OfflineFirstOutboxRepository @Inject constructor(private val outboxDao: OutboxDao) : OutboxRepository {
    override fun observePendingCount(): Flow<Int> = outboxDao.observePendingCount()

    override suspend fun getPendingBatch(limit: Int): List<OutboxItem> =
        outboxDao.getPendingBatch(limit).map { it.toDomain() }
}

class OfflineFirstAuditLogRepository @Inject constructor(private val auditLogDao: AuditLogDao) : AuditLogRepository {
    override fun observeByBranch(branchId: String, limit: Int): Flow<List<AuditLog>> =
        auditLogDao.observeByBranch(branchId, limit).map { list -> list.map { it.toDomain() } }

    override suspend fun record(log: AuditLog) {
        auditLogDao.insert(log.toEntity())
    }
}
