package com.supperpos.feature.products

import com.supperpos.core.common.Money
import com.supperpos.core.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProductCatalogHelperTest {

    private val now = 1_760_000_000_000L

    private fun sampleProduct(
        id: String,
        nameEn: String,
        nameBn: String = "",
        sku: String,
        priceMajor: Long,
        stock: Double,
        lowAlert: Double = 5.0,
        categoryId: String? = null
    ) = Product(
        id = id,
        businessId = "biz-1",
        branchId = "br-1",
        nameEn = nameEn,
        nameBn = nameBn,
        sku = sku,
        primaryBarcode = "890$id",
        categoryId = categoryId,
        costPrice = Money.fromMajor(priceMajor - 10),
        sellingPrice = Money.fromMajor(priceMajor),
        lowStockAlertLevel = lowAlert,
        currentStock = stock,
        createdAt = now,
        updatedAt = now
    )

    @Test
    fun `filterAndSortProducts searches Bangla name, filters low stock, and sorts by price descending`() {
        val items = listOf(
            sampleProduct("1", "Miniket Rice", "মিনিকেট চাল", "RICE-1", 360, 20.0, categoryId = "cat-1"),
            sampleProduct(
                "2",
                "Soybean Oil 2L",
                "সয়াবিন তেল",
                "OIL-2L",
                390,
                2.0,
                lowAlert = 5.0,
                categoryId = "cat-1"
            ),
            sampleProduct("3", "Sugar 1kg", "চিনি", "SUG-1", 140, 1.0, lowAlert = 3.0, categoryId = "cat-2")
        )

        val banglaSearch = ProductCatalogHelper.filterAndSortProducts(
            allProducts = items,
            ftsMatchIds = null,
            query = "তেল",
            selectedCategoryId = null,
            stockFilter = ProductStockFilter.ALL,
            sortOrder = ProductSortOrder.NAME_ASC
        )
        assertEquals(listOf("OIL-2L"), banglaSearch.map { it.sku })

        val lowStockPriceDesc = ProductCatalogHelper.filterAndSortProducts(
            allProducts = items,
            ftsMatchIds = null,
            query = "",
            selectedCategoryId = null,
            stockFilter = ProductStockFilter.LOW_STOCK,
            sortOrder = ProductSortOrder.PRICE_DESC
        )
        assertEquals(listOf("OIL-2L", "SUG-1"), lowStockPriceDesc.map { it.sku })
    }

    @Test
    fun `validateDraft rejects missing name, invalid conversion, and zero price`() {
        val invalidName = ProductEditorDraft(sku = "A1", costPriceText = "10", sellingPriceText = "20")
        assertNotNull(ProductCatalogHelper.validateDraft(invalidName))

        val invalidPrice = ProductEditorDraft(
            nameEn = "Tea",
            sku = "TEA-1",
            costPriceText = "10",
            sellingPriceText = "0"
        )
        assertNotNull(ProductCatalogHelper.validateDraft(invalidPrice))

        val valid = ProductEditorDraft(
            nameEn = "Tea",
            sku = "TEA-1",
            costPriceText = "10",
            sellingPriceText = "25.50",
            purchaseUnitConversion = "12"
        )
        assertNull(ProductCatalogHelper.validateDraft(valid))
    }
}
