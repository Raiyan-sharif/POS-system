package com.supperpos.core.data.seed

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.data.repository.OutboxPayloadHelper
import com.supperpos.core.data.repository.SampleDataSeeder
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.Category
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Product
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure
import javax.inject.Inject

private data class SampleProductSpec(
    val nameEn: String,
    val nameBn: String,
    val sku: String,
    val barcode: String,
    val categoryIndex: Int,
    val unitIndex: Int,
    val costMajor: Long,
    val sellMajor: Long,
    val openingStock: Double,
    val trackBatchExpiry: Boolean = false
)

class SampleDataSeederImpl @Inject constructor(
    private val catalogMetadataDao: CatalogMetadataDao,
    private val productDao: ProductDao,
    private val stockLedgerDao: StockLedgerDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : SampleDataSeeder {

    override suspend fun seedForBusinessType(
        businessId: String,
        branchId: String,
        businessType: BusinessType,
        deviceId: String,
        userId: String
    ) {
        val now = timeProvider.nowMillis()
        val categories = buildCategories(businessId, branchId, businessType, now)
        val units = buildUnits(businessId, now)
        val taxRates = buildTaxRates(businessId, now)
        val specs = sampleProductsFor(businessType)

        transactionRunner.runInTransaction {
            catalogMetadataDao.upsertCategories(categories.map { it.toEntity(deviceId, userId) })
            catalogMetadataDao.upsertUnits(units.map { it.toEntity(branchId, deviceId, userId) })
            catalogMetadataDao.upsertTaxRates(taxRates.map { it.toEntity(branchId, deviceId, userId) })

            val productEntities = mutableListOf<com.supperpos.core.database.entity.ProductEntity>()
            val movementEntities = mutableListOf<StockMovementEntity>()
            val summaryEntities = mutableListOf<StockSummaryEntity>()
            val outboxEntities = mutableListOf<com.supperpos.core.database.entity.OutboxEntity>()

            specs.forEachIndexed { idx, spec ->
                val ts = now + idx
                val productId = UuidV7.generate(ts)
                val category = categories[spec.categoryIndex.coerceIn(categories.indices)]
                val unit = units[spec.unitIndex.coerceIn(units.indices)]
                val defaultTax = taxRates.firstOrNull { it.isDefault }

                val product = Product(
                    id = productId,
                    businessId = businessId,
                    branchId = branchId,
                    nameEn = spec.nameEn,
                    nameBn = spec.nameBn,
                    sku = spec.sku,
                    primaryBarcode = spec.barcode,
                    categoryId = category.id,
                    unitId = unit.id,
                    taxRateId = defaultTax?.id,
                    costPrice = Money.fromMajor(spec.costMajor),
                    sellingPrice = Money.fromMajor(spec.sellMajor),
                    trackStock = businessType != BusinessType.RESTAURANT,
                    trackBatchExpiry = spec.trackBatchExpiry,
                    createdAt = ts,
                    updatedAt = ts
                )
                productEntities += product.toEntity(deviceId, userId)
                outboxEntities += OutboxPayloadHelper.createOutboxEntry(
                    entityType = "products",
                    entityId = productId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = ts,
                    fields = mapOf("nameEn" to spec.nameEn, "sku" to spec.sku)
                )

                if (product.trackStock && spec.openingStock > 0.0) {
                    val openingSeed = buildOpeningStockSeed(
                        businessId = businessId,
                        branchId = branchId,
                        product = product,
                        quantity = spec.openingStock,
                        timestamp = ts,
                        deviceId = deviceId,
                        userId = userId
                    )
                    movementEntities += openingSeed.first
                    summaryEntities += openingSeed.second
                    outboxEntities += openingSeed.third
                }
            }

            productDao.upsertProducts(productEntities)
            if (movementEntities.isNotEmpty()) stockLedgerDao.insertMovements(movementEntities)
            if (summaryEntities.isNotEmpty()) stockLedgerDao.upsertSummaries(summaryEntities)
            outboxDao.enqueueAll(outboxEntities)
        }
    }

    private fun buildOpeningStockSeed(
        businessId: String,
        branchId: String,
        product: Product,
        quantity: Double,
        timestamp: Long,
        deviceId: String,
        userId: String
    ): Triple<StockMovementEntity, StockSummaryEntity, com.supperpos.core.database.entity.OutboxEntity> {
        val movementId = UuidV7.generate(timestamp + 1000L)
        val movement = StockMovementEntity(
            id = movementId,
            businessId = businessId,
            branchId = branchId,
            productId = product.id,
            type = StockMovementType.OPENING,
            quantityDelta = quantity,
            unitCostMinor = product.costPrice.minorUnits,
            referenceId = product.id,
            reason = "Sample data opening stock",
            createdAt = timestamp,
            updatedAt = timestamp,
            deviceId = deviceId,
            createdBy = userId,
            updatedBy = userId
        )
        val summary = StockSummaryEntity(
            compositeKey = "${branchId}_${product.id}_base",
            businessId = businessId,
            branchId = branchId,
            productId = product.id,
            currentStock = quantity,
            updatedAt = timestamp
        )
        val outbox = OutboxPayloadHelper.createOutboxEntry(
            entityType = "stockMovements",
            entityId = movementId,
            operation = OutboxOperation.CREATE,
            nowMillis = timestamp,
            fields = mapOf("productId" to product.id, "quantityDelta" to quantity.toString())
        )
        return Triple(movement, summary, outbox)
    }

    private fun buildCategories(
        businessId: String,
        branchId: String,
        businessType: BusinessType,
        now: Long
    ): List<Category> {
        val pairs = when (businessType) {
            BusinessType.GROCERY -> listOf(
                "Staples & Rice" to "চাল ও ডাল",
                "Beverages" to "পানীয়",
                "Snacks" to "স্ন্যাকস"
            )
            BusinessType.PHARMACY -> listOf(
                "Tablets & Capsules" to "ট্যাবলেট",
                "Syrups" to "সিরাপ",
                "First Aid" to "প্রাথমিক চিকিৎসা"
            )
            BusinessType.CLOTHING -> listOf(
                "Men's Wear" to "পুরুষদের পোশাক",
                "Women's Wear" to "নারীদের পোশাক",
                "Kids" to "শিশু"
            )
            BusinessType.ELECTRONICS -> listOf(
                "Accessories" to "এক্সেসরিজ",
                "Audio" to "অডিও",
                "Cables & Power" to "চার্জার ও কেবল"
            )
            BusinessType.RESTAURANT -> listOf(
                "Main Course" to "মূল খাবার",
                "Fast Food" to "ফাস্ট ফুড",
                "Drinks" to "পানীয়"
            )
            BusinessType.GENERAL -> listOf("Popular Items" to "জনপ্রিয় পণ্য", "Daily Needs" to "নিত্যপ্রয়োজনীয়")
        }
        return pairs.mapIndexed { index, (en, bn) ->
            Category(
                id = UuidV7.generate(now + index),
                businessId = businessId,
                branchId = branchId,
                nameEn = en,
                nameBn = bn,
                sortOrder = index,
                createdAt = now,
                updatedAt = now
            )
        }
    }

    private fun buildUnits(businessId: String, now: Long): List<UnitOfMeasure> = listOf(
        UnitOfMeasure(UuidV7.generate(now + 10), businessId, "Piece", "pcs", false, now, now),
        UnitOfMeasure(UuidV7.generate(now + 11), businessId, "Kilogram", "kg", true, now, now),
        UnitOfMeasure(UuidV7.generate(now + 12), businessId, "Litre", "L", true, now, now),
        UnitOfMeasure(UuidV7.generate(now + 13), businessId, "Box", "box", false, now, now)
    )

    private fun buildTaxRates(businessId: String, now: Long): List<TaxRate> = listOf(
        TaxRate(
            id = UuidV7.generate(now + 20),
            businessId = businessId,
            name = "VAT 0% (Exempt)",
            rateBasisPoints = 0,
            isDefault = true,
            isActive = true,
            createdAt = now,
            updatedAt = now
        ),
        TaxRate(
            id = UuidV7.generate(now + 21),
            businessId = businessId,
            name = "Retail VAT 5%",
            rateBasisPoints = 500,
            isDefault = false,
            isActive = true,
            createdAt = now,
            updatedAt = now
        ),
        TaxRate(
            id = UuidV7.generate(now + 22),
            businessId = businessId,
            name = "Standard VAT 15%",
            rateBasisPoints = 1500,
            isDefault = false,
            isActive = true,
            createdAt = now,
            updatedAt = now
        )
    )

    private fun sampleProductsFor(type: BusinessType): List<SampleProductSpec> = when (type) {
        BusinessType.GROCERY -> listOf(
            spec("Miniket Rice (Loose)", "মিনিকেট চাল", "GRC-001", "8901000000011", 0, 1, 68, 75, 120.0),
            spec("Soybean Oil 1L", "সয়াবিন তেল ১ লিটার", "GRC-002", "8901000000028", 0, 2, 160, 175, 48.0),
            spec("Ispahani Tea 400g", "ইস্পাহানি চা ৪০০ গ্রাম", "GRC-003", "8901000000035", 1, 0, 195, 220, 30.0),
            spec("Pran Mango Juice 250ml", "প্রাণ আম জুস", "GRC-004", "8901000000042", 1, 0, 22, 30, 60.0),
            spec("Olympic Energy Plus", "অলিম্পিক এনার্জি বিস্কুট", "GRC-005", "8901000000059", 2, 0, 15, 20, 80.0)
        )
        BusinessType.PHARMACY -> listOf(
            spec("Napa Extend 665mg", "নাপা এক্সটেন্ড", "PHM-001", "8902000000018", 0, 0, 18, 22, 100.0, true),
            spec("Seclo 20mg (Strip)", "সেকলো ২০ মি.গ্রা.", "PHM-002", "8902000000025", 0, 0, 52, 60, 80.0, true),
            spec("Monas 10mg (Strip)", "মোনাস ১০ মি.গ্রা.", "PHM-003", "8902000000032", 0, 0, 145, 175, 40.0, true),
            spec("Tuska Syrup 100ml", "তুসকা সিরাপ", "PHM-004", "8902000000049", 1, 0, 68, 85, 25.0, true),
            spec("Savlon Antiseptic 100ml", "স্যাভলন ১০০ মি.লি.", "PHM-005", "8902000000056", 2, 0, 55, 70, 35.0, true)
        )
        BusinessType.CLOTHING -> listOf(
            spec("Cotton Polo Shirt", "কটন পোলো শার্ট", "CLT-001", "8903000000015", 0, 0, 420, 650, 25.0),
            spec("Denim Slim Jeans", "ডেনিম জিন্স", "CLT-002", "8903000000022", 0, 0, 780, 1250, 18.0),
            spec("Printed Kurti", "প্রিন্টেড কুর্তি", "CLT-003", "8903000000039", 1, 0, 650, 990, 20.0),
            spec("Kids T-Shirt", "শিশুদের টি-শার্ট", "CLT-004", "8903000000046", 2, 0, 180, 320, 30.0)
        )
        BusinessType.ELECTRONICS -> listOf(
            spec("USB-C Fast Cable 1m", "ইউএসবি-সি কেবল", "ELC-001", "8904000000012", 2, 0, 120, 250, 40.0),
            spec("20W PD Charger", "২০ ওয়াট ফাস্ট চার্জার", "ELC-002", "8904000000029", 2, 0, 450, 750, 20.0),
            spec("Wired Earphone", "ইয়ারফোন", "ELC-003", "8904000000036", 1, 0, 160, 320, 35.0),
            spec("Phone Back Cover", "ফোন ব্যাক কভার", "ELC-004", "8904000000043", 0, 0, 80, 200, 50.0)
        )
        BusinessType.RESTAURANT -> listOf(
            spec("Chicken Biryani", "চিকেন বিরিয়ানি", "RST-001", "8905000000019", 0, 0, 140, 240, 0.0),
            spec("Beef Tehari", "বিফ তেহারি", "RST-002", "8905000000026", 0, 0, 150, 260, 0.0),
            spec("Crispy Chicken Burger", "ক্রিস্পি চিকেন বার্গার", "RST-003", "8905000000033", 1, 0, 110, 210, 0.0),
            spec("Borhani Glass", "বোরহানি", "RST-004", "8905000000040", 2, 0, 25, 60, 0.0)
        )
        BusinessType.GENERAL -> listOf(
            spec("Mineral Water 500ml", "মিনারেল ওয়াটার ৫০০ মি.লি.", "GEN-001", "8906000000016", 0, 0, 14, 20, 72.0),
            spec("Ballpoint Pen", "বলপয়েন্ট কলম", "GEN-002", "8906000000023", 1, 0, 6, 10, 150.0),
            spec("A4 Notebook", "নোটবুক", "GEN-003", "8906000000030", 1, 0, 45, 70, 40.0),
            spec("Facial Tissue Box", "টিস্যু বক্স", "GEN-004", "8906000000047", 0, 3, 55, 80, 30.0)
        )
    }

    private fun spec(
        nameEn: String,
        nameBn: String,
        sku: String,
        barcode: String,
        categoryIndex: Int,
        unitIndex: Int,
        costMajor: Long,
        sellMajor: Long,
        openingStock: Double,
        trackBatchExpiry: Boolean = false
    ): SampleProductSpec = SampleProductSpec(
        nameEn = nameEn,
        nameBn = nameBn,
        sku = sku,
        barcode = barcode,
        categoryIndex = categoryIndex,
        unitIndex = unitIndex,
        costMajor = costMajor,
        sellMajor = sellMajor,
        openingStock = openingStock,
        trackBatchExpiry = trackBatchExpiry
    )
}
