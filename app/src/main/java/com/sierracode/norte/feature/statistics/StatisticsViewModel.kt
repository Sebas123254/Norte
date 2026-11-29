package com.sierracode.norte.feature.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.data.local.repository.ExpenseRepository
import com.sierracode.norte.data.settings.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    expenseRepo: ExpenseRepository,
    settingsStore: SettingsStore
) : ViewModel() {

    private val _period = MutableStateFlow(StatisticsPeriod.SIX_MONTHS)
    val period: StateFlow<StatisticsPeriod> = _period.asStateFlow()

    private val baseCurrency: Flow<String> = settingsStore.settings.map { it.baseCurrency }

    val uiState: StateFlow<StatisticsUiState> = combine(
        expenseRepo.observeAll(),
        _period,
        baseCurrency
    ) { expenses, selectedPeriod, currency ->
        StatisticsCalculator.calculateUiState(
            expenses = expenses,
            period = selectedPeriod,
            baseCurrency = currency
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatisticsUiState()
    )

    fun setPeriod(period: StatisticsPeriod) {
        _period.value = period
    }
}
