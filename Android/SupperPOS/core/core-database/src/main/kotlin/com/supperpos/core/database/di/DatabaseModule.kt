package com.supperpos.core.database.di

import android.content.Context
import androidx.room.Room
import com.supperpos.core.database.DatabasePassphraseProvider
import com.supperpos.core.database.SupperPosDatabase
import com.supperpos.core.database.SupperPosDatabaseMigrations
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePassphraseProvider(@ApplicationContext context: Context): DatabasePassphraseProvider =
        DatabasePassphraseProvider(context)

    @Provides
    @Singleton
    fun provideSupperPosDatabase(
        @ApplicationContext context: Context,
        passphraseProvider: DatabasePassphraseProvider
    ): SupperPosDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = passphraseProvider.getOrCreatePassphrase()
        val factory = SupportOpenHelperFactory(passphrase)
        return Room.databaseBuilder(
            context,
            SupperPosDatabase::class.java,
            SupperPosDatabase.DATABASE_NAME
        )
            .addMigrations(*SupperPosDatabaseMigrations.ALL_MIGRATIONS)
            .openHelperFactory(factory)
            .build()
    }

    @Provides
    fun provideOrganizationDao(db: SupperPosDatabase): OrganizationDao = db.organizationDao()

    @Provides
    fun provideCatalogMetadataDao(db: SupperPosDatabase): CatalogMetadataDao = db.catalogMetadataDao()

    @Provides
    fun provideProductDao(db: SupperPosDatabase): ProductDao = db.productDao()

    @Provides
    fun provideStockLedgerDao(db: SupperPosDatabase): StockLedgerDao = db.stockLedgerDao()

    @Provides
    fun provideInventoryOpsDao(db: SupperPosDatabase): InventoryOpsDao = db.inventoryOpsDao()

    @Provides
    fun provideOutboxDao(db: SupperPosDatabase): OutboxDao = db.outboxDao()

    @Provides
    fun provideAuditLogDao(db: SupperPosDatabase): AuditLogDao = db.auditLogDao()

    @Provides
    fun provideSyncConflictDao(db: SupperPosDatabase): SyncConflictDao = db.syncConflictDao()

    @Provides
    fun provideCustomerDao(db: SupperPosDatabase): CustomerDao = db.customerDao()

    @Provides
    fun provideShiftDao(db: SupperPosDatabase): ShiftDao = db.shiftDao()

    @Provides
    fun provideSalesDao(db: SupperPosDatabase): SalesDao = db.salesDao()

    @Provides
    fun provideReportsSalesDao(db: SupperPosDatabase): ReportsSalesDao = db.reportsSalesDao()

    @Provides
    fun provideHeldCartDao(db: SupperPosDatabase): HeldCartDao = db.heldCartDao()

    @Provides
    fun providePrinterDao(db: SupperPosDatabase): PrinterDao = db.printerDao()

    @Provides
    fun providePurchaseAndSupplierDao(db: SupperPosDatabase): PurchaseAndSupplierDao = db.purchaseAndSupplierDao()

    @Provides
    fun provideExpenseDao(db: SupperPosDatabase): ExpenseDao = db.expenseDao()

    @Provides
    fun provideRestaurantDao(db: SupperPosDatabase): RestaurantDao = db.restaurantDao()
}
