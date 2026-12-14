package com.supperpos.feature.products

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.auth.VerifyManagerOverrideUseCase
import com.supperpos.core.data.catalog.ProductBulkImportExportUseCase
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferences
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Permission
import com.supperpos.core.model.PermissionCheckResult
import com.supperpos.core.model.PermissionChecker
import com.supperpos.core.model.Product
import com.supperpos.core.model.Role
import com.supperpos.core.model.UnitOfMeasure
import com.supperpos.core.printing.BarcodeLabelPdfGenerator
import com.supperpos.core.printing.LabelPaperFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ProductsViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val staffRepository: StaffRepository,
    private val auditLogRepository: AuditLogRepository,
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val verifyManagerOverrideUseCase: VerifyManagerOverrideUseCase,
    private val bulkImportExportUseCase: ProductBulkImportExportUseCase,
    private val barcodeLabelPdfGenerator: BarcodeLabelPdfGenerator,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductsUiState())
    val uiState: StateFlow<ProductsUiState> = _uiState.asStateFlow()

    private val ftsMatchIds = MutableStateFlow<Set<String>?>(null)
    private var catalogJob: Job? = null
    private var variantsJob: Job? = null
    private var rolesSnapshot: List<Role> = emptyList()
    private var currentRoleId: String = ""

    init {
        observeSession()
    }

    fun onEvent(event: ProductsUiEvent) {
        when (event) {
            is ProductsUiEvent.SearchChanged -> handleSearchChanged(event.query)
            is ProductsUiEvent.OpenNewProduct -> openNewProduct()
            is ProductsUiEvent.OpenEditProduct -> openEditProduct(event.product)
            is ProductsUiEvent.SaveProduct -> saveProduct()
            is ProductsUiEvent.SaveVariant -> saveVariant(event)
            is ProductsUiEvent.DeleteVariant -> deleteVariant(event.variantId)
            is ProductsUiEvent.ConfirmDeleteProduct -> confirmDeleteProduct()
            is ProductsUiEvent.SaveCategory,
            is ProductsUiEvent.ConfirmDeleteCategory,
            is ProductsUiEvent.SaveUnit,
            is ProductsUiEvent.SaveBrand -> handleMetadataMutation(event)
            is ProductsUiEvent.ImportCsv -> importSpreadsheet(event.content.toByteArray(StandardCharsets.UTF_8), false)
            is ProductsUiEvent.ImportXlsx -> importSpreadsheet(event.bytes, true)
            is ProductsUiEvent.SubmitManagerOverride -> submitManagerOverride(event.pin)
            else -> handleSimpleStateEvent(event)
        }
    }

    suspend fun buildExportPayload(kind: ExportPayloadKind): ByteArray? =
        CatalogCrudActions.buildExportBytes(kind, _uiState.value, bulkImportExportUseCase)

    fun printBarcodeLabels(
        context: Context,
        selections: List<Pair<Product, Int>>,
        format: LabelPaperFormat,
        launchSystemPrint: Boolean,
        shareTitle: String
    ) {
        val s = _uiState.value
        runCatching {
            ProductFileActions.generateBarcodePdfAndDispatch(
                context = context,
                pdfGenerator = barcodeLabelPdfGenerator,
                productsWithCopies = selections,
                format = format,
                currencySymbol = s.currencySymbol,
                useBanglaDigits = s.useBanglaDigits,
                launchSystemPrint = launchSystemPrint,
                shareTitle = shareTitle
            )
        }.onSuccess {
            _uiState.update { it.copy(showLabelPrintDialog = false, snackbarMessage = "Barcode PDF generated") }
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "Failed to generate barcode PDF") }
        }
    }

    private fun observeSession() {
        viewModelScope.launch {
            appPreferencesDataSource.preferences.collect { prefs ->
                val branchId = prefs.branchId.ifBlank { return@collect }
                currentRoleId = prefs.currentUserId
                    .takeIf { it.isNotBlank() }
                    ?.let { staffRepository.getUser(it)?.roleId.orEmpty() }
                    .orEmpty()
                _uiState.update {
                    it.copy(
                        businessId = prefs.businessId,
                        branchId = branchId,
                        deviceId = prefs.deviceId,
                        currentUserId = prefs.currentUserId,
                        currencySymbol = prefs.currencySymbol,
                        useBanglaDigits = prefs.useBanglaDigits
                    )
                }
                bindBranchCatalog(prefs)
            }
        }
    }

    private fun bindBranchCatalog(prefs: AppPreferences) {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            val branchId = prefs.branchId
            combine(
                catalogRepository.observeProducts(branchId),
                catalogRepository.observeCategories(branchId),
                catalogRepository.observeBrands(branchId),
                catalogRepository.observeUnits(branchId),
                catalogRepository.observeTaxRates(branchId),
                staffRepository.observeRoles(prefs.businessId)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                CatalogSnapshot(
                    products = values[0] as List<Product>,
                    categories = values[1] as List<Category>,
                    brands = values[2] as List<Brand>,
                    units = values[3] as List<UnitOfMeasure>,
                    taxRates = values[4] as List<com.supperpos.core.model.TaxRate>,
                    roles = values[5] as List<Role>
                )
            }.collect { snap ->
                rolesSnapshot = snap.roles
                val role = snap.roles.firstOrNull { it.id == currentRoleId }
                val canEdit = role == null || PermissionChecker.hasPermission(role, Permission.PRODUCT_EDIT)
                _uiState.update { cur ->
                    val filtered = ProductCatalogHelper.filterAndSortProducts(
                        allProducts = snap.products,
                        ftsMatchIds = ftsMatchIds.value,
                        query = cur.searchQuery,
                        selectedCategoryId = cur.selectedCategoryId,
                        stockFilter = cur.stockFilter,
                        sortOrder = cur.sortOrder
                    )
                    cur.copy(
                        isLoading = false,
                        canEditProducts = canEdit,
                        allProducts = snap.products,
                        filteredProducts = filtered,
                        categories = snap.categories,
                        brands = snap.brands,
                        units = snap.units,
                        taxRates = snap.taxRates
                    )
                }
            }
        }
    }

    private fun handleSimpleStateEvent(event: ProductsUiEvent) {
        if (event is ProductsUiEvent.DismissProductEditor) {
            variantsJob?.cancel()
        }
        _uiState.update { cur ->
            val next = CatalogCrudActions.reduceSimpleUiEvent(cur, event)
            next.copy(
                filteredProducts = ProductCatalogHelper.filterAndSortProducts(
                    allProducts = next.allProducts,
                    ftsMatchIds = ftsMatchIds.value,
                    query = next.searchQuery,
                    selectedCategoryId = next.selectedCategoryId,
                    stockFilter = next.stockFilter,
                    sortOrder = next.sortOrder
                )
            )
        }
    }

    private fun handleSearchChanged(query: String) {
        _uiState.update { cur ->
            val filtered = ProductCatalogHelper.filterAndSortProducts(
                allProducts = cur.allProducts,
                ftsMatchIds = if (query.isBlank()) null else ftsMatchIds.value,
                query = query,
                selectedCategoryId = cur.selectedCategoryId,
                stockFilter = cur.stockFilter,
                sortOrder = cur.sortOrder
            )
            cur.copy(searchQuery = query, filteredProducts = filtered)
        }
        viewModelScope.launch {
            val branchId = _uiState.value.branchId
            if (query.isBlank() || branchId.isBlank()) {
                ftsMatchIds.value = null
            } else {
                val hits = catalogRepository.searchProducts(branchId, query, limit = 200)
                ftsMatchIds.value = hits.map { it.id }.toSet()
                _uiState.update { cur ->
                    cur.copy(
                        filteredProducts = ProductCatalogHelper.filterAndSortProducts(
                            allProducts = cur.allProducts,
                            ftsMatchIds = ftsMatchIds.value,
                            query = cur.searchQuery,
                            selectedCategoryId = cur.selectedCategoryId,
                            stockFilter = cur.stockFilter,
                            sortOrder = cur.sortOrder
                        )
                    )
                }
            }
        }
    }

    private fun openNewProduct() {
        val state = _uiState.value
        val defaultUnitId = state.units.firstOrNull()?.id
        val defaultTaxId = state.taxRates.firstOrNull { it.isDefault }?.id
        variantsJob?.cancel()
        _uiState.update {
            it.copy(
                editorDraft = ProductEditorDraft(
                    unitId = defaultUnitId,
                    taxRateId = defaultTaxId,
                    categoryId = state.selectedCategoryId
                ),
                editingVariants = emptyList(),
                errorMessage = null
            )
        }
    }

    private fun openEditProduct(product: Product) {
        variantsJob?.cancel()
        variantsJob = viewModelScope.launch {
            catalogRepository.observeVariants(product.id).collect { variants ->
                _uiState.update { it.copy(editingVariants = variants) }
            }
        }
        viewModelScope.launch {
            val barcodes = catalogRepository.getBarcodesForProduct(product.id)
            _uiState.update {
                it.copy(
                    editorDraft = ProductCatalogHelper.toDraft(product, barcodes),
                    errorMessage = null
                )
            }
        }
    }

    private fun saveProduct() {
        val state = _uiState.value
        val draft = state.editorDraft ?: return
        val error = ProductCatalogHelper.validateDraft(draft)
        if (error != null) {
            _uiState.update { it.copy(errorMessage = error) }
            return
        }
        executeWithProductPermission(
            title = if (draft.id == null) "Create product" else "Update product",
            reason = "Editing products requires manager approval"
        ) { approverId ->
            val now = timeProvider.nowMillis()
            val (product, extraBarcodes, openingStock) = ProductCatalogHelper.buildProductFromDraft(draft, state, now)
            catalogRepository.saveProduct(
                product = product,
                additionalBarcodes = extraBarcodes,
                initialStock = openingStock,
                deviceId = state.deviceId,
                userId = state.currentUserId,
                replaceAdditionalBarcodes = draft.id != null
            )
            auditLogRepository.record(
                ProductCatalogHelper.auditLog(
                    state = state,
                    now = now,
                    action = if (draft.id == null) "PRODUCT_CREATED" else "PRODUCT_UPDATED",
                    entityType = "products",
                    entityId = product.id,
                    approverId = approverId
                )
            )
            variantsJob?.cancel()
            _uiState.update {
                it.copy(
                    editorDraft = null,
                    editingVariants = emptyList(),
                    snackbarMessage = "Saved ${product.nameEn}",
                    errorMessage = null
                )
            }
        }
    }

    private fun saveVariant(event: ProductsUiEvent.SaveVariant) {
        val state = _uiState.value
        val sell = Money.parseMajorOrNull(event.sellText)
        val cost = Money.parseMajorOrNull(event.costText)
        val invalid = listOf(
            state.editorDraft?.id == null,
            event.name.isBlank(),
            event.sku.isBlank(),
            cost == null,
            sell == null || sell.minorUnits <= 0L
        ).any { it }
        if (invalid) {
            _uiState.update { it.copy(errorMessage = "Variant requires name, SKU, and valid price") }
            return
        }
        executeWithProductPermission("Save variant", "Editing product variants requires manager approval") { _ ->
            val name = CatalogCrudActions.saveVariant(event, state, catalogRepository, timeProvider)
            _uiState.update { it.copy(snackbarMessage = "Saved variant $name") }
        }
    }

    private fun deleteVariant(variantId: String) {
        val state = _uiState.value
        executeWithProductPermission("Delete variant", "Deleting variants requires manager approval") { _ ->
            catalogRepository.softDeleteVariant(variantId, state.branchId, state.deviceId, state.currentUserId)
            _uiState.update { it.copy(snackbarMessage = "Variant deleted") }
        }
    }

    private fun confirmDeleteProduct() {
        val state = _uiState.value
        val target = state.pendingDeleteProduct ?: return
        executeWithProductPermission("Delete product", "Deleting products requires manager approval") { approverId ->
            val now = timeProvider.nowMillis()
            catalogRepository.softDeleteProduct(target.id, state.branchId, state.deviceId, state.currentUserId)
            auditLogRepository.record(
                ProductCatalogHelper.auditLog(state, now, "PRODUCT_DELETED", "products", target.id, approverId)
            )
            _uiState.update { it.copy(pendingDeleteProduct = null, snackbarMessage = "Deleted ${target.nameEn}") }
        }
    }

    private fun handleMetadataMutation(event: ProductsUiEvent) {
        val state = _uiState.value
        when (event) {
            is ProductsUiEvent.SaveCategory -> if (event.nameEn.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Category name is required") }
            } else {
                executeWithProductPermission("Save category", "Managing categories requires manager approval") { _ ->
                    val name = CatalogCrudActions.saveCategory(event, state, catalogRepository, timeProvider)
                    _uiState.update {
                        it.copy(showCategoryDialog = false, editingCategory = null, snackbarMessage = "Saved $name")
                    }
                }
            }
            is ProductsUiEvent.ConfirmDeleteCategory -> {
                val category = state.pendingDeleteCategory ?: return
                executeWithProductPermission("Delete category", "Deleting categories requires manager approval") { _ ->
                    catalogRepository.softDeleteCategory(
                        category.id,
                        state.branchId,
                        state.deviceId,
                        state.currentUserId
                    )
                    _uiState.update {
                        it.copy(pendingDeleteCategory = null, snackbarMessage = "Deleted ${category.nameEn}")
                    }
                }
            }
            is ProductsUiEvent.SaveUnit -> if (event.name.isBlank() || event.shortName.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Unit name and short name are required") }
            } else {
                executeWithProductPermission("Save unit", "Managing units requires manager approval") { _ ->
                    val name = CatalogCrudActions.saveUnit(event, state, catalogRepository, timeProvider)
                    _uiState.update {
                        it.copy(showUnitDialog = false, editingUnit = null, snackbarMessage = "Saved $name")
                    }
                }
            }
            is ProductsUiEvent.SaveBrand -> if (event.name.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Brand name is required") }
            } else {
                executeWithProductPermission("Save brand", "Managing brands requires manager approval") { _ ->
                    val name = CatalogCrudActions.saveBrand(event, state, catalogRepository, timeProvider)
                    _uiState.update {
                        it.copy(showBrandDialog = false, editingBrand = null, snackbarMessage = "Saved $name")
                    }
                }
            }
            else -> Unit
        }
    }

    private fun importSpreadsheet(bytes: ByteArray, isXlsx: Boolean) {
        val state = _uiState.value
        executeWithProductPermission("Bulk import products", "Bulk import requires manager approval") { approverId ->
            val result = if (isXlsx) {
                bulkImportExportUseCase.importFromXlsx(
                    bytes,
                    state.businessId,
                    state.branchId,
                    state.deviceId,
                    state.currentUserId
                )
            } else {
                bulkImportExportUseCase.importFromCsv(
                    String(bytes, StandardCharsets.UTF_8),
                    state.businessId,
                    state.branchId,
                    state.deviceId,
                    state.currentUserId
                )
            }
            auditLogRepository.record(
                ProductCatalogHelper.auditLog(
                    state = state,
                    now = timeProvider.nowMillis(),
                    action = "BULK_PRODUCT_IMPORT",
                    entityType = "products",
                    entityId = "import_${result.importedCount}",
                    approverId = approverId
                )
            )
            _uiState.update {
                it.copy(
                    importResult = result,
                    snackbarMessage = "Imported ${result.importedCount} products (${result.failedCount} errors)"
                )
            }
        }
    }

    private fun submitManagerOverride(pin: String) {
        val state = _uiState.value
        val pending = state.pendingOverride ?: return
        viewModelScope.launch {
            val res = verifyManagerOverrideUseCase(
                businessId = state.businessId,
                branchId = state.branchId,
                deviceId = state.deviceId,
                actorUserId = state.currentUserId,
                requiredPermission = Permission.PRODUCT_EDIT,
                approverPin = pin,
                entityType = "products",
                entityId = state.editorDraft?.id ?: "catalog",
                reason = pending.reason
            )
            when (res) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(pendingOverride = null) }
                    pending.onApproved(res.data.id)
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(pendingOverride = pending.copy(errorMessage = res.message))
                }
            }
        }
    }

    private fun executeWithProductPermission(
        title: String,
        reason: String,
        block: suspend (approverId: String?) -> Unit
    ) {
        val role = rolesSnapshot.firstOrNull { it.id == currentRoleId }
        val result = role?.let { PermissionChecker.checkAction(it, Permission.PRODUCT_EDIT) }
            ?: PermissionCheckResult.Granted
        when (result) {
            is PermissionCheckResult.Granted -> viewModelScope.launch { block(null) }
            is PermissionCheckResult.RequiresManagerOverride -> _uiState.update {
                it.copy(
                    pendingOverride = PendingProductOverride(
                        title = title,
                        reason = reason,
                        onApproved = { approverId -> block(approverId) }
                    )
                )
            }
        }
    }
}

private data class CatalogSnapshot(
    val products: List<Product>,
    val categories: List<Category>,
    val brands: List<Brand>,
    val units: List<UnitOfMeasure>,
    val taxRates: List<com.supperpos.core.model.TaxRate>,
    val roles: List<Role>
)
