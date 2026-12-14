package com.supperpos.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.supperpos.core.common.Money
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.UnitOfMeasure
import com.supperpos.core.printing.BarcodeLabelItem
import com.supperpos.core.printing.BarcodeLabelPdfGenerator
import com.supperpos.core.printing.LabelPaperFormat
import com.supperpos.feature.products.ProductEditorDraft
import com.supperpos.feature.products.ProductsScreenContent
import com.supperpos.feature.products.ProductsUiEvent
import com.supperpos.feature.products.ProductsUiState
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class Phase4ProductsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun createSearchAndEditProductInProductsScreen() {
        val now = 1_760_000_000_000L
        val seedCategory = Category("cat-1", "biz-1", "br-1", "Beverages", "পানীয়", 1, true, now, now)
        val seedUnit = UnitOfMeasure("unit-1", "biz-1", "Piece", "pcs", false, now, now)
        val existingProduct = Product(
            id = "p-existing",
            businessId = "biz-1",
            branchId = "br-1",
            nameEn = "Mineral Water 500ml",
            sku = "WAT-500",
            primaryBarcode = "890111222333",
            categoryId = seedCategory.id,
            unitId = seedUnit.id,
            costPrice = Money.fromMajor(12),
            sellingPrice = Money.fromMajor(20),
            currentStock = 30.0,
            createdAt = now,
            updatedAt = now
        )

        composeRule.setContent {
            SupperPosTheme {
                var uiState by remember {
                    mutableStateOf(
                        ProductsUiState(
                            isLoading = false,
                            businessId = "biz-1",
                            branchId = "br-1",
                            categories = listOf(seedCategory),
                            units = listOf(seedUnit),
                            allProducts = listOf(existingProduct),
                            filteredProducts = listOf(existingProduct)
                        )
                    )
                }
                ProductsScreenContent(
                    state = uiState,
                    onEvent = { event ->
                        uiState = reduceTestProductsState(uiState, event, now)
                    },
                    onExportPayload = {},
                    onPrintLabels = { _, _, _ -> }
                )
            }
        }

        // 1. Create product
        composeRule.onNodeWithTag("fab_products_add").performClick()
        composeRule.onNodeWithTag("input_product_name_en").performTextInput("Ispahani Tea 400g")
        composeRule.onNodeWithTag("input_product_sku").performTextInput("TEA-400")
        composeRule.onNodeWithTag("input_product_barcode").performTextInput("890987654321")
        composeRule.onNodeWithTag("input_product_cost").performTextInput("180")
        composeRule.onNodeWithTag("input_product_sell").performTextInput("220")
        composeRule.onNodeWithTag("btn_save_product").performClick()

        composeRule.onNodeWithText("Ispahani Tea 400g").assertIsDisplayed()

        // 2. Search for created product
        composeRule.onNodeWithTag("products_search_field").performTextInput("TEA-400")
        composeRule.onNodeWithTag("product_card_TEA-400").assertIsDisplayed()

        // 3. Edit product name
        composeRule.onNodeWithTag("product_card_TEA-400").performClick()
        composeRule.onNodeWithTag("input_product_name_en").performTextReplacement("Ispahani Mirzapore Tea 400g")
        composeRule.onNodeWithTag("btn_save_product").performClick()

        composeRule.onNodeWithText("Ispahani Mirzapore Tea 400g").assertIsDisplayed()
    }

    @Test
    fun barcodeLabelPdfGeneratorProducesValidA4AndThermalPdfFiles() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val generator = BarcodeLabelPdfGenerator()
        val items = listOf(
            BarcodeLabelItem(
                title = "Miniket Rice 5kg",
                subtitle = "মিনিকেট চাল",
                priceText = "৳ 360.00",
                barcodeValue = "8901234567890",
                copies = 25
            )
        )

        val a4File = File(context.cacheDir, "test_labels_a4.pdf")
        generator.generateToFile(items, LabelPaperFormat.A4_SHEET, a4File)
        assertTrue(a4File.exists() && a4File.length() > 500)
        assertTrue(a4File.readBytes().copyOfRange(0, 4).decodeToString() == "%PDF")

        val thermalFile = File(context.cacheDir, "test_labels_58mm.pdf")
        generator.generateToFile(items.take(1).map { it.copy(copies = 2) }, LabelPaperFormat.THERMAL_58MM, thermalFile)
        assertTrue(thermalFile.exists() && thermalFile.length() > 300)
        assertTrue(thermalFile.readBytes().copyOfRange(0, 4).decodeToString() == "%PDF")
    }
}

private fun reduceTestProductsState(cur: ProductsUiState, event: ProductsUiEvent, now: Long): ProductsUiState =
    when (event) {
        is ProductsUiEvent.OpenNewProduct -> cur.copy(editorDraft = ProductEditorDraft())
        is ProductsUiEvent.OpenEditProduct -> cur.copy(
            editorDraft = ProductEditorDraft(
                id = event.product.id,
                nameEn = event.product.nameEn,
                sku = event.product.sku,
                primaryBarcode = event.product.primaryBarcode,
                costPriceText = event.product.costPrice.toMajorBigDecimal().toPlainString(),
                sellingPriceText = event.product.sellingPrice.toMajorBigDecimal().toPlainString(),
                createdAt = event.product.createdAt
            )
        )
        is ProductsUiEvent.UpdateDraft -> cur.copy(editorDraft = cur.editorDraft?.let(event.transform))
        is ProductsUiEvent.DismissProductEditor -> cur.copy(editorDraft = null)
        is ProductsUiEvent.SaveProduct -> {
            val draft = cur.editorDraft ?: return cur
            val saved = Product(
                id = draft.id ?: "p-${cur.allProducts.size + 1}",
                businessId = cur.businessId,
                branchId = cur.branchId,
                nameEn = draft.nameEn.trim(),
                sku = draft.sku.trim(),
                primaryBarcode = draft.primaryBarcode.trim(),
                costPrice = Money.parseMajorOrNull(draft.costPriceText) ?: Money.ZERO,
                sellingPrice = Money.parseMajorOrNull(draft.sellingPriceText) ?: Money.ZERO,
                currentStock = draft.openingStockText.toDoubleOrNull() ?: 0.0,
                createdAt = now,
                updatedAt = now
            )
            val updatedList = cur.allProducts.filterNot { it.id == saved.id } + saved
            cur.copy(
                editorDraft = null,
                allProducts = updatedList,
                filteredProducts = updatedList.filter {
                    cur.searchQuery.isBlank() ||
                        it.sku.contains(cur.searchQuery, ignoreCase = true) ||
                        it.nameEn.contains(cur.searchQuery, ignoreCase = true)
                }
            )
        }
        is ProductsUiEvent.SearchChanged -> cur.copy(
            searchQuery = event.query,
            filteredProducts = cur.allProducts.filter {
                event.query.isBlank() ||
                    it.sku.contains(event.query, ignoreCase = true) ||
                    it.nameEn.contains(event.query, ignoreCase = true)
            }
        )
        else -> cur
    }
