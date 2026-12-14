package com.supperpos.feature.purchases

import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Product
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.Supplier
import com.supperpos.core.model.SupplierLedgerEntry

enum class PurchasesTab {
    PURCHASES,
    SUPPLIERS
}

data class SupplierEditorState(
    val id: String? = null,
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val openingBalanceText: String = "0"
)

data class PurchaseDraftLine(
    val productId: String,
    val productName: String,
    val qtyText: String = "1",
    val unitCostText: String = "0",
    val batchNumber: String = "",
    val expiryDaysText: String = ""
)

data class PurchaseFormSubmit(
    val supplierId: String,
    val referenceNumber: String,
    val receiveImmediately: Boolean,
    val paidAmountText: String,
    val method: PaymentMethod,
    val note: String,
    val lines: List<PurchaseDraftLine>
)

data class PurchasesUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val currencySymbol: String = "৳",
    val useBanglaDigits: Boolean = false,
    val costingMethod: CostingMethod = CostingMethod.WEIGHTED_AVERAGE,
    val selectedTab: PurchasesTab = PurchasesTab.PURCHASES,
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val products: List<Product> = emptyList(),
    val editingSupplier: SupplierEditorState? = null,
    val showCreatePurchaseDialog: Boolean = false,
    val selectedSupplierLedgerOwner: Supplier? = null,
    val supplierLedger: List<SupplierLedgerEntry> = emptyList(),
    val payingSupplier: Supplier? = null,
    val selectedPurchaseDetails: Purchase? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class PurchasesCallbacks(
    val onSelectTab: (PurchasesTab) -> Unit = {},
    val onOpenAddSupplier: () -> Unit = {},
    val onOpenEditSupplier: (Supplier) -> Unit = {},
    val onDismissSupplierDialog: () -> Unit = {},
    val onSaveSupplier: (SupplierEditorState) -> Unit = {},
    val onOpenSupplierLedger: (Supplier) -> Unit = {},
    val onDismissSupplierLedger: () -> Unit = {},
    val onOpenPaySupplier: (Supplier) -> Unit = {},
    val onDismissPaySupplier: () -> Unit = {},
    val onSubmitSupplierPayment: (Supplier, String, PaymentMethod, String) -> Unit = { _, _, _, _ -> },
    val onOpenCreatePurchase: () -> Unit = {},
    val onDismissCreatePurchase: () -> Unit = {},
    val onSubmitPurchase: (PurchaseFormSubmit) -> Unit = {},
    val onSelectPurchase: (String) -> Unit = {},
    val onDismissPurchaseDetails: () -> Unit = {},
    val onReceivePurchase: (Purchase, String, PaymentMethod) -> Unit = { _, _, _ -> },
    val onReturnPurchaseFull: (Purchase, String) -> Unit = { _, _ -> },
    val onClearMessages: () -> Unit = {}
)
