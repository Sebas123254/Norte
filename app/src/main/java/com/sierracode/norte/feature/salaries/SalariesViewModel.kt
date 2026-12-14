package com.sierracode.norte.feature.salaries

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.local.repository.IncomeRepository
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import com.sierracode.norte.util.lastDueDate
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SalaryItemUi(
    val salary: Salary,
    val isPendingCollection: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SalariesViewModel @Inject constructor(
    private val salaryRepo: SalaryRepository,
    private val incomeRepo: IncomeRepository,
    settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val baseCurrency: StateFlow<String> = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "MXN")

    val amountsVisible: StateFlow<Boolean> = settingsStore.settings
        .map { it.amountsVisible }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val refreshVersion = MutableStateFlow(0)

    val items: StateFlow<UiState<List<SalaryItemUi>>> = refreshVersion
        .flatMapLatest {
            combine(salaryRepo.observeAll(), incomeRepo.observeAll()) { salaries, incomes ->
                val today = LocalDate.now()
                salaries.map { salary ->
                    val due = if (salary.active) lastDueDate(salary, today) else null
                    val minEpochDay = due?.minusDays(3)?.toEpochDay()
                    val isPending = due != null && minEpochDay != null && incomes.none { income ->
                        income.salaryId == salary.id && income.dateEpochDay >= minEpochDay
                    }
                    SalaryItemUi(salary = salary, isPendingCollection = isPending)
                }
            }.asUiState(
                errorMessage = context.getString(R.string.salaries_load_error),
                isEmpty = { it.isEmpty() }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val estimatedMonthlyTotal: StateFlow<Long> = salaryRepo.observeActive()
        .map { activeSalaries ->
            activeSalaries.fold(0L) { acc, salary ->
                runCatching {
                    Math.addExact(acc, salary.frequency.monthlyEquivalentCents(salary.amountCents))
                }.getOrDefault(Long.MAX_VALUE)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _pendingUndo = MutableStateFlow<List<Salary>>(emptyList())
    val pendingUndo: StateFlow<List<Salary>> = _pendingUndo.asStateFlow()

    fun toggleActive(salary: Salary, active: Boolean) = viewModelScope.launch {
        salaryRepo.upsert(salary.copy(active = active))
    }

    fun deleteWithUndo(salary: Salary) = deleteManyWithUndo(listOf(salary))

    fun deleteManyWithUndo(list: List<Salary>) = viewModelScope.launch {
        list.forEach { salaryRepo.delete(it) }
        _pendingUndo.value = list
    }

    fun undoDelete() = viewModelScope.launch {
        salaryRepo.upsertAll(_pendingUndo.value)
        _pendingUndo.value = emptyList()
    }

    fun consumeUndo() {
        _pendingUndo.value = emptyList()
    }

    fun retry() {
        refreshVersion.update { it + 1 }
    }
}
