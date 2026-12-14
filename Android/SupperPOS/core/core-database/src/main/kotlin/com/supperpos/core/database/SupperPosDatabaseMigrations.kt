package com.supperpos.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object SupperPosDatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE products ADD COLUMN purchaseUnitId TEXT")
            db.execSQL("ALTER TABLE products ADD COLUMN purchaseUnitConversion REAL NOT NULL DEFAULT 1.0")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            createRestaurantTablesAndModifiers(db)
            createRestaurantOrders(db)
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `promotions` (
                    `id` TEXT NOT NULL,
                    `businessId` TEXT NOT NULL,
                    `branchId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `ruleType` TEXT NOT NULL,
                    `categoryId` TEXT,
                    `productId` TEXT,
                    `customerGroupId` TEXT,
                    `minQty` REAL,
                    `buyQty` INTEGER,
                    `getFreeQty` INTEGER,
                    `discountPercentBasisPoints` INTEGER,
                    `fixedDiscountMinor` INTEGER,
                    `specialPriceMinor` INTEGER,
                    `minCartSpendMinor` INTEGER,
                    `code` TEXT,
                    `startHourOfDay` INTEGER,
                    `endHourOfDay` INTEGER,
                    `expiresAtMillis` INTEGER,
                    `usageLimit` INTEGER,
                    `usedCount` INTEGER NOT NULL DEFAULT 0,
                    `allowStacking` INTEGER NOT NULL DEFAULT 0,
                    `isActive` INTEGER NOT NULL DEFAULT 1,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotions_branchId` ON `promotions` (`branchId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotions_code` ON `promotions` (`code`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotions_ruleType` ON `promotions` (`ruleType`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotions_isActive` ON `promotions` (`isActive`)")
        }
    }

    private fun createRestaurantTablesAndModifiers(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `restaurant_tables` (
                `id` TEXT NOT NULL,
                `businessId` TEXT NOT NULL,
                `branchId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `seats` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `activeOrderId` TEXT,
                `mergedIntoTableId` TEXT,
                `updatedAt` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_restaurant_tables_branchId` " +
                "ON `restaurant_tables` (`branchId`)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_restaurant_tables_status` ON `restaurant_tables` (`status`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `restaurant_modifiers` (
                `id` TEXT NOT NULL,
                `businessId` TEXT NOT NULL,
                `branchId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `priceDeltaMinor` INTEGER NOT NULL,
                `isCombo` INTEGER NOT NULL,
                `isActive` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_restaurant_modifiers_branchId` " +
                "ON `restaurant_modifiers` (`branchId`)"
        )
    }

    private fun createRestaurantOrders(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `restaurant_orders` (
                `id` TEXT NOT NULL,
                `businessId` TEXT NOT NULL,
                `branchId` TEXT NOT NULL,
                `tableId` TEXT,
                `tableLabel` TEXT NOT NULL,
                `orderType` TEXT NOT NULL,
                `guestCount` INTEGER NOT NULL,
                `serviceChargeRateBps` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_restaurant_orders_branchId` " +
                "ON `restaurant_orders` (`branchId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_restaurant_orders_tableId` " +
                "ON `restaurant_orders` (`tableId`)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_restaurant_orders_status` ON `restaurant_orders` (`status`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `restaurant_order_items` (
                `id` TEXT NOT NULL,
                `orderId` TEXT NOT NULL,
                `productId` TEXT NOT NULL,
                `productName` TEXT NOT NULL,
                `quantity` REAL NOT NULL,
                `unitPriceMinor` INTEGER NOT NULL,
                `modifiersSummary` TEXT NOT NULL,
                `modifiersDeltaPerUnitMinor` INTEGER NOT NULL,
                `sentToKitchenQty` REAL NOT NULL,
                `note` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`orderId`) REFERENCES `restaurant_orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_restaurant_order_items_orderId` " +
                "ON `restaurant_order_items` (`orderId`)"
        )
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
