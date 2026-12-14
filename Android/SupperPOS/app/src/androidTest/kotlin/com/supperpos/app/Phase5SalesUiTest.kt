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
import androidx.compose.ui.test.performTextReplacement
import com.supperpos.core.common.Money
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.Customer
import com.supperpos.core.model.Product
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.Shift
import com.supperpos.core.model.usecase.SplitPaymentValidationResult
import com.supperpos.core.model.usecase.SplitPaymentValidator
import com.supperpos.feature.sales.SalesCartLine
import com.supperpos.feature.sales.SalesScreenContent
import com.supperpos.feature.sales.SalesUiEvent
import com.supperpos.feature.sales.SalesUiState
import org.junit.Rule
import org.junit.Test

class Phase5SalesUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun completesFullSplitPaymentSaleOfflineInPosCheckout() {
        val now = 1_797_206_400_000L
        val shift =
            Shift("sh-1", "b1", "br1", "u1", Money.fromMajor(500), openedAt = now, createdAt = now, updatedAt = now)
        val rice = Product(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Miniket Rice 5kg",
            sku = "RICE-5KG",
            primaryBarcode = "890111",
            costPrice = Money.fromMajor(320),
            sellingPrice = Money.fromMajor(360),
            currentStock = 25.0,
            createdAt = now,
            updatedAt = now
        )
        val oil = Product(
            id = "p2",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Soybean Oil 2L",
            sku = "OIL-2L",
            primaryBarcode = "890222",
            costPrice = Money.fromMajor(350),
            sellingPrice = Money.fromMajor(400),
            currentStock = 18.0,
            createdAt = now,
            updatedAt = now
        )
        val customer = Customer("c1", "b1", "br1", "Karim Enterprise", "01711000000", createdAt = now, updatedAt = now)

        composeRule.setContent {
            SupperPosTheme {
                var state by remember {
                    mutableStateOf(
                        SalesUiState(
                            isLoading = false,
                            businessId = "b1",
                            branchId = "br1",
                            branchCode = "DHK1",
                            deviceCode = "D01",
                            activeShift = shift,
                            allProducts = listOf(rice, oil),
                            filteredProducts = listOf(rice, oil),
                            customers = listOf(customer)
                        )
                    )
                }
                SalesScreenContent(
                    state = state,
                    onEvent = { event ->
                        state = reducePhase5UiTestState(state, event, now)
                    }
                )
            }
        }

        // Add two products (360 + 400 = 760)
        composeRule.onNodeWithTag("pos_tile_RICE-5KG").performClick()
        composeRule.onNodeWithTag("pos_tile_OIL-2L").performClick()

        // Open Pay button (mobile bottom bar or tablet panel)
        composeRule.onNodeWithTag("btn_checkout_pay").let { node ->
            runCatching {
                node.assertIsDisplayed()
                node.performClick()
            }.onFailure {
                composeRule.onNodeWithTag("btn_mobile_pay").performClick()
            }
        }

        // Replace default cash payment with split payment: Cash 300 + bKash 460
        composeRule.onNodeWithTag("input_payment_amount").performTextReplacement("300")
        composeRule.onNodeWithTag("btn_add_payment_line").performClick()

        composeRule.onNodeWithTag("chip_method_BKASH").performClick()
        composeRule.onNodeWithTag("input_payment_amount").performTextReplacement("460")
        composeRule.onNodeWithTag("input_payment_txref").performTextReplacement("BK88991")
        composeRule.onNodeWithTag("btn_add_payment_line").performClick()

        // Complete sale and verify receipt dialog with generated invoice number
        composeRule.onNodeWithTag("btn_confirm_complete_sale").performClick()
        composeRule.onNodeWithText("Sale Completed · DHK1-D01-261214-0001").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_receipt_done").performClick()
    }
}

private fun reducePhase5UiTestState(cur: SalesUiState, event: SalesUiEvent, now: Long): SalesUiState = when (event) {
    is SalesUiEvent.TapProduct -> {
        val updated = cur.cartLines + SalesCartLine(
            key = event.product.id,
            productId = event.product.id,
            name = event.product.nameEn,
            quantity = 1.0,
            allowDecimal = false,
            baseUnitPrice = event.product.sellingPrice,
            unitPrice = event.product.sellingPrice,
            costPrice = event.product.costPrice
        )
        val totalMinor = updated.sumOf { it.unitPrice.minorUnits }
        cur.copy(
            cartLines = updated,
            cartTotals = cur.cartTotals.copy(subtotal = Money(totalMinor), grandTotal = Money(totalMinor))
        )
    }
    is SalesUiEvent.OpenPaymentDialog -> cur.copy(showPaymentDialog = true, paymentLines = emptyList())
    is SalesUiEvent.SetPaymentLines -> cur.copy(paymentLines = event.lines)
    is SalesUiEvent.CompleteSale -> {
        val res = SplitPaymentValidator.validate(cur.cartTotals.grandTotal, cur.paymentLines, cur.attachedCustomer)
        val valid = res as SplitPaymentValidationResult.Valid
        val sale = Sale(
            id = "s-1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh-1",
            subtotal = cur.cartTotals.subtotal,
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = cur.cartTotals.grandTotal,
            paid = valid.totalPaid,
            change = valid.change,
            due = valid.due,
            createdAt = now,
            updatedAt = now
        )
        val items = cur.cartLines.mapIndexed { idx, line ->
            SaleItem(
                id = "si-$idx",
                saleId = "s-1",
                businessId = "b1",
                branchId = "br1",
                productId = line.productId,
                productName = line.name,
                quantity = line.quantity,
                unitPrice = line.unitPrice,
                costPrice = line.costPrice,
                discount = Money.ZERO,
                tax = Money.ZERO,
                lineTotal = line.unitPrice
            )
        }
        val payments = valid.settledPayments.mapIndexed { idx, p ->
            SalePayment("sp-$idx", "s-1", "b1", "br1", p.method, p.amount, p.transactionRef, now)
        }
        cur.copy(
            showPaymentDialog = false,
            cartLines = emptyList(),
            lastCompletedSale = SaleDetails(sale, items, payments)
        )
    }
    is SalesUiEvent.DismissCompletedReceipt -> cur.copy(lastCompletedSale = null)
    else -> cur
}
