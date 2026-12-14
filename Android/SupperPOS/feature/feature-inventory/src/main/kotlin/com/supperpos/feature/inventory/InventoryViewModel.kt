package com.supperpos.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.data.repository.AdjustStockRequest
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.InventoryRepository
import com.supperpos.core.data.repository.PostStockCountRequest
import com.supperpos.core.data.repository.SendTransferRequest
import com.supperpos.core.data.repository.StockCountLineInput
import com.supperpos.core.data.repository.TransferLineInput
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.Product
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.usecase.StockCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val catalogRepository: CatalogRepository,
    private val inventoryRepository: InventoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InventoryUiState())
    val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()
    private var branchJob: Job? = null

    init {
        observePreferences()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            appPreferencesDataSource.preferences.collect { prefs ->
                val branchId = prefs.branchId.ifBlank { return@collect }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        businessId = prefs.businessId,
                        branchId = branchId,
                        deviceId = prefs.deviceId,
                        currentUserId = prefs.currentUserId,
                        currencySymbol = prefs.currencySymbol
                    )
                }
                observeBranchInventory(prefs.businessId, branchId)
            }
        }
    }

    private fun observeBranchInventory(businessId: String, branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                catalogRepository.observeProducts(branchId),
                inventoryRepository.observeMovements(branchId),
                inventoryRepository.observeBatches(branchId),
                inventoryRepository.observeStockCounts(branchId),
                inventoryRepository.observeTransfers(branchId),
                businessRepository.observeBranches(businessId)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                InventoryBranchSnapshot(
                    products = values[0] as List<Product>,
                    movements = values[1] as List<com.supperpos.core.model.StockMovement>,
                    batches = values[2] as List<com.supperpos.core.model.ProductBatch>,
                    counts = values[3] as List<com.supperpos.core.model.StockCount>,
                    transfers = values[4] as List<com.supperpos.core.model.StockTransfer>,
                    branches = (values[5] as List<com.supperpos.core.model.Branch>).filterNot { it.id == branchId }
                )
            }.collect { snap ->
                _uiState.update { cur ->
                    cur.copy(
                        products = snap.products,
                        filteredProducts = applyFilter(snap.products, cur.stockFilter, cur.searchQuery),
                        lowStockCount = StockCalculator.findLowStockProducts(snap.products).size,
                        outOfStockCount = StockCalculator.findOutOfStockProducts(snap.products).size,
                        movements = snap.movements,
                        batches = snap.batches,
                        stockCounts = snap.counts,
                        transfers = snap.transfers,
                        otherBranches = snap.branches
                    )
                }
            }
        }
    }

    fun selectTab(tab: InventoryTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun selectFilter(filter: StockFilter) = _uiState.update { cur ->
        cur.copy(
            stockFilter = filter,
            filteredProducts = applyFilter(cur.products, filter, cur.searchQuery)
        )
    }

    fun updateSearch(query: String) = _uiState.update { cur ->
        cur.copy(
            searchQuery = query,
            filteredProducts = applyFilter(cur.products, cur.stockFilter, query)
        )
    }

    fun openAdjust(product: Product?) = _uiState.update { it.copy(adjustTargetProduct = product) }

    fun submitAdjustment(product: Product, type: StockMovementType, qtyText: String, reason: String) {
        val qty = qtyText.trim().toDoubleOrNull()
        if (qty == null || qty <= 0.0 || reason.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter positive quantity and reason") }
            return
        }
        val s = _uiState.value
        viewModelScope.launch {
            val res = inventoryRepository.recordAdjustment(
                AdjustStockRequest(
                    businessId = s.businessId,
                    branchId = s.branchId,
                    productId = product.id,
                    type = type,
                    quantity = qty,
                    unitCost = product.costPrice,
                    reason = reason,
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        adjustTargetProduct = null,
                        snackbarMessage = "Stock adjusted for ${product.nameEn}"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun openStockCount() {
        val drafts = _uiState.value.products.filter { it.trackStock }.map { p ->
            StockCountDraftLine(
                productId = p.id,
                productName = p.nameEn,
                systemQuantity = p.currentStock,
                countedText = p.currentStock.toString()
            )
        }
        _uiState.update { it.copy(showStockCountDialog = true, draftCountLines = drafts) }
    }

    fun dismissStockCount() = _uiState.update { it.copy(showStockCountDialog = false, draftCountLines = emptyList()) }

    fun updateCountLine(productId: String, text: String) {
        _uiState.update { cur ->
            cur.copy(
                draftCountLines = cur.draftCountLines.map { line ->
                    if (line.productId == productId) line.copy(countedText = text) else line
                }
            )
        }
    }

    fun submitStockCount(note: String) {
        val s = _uiState.value
        val lines = s.draftCountLines.mapNotNull { line ->
            val counted = line.countedText.trim().toDoubleOrNull() ?: return@mapNotNull null
            StockCountLineInput(productId = line.productId, countedQuantity = counted)
        }
        viewModelScope.launch {
            val res = inventoryRepository.postStockCount(
                PostStockCountRequest(
                    businessId = s.businessId,
                    branchId = s.branchId,
                    note = note,
                    items = lines,
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        showStockCountDialog = false,
                        draftCountLines = emptyList(),
                        snackbarMessage = "Stock count posted"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun openTransfer(visible: Boolean) = _uiState.update { it.copy(showTransferDialog = visible) }

    fun submitTransfer(toBranchId: String, product: Product, qtyText: String, note: String) {
        val qty = qtyText.trim().toDoubleOrNull()
        if (qty == null || qty <= 0.0 || toBranchId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Select destination branch and valid quantity") }
            return
        }
        val s = _uiState.value
        viewModelScope.launch {
            val res = inventoryRepository.sendStockTransfer(
                SendTransferRequest(
                    businessId = s.businessId,
                    fromBranchId = s.branchId,
                    toBranchId = toBranchId.trim(),
                    note = note,
                    items = listOf(
                        TransferLineInput(productId = product.id, quantity = qty, unitCost = product.costPrice)
                    ),
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        showTransferDialog = false,
                        snackbarMessage = "Stock transfer sent"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun receiveTransfer(transferId: String) {
        val s = _uiState.value
        viewModelScope.launch {
            val res = inventoryRepository.receiveStockTransfer(transferId, s.deviceId, s.currentUserId)
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(snackbarMessage = "Transfer received into branch stock")
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }

    private fun applyFilter(products: List<Product>, filter: StockFilter, query: String): List<Product> {
        val byStock = when (filter) {
            StockFilter.ALL -> products
            StockFilter.LOW_STOCK -> StockCalculator.findLowStockProducts(products)
            StockFilter.OUT_OF_STOCK -> StockCalculator.findOutOfStockProducts(products)
        }
        val q = query.trim()
        return if (q.isBlank()) {
            byStock
        } else {
            byStock.filter {
                it.nameEn.contains(q, ignoreCase = true) ||
                    it.nameBn.contains(q, ignoreCase = true) ||
                    it.sku.contains(q, ignoreCase = true) ||
                    it.primaryBarcode.contains(q, ignoreCase = true)
            }
        }
    }
}

private data class InventoryBranchSnapshot(
    val products: List<Product>,
    val movements: List<com.supperpos.core.model.StockMovement>,
    val batches: List<com.supperpos.core.model.ProductBatch>,
    val counts: List<com.supperpos.core.model.StockCount>,
    val transfers: List<com.supperpos.core.model.StockTransfer>,
    val branches: List<com.supperpos.core.model.Branch>
)
