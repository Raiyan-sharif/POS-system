package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.BranchEntity
import com.supperpos.core.database.entity.BusinessEntity
import com.supperpos.core.database.entity.DeviceEntity
import com.supperpos.core.database.entity.RoleEntity
import com.supperpos.core.database.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OrganizationDao {
    @Upsert
    suspend fun upsertBusiness(business: BusinessEntity)

    @Query("SELECT * FROM businesses WHERE id = :id AND isDeleted = 0")
    suspend fun getBusiness(id: String): BusinessEntity?

    @Query("SELECT * FROM businesses WHERE isDeleted = 0 LIMIT 1")
    fun observePrimaryBusiness(): Flow<BusinessEntity?>

    @Upsert
    suspend fun upsertBranch(branch: BranchEntity)

    @Query("SELECT * FROM branches WHERE businessId = :businessId AND isDeleted = 0 ORDER BY name ASC")
    fun observeBranches(businessId: String): Flow<List<BranchEntity>>

    @Query("SELECT * FROM branches WHERE id = :branchId AND isDeleted = 0")
    suspend fun getBranch(branchId: String): BranchEntity?

    @Upsert
    suspend fun upsertDevice(device: DeviceEntity)

    @Query("SELECT * FROM devices WHERE id = :deviceId AND isDeleted = 0")
    suspend fun getDevice(deviceId: String): DeviceEntity?

    @Upsert
    suspend fun upsertRole(role: RoleEntity)

    @Query("SELECT * FROM roles WHERE businessId = :businessId AND isDeleted = 0 ORDER BY name ASC")
    fun observeRoles(businessId: String): Flow<List<RoleEntity>>

    @Query("SELECT * FROM roles WHERE id = :roleId AND isDeleted = 0")
    suspend fun getRole(roleId: String): RoleEntity?

    @Upsert
    suspend fun upsertUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeUsers(branchId: String): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :userId AND isDeleted = 0")
    suspend fun getUser(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE branchId = :branchId AND isActive = 1 AND isDeleted = 0")
    suspend fun getActiveUsers(branchId: String): List<UserEntity>
}
