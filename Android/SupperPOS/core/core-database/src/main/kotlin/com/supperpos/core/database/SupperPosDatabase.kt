package com.supperpos.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.supperpos.core.database.dao.AuditLogDao
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.HeldCartDao
import com.supperpos.core.database.dao.InventoryOpsDao
import com.supperpos.core.database.dao.OrganizationDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.PrinterDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.ReportsSalesDao
import com.supperpos.core.database.dao.RestaurantDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.ShiftDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.dao.SyncConflictDao
import com.supperpos.core.database.entity.AuditLogEntity
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.BranchEntity
import com.supperpos.core.database.entity.BrandEntity
import com.supperpos.core.database.entity.BusinessEntity
import com.supperpos.core.database.entity.CashMovementEntity
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.CouponEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerGroupEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.DeviceEntity
import com.supperpos.core.database.entity.ExpenseCategoryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.HeldCartEntity
import com.supperpos.core.database.entity.HeldCartItemEntity
import com.supperpos.core.database.entity.InvoiceSequenceEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import com.supperpos.core.database.entity.MenuModifierEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.PriceListEntity
import com.supperpos.core.database.entity.PrinterEntity
import com.supperpos.core.database.entity.ProductBarcodeEntity
import com.supperpos.core.database.entity.PromotionEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.ProductFtsEntity
import com.supperpos.core.database.entity.ProductVariantEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.RestaurantOrderEntity
import com.supperpos.core.database.entity.RestaurantOrderItemEntity
import com.supperpos.core.database.entity.RestaurantTableEntity
import com.supperpos.core.database.entity.RoleEntity
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.SalePaymentEntity
import com.supperpos.core.database.entity.SaleReturnEntity
import com.supperpos.core.database.entity.SaleReturnItemEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.ShiftEntity
import com.supperpos.core.database.entity.StockCountEntity
import com.supperpos.core.database.entity.StockCountItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.StockTransferEntity
import com.supperpos.core.database.entity.StockTransferItemEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.database.entity.SupplierPaymentEntity
import com.supperpos.core.database.entity.SyncConflictEntity
import com.supperpos.core.database.entity.SyncCursorEntity
import com.supperpos.core.database.entity.TaxRateEntity
import com.supperpos.core.database.entity.UnitEntity
import com.supperpos.core.database.entity.UserEntity

@Database(
    entities = [
        BusinessEntity::class,
        BranchEntity::class,
        DeviceEntity::class,
        RoleEntity::class,
        UserEntity::class,
        CategoryEntity::class,
        BrandEntity::class,
        UnitEntity::class,
        TaxRateEntity::class,
        ProductEntity::class,
        ProductFtsEntity::class,
        ProductVariantEntity::class,
        ProductBarcodeEntity::class,
        BatchEntity::class,
        PriceListEntity::class,
        ShiftEntity::class,
        CashMovementEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        SalePaymentEntity::class,
        HeldCartEntity::class,
        HeldCartItemEntity::class,
        SaleReturnEntity::class,
        SaleReturnItemEntity::class,
        InvoiceSequenceEntity::class,
        StockMovementEntity::class,
        StockSummaryEntity::class,
        StockCountEntity::class,
        StockCountItemEntity::class,
        StockTransferEntity::class,
        StockTransferItemEntity::class,
        SupplierEntity::class,
        SupplierLedgerEntryEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        SupplierPaymentEntity::class,
        CustomerGroupEntity::class,
        CustomerEntity::class,
        CustomerLedgerEntryEntity::class,
        LoyaltyTransactionEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        CouponEntity::class,
        PrinterEntity::class,
        SettingEntity::class,
        OutboxEntity::class,
        SyncConflictEntity::class,
        SyncCursorEntity::class,
        AuditLogEntity::class,
        RestaurantTableEntity::class,
        MenuModifierEntity::class,
        RestaurantOrderEntity::class,
        RestaurantOrderItemEntity::class,
        PromotionEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(SupperPosConverters::class, SupperPosCatalogConverters::class)
abstract class SupperPosDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun catalogMetadataDao(): CatalogMetadataDao
    abstract fun productDao(): ProductDao
    abstract fun stockLedgerDao(): StockLedgerDao
    abstract fun inventoryOpsDao(): InventoryOpsDao
    abstract fun outboxDao(): OutboxDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun syncConflictDao(): SyncConflictDao
    abstract fun promotionDao(): com.supperpos.core.database.dao.PromotionDao
    abstract fun customerDao(): CustomerDao
    abstract fun shiftDao(): ShiftDao
    abstract fun salesDao(): SalesDao
    abstract fun reportsSalesDao(): ReportsSalesDao
    abstract fun heldCartDao(): HeldCartDao
    abstract fun printerDao(): PrinterDao
    abstract fun purchaseAndSupplierDao(): PurchaseAndSupplierDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun restaurantDao(): RestaurantDao

    companion object {
        const val DATABASE_NAME = "supperpos.db"
    }
}
