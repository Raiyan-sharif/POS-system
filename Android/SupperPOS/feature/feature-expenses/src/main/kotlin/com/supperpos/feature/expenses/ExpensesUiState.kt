package com.supperpos.feature.expenses

import com.supperpos.core.common.Money
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
import com.supperpos.core.model.PaymentMethod

data class ExpenseEditorState(
    val id: String? = null,
    val categoryId: String = "",
    val amountText: String = "",
    val method: PaymentMethod = PaymentMethod.CASH,
    val note: String = "",
    val receiptImageUri: String? = null
)

data class ExpensesUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val currencySymbol: String = "৳",
    val useBanglaDigits: Boolean = false,
    val selectedCategoryId: String? = null,
    val categories: List<ExpenseCategory> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val filteredExpenses: List<Expense> = emptyList(),
    val totalFilteredExpense: Money = Money.ZERO,
    val editingExpense: ExpenseEditorState? = null,
    val showAddCategoryDialog: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class ExpensesCallbacks(
    val onSelectCategory: (String?) -> Unit = {},
    val onOpenAddExpense: () -> Unit = {},
    val onOpenEditExpense: (Expense) -> Unit = {},
    val onDismissExpenseDialog: () -> Unit = {},
    val onSaveExpense: (ExpenseEditorState) -> Unit = {},
    val onDeleteExpense: (String) -> Unit = {},
    val onOpenAddCategory: (Boolean) -> Unit = {},
    val onSaveCategory: (String) -> Unit = {},
    val onClearMessages: () -> Unit = {}
)
