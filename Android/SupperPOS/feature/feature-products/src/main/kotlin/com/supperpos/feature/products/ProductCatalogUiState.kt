package com.supperpos.feature.products

import com.supperpos.core.data.catalog.ProductImportResult
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure

enum class ProductsTab {
    PRODUCTS,
    CATEGORIES,
    UNITS_AND_BRANDS
}

enum class ProductStockFilter {
    ALL,
    LOW_STOCK,
    INACTIVE
}

enum class ProductSortOrder {
    NAME_ASC,
    PRICE_DESC,
    STOCK_ASC
}

data class ProductEditorDraft(
    val id: String? = null,
    val nameEn: String = "",
    val nameBn: String = "",
    val sku: String = "",
    val primaryBarcode: String = "",
    val additionalBarcodes: List<String> = emptyList(),
    val categoryId: String? = null,
    val brandId: String? = null,
    val unitId: String? = null,
    val purchaseUnitId: String? = null,
    val purchaseUnitConversion: String = "1",
    val taxRateId: String? = null,
    val costPriceText: String = "",
    val sellingPriceText: String = "",
    val wholesalePriceText: String = "",
    val mrpText: String = "",
    val openingStockText: String = "0",
    val lowStockAlertText: String = "5",
    val trackStock: Boolean = true,
    val trackBatchExpiry: Boolean = false,
    val isActive: Boolean = true,
    val imageUri: String? = null,
    val createdAt: Long? = null
)

data class PendingProductOverride(
    val title: String,
    val reason: String,
    val errorMessage: String? = null,
    val onApproved: suspend (approverId: String) -> Unit
)

data class ProductsUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val currencySymbol: String = "৳",
    val useBanglaDigits: Boolean = false,
    val canEditProducts: Boolean = true,
    val selectedTab: ProductsTab = ProductsTab.PRODUCTS,
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val stockFilter: ProductStockFilter = ProductStockFilter.ALL,
    val sortOrder: ProductSortOrder = ProductSortOrder.NAME_ASC,
    val allProducts: List<Product> = emptyList(),
    val filteredProducts: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val brands: List<Brand> = emptyList(),
    val units: List<UnitOfMeasure> = emptyList(),
    val taxRates: List<TaxRate> = emptyList(),
    val editorDraft: ProductEditorDraft? = null,
    val editingVariants: List<ProductVariant> = emptyList(),
    val editingCategory: Category? = null,
    val showCategoryDialog: Boolean = false,
    val showUnitDialog: Boolean = false,
    val editingUnit: UnitOfMeasure? = null,
    val showBrandDialog: Boolean = false,
    val editingBrand: Brand? = null,
    val pendingDeleteProduct: Product? = null,
    val pendingDeleteCategory: Category? = null,
    val showImportExportDialog: Boolean = false,
    val importResult: ProductImportResult? = null,
    val showLabelPrintDialog: Boolean = false,
    val pendingOverride: PendingProductOverride? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface ProductsUiEvent {
    data class SelectTab(val tab: ProductsTab) : ProductsUiEvent
    data class SearchChanged(val query: String) : ProductsUiEvent
    data class SelectCategoryFilter(val categoryId: String?) : ProductsUiEvent
    data class SelectStockFilter(val filter: ProductStockFilter) : ProductsUiEvent
    data class SelectSortOrder(val order: ProductSortOrder) : ProductsUiEvent
    data object OpenNewProduct : ProductsUiEvent
    data class OpenEditProduct(val product: Product) : ProductsUiEvent
    data class UpdateDraft(val transform: (ProductEditorDraft) -> ProductEditorDraft) : ProductsUiEvent
    data object DismissProductEditor : ProductsUiEvent
    data object SaveProduct : ProductsUiEvent
    data class SaveVariant(
        val id: String?,
        val name: String,
        val sku: String,
        val barcode: String,
        val costText: String,
        val sellText: String,
        val openingStockText: String,
        val isActive: Boolean
    ) : ProductsUiEvent
    data class DeleteVariant(val variantId: String) : ProductsUiEvent
    data class RequestDeleteProduct(val product: Product) : ProductsUiEvent
    data object DismissDeleteProduct : ProductsUiEvent
    data object ConfirmDeleteProduct : ProductsUiEvent
    data class OpenCategoryEditor(val category: Category?) : ProductsUiEvent
    data object DismissCategoryEditor : ProductsUiEvent
    data class SaveCategory(val id: String?, val nameEn: String, val nameBn: String, val sortOrder: Int) :
        ProductsUiEvent
    data class RequestDeleteCategory(val category: Category) : ProductsUiEvent
    data object DismissDeleteCategory : ProductsUiEvent
    data object ConfirmDeleteCategory : ProductsUiEvent
    data class OpenUnitEditor(val unit: UnitOfMeasure?) : ProductsUiEvent
    data object DismissUnitEditor : ProductsUiEvent
    data class SaveUnit(val id: String?, val name: String, val shortName: String, val allowDecimal: Boolean) :
        ProductsUiEvent
    data class OpenBrandEditor(val brand: Brand?) : ProductsUiEvent
    data object DismissBrandEditor : ProductsUiEvent
    data class SaveBrand(val id: String?, val name: String, val isActive: Boolean) : ProductsUiEvent
    data class SetImportExportVisible(val visible: Boolean) : ProductsUiEvent
    data class ImportCsv(val content: String) : ProductsUiEvent
    data class ImportXlsx(val bytes: ByteArray) : ProductsUiEvent
    data class SetLabelPrintVisible(val visible: Boolean) : ProductsUiEvent
    data class SubmitManagerOverride(val pin: String) : ProductsUiEvent
    data object DismissManagerOverride : ProductsUiEvent
    data class ShowMessage(val message: String) : ProductsUiEvent
    data class ShowError(val message: String) : ProductsUiEvent
    data object ClearMessages : ProductsUiEvent
}
