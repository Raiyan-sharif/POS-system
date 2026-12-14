package com.supperpos.feature.sales

import com.supperpos.core.common.Money
import com.supperpos.core.model.Category
import com.supperpos.core.model.Coupon
import com.supperpos.core.model.Customer
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Permission
import com.supperpos.core.model.Product
import com.supperpos.core.model.RoundingModeOption
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.Shift
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.usecase.CartTotalsResult
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.ReturnLineRequest
import com.supperpos.core.model.usecase.ShiftSummaryReport
import com.supperpos.core.printing.ReceiptPdfFormat
import java.io.File

enum class SalesTab {
    SELL,
    HELD,
    HISTORY,
    SHIFT
}

data class SalesCartLine(
    val key: String,
    val productId: String,
    val variantId: String? = null,
    val name: String,
    val quantity: Double,
    val allowDecimal: Boolean,
    val baseUnitPrice: Money,
    val unitPrice: Money,
    val costPrice: Money,
    val discountType: DiscountType = DiscountType.FIXED_AMOUNT,
    val discountValue: Long = 0L,
    val taxRateBasisPoints: Int = 0,
    val trackStock: Boolean = true,
    val trackBatchExpiry: Boolean = false,
    val note: String = ""
)

data class PendingSalesOverride(
    val permission: Permission,
    val title: String,
    val reason: String,
    val entityId: String,
    val errorMessage: String? = null,
    val onApproved: suspend (approverId: String) -> Unit
)

data class PendingPdfDispatch(val file: File, val jobName: String, val shareOnly: Boolean)

data class SalesUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val shopName: String = "SupperPOS",
    val branchName: String = "",
    val branchCode: String = "BR1",
    val deviceId: String = "",
    val deviceCode: String = "D01",
    val currentUserId: String = "",
    val currencySymbol: String = "৳",
    val useBanglaDigits: Boolean = false,
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val roundingMode: RoundingModeOption = RoundingModeOption.NONE,
    val selectedTab: SalesTab = SalesTab.SELL,
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val allProducts: List<Product> = emptyList(),
    val filteredProducts: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val taxRates: List<TaxRate> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val activeShift: Shift? = null,
    val shiftSummary: ShiftSummaryReport? = null,
    val heldCarts: List<HeldCart> = emptyList(),
    val salesHistory: List<Sale> = emptyList(),
    val cartLines: List<SalesCartLine> = emptyList(),
    val attachedCustomer: Customer? = null,
    val cartDiscountType: DiscountType = DiscountType.FIXED_AMOUNT,
    val cartDiscountText: String = "",
    val couponCodeInput: String = "",
    val appliedCoupon: Coupon? = null,
    val serviceChargeText: String = "",
    val roundingOption: RoundingModeOption = RoundingModeOption.NONE,
    val resumedHeldCartId: String? = null,
    val cartTotals: CartTotalsResult = CartTotalsResult(
        lines = emptyList(),
        subtotal = Money.ZERO,
        itemDiscountTotal = Money.ZERO,
        cartDiscountTotal = Money.ZERO,
        taxableBaseTotal = Money.ZERO,
        taxTotal = Money.ZERO,
        serviceCharge = Money.ZERO,
        roundingDelta = Money.ZERO,
        grandTotal = Money.ZERO
    ),
    val editingCartLineKey: String? = null,
    val showMobileCartSheet: Boolean = false,
    val showScannerSheet: Boolean = false,
    val unknownBarcodePrompt: String? = null,
    val showCustomerPicker: Boolean = false,
    val showHoldCartDialog: Boolean = false,
    val showPaymentDialog: Boolean = false,
    val paymentLines: List<PaymentLineInput> = emptyList(),
    val allowPartialAsDue: Boolean = true,
    val saleNote: String = "",
    val lastCompletedSale: SaleDetails? = null,
    val selectedSaleDetails: SaleDetails? = null,
    val showReturnDialog: Boolean = false,
    val showVoidDialog: Boolean = false,
    val showOpenShiftDialog: Boolean = false,
    val showCloseShiftDialog: Boolean = false,
    val showCashMovementDialog: Boolean = false,
    val pendingOverride: PendingSalesOverride? = null,
    val pendingPdfDispatch: PendingPdfDispatch? = null,
    val scanFeedbackTrigger: Long = 0L,
    val scanErrorTrigger: Long = 0L,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface SalesUiEvent {
    data class SelectTab(val tab: SalesTab) : SalesUiEvent
    data class SearchQueryChanged(val query: String) : SalesUiEvent
    data class SelectCategory(val categoryId: String?) : SalesUiEvent
    data class SubmitBarcode(val barcode: String) : SalesUiEvent
    data class TapProduct(val product: Product) : SalesUiEvent
    data class IncrementLine(val key: String, val delta: Double) : SalesUiEvent
    data class OpenEditCartLine(val key: String?) : SalesUiEvent
    data class UpdateCartLine(
        val key: String,
        val quantityText: String,
        val unitPriceText: String,
        val discountType: DiscountType,
        val discountText: String,
        val note: String
    ) : SalesUiEvent
    data class RemoveCartLine(val key: String) : SalesUiEvent
    data object ClearCart : SalesUiEvent
    data class SetMobileCartSheet(val visible: Boolean) : SalesUiEvent
    data class SetScannerVisible(val visible: Boolean) : SalesUiEvent
    data object DismissUnknownBarcode : SalesUiEvent
    data class SetCustomerPickerVisible(val visible: Boolean) : SalesUiEvent
    data class AttachCustomer(val customer: Customer?) : SalesUiEvent
    data class QuickCreateCustomer(val name: String, val phone: String, val creditLimitText: String) : SalesUiEvent
    data class UpdateCartDiscount(val type: DiscountType, val text: String) : SalesUiEvent
    data class ApplyCouponCode(val code: String) : SalesUiEvent
    data class UpdateServiceCharge(val text: String) : SalesUiEvent
    data class UpdateRounding(val mode: RoundingModeOption) : SalesUiEvent
    data class SetHoldCartVisible(val visible: Boolean) : SalesUiEvent
    data class HoldCurrentCart(val label: String, val note: String) : SalesUiEvent
    data class ResumeHeldCart(val cart: HeldCart) : SalesUiEvent
    data class DeleteHeldCart(val heldCartId: String) : SalesUiEvent
    data object OpenPaymentDialog : SalesUiEvent
    data object DismissPaymentDialog : SalesUiEvent
    data class SetPaymentLines(val lines: List<PaymentLineInput>) : SalesUiEvent
    data class TogglePartialDue(val allow: Boolean) : SalesUiEvent
    data class UpdateSaleNote(val note: String) : SalesUiEvent
    data object CompleteSale : SalesUiEvent
    data object DismissCompletedReceipt : SalesUiEvent
    data class OpenSaleDetails(val saleId: String) : SalesUiEvent
    data class FindSaleByInvoice(val invoice: String) : SalesUiEvent
    data object DismissSaleDetails : SalesUiEvent
    data class SetReturnDialogVisible(val visible: Boolean) : SalesUiEvent
    data class SubmitReturn(val lines: List<ReturnLineRequest>, val refundMethod: PaymentMethod, val reason: String) :
        SalesUiEvent
    data class SetVoidDialogVisible(val visible: Boolean) : SalesUiEvent
    data class SubmitVoid(val reason: String) : SalesUiEvent
    data class SetOpenShiftVisible(val visible: Boolean) : SalesUiEvent
    data class OpenShift(val openingCashText: String, val note: String) : SalesUiEvent
    data class SetCloseShiftVisible(val visible: Boolean) : SalesUiEvent
    data class CloseShift(val countedCashText: String, val note: String) : SalesUiEvent
    data class SetCashMovementVisible(val visible: Boolean) : SalesUiEvent
    data class SubmitCashMovement(val isCashIn: Boolean, val amountText: String, val reason: String) : SalesUiEvent
    data class SubmitManagerOverride(val pin: String) : SalesUiEvent
    data object DismissManagerOverride : SalesUiEvent
    data class PrintSaleThermal(val details: SaleDetails) : SalesUiEvent
    data class ExportSalePdf(
        val details: SaleDetails,
        val format: ReceiptPdfFormat,
        val shareOnly: Boolean,
        val outputDir: File
    ) : SalesUiEvent
    data object ConsumePendingPdfDispatch : SalesUiEvent
    data class PrintShiftReport(val isZReport: Boolean) : SalesUiEvent
    data object KickCashDrawer : SalesUiEvent
    data object ClearMessages : SalesUiEvent
}
