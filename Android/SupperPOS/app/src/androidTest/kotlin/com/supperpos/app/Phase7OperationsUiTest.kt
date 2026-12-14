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
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Product
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.PurchaseStatus
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.Supplier
import com.supperpos.feature.customers.CustomersCallbacks
import com.supperpos.feature.customers.CustomersScreenContent
import com.supperpos.feature.customers.CustomersUiState
import com.supperpos.feature.expenses.ExpensesCallbacks
import com.supperpos.feature.expenses.ExpensesScreenContent
import com.supperpos.feature.expenses.ExpensesUiState
import com.supperpos.feature.inventory.InventoryCallbacks
import com.supperpos.feature.inventory.InventoryScreenContent
import com.supperpos.feature.inventory.InventoryUiState
import com.supperpos.feature.purchases.PurchasesCallbacks
import com.supperpos.feature.purchases.PurchasesScreenContent
import com.supperpos.feature.purchases.PurchasesTab
import com.supperpos.feature.purchases.PurchasesUiState
import com.supperpos.feature.purchases.SupplierEditorState
import org.junit.Rule
import org.junit.Test

class Phase7OperationsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun inventoryScreenRecordsStockAdjustment() {
        val rice = Product(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Miniket Rice",
            sku = "RICE",
            costPrice = Money.fromMajor(60),
            sellingPrice = Money.fromMajor(75),
            lowStockAlertLevel = 5.0,
            currentStock = 4.0,
            createdAt = 1L,
            updatedAt = 1L
        )
        composeRule.setContent {
            SupperPosTheme {
                var state by remember {
                    mutableStateOf(
                        InventoryUiState(
                            isLoading = false,
                            products = listOf(rice),
                            filteredProducts = listOf(rice),
                            lowStockCount = 1
                        )
                    )
                }
                InventoryScreenContent(
                    state = state,
                    callbacks = InventoryCallbacks(
                        onOpenAdjust = { p -> state = state.copy(adjustTargetProduct = p) },
                        onDismissAdjust = { state = state.copy(adjustTargetProduct = null) },
                        onSubmitAdjust = { prod, type, qtyText, _ ->
                            val delta = if (type ==
                                StockMovementType.ADJUSTMENT_IN
                            ) {
                                qtyText.toDouble()
                            } else {
                                -qtyText.toDouble()
                            }
                            val updated = prod.copy(currentStock = prod.currentStock + delta)
                            state = state.copy(
                                products = listOf(updated),
                                filteredProducts = listOf(updated),
                                adjustTargetProduct = null
                            )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_adjust_RICE").performClick()
        composeRule.onNodeWithTag("input_adj_qty").performTextReplacement("6")
        composeRule.onNodeWithTag("input_adj_reason").performTextReplacement("Found shelf stock")
        composeRule.onNodeWithTag("btn_confirm_adjustment").performClick()

        composeRule.onNodeWithText("Stock: 10.0 · Alert: 5.0").assertIsDisplayed()
    }

    @Test
    fun purchasesScreenAddsSupplierAndCreatesGrn() {
        val rice = Product(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Miniket Rice",
            sku = "RICE",
            costPrice = Money.fromMajor(60),
            sellingPrice = Money.fromMajor(75),
            createdAt = 1L,
            updatedAt = 1L
        )
        composeRule.setContent {
            SupperPosTheme {
                var state by remember {
                    mutableStateOf(PurchasesUiState(isLoading = false, products = listOf(rice)))
                }
                PurchasesScreenContent(
                    state = state,
                    callbacks = PurchasesCallbacks(
                        onSelectTab = { state = state.copy(selectedTab = it) },
                        onOpenAddSupplier = { state = state.copy(editingSupplier = SupplierEditorState()) },
                        onSaveSupplier = { ed ->
                            val sup =
                                Supplier(
                                    "s1",
                                    "b1",
                                    "br1",
                                    ed.name,
                                    ed.phone,
                                    payableBalance = Money.ZERO,
                                    createdAt = 1L,
                                    updatedAt = 1L
                                )
                            state =
                                state.copy(
                                    suppliers = state.suppliers + sup,
                                    editingSupplier = null,
                                    selectedTab = PurchasesTab.SUPPLIERS
                                )
                        },
                        onOpenCreatePurchase = { state = state.copy(showCreatePurchaseDialog = true) },
                        onSubmitPurchase = { form ->
                            val po = Purchase(
                                id = "po1",
                                businessId = "b1",
                                branchId = "br1",
                                supplierId = form.supplierId,
                                supplierName = "Padma Mills",
                                referenceNumber = "GRN-100",
                                status = PurchaseStatus.RECEIVED,
                                totalAmount = Money.fromMajor(600),
                                paidAmount = Money.ZERO,
                                createdAt = 1L,
                                updatedAt = 1L
                            )
                            state =
                                state.copy(
                                    purchases = listOf(po),
                                    showCreatePurchaseDialog = false,
                                    selectedTab = PurchasesTab.PURCHASES
                                )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_add_supplier").performClick()
        composeRule.onNodeWithTag("input_supplier_name").performTextReplacement("Padma Mills")
        composeRule.onNodeWithTag("btn_save_supplier").performClick()
        composeRule.onNodeWithTag("supplier_card_Padma Mills").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_new_purchase").performClick()
        composeRule.onNodeWithTag("btn_submit_purchase").performClick()
        composeRule.onNodeWithText("GRN-100 · RECEIVED").assertIsDisplayed()
    }

    @Test
    fun customersScreenCreatesBakiCustomerAndCollectsPartialDue() {
        composeRule.setContent {
            SupperPosTheme {
                var state by remember { mutableStateOf(CustomersUiState(isLoading = false)) }
                CustomersScreenContent(
                    state = state,
                    callbacks = CustomersCallbacks(
                        onOpenAddCustomer = {
                            state =
                                state.copy(editingCustomer = com.supperpos.feature.customers.CustomerEditorState())
                        },
                        onSaveCustomer = { ed ->
                            val due = Money.parseMajorOrNull(ed.openingDueText) ?: Money.ZERO
                            val c = Customer(
                                id = "c1",
                                businessId = "b1",
                                branchId = "br1",
                                name = ed.name,
                                phone = ed.phone,
                                openingDue = due,
                                currentDue = due,
                                createdAt = 1L,
                                updatedAt = 1L
                            )
                            state =
                                state.copy(customers = listOf(c), filteredCustomers = listOf(c), editingCustomer = null)
                        },
                        onOpenPayDue = { c -> state = state.copy(payingCustomer = c) },
                        onSubmitDuePayment = { cust, amtText, _, _ ->
                            val pay = Money.parseMajorOrNull(amtText) ?: Money.ZERO
                            val nextDue = Money(cust.currentDue.minorUnits - pay.minorUnits)
                            val updated = cust.copy(currentDue = nextDue)
                            state =
                                state.copy(
                                    customers = listOf(updated),
                                    filteredCustomers = listOf(updated),
                                    payingCustomer = null
                                )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_add_customer").performClick()
        composeRule.onNodeWithTag("input_cust_name").performTextReplacement("Hasan Ali")
        composeRule.onNodeWithTag("input_cust_opening_due").performTextReplacement("500")
        composeRule.onNodeWithTag("btn_save_customer").performClick()

        composeRule.onNodeWithTag("customer_card_Hasan Ali").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_collect_due_Hasan Ali").performClick()
        composeRule.onNodeWithTag("input_collect_due_amount").performTextReplacement("200")
        composeRule.onNodeWithTag("btn_confirm_collect_due").performClick()

        composeRule.onNodeWithText("৳ 300.00").assertIsDisplayed()
    }

    @Test
    fun expensesScreenAddsExpenseAndUpdatesTotal() {
        val rent = ExpenseCategory("cat1", "b1", "br1", "Rent", 1L, 1L)
        composeRule.setContent {
            SupperPosTheme {
                var state by remember {
                    mutableStateOf(ExpensesUiState(isLoading = false, categories = listOf(rent)))
                }
                ExpensesScreenContent(
                    state = state,
                    callbacks = ExpensesCallbacks(
                        onOpenAddExpense = {
                            state =
                                state.copy(
                                    editingExpense = com.supperpos.feature.expenses.ExpenseEditorState(
                                        categoryId = rent.id
                                    )
                                )
                        },
                        onSaveExpense = { ed ->
                            val amt = Money.parseMajorOrNull(ed.amountText) ?: Money.ZERO
                            val exp = Expense(
                                id = "e1",
                                businessId = "b1",
                                branchId = "br1",
                                categoryId = ed.categoryId,
                                categoryName = "Rent",
                                amount = amt,
                                method = PaymentMethod.CASH,
                                note = ed.note,
                                createdAt = 1L,
                                updatedAt = 1L
                            )
                            val list = state.expenses + exp
                            state = state.copy(
                                expenses = list,
                                filteredExpenses = list,
                                totalFilteredExpense = Money(list.sumOf { it.amount.minorUnits }),
                                editingExpense = null
                            )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_add_expense").performClick()
        composeRule.onNodeWithTag("input_expense_amount").performTextReplacement("1200")
        composeRule.onNodeWithTag("input_expense_note").performTextReplacement("December shop rent")
        composeRule.onNodeWithTag("btn_save_expense").performClick()

        composeRule.onNodeWithText("Total: ৳ 1,200.00").assertIsDisplayed()
    }
}
