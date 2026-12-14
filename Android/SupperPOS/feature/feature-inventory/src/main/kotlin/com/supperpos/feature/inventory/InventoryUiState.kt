package com.supperpos.feature.inventory

import com.supperpos.core.model.Branch
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBatch
import com.supperpos.core.model.StockCount
import com.supperpos.core.model.StockMovement
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.StockTransfer

enum class InventoryTab {
    STOCK,
    MOVEMENTS,
    BATCHES,
    COUNTS,
    TRANSFERS
}

enum class StockFilter {
    ALL,
    LOW_STOCK,
    OUT_OF_STOCK
}

data class StockCountDraftLine(
    val productId: String,
    val productName: String,
    val systemQuantity: Double,
    val countedText: String
)

data class InventoryUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val currencySymbol: String = "৳",
    val selectedTab: InventoryTab = InventoryTab.STOCK,
    val stockFilter: StockFilter = StockFilter.ALL,
    val searchQuery: String = "",
    val products: List<Product> = emptyList(),
    val filteredProducts: List<Product> = emptyList(),
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val movements: List<StockMovement> = emptyList(),
    val batches: List<ProductBatch> = emptyList(),
    val stockCounts: List<StockCount> = emptyList(),
    val transfers: List<StockTransfer> = emptyList(),
    val otherBranches: List<Branch> = emptyList(),
    val adjustTargetProduct: Product? = null,
    val showStockCountDialog: Boolean = false,
    val draftCountLines: List<StockCountDraftLine> = emptyList(),
    val showTransferDialog: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class InventoryCallbacks(
    val onSelectTab: (InventoryTab) -> Unit = {},
    val onSelectFilter: (StockFilter) -> Unit = {},
    val onSearchChange: (String) -> Unit = {},
    val onOpenAdjust: (Product) -> Unit = {},
    val onDismissAdjust: () -> Unit = {},
    val onSubmitAdjust: (Product, StockMovementType, String, String) -> Unit = { _, _, _, _ -> },
    val onOpenStockCount: () -> Unit = {},
    val onDismissStockCount: () -> Unit = {},
    val onUpdateCountLine: (String, String) -> Unit = { _, _ -> },
    val onSubmitStockCount: (String) -> Unit = {},
    val onOpenTransfer: () -> Unit = {},
    val onDismissTransfer: () -> Unit = {},
    val onSubmitTransfer: (String, Product, String, String) -> Unit = { _, _, _, _ -> },
    val onReceiveTransfer: (String) -> Unit = {},
    val onClearMessages: () -> Unit = {}
)
