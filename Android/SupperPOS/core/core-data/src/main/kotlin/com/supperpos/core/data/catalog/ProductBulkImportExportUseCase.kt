package com.supperpos.core.data.catalog

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure
import java.math.BigDecimal
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

data class ImportRowError(val rowNumber: Int, val sku: String, val message: String)

data class ProductImportResult(
    val totalDataRows: Int,
    val createdCount: Int,
    val updatedCount: Int,
    val failedCount: Int,
    val errors: List<ImportRowError>
) {
    val importedCount: Int get() = createdCount + updatedCount
}

class ProductBulkImportExportUseCase @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    fun generateCsvTemplate(): String = ProductSpreadsheetCodec.writeCsv(templateRows())

    fun generateXlsxTemplate(): ByteArray = ProductSpreadsheetCodec.writeXlsx(templateRows())

    suspend fun exportProductsToCsv(branchId: String): String =
        ProductSpreadsheetCodec.writeCsv(buildExportRows(branchId))

    suspend fun exportProductsToXlsx(branchId: String): ByteArray =
        ProductSpreadsheetCodec.writeXlsx(buildExportRows(branchId))

    suspend fun importFromCsv(
        csvContent: String,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String
    ): ProductImportResult = importRows(
        rows = ProductSpreadsheetCodec.parseCsv(csvContent),
        businessId = businessId,
        branchId = branchId,
        deviceId = deviceId,
        userId = userId
    )

    suspend fun importFromXlsx(
        xlsxBytes: ByteArray,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String
    ): ProductImportResult = importRows(
        rows = ProductSpreadsheetCodec.parseXlsx(xlsxBytes),
        businessId = businessId,
        branchId = branchId,
        deviceId = deviceId,
        userId = userId
    )

    fun formatErrorReportCsv(errors: List<ImportRowError>): String {
        val header = listOf("row_number", "sku", "error")
        val body = errors.map { listOf(it.rowNumber.toString(), it.sku, it.message) }
        return ProductSpreadsheetCodec.writeCsv(listOf(header) + body)
    }

    private suspend fun buildExportRows(branchId: String): List<List<String>> {
        val categories = catalogRepository.observeCategories(branchId).first().associateBy { it.id }
        val brands = catalogRepository.observeBrands(branchId).first().associateBy { it.id }
        val units = catalogRepository.observeUnits(branchId).first().associateBy { it.id }
        val taxRates = catalogRepository.observeTaxRates(branchId).first().associateBy { it.id }
        val products = catalogRepository.observeProducts(branchId).first()
        val dataRows = products.map { p ->
            val extraBarcodes = catalogRepository.getBarcodesForProduct(p.id)
                .joinToString("|") { it.barcode }
            val taxPercent = taxRates[p.taxRateId]?.let {
                BigDecimal(it.rateBasisPoints).divide(BigDecimal(BASIS_POINTS_PER_PERCENT))
                    .stripTrailingZeros().toPlainString()
            }.orEmpty()
            listOf(
                p.nameEn,
                p.nameBn,
                p.sku,
                p.primaryBarcode,
                extraBarcodes,
                categories[p.categoryId]?.nameEn.orEmpty(),
                brands[p.brandId]?.name.orEmpty(),
                units[p.unitId]?.shortName.orEmpty(),
                units[p.purchaseUnitId]?.shortName.orEmpty(),
                p.purchaseUnitConversion.toString(),
                p.costPrice.toMajorBigDecimal().toPlainString(),
                p.sellingPrice.toMajorBigDecimal().toPlainString(),
                p.wholesalePrice.toMajorBigDecimal().toPlainString(),
                p.mrp.toMajorBigDecimal().toPlainString(),
                taxPercent,
                p.currentStock.toString(),
                p.lowStockAlertLevel.toString(),
                p.trackStock.toString(),
                p.trackBatchExpiry.toString(),
                p.isActive.toString()
            )
        }
        return listOf(HEADERS) + dataRows
    }

    private suspend fun importRows(
        rows: List<List<String>>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String
    ): ProductImportResult {
        val headerValidation = validateSpreadsheetHeaders(rows)
        if (headerValidation != null) return headerValidation

        val headerIndex = rows.first().mapIndexed { index, name ->
            name.trim().lowercase() to index
        }.toMap()
        val dataRows = rows.drop(1)
        val errors = mutableListOf<ImportRowError>()
        val seenSkus = hashSetOf<String>()
        val parsedEntries = mutableListOf<ParsedImportRow>()
        dataRows.forEachIndexed { idx, row ->
            val outcome = parseImportRow(idx + 2, row, headerIndex, seenSkus)
            outcome.error?.let(errors::add)
            outcome.parsed?.let(parsedEntries::add)
        }

        val counts = if (parsedEntries.isNotEmpty()) {
            persistParsedEntries(parsedEntries, businessId, branchId, deviceId, userId)
        } else {
            0 to 0
        }

        return ProductImportResult(
            totalDataRows = dataRows.size,
            createdCount = counts.first,
            updatedCount = counts.second,
            failedCount = errors.size,
            errors = errors
        )
    }

    private fun validateSpreadsheetHeaders(rows: List<List<String>>): ProductImportResult? {
        if (rows.isEmpty()) {
            return ProductImportResult(0, 0, 0, 0, listOf(ImportRowError(0, "", "File is empty")))
        }
        val headerSet = rows.first().map { it.trim().lowercase() }.toSet()
        val missingHeaders = REQUIRED_HEADERS.filterNot { it in headerSet }
        return if (missingHeaders.isEmpty()) {
            null
        } else {
            ProductImportResult(
                totalDataRows = 0,
                createdCount = 0,
                updatedCount = 0,
                failedCount = 1,
                errors = listOf(ImportRowError(1, "", "Missing headers: ${missingHeaders.joinToString()}"))
            )
        }
    }

    private suspend fun persistParsedEntries(
        entries: List<ParsedImportRow>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String
    ): Pair<Int, Int> {
        var created = 0
        var updated = 0
        transactionRunner.runInTransaction {
            val lookup = ImportLookupCache(
                categories = catalogRepository.observeCategories(branchId).first()
                    .associateBy { it.nameEn.trim().lowercase() }.toMutableMap(),
                brands = catalogRepository.observeBrands(branchId).first()
                    .associateBy { it.name.trim().lowercase() }.toMutableMap(),
                units = catalogRepository.observeUnits(branchId).first()
                    .associateBy { it.shortName.trim().lowercase() }.toMutableMap(),
                taxRates = catalogRepository.observeTaxRates(branchId).first()
                    .associateBy { it.rateBasisPoints }.toMutableMap(),
                existingBySku = catalogRepository.observeProducts(branchId).first()
                    .associateBy { it.sku.trim().lowercase() }
            )
            val baseNow = timeProvider.nowMillis()
            entries.forEachIndexed { idx, entry ->
                val isNew = persistSingleEntry(entry, lookup, businessId, branchId, deviceId, userId, baseNow + idx)
                if (isNew) created++ else updated++
            }
        }
        return created to updated
    }

    private suspend fun persistSingleEntry(
        entry: ParsedImportRow,
        lookup: ImportLookupCache,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String,
        ts: Long
    ): Boolean {
        val categoryId = resolveCategoryId(
            entry.categoryName,
            lookup.categories,
            businessId,
            branchId,
            deviceId,
            userId,
            ts
        )
        val brandId = resolveBrandId(entry.brandName, lookup.brands, businessId, branchId, deviceId, userId, ts)
        val unitId = resolveUnitId(entry.unitShort, lookup.units, businessId, branchId, deviceId, userId, ts)
        val purchaseUnitId = resolveUnitId(
            entry.purchaseUnitShort,
            lookup.units,
            businessId,
            branchId,
            deviceId,
            userId,
            ts + 1
        )
        val taxId = resolveTaxId(entry.taxBasisPoints, lookup.taxRates, businessId, branchId, deviceId, userId, ts)
        val existing = lookup.existingBySku[entry.sku.lowercase()]
        val productId = existing?.id ?: UuidV7.generate(ts)
        val product = Product(
            id = productId,
            businessId = businessId,
            branchId = branchId,
            nameEn = entry.nameEn,
            nameBn = entry.nameBn,
            sku = entry.sku,
            primaryBarcode = entry.primaryBarcode,
            categoryId = categoryId ?: existing?.categoryId,
            brandId = brandId ?: existing?.brandId,
            unitId = unitId ?: existing?.unitId,
            purchaseUnitId = purchaseUnitId ?: existing?.purchaseUnitId,
            purchaseUnitConversion = entry.purchaseConversion,
            taxRateId = taxId ?: existing?.taxRateId,
            costPrice = entry.costPrice,
            sellingPrice = entry.sellingPrice,
            wholesalePrice = entry.wholesalePrice,
            mrp = entry.mrp,
            trackStock = entry.trackStock,
            trackBatchExpiry = entry.trackBatchExpiry,
            lowStockAlertLevel = entry.lowStockAlertLevel,
            imageUri = existing?.imageUri,
            isActive = entry.isActive,
            createdAt = existing?.createdAt ?: ts,
            updatedAt = ts
        )
        val extraBarcodes = entry.additionalBarcodes.mapIndexed { bIdx, code ->
            ProductBarcode(UuidV7.generate(ts + bIdx + 10), productId, null, businessId, code, ts)
        }
        catalogRepository.saveProduct(
            product = product,
            additionalBarcodes = extraBarcodes,
            initialStock = if (existing == null) entry.openingStock else null,
            deviceId = deviceId,
            userId = userId,
            replaceAdditionalBarcodes = extraBarcodes.isNotEmpty()
        )
        return existing == null
    }

    private suspend fun resolveCategoryId(
        name: String,
        cache: MutableMap<String, Category>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String,
        now: Long
    ): String? {
        val key = name.trim().lowercase()
        return if (key.isEmpty()) {
            null
        } else {
            cache[key]?.id ?: Category(
                id = UuidV7.generate(now),
                businessId = businessId,
                branchId = branchId,
                nameEn = name.trim(),
                sortOrder = cache.size + 1,
                createdAt = now,
                updatedAt = now
            ).also {
                catalogRepository.saveCategory(it, deviceId, userId)
                cache[key] = it
            }.id
        }
    }

    private suspend fun resolveBrandId(
        name: String,
        cache: MutableMap<String, Brand>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String,
        now: Long
    ): String? {
        val key = name.trim().lowercase()
        return if (key.isEmpty()) {
            null
        } else {
            cache[key]?.id ?: Brand(
                id = UuidV7.generate(now),
                businessId = businessId,
                branchId = branchId,
                name = name.trim(),
                createdAt = now,
                updatedAt = now
            ).also {
                catalogRepository.saveBrand(it, branchId, deviceId, userId)
                cache[key] = it
            }.id
        }
    }

    private suspend fun resolveUnitId(
        shortName: String,
        cache: MutableMap<String, UnitOfMeasure>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String,
        now: Long
    ): String? {
        val key = shortName.trim().lowercase()
        return if (key.isEmpty()) {
            null
        } else {
            cache[key]?.id ?: UnitOfMeasure(
                id = UuidV7.generate(now),
                businessId = businessId,
                name = shortName.trim(),
                shortName = shortName.trim(),
                allowDecimal = key in setOf("kg", "g", "l", "litre", "ml", "m", "metre"),
                createdAt = now,
                updatedAt = now
            ).also {
                catalogRepository.saveUnit(it, branchId, deviceId, userId)
                cache[key] = it
            }.id
        }
    }

    private suspend fun resolveTaxId(
        basisPoints: Int?,
        cache: MutableMap<Int, TaxRate>,
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String,
        now: Long
    ): String? = if (basisPoints == null || basisPoints < 0) {
        null
    } else {
        cache[basisPoints]?.id ?: run {
            val percent = BigDecimal(basisPoints).divide(BigDecimal(BASIS_POINTS_PER_PERCENT))
                .stripTrailingZeros().toPlainString()
            TaxRate(
                id = UuidV7.generate(now),
                businessId = businessId,
                name = "VAT $percent%",
                rateBasisPoints = basisPoints,
                createdAt = now,
                updatedAt = now
            ).also {
                catalogRepository.saveTaxRate(it, branchId, deviceId, userId)
                cache[basisPoints] = it
            }.id
        }
    }

    private fun parseImportRow(
        rowNum: Int,
        row: List<String>,
        headerIndex: Map<String, Int>,
        seenSkus: MutableSet<String>
    ): RowParseOutcome {
        fun cell(key: String): String = headerIndex[key]?.let { row.getOrNull(it) }?.trim().orEmpty()
        val nameEn = cell("name_en")
        val sku = cell("sku")
        val costMoney = Money.parseMajorOrNull(cell("cost_price"))
        val sellMoney = Money.parseMajorOrNull(cell("selling_price"))
        val conversionRaw = cell("purchase_conversion")
        val purchaseConversion = if (conversionRaw.isEmpty()) 1.0 else conversionRaw.toDoubleOrNull()
        val openingRaw = cell("opening_stock")
        val openingStock = if (openingRaw.isEmpty()) 0.0 else openingRaw.toDoubleOrNull()
        val lowAlertRaw = cell("low_stock_alert")
        val lowAlert = if (lowAlertRaw.isEmpty()) DEFAULT_LOW_STOCK_ALERT else lowAlertRaw.toDoubleOrNull()

        val errorMsg = validateRowFields(
            nameEn = nameEn,
            sku = sku,
            seenSkus = seenSkus,
            costMoney = costMoney,
            sellMoney = sellMoney,
            purchaseConversion = purchaseConversion,
            openingStock = openingStock,
            lowAlert = lowAlert
        )
        if (errorMsg != null) {
            return RowParseOutcome(error = ImportRowError(rowNum, sku, errorMsg))
        }

        val validSell = requireNotNull(sellMoney)
        val wholesale = Money.parseMajorOrNull(cell("wholesale_price")) ?: validSell
        val mrp = Money.parseMajorOrNull(cell("mrp")) ?: validSell
        val taxPercent = cell("tax_percent").toDoubleOrNull()
        val extraBarcodes = cell("additional_barcodes").split('|', ';')
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        return RowParseOutcome(
            parsed = ParsedImportRow(
                nameEn = nameEn,
                nameBn = cell("name_bn"),
                sku = sku,
                primaryBarcode = cell("primary_barcode"),
                additionalBarcodes = extraBarcodes,
                categoryName = cell("category"),
                brandName = cell("brand"),
                unitShort = cell("unit"),
                purchaseUnitShort = cell("purchase_unit"),
                purchaseConversion = requireNotNull(purchaseConversion),
                costPrice = requireNotNull(costMoney),
                sellingPrice = validSell,
                wholesalePrice = wholesale,
                mrp = mrp,
                taxBasisPoints = taxPercent?.let { (it * BASIS_POINTS_PER_PERCENT).roundToInt() },
                openingStock = requireNotNull(openingStock),
                lowStockAlertLevel = requireNotNull(lowAlert),
                trackStock = parseBooleanCell(cell("track_stock"), default = true),
                trackBatchExpiry = parseBooleanCell(cell("track_batch_expiry"), default = false),
                isActive = parseBooleanCell(cell("active"), default = true)
            )
        )
    }

    private fun validateRowFields(
        nameEn: String,
        sku: String,
        seenSkus: MutableSet<String>,
        costMoney: Money?,
        sellMoney: Money?,
        purchaseConversion: Double?,
        openingStock: Double?,
        lowAlert: Double?
    ): String? {
        val checks = listOf(
            (nameEn.isBlank()) to "Missing product English name (name_en)",
            (sku.isBlank()) to "Missing SKU",
            (!seenSkus.add(sku.lowercase())) to "Duplicate SKU in file: $sku",
            (costMoney == null || costMoney.minorUnits < 0L) to "Invalid cost_price",
            (sellMoney == null || sellMoney.minorUnits <= 0L) to "Invalid selling_price (must be > 0)",
            (purchaseConversion == null || purchaseConversion <= 0.0) to "Invalid purchase_conversion",
            (openingStock == null || openingStock < 0.0) to "Invalid opening_stock",
            (lowAlert == null || lowAlert < 0.0) to "Invalid low_stock_alert"
        )
        return checks.firstOrNull { it.first }?.second
    }

    private fun parseBooleanCell(value: String, default: Boolean): Boolean = when (value.trim().lowercase()) {
        "true", "1", "yes", "y" -> true
        "false", "0", "no", "n" -> false
        else -> default
    }

    private fun templateRows(): List<List<String>> = listOf(
        HEADERS,
        listOf(
            "Miniket Rice 5kg",
            "মিনিকেট চাল ৫ কেজি",
            "RICE-5KG",
            "8901234567890",
            "8901234567891",
            "Groceries",
            "Pran",
            "pcs",
            "box",
            "12",
            "320.00",
            "360.00",
            "350.00",
            "365.00",
            "0",
            "25",
            "5",
            "true",
            "false",
            "true"
        )
    )

    companion object {
        private const val BASIS_POINTS_PER_PERCENT = 100
        private const val DEFAULT_LOW_STOCK_ALERT = 5.0

        val HEADERS = listOf(
            "name_en",
            "name_bn",
            "sku",
            "primary_barcode",
            "additional_barcodes",
            "category",
            "brand",
            "unit",
            "purchase_unit",
            "purchase_conversion",
            "cost_price",
            "selling_price",
            "wholesale_price",
            "mrp",
            "tax_percent",
            "opening_stock",
            "low_stock_alert",
            "track_stock",
            "track_batch_expiry",
            "active"
        )

        private val REQUIRED_HEADERS = listOf("name_en", "sku", "cost_price", "selling_price")
    }
}

private data class ImportLookupCache(
    val categories: MutableMap<String, Category>,
    val brands: MutableMap<String, Brand>,
    val units: MutableMap<String, UnitOfMeasure>,
    val taxRates: MutableMap<Int, TaxRate>,
    val existingBySku: Map<String, Product>
)

private data class RowParseOutcome(val parsed: ParsedImportRow? = null, val error: ImportRowError? = null)

private data class ParsedImportRow(
    val nameEn: String,
    val nameBn: String,
    val sku: String,
    val primaryBarcode: String,
    val additionalBarcodes: List<String>,
    val categoryName: String,
    val brandName: String,
    val unitShort: String,
    val purchaseUnitShort: String,
    val purchaseConversion: Double,
    val costPrice: Money,
    val sellingPrice: Money,
    val wholesalePrice: Money,
    val mrp: Money,
    val taxBasisPoints: Int?,
    val openingStock: Double,
    val lowStockAlertLevel: Double,
    val trackStock: Boolean,
    val trackBatchExpiry: Boolean,
    val isActive: Boolean
)
