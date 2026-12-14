package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.catalog.ProductBulkImportExportUseCase
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryCatalogRepository : CatalogRepository {
    val categories = MutableStateFlow<List<Category>>(emptyList())
    val brands = MutableStateFlow<List<Brand>>(emptyList())
    val units = MutableStateFlow<List<UnitOfMeasure>>(emptyList())
    val taxRates = MutableStateFlow<List<TaxRate>>(emptyList())
    val products = MutableStateFlow<List<Product>>(emptyList())
    val variants = MutableStateFlow<List<ProductVariant>>(emptyList())
    val barcodes = MutableStateFlow<List<ProductBarcode>>(emptyList())

    override fun observeCategories(branchId: String): Flow<List<Category>> = categories
    override fun observeBrands(branchId: String): Flow<List<Brand>> = brands
    override fun observeUnits(branchId: String): Flow<List<UnitOfMeasure>> = units
    override fun observeTaxRates(branchId: String): Flow<List<TaxRate>> = taxRates
    override fun observeProducts(branchId: String): Flow<List<Product>> = products
    override fun observeVariants(productId: String): Flow<List<ProductVariant>> =
        variants.map { list -> list.filter { it.productId == productId } }

    override suspend fun searchProducts(branchId: String, query: String, limit: Int): List<Product> =
        products.value.filter { it.nameEn.contains(query, ignoreCase = true) }.take(limit)

    override suspend fun findProductByBarcode(branchId: String, barcode: String): Product? =
        products.value.firstOrNull { it.primaryBarcode == barcode }

    override suspend fun getProduct(productId: String): Product? = products.value.firstOrNull { it.id == productId }

    override suspend fun getBarcodesForProduct(productId: String): List<ProductBarcode> =
        barcodes.value.filter { it.productId == productId }

    override suspend fun saveCategory(category: Category, deviceId: String, userId: String) {
        categories.value = categories.value.filterNot { it.id == category.id } + category
    }

    override suspend fun softDeleteCategory(categoryId: String, branchId: String, deviceId: String, userId: String) {
        categories.value = categories.value.filterNot { it.id == categoryId }
    }

    override suspend fun saveBrand(brand: Brand, branchId: String, deviceId: String, userId: String) {
        brands.value = brands.value.filterNot { it.id == brand.id } + brand
    }

    override suspend fun saveUnit(unit: UnitOfMeasure, branchId: String, deviceId: String, userId: String) {
        units.value = units.value.filterNot { it.id == unit.id } + unit
    }

    override suspend fun saveTaxRate(taxRate: TaxRate, branchId: String, deviceId: String, userId: String) {
        taxRates.value = taxRates.value.filterNot { it.id == taxRate.id } + taxRate
    }

    override suspend fun saveProduct(
        product: Product,
        additionalBarcodes: List<ProductBarcode>,
        initialStock: Double?,
        deviceId: String,
        userId: String,
        replaceAdditionalBarcodes: Boolean
    ) {
        val withStock = if (initialStock != null) product.copy(currentStock = initialStock) else product
        products.value = products.value.filterNot { it.id == product.id } + withStock
        if (replaceAdditionalBarcodes) {
            barcodes.value = barcodes.value.filterNot { it.productId == product.id }
        }
        if (additionalBarcodes.isNotEmpty()) {
            barcodes.value = barcodes.value + additionalBarcodes
        }
    }

    override suspend fun saveVariant(variant: ProductVariant, initialStock: Double?, deviceId: String, userId: String) {
        variants.value = variants.value.filterNot { it.id == variant.id } + variant
    }

    override suspend fun softDeleteVariant(variantId: String, branchId: String, deviceId: String, userId: String) {
        variants.value = variants.value.filterNot { it.id == variantId }
    }

    override suspend fun softDeleteProduct(productId: String, branchId: String, deviceId: String, userId: String) {
        products.value = products.value.filterNot { it.id == productId }
    }
}

class ProductBulkImportExportTest {

    private val repo = InMemoryCatalogRepository()
    private val useCase = ProductBulkImportExportUseCase(
        catalogRepository = repo,
        transactionRunner = object : TransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
        },
        timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = 1_760_000_000_000L
        }
    )

    @Test
    fun `imports 1000 row CSV cleanly and returns exact row-level error report for invalid rows`() = runTest {
        val sb = StringBuilder()
        sb.appendLine(ProductBulkImportExportUseCase.HEADERS.joinToString(","))
        for (i in 1..1000) {
            sb.appendLine(
                "Item $i,পণ্য $i,SKU-$i,890000$i,891000$i|892000$i," +
                    "Groceries,Pran,pcs,box,12,45.50,60.00,55.00,65.00,5,10,3,true,false,true"
            )
        }
        // 5 invalid rows (rows 1002..1006 in CSV 1-based line numbers)
        sb.appendLine(",নাম,ERR-1,8909001,,Groceries,,pcs,box,1,10,20,20,20,0,1,1,true,false,true")
        sb.appendLine("Missing SKU,,,8909002,,Groceries,,pcs,box,1,10,20,20,20,0,1,1,true,false,true")
        sb.appendLine("Duplicate SKU,,SKU-1,8909003,,Groceries,,pcs,box,1,10,20,20,20,0,1,1,true,false,true")
        sb.appendLine("Bad Cost,,ERR-4,8909004,,Groceries,,pcs,box,1,-5,20,20,20,0,1,1,true,false,true")
        sb.appendLine("Zero Sell,,ERR-5,8909005,,Groceries,,pcs,box,1,10,0,20,20,0,1,1,true,false,true")

        val result = useCase.importFromCsv(
            csvContent = sb.toString(),
            businessId = "biz-1",
            branchId = "br-1",
            deviceId = "dev-1",
            userId = "usr-1"
        )

        assertEquals(1005, result.totalDataRows)
        assertEquals(1000, result.createdCount)
        assertEquals(0, result.updatedCount)
        assertEquals(5, result.failedCount)
        assertEquals(5, result.errors.size)
        assertEquals(1000, repo.observeProducts("br-1").first().size)

        val firstItem = repo.observeProducts("br-1").first().first { it.sku == "SKU-1" }
        assertEquals("পণ্য 1", firstItem.nameBn)
        assertEquals(Money(4550L), firstItem.costPrice)
        assertEquals(Money(6000L), firstItem.sellingPrice)
        assertEquals(12.0, firstItem.purchaseUnitConversion, 0.001)
        assertEquals(2, repo.getBarcodesForProduct(firstItem.id).size)

        val errorCsv = useCase.formatErrorReportCsv(result.errors)
        assertTrue(errorCsv.contains("1002"))
        assertTrue(errorCsv.contains("ERR-4"))
        assertTrue(errorCsv.contains("Duplicate SKU"))
    }

    @Test
    fun `xlsx export and re-import round trips products cleanly`() = runTest {
        val templateCsv = useCase.generateCsvTemplate()
        val firstImport = useCase.importFromCsv(templateCsv, "biz-1", "br-1", "dev-1", "usr-1")
        assertEquals(1, firstImport.createdCount)

        val xlsxBytes = useCase.exportProductsToXlsx("br-1")
        assertTrue(xlsxBytes.isNotEmpty())

        val secondImport = useCase.importFromXlsx(xlsxBytes, "biz-1", "br-1", "dev-1", "usr-1")
        assertEquals(1, secondImport.totalDataRows)
        assertEquals(0, secondImport.createdCount)
        assertEquals(1, secondImport.updatedCount)
        assertEquals(0, secondImport.failedCount)
    }
}
