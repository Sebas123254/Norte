package com.sierracode.norte.feature.expenses

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.TransactionType
import com.sierracode.norte.data.local.repository.ExpenseRepository
import com.sierracode.norte.data.settings.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

sealed interface MonthFilter {
    data object All : MonthFilter
    data object ThisMonth : MonthFilter
    data object LastMonth : MonthFilter
}

data class FilterTotals(val expenses: Long, val incomes: Long) {
    val balance: Long get() = incomes - expenses
}

@HiltViewModel
class ExpensesViewModel @Inject constructor(
    private val repo: ExpenseRepository,
    private val settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    // ---- Estado de filtros ----
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _monthFilter = MutableStateFlow<MonthFilter>(MonthFilter.All)
    val monthFilter: StateFlow<MonthFilter> = _monthFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow<ExpenseCategory?>(null)
    val categoryFilter: StateFlow<ExpenseCategory?> = _categoryFilter.asStateFlow()

    val baseCurrency = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "MXN")

    val amountsVisible = settingsStore.settings
        .map { it.amountsVisible }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    // ---- Lista filtrada ----
    private val refreshVersion = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val filtered: StateFlow<UiState<List<Expense>>> = refreshVersion
        .flatMapLatest {
            combine(repo.observeAll(), _query, _monthFilter, _categoryFilter) { all, q, month, cat ->
                all.filter { e ->
                    matchesQuery(e, q) && matchesMonth(e, month) && (cat == null || e.category == cat)
                }
            }.asUiState(
                errorMessage = context.getString(R.string.expenses_load_error),
                isEmpty = { it.isEmpty() },
                emitLoading = { !_isRefreshing.value }
            ).onEach { state ->
                if (state !is UiState.Loading) _isRefreshing.value = false
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val totals: StateFlow<UiState<FilterTotals>> = filtered.map { state ->
        when (state) {
            UiState.Loading -> UiState.Loading
            UiState.Empty -> UiState.Empty
            is UiState.Error -> state
            is UiState.Loaded -> {
                var expenses = 0L
                var incomes = 0L
                state.data.forEach { expense ->
                    if (expense.type == TransactionType.GASTO) expenses += expense.amountCents
                    else incomes += expense.amountCents
                }
                UiState.Loaded(FilterTotals(expenses, incomes))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    // ---- Undo ----
    private val _pendingUndo = MutableStateFlow<List<Expense>>(emptyList())
    val pendingUndo: StateFlow<List<Expense>> = _pendingUndo.asStateFlow()

    fun deleteManyWithUndo(list: List<Expense>) = viewModelScope.launch {
        repo.deleteByIds(list.map { it.id })
        _pendingUndo.value = list
    }

    fun deleteWithUndo(expense: Expense) = deleteManyWithUndo(listOf(expense))

    fun undoDelete() = viewModelScope.launch {
        repo.upsertAll(_pendingUndo.value)
        _pendingUndo.value = emptyList()
    }

    fun consumeUndo() { _pendingUndo.value = emptyList() }

    // ---- Setters ----
    fun setQuery(q: String) { _query.value = q }
    fun setMonth(m: MonthFilter) { _monthFilter.value = m }
    fun setCategory(c: ExpenseCategory?) { _categoryFilter.value = c }

    fun clearFilters() {
        _query.value = ""
        _monthFilter.value = MonthFilter.All
        _categoryFilter.value = null
    }

    fun refresh() {
        _isRefreshing.value = true
        refreshVersion.update { it + 1 }
    }

    fun retry() {
        _isRefreshing.value = false
        refreshVersion.update { it + 1 }
    }

    // ---- Helpers ----
    private fun matchesQuery(e: Expense, raw: String): Boolean {
        val q = raw.trim()
        if (q.isEmpty()) return true
        val haystack = buildString {
            append(e.merchant ?: "")
            append(' ').append(e.notes ?: "")
            append(' ').append(e.displayCategory)
            append(' ').append(e.paymentMethod.name)
        }
        if (haystack.contains(q, ignoreCase = true)) return true
        // Búsqueda por monto
        if (formatMoneyRaw(e.amountCents).contains(q)) return true
        if (e.amountCents.toString().contains(q)) return true
        return false
    }

    private fun matchesMonth(e: Expense, filter: MonthFilter): Boolean {
        val date = LocalDate.ofEpochDay(e.dateEpochDay)
        val ym = YearMonth.from(date)
        return when (filter) {
            MonthFilter.All       -> true
            MonthFilter.ThisMonth -> ym == YearMonth.now()
            MonthFilter.LastMonth -> ym == YearMonth.now().minusMonths(1)
        }
    }
}