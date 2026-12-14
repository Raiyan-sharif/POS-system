package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.CashMovementEntity
import com.supperpos.core.database.entity.ShiftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftDao {

    @Upsert
    suspend fun upsertShift(shift: ShiftEntity)

    @Query(
        """
        SELECT * FROM shifts
        WHERE branchId = :branchId AND isClosed = 0 AND isDeleted = 0
        ORDER BY openedAt DESC
        LIMIT 1
        """
    )
    fun observeActiveShift(branchId: String): Flow<ShiftEntity?>

    @Query("SELECT * FROM shifts WHERE branchId = :branchId AND isDeleted = 0 ORDER BY openedAt DESC LIMIT :limit")
    fun observeShifts(branchId: String, limit: Int = 50): Flow<List<ShiftEntity>>

    @Query("SELECT * FROM shifts WHERE id = :shiftId AND isDeleted = 0")
    suspend fun getShift(shiftId: String): ShiftEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCashMovement(movement: CashMovementEntity)

    @Query(
        """
        SELECT * FROM cash_movements
        WHERE shiftId = :shiftId AND isDeleted = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeCashMovements(shiftId: String): Flow<List<CashMovementEntity>>

    @Query(
        """
        SELECT * FROM cash_movements
        WHERE shiftId = :shiftId AND isDeleted = 0
        ORDER BY createdAt ASC
        """
    )
    suspend fun getCashMovementsForShift(shiftId: String): List<CashMovementEntity>

    @Query(
        """
        SELECT * FROM shifts
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND openedAt BETWEEN :startMillis AND :endMillis
        ORDER BY openedAt DESC
        """
    )
    suspend fun getShiftsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<ShiftEntity>

    @Query(
        """
        SELECT * FROM cash_movements
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getCashMovementsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<CashMovementEntity>
}
