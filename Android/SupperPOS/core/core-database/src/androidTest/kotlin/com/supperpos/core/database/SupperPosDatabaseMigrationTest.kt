package com.supperpos.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SupperPosDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SupperPosDatabase::class.java
    )

    @Test
    fun createVersion1SchemaSucceedsAndExportsValidTables() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO businesses (
                    id, name, ownerName, phone, email, businessType, currencySymbol,
                    currencyCode, taxMode, costingMethod, createdAt, updatedAt,
                    version, isDeleted, syncStatus, deviceId, createdBy, updatedBy
                ) VALUES (
                    'biz-1', 'Dhaka Super Shop', 'Kamal', '01711000000', '',
                    'GROCERY', '৳', 'BDT', 'EXCLUSIVE', 'WEIGHTED_AVERAGE',
                    1000, 1000, 1, 0, 'PENDING', 'dev-1', 'usr-1', 'usr-1'
                )
                """.trimIndent()
            )
            db.query("SELECT name FROM businesses WHERE id = 'biz-1'").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("Dhaka Super Shop", cursor.getString(0))
            }
        }
    }

    @Test
    fun migrate1To2PreservesProductsAndSetsDefaultPurchaseUnitConversion() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO products (
                    id, businessId, branchId, nameEn, nameBn, sku, primaryBarcode,
                    costPriceMinor, sellingPriceMinor, wholesalePriceMinor, mrpMinor,
                    trackStock, trackBatchExpiry, lowStockAlertLevel, isActive,
                    createdAt, updatedAt, version, isDeleted, syncStatus,
                    deviceId, createdBy, updatedBy
                ) VALUES (
                    'prod-1', 'biz-1', 'br-1', 'Fresh Milk 1L', '', 'MILK-1L', '8900001',
                    7500, 9000, 8500, 9000,
                    1, 0, 5.0, 1,
                    1000, 1000, 1, 0, 'PENDING',
                    'dev-1', 'usr-1', 'usr-1'
                )
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 2, true, SupperPosDatabaseMigrations.MIGRATION_1_2).use { db ->
            db.query("SELECT purchaseUnitId, purchaseUnitConversion FROM products WHERE id = 'prod-1'").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertTrue(cursor.isNull(0))
                org.junit.Assert.assertEquals(1.0, cursor.getDouble(1), 0.0001)
            }
        }
    }

    @Test
    fun migrate2To3CreatesRestaurantTablesAndOrders() {
        helper.createDatabase(TEST_DB, 2).close()

        helper.runMigrationsAndValidate(
            TEST_DB,
            3,
            true,
            SupperPosDatabaseMigrations.MIGRATION_2_3
        ).use { db ->
            db.execSQL(
                """
                INSERT INTO restaurant_tables (
                    id, businessId, branchId, name, seats, status, activeOrderId,
                    mergedIntoTableId, updatedAt, isDeleted, syncStatus
                ) VALUES (
                    't-1', 'biz-1', 'br-1', 'Table 1', 4, 'AVAILABLE', NULL,
                    NULL, 2000, 0, 'PENDING'
                )
                """.trimIndent()
            )
            db.query("SELECT name, seats FROM restaurant_tables WHERE id = 't-1'").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("Table 1", cursor.getString(0))
                org.junit.Assert.assertEquals(4, cursor.getInt(1))
            }
        }
    }

    @Test
    fun migrate3To4CreatesPromotionsTable() {
        helper.createDatabase(TEST_DB, 3).close()

        helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            SupperPosDatabaseMigrations.MIGRATION_3_4
        ).use { db ->
            db.execSQL(
                """
                INSERT INTO promotions (
                    id, businessId, branchId, name, ruleType, discountPercentBasisPoints,
                    allowStacking, isActive, createdAt, updatedAt
                ) VALUES (
                    'p-1', 'biz-1', 'br-1', '10% Off', 'CATEGORY_PERCENT', 1000,
                    0, 1, 3000, 3000
                )
                """.trimIndent()
            )
            db.query("SELECT name, ruleType FROM promotions WHERE id = 'p-1'").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("10% Off", cursor.getString(0))
                org.junit.Assert.assertEquals("CATEGORY_PERCENT", cursor.getString(1))
            }
        }
    }

    companion object {
        private const val TEST_DB = "supperpos-migration-test.db"
    }
}
