package com.supperpos.feature.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.ExpenseRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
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
class ExpensesViewModel @Inject constructor(
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val expenseRepository: ExpenseRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExpensesUiState())
    val uiState: StateFlow<ExpensesUiState> = _uiState.asStateFlow()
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
                        currencySymbol = prefs.currencySymbol,
                        useBanglaDigits = prefs.useBanglaDigits
                    )
                }
                expenseRepository.ensureDefaultCategories(
                    prefs.businessId,
                    branchId,
                    prefs.deviceId,
                    prefs.currentUserId
                )
                observeBranchExpenses(branchId)
            }
        }
    }

    private fun observeBranchExpenses(branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                expenseRepository.observeCategories(branchId),
                expenseRepository.observeExpenses(branchId)
            ) { categories, expenses -> categories to expenses }.collect { (categories, expenses) ->
                _uiState.update { cur ->
                    val filtered = filterExpenses(expenses, cur.selectedCategoryId)
                    cur.copy(
                        categories = categories,
                        expenses = expenses,
                        filteredExpenses = filtered,
                        totalFilteredExpense = Money(filtered.sumOf { it.amount.minorUnits })
                    )
                }
            }
        }
    }

    fun selectCategory(categoryId: String?) {
        _uiState.update { cur ->
            val filtered = filterExpenses(cur.expenses, categoryId)
            cur.copy(
                selectedCategoryId = categoryId,
                filteredExpenses = filtered,
                totalFilteredExpense = Money(filtered.sumOf { it.amount.minorUnits })
            )
        }
    }

    fun openAddExpense() {
        val firstCatId = _uiState.value.categories.firstOrNull()?.id.orEmpty()
        _uiState.update { it.copy(editingExpense = ExpenseEditorState(categoryId = firstCatId)) }
    }

    fun openEditExpense(expense: Expense) {
        _uiState.update {
            it.copy(
                editingExpense = ExpenseEditorState(
                    id = expense.id,
                    categoryId = expense.categoryId,
                    amountText = expense.amount.toMajorBigDecimal().toPlainString(),
                    method = expense.method,
                    note = expense.note,
                    receiptImageUri = expense.receiptImageUri
                )
            )
        }
    }

    fun dismissExpenseDialog() = _uiState.update { it.copy(editingExpense = null) }

    fun saveExpense(editor: ExpenseEditorState) {
        val amount = Money.parseMajorOrNull(editor.amountText)
        if (amount == null || amount.minorUnits <= 0L || editor.categoryId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Select category and positive amount") }
            return
        }
        val s = _uiState.value
        val now = timeProvider.nowMillis()
        val existing = editor.id?.let { id -> s.expenses.firstOrNull { it.id == id } }
        val expense = Expense(
            id = editor.id ?: UuidV7.generate(now),
            businessId = s.businessId,
            branchId = s.branchId,
            categoryId = editor.categoryId,
            amount = amount,
            method = editor.method,
            note = editor.note.trim(),
            receiptImageUri = editor.receiptImageUri,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        viewModelScope.launch {
            expenseRepository.saveExpense(expense, s.deviceId, s.currentUserId)
            _uiState.update { it.copy(editingExpense = null, snackbarMessage = "Expense saved") }
        }
    }

    fun deleteExpense(expenseId: String) {
        val s = _uiState.value
        viewModelScope.launch {
            expenseRepository.softDeleteExpense(expenseId, s.deviceId, s.currentUserId)
            _uiState.update { it.copy(snackbarMessage = "Expense deleted") }
        }
    }

    fun setAddCategoryVisible(visible: Boolean) = _uiState.update { it.copy(showAddCategoryDialog = visible) }

    fun saveCategory(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val s = _uiState.value
        val now = timeProvider.nowMillis()
        viewModelScope.launch {
            expenseRepository.saveCategory(
                ExpenseCategory(UuidV7.generate(now), s.businessId, s.branchId, clean, now, now),
                s.deviceId,
                s.currentUserId
            )
            _uiState.update { it.copy(showAddCategoryDialog = false, snackbarMessage = "Added category $clean") }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }

    private fun filterExpenses(expenses: List<Expense>, categoryId: String?): List<Expense> =
        if (categoryId == null) expenses else expenses.filter { it.categoryId == categoryId }
}
