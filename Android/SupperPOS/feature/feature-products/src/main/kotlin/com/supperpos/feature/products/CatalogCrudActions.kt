package com.supperpos.feature.products

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.catalog.ProductBulkImportExportUseCase
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.UnitOfMeasure
import java.nio.charset.StandardCharsets

enum class ExportPayloadKind(val fileName: String, val mimeType: String) {
    CSV_TEMPLATE("supperpos_products_template.csv", "text/csv"),
    XLSX_TEMPLATE(
        "supperpos_products_template.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    CATALOG_CSV("supperpos_products_export.csv", "text/csv"),
    CATALOG_XLSX(
        "supperpos_products_export.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    ERROR_REPORT_CSV("supperpos_import_errors.csv", "text/csv")
}

internal object CatalogCrudActions {

    suspend fun buildExportBytes(
        kind: ExportPayloadKind,
        state: ProductsUiState,
        useCase: ProductBulkImportExportUseCase
    ): ByteArray? = when (kind) {
        ExportPayloadKind.CSV_TEMPLATE -> useCase.generateCsvTemplate().toByteArray(StandardCharsets.UTF_8)
        ExportPayloadKind.XLSX_TEMPLATE -> useCase.generateXlsxTemplate()
        ExportPayloadKind.CATALOG_CSV ->
            useCase.exportProductsToCsv(state.branchId).toByteArray(StandardCharsets.UTF_8)
        ExportPayloadKind.CATALOG_XLSX -> useCase.exportProductsToXlsx(state.branchId)
        ExportPayloadKind.ERROR_REPORT_CSV ->
            state.importResult?.errors
                ?.takeIf { it.isNotEmpty() }
                ?.let { useCase.formatErrorReportCsv(it).toByteArray(StandardCharsets.UTF_8) }
    }

    suspend fun saveVariant(
        event: ProductsUiEvent.SaveVariant,
        state: ProductsUiState,
        catalogRepository: CatalogRepository,
        timeProvider: TimeProvider
    ): String {
        val productId = requireNotNull(state.editorDraft?.id)
        val now = timeProvider.nowMillis()
        val variant = ProductVariant(
            id = event.id ?: UuidV7.generate(now),
            productId = productId,
            businessId = state.businessId,
            branchId = state.branchId,
            name = event.name.trim(),
            sku = event.sku.trim(),
            barcode = event.barcode.trim(),
            costPrice = Money.parseMajorOrNull(event.costText) ?: Money.ZERO,
            sellingPrice = requireNotNull(Money.parseMajorOrNull(event.sellText)),
            isActive = event.isActive,
            createdAt = now,
            updatedAt = now
        )
        val initialStock = if (event.id == null) event.openingStockText.toDoubleOrNull() else null
        catalogRepository.saveVariant(variant, initialStock, state.deviceId, state.currentUserId)
        return variant.name
    }

    suspend fun saveCategory(
        event: ProductsUiEvent.SaveCategory,
        state: ProductsUiState,
        catalogRepository: CatalogRepository,
        timeProvider: TimeProvider
    ): String {
        val now = timeProvider.nowMillis()
        val category = Category(
            id = event.id ?: UuidV7.generate(now),
            businessId = state.businessId,
            branchId = state.branchId,
            nameEn = event.nameEn.trim(),
            nameBn = event.nameBn.trim(),
            sortOrder = event.sortOrder,
            createdAt = state.editingCategory?.createdAt ?: now,
            updatedAt = now
        )
        catalogRepository.saveCategory(category, state.deviceId, state.currentUserId)
        return category.nameEn
    }

    suspend fun saveUnit(
        event: ProductsUiEvent.SaveUnit,
        state: ProductsUiState,
        catalogRepository: CatalogRepository,
        timeProvider: TimeProvider
    ): String {
        val now = timeProvider.nowMillis()
        val unit = UnitOfMeasure(
            id = event.id ?: UuidV7.generate(now),
            businessId = state.businessId,
            name = event.name.trim(),
            shortName = event.shortName.trim(),
            allowDecimal = event.allowDecimal,
            createdAt = state.editingUnit?.createdAt ?: now,
            updatedAt = now
        )
        catalogRepository.saveUnit(unit, state.branchId, state.deviceId, state.currentUserId)
        return unit.shortName
    }

    suspend fun saveBrand(
        event: ProductsUiEvent.SaveBrand,
        state: ProductsUiState,
        catalogRepository: CatalogRepository,
        timeProvider: TimeProvider
    ): String {
        val now = timeProvider.nowMillis()
        val brand = Brand(
            id = event.id ?: UuidV7.generate(now),
            businessId = state.businessId,
            branchId = state.branchId,
            name = event.name.trim(),
            isActive = event.isActive,
            createdAt = state.editingBrand?.createdAt ?: now,
            updatedAt = now
        )
        catalogRepository.saveBrand(brand, state.branchId, state.deviceId, state.currentUserId)
        return brand.name
    }

    fun reduceSimpleUiEvent(cur: ProductsUiState, event: ProductsUiEvent): ProductsUiState = when (event) {
        is ProductsUiEvent.SelectTab -> cur.copy(selectedTab = event.tab)
        is ProductsUiEvent.SelectCategoryFilter -> cur.copy(selectedCategoryId = event.categoryId)
        is ProductsUiEvent.SelectStockFilter -> cur.copy(stockFilter = event.filter)
        is ProductsUiEvent.SelectSortOrder -> cur.copy(sortOrder = event.order)
        is ProductsUiEvent.UpdateDraft -> cur.copy(
            editorDraft = cur.editorDraft?.let(event.transform),
            errorMessage = null
        )
        is ProductsUiEvent.DismissProductEditor -> cur.copy(editorDraft = null, editingVariants = emptyList())
        is ProductsUiEvent.RequestDeleteProduct -> cur.copy(pendingDeleteProduct = event.product)
        is ProductsUiEvent.DismissDeleteProduct -> cur.copy(pendingDeleteProduct = null)
        else -> reduceDialogOrMessageEvent(cur, event)
    }

    private fun reduceDialogOrMessageEvent(cur: ProductsUiState, event: ProductsUiEvent): ProductsUiState =
        when (event) {
            is ProductsUiEvent.OpenCategoryEditor ->
                cur.copy(showCategoryDialog = true, editingCategory = event.category)
            is ProductsUiEvent.DismissCategoryEditor ->
                cur.copy(showCategoryDialog = false, editingCategory = null)
            is ProductsUiEvent.RequestDeleteCategory -> cur.copy(pendingDeleteCategory = event.category)
            is ProductsUiEvent.DismissDeleteCategory -> cur.copy(pendingDeleteCategory = null)
            is ProductsUiEvent.OpenUnitEditor -> cur.copy(showUnitDialog = true, editingUnit = event.unit)
            is ProductsUiEvent.DismissUnitEditor -> cur.copy(showUnitDialog = false, editingUnit = null)
            is ProductsUiEvent.OpenBrandEditor -> cur.copy(showBrandDialog = true, editingBrand = event.brand)
            is ProductsUiEvent.DismissBrandEditor -> cur.copy(showBrandDialog = false, editingBrand = null)
            else -> reduceOverlayOrMessageEvent(cur, event)
        }

    private fun reduceOverlayOrMessageEvent(cur: ProductsUiState, event: ProductsUiEvent): ProductsUiState =
        when (event) {
            is ProductsUiEvent.SetImportExportVisible -> cur.copy(showImportExportDialog = event.visible)
            is ProductsUiEvent.SetLabelPrintVisible -> cur.copy(showLabelPrintDialog = event.visible)
            is ProductsUiEvent.DismissManagerOverride -> cur.copy(pendingOverride = null)
            is ProductsUiEvent.ShowMessage -> cur.copy(snackbarMessage = event.message)
            is ProductsUiEvent.ShowError -> cur.copy(errorMessage = event.message)
            is ProductsUiEvent.ClearMessages -> cur.copy(snackbarMessage = null, errorMessage = null)
            else -> cur
        }
}
