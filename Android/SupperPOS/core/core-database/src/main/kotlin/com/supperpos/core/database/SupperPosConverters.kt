package com.supperpos.core.database

import androidx.room.TypeConverter
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Permission
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.UserRole
import java.math.BigDecimal

class SupperPosConverters {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? = value?.let { BigDecimal(it) }

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)

    @TypeConverter
    fun fromUserRole(value: UserRole): String = value.name

    @TypeConverter
    fun toUserRole(value: String): UserRole = UserRole.valueOf(value)

    @TypeConverter
    fun fromBusinessType(value: BusinessType): String = value.name

    @TypeConverter
    fun toBusinessType(value: String): BusinessType = BusinessType.valueOf(value)

    @TypeConverter
    fun fromPaymentMethod(value: PaymentMethod): String = value.name

    @TypeConverter
    fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter
    fun fromOutboxOperation(value: OutboxOperation): String = value.name

    @TypeConverter
    fun toOutboxOperation(value: String): OutboxOperation = OutboxOperation.valueOf(value)
}

class SupperPosCatalogConverters {
    @TypeConverter
    fun fromTaxMode(value: TaxMode): String = value.name

    @TypeConverter
    fun toTaxMode(value: String): TaxMode = TaxMode.valueOf(value)

    @TypeConverter
    fun fromCostingMethod(value: CostingMethod): String = value.name

    @TypeConverter
    fun toCostingMethod(value: String): CostingMethod = CostingMethod.valueOf(value)

    @TypeConverter
    fun fromStockMovementType(value: StockMovementType): String = value.name

    @TypeConverter
    fun toStockMovementType(value: String): StockMovementType = StockMovementType.valueOf(value)

    @TypeConverter
    fun fromDiscountType(value: DiscountType): String = value.name

    @TypeConverter
    fun toDiscountType(value: String): DiscountType = DiscountType.valueOf(value)

    @TypeConverter
    fun fromPermissions(value: Set<Permission>): String = value.joinToString(",") { it.name }

    @TypeConverter
    fun toPermissions(value: String): Set<Permission> {
        if (value.isBlank()) return emptySet()
        return value.split(",")
            .mapNotNull { token -> runCatching { Permission.valueOf(token.trim()) }.getOrNull() }
            .toSet()
    }
}
