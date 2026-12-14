package com.sierracode.norte.feature.incomes

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Income
import com.sierracode.norte.data.local.entity.IncomeCategory
import com.sierracode.norte.data.local.repository.IncomeRepository
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.feature.expenses.MonthFilter
import com.sierracode.norte.feature.expenses.formatMoneyRaw
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class IncomesViewModel @Inject constructor(
    private val repo: IncomeRepository,
    settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _monthFilter = MutableStateFlow<MonthFilter>(MonthFilter.All)
    val monthFilter: StateFlow<MonthFilter> = _monthFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow<IncomeCategory?>(null)
    val categoryFilter: StateFlow<IncomeCategory?> = _categoryFilter.asStateFlow()

    val baseCurrency: StateFlow<String> = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "MXN")

    val amountsVisible: StateFlow<Boolean> = settingsStore.settings
        .map { it.amountsVisible }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val refreshVersion = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val monthTotal: StateFlow<Long> = refreshVersion
        .flatMapLatest {
            val today = LocalDate.now()
            val startOfMonth = today.withDayOfMonth(1).toEpochDay()
            val endOfMonth = today.withDayOfMonth(today.lengthOfMonth()).toEpochDay()
            repo.observeTotalIncome(startOfMonth, endOfMonth)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val filtered: StateFlow<UiState<List<Income>>> = refreshVersion
        .flatMapLatest {
            combine(repo.observeAll(), _query, _monthFilter, _categoryFilter) { all, q, month, cat ->
                all.filter { income ->
                    matchesQuery(income, q) &&
                        matchesMonth(income, month) &&
                        (cat == null || income.category == cat)
                }
            }.asUiState(
                errorMessage = context.getString(R.string.incomes_load_error),
                isEmpty = { it.isEmpty() },
                emitLoading = { !_isRefreshing.value }
            ).onEach { state ->
                if (state !is UiState.Loading) _isRefreshing.value = false
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val filteredTotal: StateFlow<UiState<Long>> = filtered
        .map { state ->
            when (state) {
                UiState.Loading -> UiState.Loading
                UiState.Empty -> UiState.Empty
                is UiState.Error -> state
                is UiState.Loaded -> UiState.Loaded(state.data.sumOf { it.amountCents })
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    private val _pendingUndo = MutableStateFlow<List<Income>>(emptyList())
    val pendingUndo: StateFlow<List<Income>> = _pendingUndo.asStateFlow()

    fun deleteManyWithUndo(list: List<Income>) = viewModelScope.launch {
        repo.deleteByIds(list.map { it.id })
        _pendingUndo.value = list
    }

    fun deleteWithUndo(income: Income) = deleteManyWithUndo(listOf(income))

    fun undoDelete() = viewModelScope.launch {
        repo.upsertAll(_pendingUndo.value)
        _pendingUndo.value = emptyList()
    }

    fun consumeUndo() {
        _pendingUndo.value = emptyList()
    }

    fun setQuery(q: String) {
        _query.value = q
    }

    fun setMonth(m: MonthFilter) {
        _monthFilter.value = m
    }

    fun setCategory(c: IncomeCategory?) {
        _categoryFilter.value = c
    }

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

    private fun matchesQuery(income: Income, raw: String): Boolean {
        val q = raw.trim()
        if (q.isEmpty()) return true
        val haystack = buildString {
            append(income.source ?: "")
            append(' ').append(income.notes ?: "")
            append(' ').append(income.displayCategory)
        }
        if (haystack.contains(q, ignoreCase = true)) return true
        if (formatMoneyRaw(income.amountCents).contains(q)) return true
        if (income.amountCents.toString().contains(q)) return true
        return false
    }

    private fun matchesMonth(income: Income, filter: MonthFilter): Boolean {
        val date = LocalDate.ofEpochDay(income.dateEpochDay)
        val ym = YearMonth.from(date)
        return when (filter) {
            MonthFilter.All -> true
            MonthFilter.ThisMonth -> ym == YearMonth.now()
            MonthFilter.LastMonth -> ym == YearMonth.now().minusMonths(1)
        }
    }
}
