package com.sierracode.norte.feature.debts

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Debt
import com.sierracode.norte.data.local.entity.DebtStatus
import com.sierracode.norte.data.local.entity.DebtStrategy
import com.sierracode.norte.data.local.entity.DebtType
import com.sierracode.norte.data.local.repository.DebtRepository
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.PaymentStrategy
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import com.sierracode.norte.ui.components.EmptyState
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.rememberSelectionState
import com.sierracode.norte.ui.components.InfoTooltip
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.formatDate
import com.sierracode.norte.util.money
import com.sierracode.norte.util.parseMoneyToCents
import com.sierracode.norte.util.sanitizeDecimalInput
import com.sierracode.norte.util.withTabularFigures
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class DebtFilter { ACTIVAS, TODAS, PAGADAS }

private fun DebtType.labelRes(): Int = when (this) {
    DebtType.TARJETA -> R.string.debts_type_card
    DebtType.PRESTAMO -> R.string.debts_type_loan
    DebtType.PERSONAL -> R.string.debts_type_personal
    DebtType.ESCOLAR -> R.string.debts_type_school
    DebtType.OTRA -> R.string.debts_type_other
}

sealed interface DebtsUiState {
    data object Loading : DebtsUiState
    data object EmptyNoDebts : DebtsUiState
    data class EmptyFiltered(val activeFilters: Int) : DebtsUiState
    data class Loaded(val debts: List<Debt>) : DebtsUiState
    data class Error(val message: String) : DebtsUiState
}

data class DebtPlanConfig(
    val monthlyDebtBudgetCents: Long = 0L,
    val percent: Int = 0
)

internal fun calculateEffectiveDebtBudgetCents(
    monthlyDebtBudgetCents: Long,
    percent: Int,
    monthlyIncomeCents: Long
): Long = if (percent > 0 && monthlyIncomeCents > 0L) {
    (monthlyIncomeCents.toDouble() * percent / 100.0).toLong()
} else {
    monthlyDebtBudgetCents
}

data class DebtHeaderSummary(
    val activeCount: Int,
    val minimumTotalCents: Long,
    val nextDueEpochDay: Long?
)

internal fun minimumIncomePercentage(minimumRequiredCents: Long, monthlyIncomeCents: Long): Int =
    (minimumRequiredCents.toDouble() * 100.0 / monthlyIncomeCents.toDouble()).roundToInt()

internal fun List<Debt>.toDebtsUiState(filter: DebtFilter, strategy: DebtStrategy): DebtsUiState {
    if (isEmpty()) return DebtsUiState.EmptyNoDebts

    val filtered = when (filter) {
        DebtFilter.ACTIVAS -> filter { it.status == DebtStatus.ACTIVA }
        DebtFilter.PAGADAS -> filter { it.status == DebtStatus.PAGADA }
        DebtFilter.TODAS -> this
    }
    if (filtered.isEmpty()) {
        return DebtsUiState.EmptyFiltered(activeFilters = if (filter == DebtFilter.TODAS) 0 else 1)
    }
    return DebtsUiState.Loaded(prioritizeDebts(filtered, strategy))
}

private fun PaymentStrategy.toDebtStrategy(): DebtStrategy = when (this) {
    PaymentStrategy.SNOWBALL -> DebtStrategy.SNOWBALL
    PaymentStrategy.AVALANCHE -> DebtStrategy.AVALANCHE
}

private fun DebtStrategy.toPaymentStrategy(): PaymentStrategy = when (this) {
    DebtStrategy.SNOWBALL -> PaymentStrategy.SNOWBALL
    DebtStrategy.AVALANCHE -> PaymentStrategy.AVALANCHE
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DebtsViewModel @Inject constructor(
    private val repo: DebtRepository,
    salaryRepo: SalaryRepository,
    private val settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val baseCurrency = settingsStore.settings.map { it.baseCurrency }
    val amountsVisible = settingsStore.settings
        .map { it.amountsVisible }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val monthlyIncomeCents: StateFlow<Long> = salaryRepo.observeActive()
        .map { salaries ->
            runCatching {
                salaries.fold(0L) { total, salary ->
                    Math.addExact(total, salary.frequency.monthlyEquivalentCents(salary.amountCents))
                }
            }.getOrDefault(0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val selectedFilter = MutableStateFlow(DebtFilter.TODAS)

    private val refreshVersion = MutableStateFlow(0)
    private val _refreshingDebts = MutableStateFlow(false)
    private val _refreshingTotal = MutableStateFlow(false)
    val isRefreshing = combine(_refreshingDebts, _refreshingTotal) { debts, total ->
        debts || total
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val totalActive = refreshVersion.flatMapLatest {
        repo.observeTotalActive()
            .map { it ?: 0L }
            .asUiState(
                errorMessage = context.getString(R.string.debts_total_load_error),
                emitLoading = { !_refreshingTotal.value }
            )
            .onEach { state ->
                if (state !is UiState.Loading) _refreshingTotal.value = false
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val debtHeaderSummary: StateFlow<DebtHeaderSummary> = repo.observeActive()
        .map { activeDebts ->
            var minimumTotalCents = 0L
            activeDebts.forEach { debt ->
                minimumTotalCents = try {
                    Math.addExact(minimumTotalCents, debt.minimumPaymentCents)
                } catch (_: ArithmeticException) {
                    Long.MAX_VALUE
                }
            }
            val todayEpochDay = LocalDate.now().toEpochDay()
            DebtHeaderSummary(
                activeCount = activeDebts.size,
                minimumTotalCents = minimumTotalCents,
                nextDueEpochDay = activeDebts.asSequence()
                    .mapNotNull { it.dueDateEpochDay }
                    .filter { it >= todayEpochDay }
                    .minOrNull()
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            DebtHeaderSummary(activeCount = 0, minimumTotalCents = 0L, nextDueEpochDay = null)
        )

    val selectedStrategy = combine(
        settingsStore.settings.map { it.paymentStrategy to it.debtStrategy },
        repo.observeAll()
    ) { (paymentStrategy, legacyStrategy), allDebts ->
        paymentStrategy ?: legacyStrategy?.toPaymentStrategy() ?: inferLegacyDebtStrategy(allDebts).toPaymentStrategy()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PaymentStrategy.SNOWBALL)

    val debtPlanConfig: StateFlow<DebtPlanConfig> = settingsStore.settings
        .map { DebtPlanConfig(it.monthlyDebtBudgetCents, it.monthlyDebtBudgetPercent) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtPlanConfig())

    val effectiveBudgetCents: StateFlow<Long> = combine(debtPlanConfig, monthlyIncomeCents) { config, income ->
        calculateEffectiveDebtBudgetCents(config.monthlyDebtBudgetCents, config.percent, income)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    internal val paymentPlan: StateFlow<UiState<DebtPaymentPlan>> = combine(
        repo.observeAll(), selectedStrategy, effectiveBudgetCents
    ) { allDebts, strategy, budget ->
        calculateDebtPayments(allDebts, strategy.toDebtStrategy(), budget)
    }.asUiState(
        errorMessage = context.getString(R.string.debts_plan_calculation_error),
        isEmpty = { false }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    internal val debtProjection: StateFlow<DebtProjection?> = combine(
        repo.observeAll(), selectedStrategy, effectiveBudgetCents
    ) { allDebts, strategy, budget ->
        budget.takeIf { it > 0L }?.let {
            projectDebtPayoff(allDebts, strategy.toDebtStrategy(), it)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val debts = refreshVersion.flatMapLatest {
        combine(repo.observeAll(), selectedFilter, selectedStrategy) { allDebts, filter, strategy ->
            allDebts.toDebtsUiState(filter, strategy.toDebtStrategy())
        }.onStart {
            if (!_refreshingDebts.value) emit(DebtsUiState.Loading)
        }.catch { cause ->
            if (cause is CancellationException) throw cause
            emit(DebtsUiState.Error(context.getString(R.string.debts_load_error)))
        }.onEach { state ->
            if (state !is DebtsUiState.Loading) _refreshingDebts.value = false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtsUiState.Loading)

    private val _pendingUndo = MutableStateFlow<List<Debt>>(emptyList())
    val pendingUndo: StateFlow<List<Debt>> = _pendingUndo.asStateFlow()

    fun refresh() {
        _refreshingDebts.value = true
        _refreshingTotal.value = true
        refreshVersion.update { it + 1 }
    }

    fun retry() {
        _refreshingDebts.value = false
        _refreshingTotal.value = false
        refreshVersion.update { it + 1 }
    }

    fun setFilter(filter: DebtFilter) {
        selectedFilter.value = filter
    }

    fun clearFilters() {
        selectedFilter.value = DebtFilter.TODAS
    }

    fun setStrategy(strategy: PaymentStrategy) = viewModelScope.launch {
        settingsStore.setPaymentStrategy(strategy)
    }

    fun saveDebtPlanConfig(monthlyDebtBudgetCents: Long, percent: Int) = viewModelScope.launch {
        settingsStore.setMonthlyDebtBudget(monthlyDebtBudgetCents)
        settingsStore.setMonthlyDebtBudgetPercent(percent)
    }

    fun addDebt(
        creditorName: String,
        description: String,
        amountCents: Long,
        interestRatePercent: Float,
        minimumPaymentCents: Long,
        dueDate: LocalDate?,
        type: DebtType
    ) = viewModelScope.launch {
        repo.upsert(
            Debt(
                creditorName = creditorName,
                description = description,
                amountCents = amountCents,
                interestRatePercent = interestRatePercent,
                minimumPaymentCents = minimumPaymentCents,
                dueDateEpochDay = dueDate?.toEpochDay(),
                type = type,
                strategy = selectedStrategy.value.toDebtStrategy(),
                status = DebtStatus.ACTIVA
            )
        )
    }

    fun updateDebt(
        debt: Debt,
        creditor: String,
        description: String,
        amountCents: Long,
        interest: Float,
        minPaymentCents: Long,
        dueDate: LocalDate?,
        type: DebtType
    ) = viewModelScope.launch {
        repo.upsert(
            debt.copy(
                creditorName = creditor,
                description = description,
                amountCents = amountCents,
                interestRatePercent = interest,
                minimumPaymentCents = minPaymentCents,
                dueDateEpochDay = dueDate?.toEpochDay(),
                type = type,
                status = if (amountCents > 0L && debt.status == DebtStatus.PAGADA) {
                    DebtStatus.ACTIVA
                } else {
                    debt.status
                }
            )
        )
    }

    fun makePayment(debt: Debt, paymentCents: Long) = viewModelScope.launch {
        repo.makePayment(debt, paymentCents)
    }

    fun deleteManyWithUndo(list: List<Debt>) = viewModelScope.launch {
        list.forEach { repo.delete(it) }
        _pendingUndo.value = list
    }

    fun deleteWithUndo(debt: Debt) = deleteManyWithUndo(listOf(debt))

    fun undoDelete() = viewModelScope.launch {
        _pendingUndo.value.forEach { repo.upsert(it) }
        _pendingUndo.value = emptyList()
    }

    fun consumeUndo() {
        _pendingUndo.value = emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    nav: NavController,
    openAddDialog: Boolean = false,
    vm: DebtsViewModel = hiltViewModel()
) {
    val debtsState by vm.debts.collectAsState()
    val pendingUndo by vm.pendingUndo.collectAsState()
    val totalActiveState by vm.totalActive.collectAsState()
    val totalActiveCents = (totalActiveState as? UiState.Loaded<Long>)?.data
    val headerSummary by vm.debtHeaderSummary.collectAsState()
    val debtPlanConfig by vm.debtPlanConfig.collectAsState()
    val effectiveBudgetCents by vm.effectiveBudgetCents.collectAsState()
    val paymentPlanState by vm.paymentPlan.collectAsState()
    val paymentPlan = (paymentPlanState as? UiState.Loaded<DebtPaymentPlan>)?.data
    val debtProjection by vm.debtProjection.collectAsState()
    val hasDebtPlanConfig = effectiveBudgetCents > 0L
    val suggestedPaymentCents = paymentPlan
        ?.takeIf { !it.isUnderfunded }
        ?.paymentsCentsByDebtId
        ?.values
        ?.sum()
        ?: effectiveBudgetCents
    val recommendedPayments = if (hasDebtPlanConfig && paymentPlan?.isUnderfunded == false) {
        paymentPlan.paymentsCentsByDebtId
    } else {
        emptyMap()
    }
    val currentFilter by vm.selectedFilter.collectAsState()
    val currentStrategy by vm.selectedStrategy.collectAsState()
    val currency by vm.baseCurrency.collectAsState("MXN")
    val amountsVisible by vm.amountsVisible.collectAsState()
    val monthlyIncomeCents by vm.monthlyIncomeCents.collectAsState()

    var showAddDialog by rememberSaveable(openAddDialog) { mutableStateOf(openAddDialog) }
    var showPlanConfigDialog by rememberSaveable { mutableStateOf(false) }
    var payingDebt by remember { mutableStateOf<Debt?>(null) }
    var editingDebt by remember { mutableStateOf<Debt?>(null) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSelectionState()
    val visibleDebts = (debtsState as? DebtsUiState.Loaded)?.debts.orEmpty()
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val newDebtLabel = stringResource(R.string.debts_new)
    val undoMessage = when {
        pendingUndo.isEmpty() -> null
        pendingUndo.size == 1 -> stringResource(
            R.string.debt_deleted_snackbar,
            pendingUndo.single().creditorName
        )
        else -> stringResource(R.string.debts_deleted_snackbar_many, pendingUndo.size)
    }

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(pendingUndo) {
        if (pendingUndo.isEmpty()) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = undoMessage ?: return@LaunchedEffect,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) vm.undoDelete() else vm.consumeUndo()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { selection.selectAll(visibleDebts.map { it.id }) },
                    onEdit = if (selection.count == 1) ({
                        editingDebt = visibleDebts.firstOrNull { selection.isSelected(it.id) }
                        selection.clear()
                    }) else null,
                    onDelete = {
                        vm.deleteManyWithUndo(visibleDebts.filter { selection.isSelected(it.id) })
                        selection.clear()
                    }
                )
            } else {
                TopAppBar(title = { Text(stringResource(R.string.nav_debts)) })
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(newDebtLabel) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Crossfade(targetState = debtsState, animationSpec = tween(120), label = "debts-state") { state ->
                if (state is DebtsUiState.Loaded) {
                    LaunchedEffect(state.debts) {
                        selection.retainOnly(state.debts.map { it.id }.toSet())
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state is DebtsUiState.Loaded || state is DebtsUiState.EmptyFiltered) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountBalance,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Text(
                                            stringResource(R.string.debts_total_label),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        InfoTooltip(
                                            text = stringResource(R.string.tooltip_total_debt),
                                            rich = false
                                        )
                                    }
                                    totalActiveCents?.let { cents ->
                                        Text(
                                            if (amountsVisible) money(cents, currency) else stringResource(R.string.dashboard_amount_hidden),
                                            style = MaterialTheme.typography.headlineLarge.withTabularFigures(),
                                            fontWeight = FontWeight.Bold,
                                            color = if (cents == 0L) ExtendedTheme.success else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (headerSummary.minimumTotalCents > 0L) {
                                            stringResource(
                                                R.string.debts_header_summary,
                                                headerSummary.activeCount,
                                                if (amountsVisible) money(headerSummary.minimumTotalCents, currency)
                                                else stringResource(R.string.dashboard_amount_hidden)
                                            )
                                        } else {
                                            stringResource(R.string.debts_header_summary_no_min, headerSummary.activeCount)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    headerSummary.nextDueEpochDay?.let { epochDay ->
                                        Text(
                                            stringResource(
                                                R.string.debts_header_next_due,
                                                formatDate(LocalDate.ofEpochDay(epochDay))
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            DebtStrategyCard(
                                strategy = currentStrategy,
                                effectiveBudgetCents = effectiveBudgetCents,
                                budgetPercent = debtPlanConfig.percent,
                                monthlyIncomeCents = monthlyIncomeCents,
                                paymentPlan = paymentPlan,
                                currency = currency,
                                amountsVisible = amountsVisible,
                                projection = debtProjection,
                                suggestedPaymentCents = suggestedPaymentCents,
                                paymentPlanError = if (paymentPlanState is UiState.Error) {
                                    stringResource(R.string.debts_plan_calculation_error)
                                } else null,
                                onStrategySelected = vm::setStrategy,
                                onConfigurePlan = { showPlanConfigDialog = true }
                            )
                        }

                        item {
                            Column {
                                FilterPanelToggle(
                                    expanded = filtersExpanded,
                                    activeFilterCount = (state as? DebtsUiState.EmptyFiltered)?.activeFilters
                                        ?: if (currentFilter == DebtFilter.TODAS) 0 else 1,
                                    onToggle = { filtersExpanded = !filtersExpanded }
                                )
                                if (filtersExpanded) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        DebtFilter.entries.forEach { filter ->
                                            FilterChip(
                                                selected = currentFilter == filter,
                                                onClick = {
                                                    vm.setFilter(
                                                        if (currentFilter == filter && filter != DebtFilter.TODAS) {
                                                            DebtFilter.TODAS
                                                        } else {
                                                            filter
                                                        }
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        when (filter) {
                                                            DebtFilter.ACTIVAS -> stringResource(R.string.debts_filter_active)
                                                            DebtFilter.PAGADAS -> stringResource(R.string.debts_filter_paid)
                                                            DebtFilter.TODAS -> stringResource(R.string.debts_filter_all)
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (state) {
                        DebtsUiState.Loading -> item { UiStateLoadingCards(count = 2) }
                        DebtsUiState.EmptyNoDebts -> item {
                            Box(
                                modifier = Modifier.fillParentMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyState(
                                    icon = Icons.Filled.CheckCircle,
                                    title = stringResource(R.string.debts_empty_no_debts_title),
                                    body = stringResource(R.string.debts_empty_no_debts_body),
                                    actionLabel = newDebtLabel,
                                    onAction = { showAddDialog = true }
                                )
                            }
                        }
                        is DebtsUiState.EmptyFiltered -> item {
                            EmptyState(
                                icon = Icons.Outlined.FilterAltOff,
                                title = stringResource(R.string.debts_empty_filtered_title),
                                body = stringResource(R.string.debts_empty_filtered_body),
                                actionLabel = stringResource(R.string.debts_clear_filters),
                                onAction = {
                                    vm.clearFilters()
                                    filtersExpanded = false
                                }
                            )
                        }
                        is DebtsUiState.Loaded -> itemsIndexed(state.debts, key = { _, debt -> debt.id }) { index, debt ->
                            DebtItemCard(
                                debt = debt,
                                currency = currency,
                                amountsVisible = amountsVisible,
                                priority = if (debt.status != DebtStatus.PAGADA) index + 1 else null,
                                recommendedPaymentCents = recommendedPayments[debt.id],
                                projection = debtProjection,
                                selected = selection.isSelected(debt.id),
                                onClick = {
                                    if (selection.isActive) selection.toggle(debt.id)
                                    else editingDebt = debt
                                },
                                onLongClick = {
                                    if (!selection.isSelected(debt.id)) selection.toggle(debt.id)
                                },
                                onEditClick = { editingDebt = debt },
                                onPaymentClick = { payingDebt = debt },
                                onDeleteClick = { vm.deleteWithUndo(debt) }
                            )
                        }
                        is DebtsUiState.Error -> item { UiStateErrorContent(state.message, vm::retry) }
                    }
                    item { Spacer(Modifier.navigationBarsPadding().height(88.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        AddDebtDialog(
            currency = currency,
            onDismiss = { showAddDialog = false },
            onConfirm = { creditor, desc, amount, interest, minPayment, dueDate, type ->
                vm.addDebt(creditor, desc, amount, interest, minPayment, dueDate, type)
                showAddDialog = false
            }
        )
    }

    editingDebt?.let { debt ->
        AddDebtDialog(
            currency = currency,
            debt = debt,
            onDismiss = { editingDebt = null },
            onConfirm = { creditor, description, amount, interest, minPayment, dueDate, type ->
                vm.updateDebt(debt, creditor, description, amount, interest, minPayment, dueDate, type)
                editingDebt = null
            }
        )
    }

    payingDebt?.let { debt ->
        MakePaymentDialog(
            debt = debt,
            currency = currency,
            onDismiss = { payingDebt = null },
            onConfirm = { paymentCents ->
                vm.makePayment(debt, paymentCents)
                payingDebt = null
            }
        )
    }

    if (showPlanConfigDialog) {
        DebtPlanConfigDialog(
            monthlyDebtBudgetCents = debtPlanConfig.monthlyDebtBudgetCents,
            monthlyDebtBudgetPercent = debtPlanConfig.percent,
            monthlyIncomeCents = monthlyIncomeCents,
            minimumRequiredCents = headerSummary.minimumTotalCents,
            currency = currency,
            amountsVisible = amountsVisible,
            onDismiss = { showPlanConfigDialog = false },
            onSave = { budget, percent ->
                vm.saveDebtPlanConfig(budget, percent)
                showPlanConfigDialog = false
            }
        )
    }
}

@Composable
private fun DebtStrategyCard(
    strategy: PaymentStrategy,
    effectiveBudgetCents: Long,
    budgetPercent: Int,
    monthlyIncomeCents: Long,
    paymentPlan: DebtPaymentPlan?,
    currency: String,
    amountsVisible: Boolean,
    projection: DebtProjection?,
    suggestedPaymentCents: Long,
    paymentPlanError: String?,
    onStrategySelected: (PaymentStrategy) -> Unit,
    onConfigurePlan: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.debts_payment_plan_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                InfoTooltip(
                    text = stringResource(R.string.tooltip_payment_plan),
                    rich = false
                )
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.debts_strategy_collapse else R.string.debts_strategy_expand
                        )
                    )
                }
            }
            Text(
                stringResource(
                    if (strategy == PaymentStrategy.SNOWBALL) {
                        R.string.debts_strategy_snowball_description
                    } else {
                        R.string.debts_strategy_avalanche_description
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (projection == null) {
                Text(
                    stringResource(R.string.debts_plan_not_configured),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val months = projection.monthsToPayoff
                if (months == null) {
                    Text(
                        stringResource(R.string.debts_projection_budget_insufficient),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    val payoffMonth = YearMonth.now().plusMonths(months.toLong())
                        .format(DateTimeFormatter.ofPattern("MM/yyyy"))
                    Text(
                        stringResource(R.string.debts_projection_debt_free, months, payoffMonth),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                if (projection.totalInterestCents > 0L) {
                    Text(
                        stringResource(
                            R.string.debts_projection_interest,
                            if (amountsVisible) money(projection.totalInterestCents, currency)
                            else stringResource(R.string.dashboard_amount_hidden)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Text(
                stringResource(
                    R.string.debts_plan_recommended_payment,
                    if (amountsVisible) money(suggestedPaymentCents, currency)
                    else stringResource(R.string.dashboard_amount_hidden)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            paymentPlanError?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (effectiveBudgetCents > 0L || budgetPercent > 0) {
                Text(
                    stringResource(
                        R.string.debts_plan_budget_summary,
                        if (amountsVisible) money(effectiveBudgetCents, currency)
                        else stringResource(R.string.dashboard_amount_hidden)
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                if (budgetPercent > 0) {
                    Text(
                        stringResource(R.string.debts_plan_budget_percent, budgetPercent),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (expanded) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PaymentStrategy.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = strategy == item,
                            onClick = { onStrategySelected(item) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PaymentStrategy.entries.size
                            ),
                            label = {
                                Text(
                                    stringResource(
                                        if (item == PaymentStrategy.SNOWBALL) {
                                            R.string.debts_payment_plan_snowball
                                        } else {
                                            R.string.debts_payment_plan_avalanche
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
                if (monthlyIncomeCents > 0L && paymentPlan != null) {
                    val incomePercentage = minimumIncomePercentage(
                        paymentPlan.minimumRequiredCents,
                        monthlyIncomeCents
                    )
                    Text(
                        stringResource(
                            R.string.debts_plan_income_summary,
                            if (amountsVisible) money(monthlyIncomeCents, currency)
                            else stringResource(R.string.dashboard_amount_hidden),
                            if (amountsVisible) money(paymentPlan.minimumRequiredCents, currency)
                            else stringResource(R.string.dashboard_amount_hidden),
                            incomePercentage
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (incomePercentage > 40) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onConfigurePlan, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(
                            if (effectiveBudgetCents > 0L || budgetPercent > 0) {
                                R.string.debts_plan_edit
                            } else {
                                R.string.debts_plan_configure
                            }
                        )
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun DebtItemCard(
    debt: Debt,
    currency: String,
    amountsVisible: Boolean,
    priority: Int?,
    recommendedPaymentCents: Long?,
    projection: DebtProjection?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEditClick: () -> Unit,
    onPaymentClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isPaid = debt.status == DebtStatus.PAGADA
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.perform(AppHapticEvent.LongPress)
                    onLongClick()
                }
            )
            .semantics(mergeDescendants = true) { this.selected = selected },
        colors = CardDefaults.cardColors(
            containerColor = when {
                selected -> MaterialTheme.colorScheme.primaryContainer
                isPaid -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        debt.creditorName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        listOfNotNull(
                            debt.description.takeIf { it.isNotBlank() },
                            stringResource(debt.type.labelRes())
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Badge de Estado
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isPaid) ExtendedTheme.successContainer
                    else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (isPaid) stringResource(R.string.debts_status_paid) else stringResource(R.string.debts_status_active),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (isPaid) ExtendedTheme.onSuccessContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                    )
                }

                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.shared_more_options))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            onClick = {
                                menuOpen = false
                                onEditClick()
                            },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = {
                                menuOpen = false
                                onDeleteClick()
                            },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(stringResource(R.string.debts_pending_amount_label), style = MaterialTheme.typography.labelSmall)
                    Text(
                        if (amountsVisible) money(debt.amountCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.headlineMedium.withTabularFigures(),
                        fontWeight = FontWeight.Bold,
                        color = if (isPaid) ExtendedTheme.success else MaterialTheme.colorScheme.error
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (debt.interestRatePercent > 0f) {
                        Text(
                            stringResource(R.string.debts_interest_format, DecimalFormat("0.##").format(debt.interestRatePercent)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (debt.minimumPaymentCents > 0L) {
                        Text(
                            stringResource(
                                R.string.debts_min_payment_format,
                                if (amountsVisible) money(debt.minimumPaymentCents, currency) else stringResource(R.string.dashboard_amount_hidden)
                            ),
                            style = MaterialTheme.typography.bodyMedium.withTabularFigures()
                        )
                    }
                    if (!isPaid) {
                        debt.dueDateEpochDay?.let { epochDay ->
                            val dueDate = LocalDate.ofEpochDay(epochDay)
                            Text(
                                stringResource(R.string.debts_due_date_format, formatDate(dueDate)),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dueDate.isBefore(LocalDate.now())) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    projection?.payoffByDebtId?.get(debt.id)?.let { months ->
                        Text(
                            stringResource(R.string.debts_projection_card_payoff, months),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    recommendedPaymentCents?.let { amount ->
                        Text(
                            stringResource(
                                R.string.debts_plan_recommended_payment,
                                if (amountsVisible) money(amount, currency) else stringResource(R.string.dashboard_amount_hidden)
                            ),
                            style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (priority != null) {
                    Text(
                        stringResource(R.string.debts_priority_format, priority),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row {
                    if (!isPaid) {
                        Button(
                            onClick = onPaymentClick,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.debts_action_pay))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddDebtDialog(
    currency: String,
    debt: Debt? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        creditor: String,
        desc: String,
        amountCents: Long,
        interestPercent: Float,
        minimumPaymentCents: Long,
        dueDate: LocalDate?,
        type: DebtType
    ) -> Unit
) {
    var creditor by rememberSaveable(debt?.id) { mutableStateOf(debt?.creditorName.orEmpty()) }
    val haptics = rememberAppHaptics()
    var description by rememberSaveable(debt?.id) { mutableStateOf(debt?.description.orEmpty()) }
    var amountText by rememberSaveable(debt?.id) {
        mutableStateOf(debt?.let { BigDecimal.valueOf(it.amountCents, 2).toPlainString() }.orEmpty())
    }
    var selectedType by rememberSaveable(debt?.id) {
        mutableStateOf(debt?.type ?: DebtType.OTRA)
    }
    var interestText by rememberSaveable(debt?.id) {
        mutableStateOf(
            debt?.let {
                if (it.type == DebtType.PERSONAL || it.interestRatePercent == 0f) ""
                else it.interestRatePercent.toString()
            }.orEmpty()
        )
    }
    var minPaymentText by rememberSaveable(debt?.id) {
        mutableStateOf(
            debt?.let {
                if (it.minimumPaymentCents == 0L) ""
                else BigDecimal.valueOf(it.minimumPaymentCents, 2).toPlainString()
            }.orEmpty()
        )
    }
    var dueDateEpochDay by rememberSaveable(debt?.id) { mutableStateOf(debt?.dueDateEpochDay) }
    var showDueDatePicker by rememberSaveable(debt?.id) { mutableStateOf(false) }
    val dueDate = dueDateEpochDay?.let { LocalDate.ofEpochDay(it) }
    var creditorError by rememberSaveable(debt?.id) { mutableStateOf(false) }
    var amountError by rememberSaveable(debt?.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (debt != null) R.string.debts_dialog_edit_title
                    else R.string.debts_dialog_add_title
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = creditor,
                    onValueChange = { creditor = it; creditorError = false },
                    label = { Text(stringResource(R.string.debts_field_creditor_label)) },
                    placeholder = { Text(stringResource(R.string.debts_field_creditor_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    isError = creditorError,
                    supportingText = if (creditorError) {
                        { Text(stringResource(R.string.debt_ui_creditor_required)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.debts_field_concept_label)) },
                    placeholder = { Text(stringResource(R.string.debts_field_concept_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next
                    ),
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.debts_field_type_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DebtType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                if (type == DebtType.PERSONAL) interestText = ""
                            },
                            label = { Text(stringResource(type.labelRes())) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = sanitizeDecimalInput(it, 2); amountError = false },
                    label = { Text(stringResource(R.string.debts_field_amount_label)) },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    isError = amountError,
                    supportingText = if (amountError) {
                        { Text(stringResource(R.string.debt_ui_amount_invalid)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = interestText,
                    onValueChange = { interestText = sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.debts_field_interest_label)) },
                    placeholder = { Text(stringResource(R.string.debts_field_interest_placeholder)) },
                    supportingText = { Text(stringResource(R.string.debts_field_interest_helper)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minPaymentText,
                    onValueChange = { minPaymentText = sanitizeDecimalInput(it, 2) },
                    label = { Text(stringResource(R.string.debts_field_min_payment_label)) },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDueDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.debts_field_due_date_label),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                dueDate?.let(::formatDate)
                                    ?: stringResource(R.string.document_form_select_date),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Icon(Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
                if (showDueDatePicker) {
                    val datePickerState = rememberDatePickerState(
                        initialSelectedDateMillis = dueDate?.atStartOfDay(ZoneOffset.UTC)
                            ?.toInstant()?.toEpochMilli()
                    )
                    DatePickerDialog(
                        onDismissRequest = { showDueDatePicker = false },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (dueDate != null) {
                                    TextButton(onClick = {
                                        dueDateEpochDay = null
                                        showDueDatePicker = false
                                    }) {
                                        Text(stringResource(R.string.document_form_remove_date))
                                    }
                                }
                                TextButton(onClick = {
                                    dueDateEpochDay = datePickerState.selectedDateMillis?.let {
                                        Instant.ofEpochMilli(it)
                                            .atZone(ZoneOffset.UTC)
                                            .toLocalDate()
                                            .toEpochDay()
                                    }
                                    showDueDatePicker = false
                                }) {
                                    Text(stringResource(R.string.document_form_accept))
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDueDatePicker = false }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    ) {
                        DatePicker(state = datePickerState)
                    }
                }


            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsedAmount = parseMoneyToCents(amountText)
                    val interest = interestText.replace(',', '.').toFloatOrNull() ?: 0f
                    val minPayment = parseMoneyToCents(minPaymentText) ?: 0L
                    creditorError = creditor.isBlank()
                    amountError = parsedAmount == null || parsedAmount <= 0L

                    if (!creditorError && !amountError && parsedAmount != null) {
                        haptics.perform(AppHapticEvent.Confirm)
                        val amount = parsedAmount
                        onConfirm(
                            creditor.trim(),
                            description.trim(),
                            amount,
                            interest,
                            minPayment,
                            dueDate,
                            selectedType
                        )
                    } else {
                        haptics.perform(AppHapticEvent.Reject)
                    }
                }
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}



@Composable
private fun MakePaymentDialog(
    debt: Debt,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (paymentCents: Long) -> Unit
) {
    var paymentText by rememberSaveable { mutableStateOf("") }
    var paymentError by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.debts_dialog_payment_title, debt.creditorName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.debts_current_debt_format, money(debt.amountCents, currency)),
                    style = MaterialTheme.typography.titleSmall.withTabularFigures()
                )

                OutlinedTextField(
                    value = paymentText,
                    onValueChange = { paymentText = sanitizeDecimalInput(it, 2); paymentError = false },
                    label = { Text(stringResource(R.string.debts_field_payment_amount_label)) },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    isError = paymentError,
                    supportingText = if (paymentError) {
                        { Text(stringResource(R.string.debt_ui_amount_invalid)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (debt.minimumPaymentCents in 1 until debt.amountCents) {
                        OutlinedButton(
                            onClick = { paymentText = BigDecimal.valueOf(debt.minimumPaymentCents, 2).toPlainString() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text(stringResource(R.string.debts_btn_min_payment), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = { paymentText = BigDecimal.valueOf(debt.amountCents, 2).toPlainString() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(stringResource(R.string.debts_btn_pay_all), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = parseMoneyToCents(paymentText)
                    paymentError = cents == null || cents <= 0L
                    if (!paymentError && cents != null) {
                        haptics.perform(AppHapticEvent.Confirm)
                        onConfirm(cents)
                    } else {
                        haptics.perform(AppHapticEvent.Reject)
                    }
                }
            ) {
                Text(stringResource(R.string.debts_btn_confirm_payment))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun DebtPlanConfigDialog(
    monthlyDebtBudgetCents: Long,
    monthlyDebtBudgetPercent: Int,
    monthlyIncomeCents: Long,
    minimumRequiredCents: Long,
    currency: String,
    amountsVisible: Boolean,
    onDismiss: () -> Unit,
    onSave: (monthlyDebtBudgetCents: Long, percent: Int) -> Unit
) {
    var budgetText by rememberSaveable(monthlyDebtBudgetCents) {
        mutableStateOf(if (monthlyDebtBudgetCents > 0L) BigDecimal.valueOf(monthlyDebtBudgetCents, 2).toPlainString() else "")
    }
    var percentageText by rememberSaveable(monthlyDebtBudgetPercent) {
        mutableStateOf(monthlyDebtBudgetPercent.takeIf { it in 1..100 }?.toString() ?: "10")
    }
    var selectedPercentageMode by rememberSaveable(monthlyDebtBudgetCents, monthlyDebtBudgetPercent) {
        mutableStateOf(monthlyDebtBudgetPercent > 0 && monthlyIncomeCents > 0L)
    }
    val percentageMode = monthlyIncomeCents > 0L && selectedPercentageMode
    var error by rememberSaveable { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.debts_plan_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (monthlyIncomeCents > 0L) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !percentageMode,
                            onClick = { selectedPercentageMode = false; error = null },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            label = { Text(stringResource(R.string.debts_plan_mode_fixed)) }
                        )
                        SegmentedButton(
                            selected = percentageMode,
                            onClick = { selectedPercentageMode = true; error = null },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            label = { Text(stringResource(R.string.debts_plan_mode_percentage)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = if (percentageMode) percentageText else budgetText,
                    onValueChange = {
                        if (percentageMode) percentageText = it.filter { char -> char in '0'..'9' }.take(3)
                        else budgetText = sanitizeDecimalInput(it, 2)
                        error = null
                    },
                    label = {
                        Text(
                            stringResource(
                                if (percentageMode) R.string.debts_plan_percent_label
                                else R.string.debts_plan_monthly_budget_label
                            )
                        )
                    },
                    prefix = if (percentageMode) null else { { Text(currency) } },
                    trailingIcon = if (percentageMode) ({ Text("%") }) else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (percentageMode) KeyboardType.Number else KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (monthlyIncomeCents > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 20, 30).forEach { percentage ->
                            val cents = (monthlyIncomeCents.toDouble() * percentage / 100.0).roundToLong()
                            AssistChip(
                                onClick = {
                                    if (percentageMode) percentageText = percentage.toString()
                                    else budgetText = BigDecimal.valueOf(cents, 2).toPlainString()
                                    error = null
                                },
                                label = { Text(stringResource(R.string.debts_plan_chip_percent, percentage)) }
                            )
                        }
                        if (!percentageMode) {
                            AssistChip(
                                onClick = {
                                    budgetText = BigDecimal.valueOf(minimumRequiredCents, 2).toPlainString()
                                    error = null
                                },
                                label = { Text(stringResource(R.string.debts_plan_chip_minimums)) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.debts_plan_income_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (percentageMode) {
                    val percent = percentageText.toIntOrNull()
                    if (percent != null && percent in 1..100) {
                        val previewCents = calculateEffectiveDebtBudgetCents(0L, percent, monthlyIncomeCents)
                        Text(
                            stringResource(
                                R.string.debts_plan_budget_preview,
                                if (amountsVisible) money(previewCents, currency)
                                else stringResource(R.string.dashboard_amount_hidden)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (percentageMode) {
                    val percent = percentageText.toIntOrNull()
                    error = if (percent == null || percent !in 1..100) R.string.debts_plan_budget_invalid else null
                    if (error == null && percent != null) onSave(monthlyDebtBudgetCents, percent)
                } else {
                    val budget = parseMoneyToCents(budgetText)
                    error = if (budget == null || budget <= 0L) R.string.debts_plan_budget_invalid else null
                    if (error == null && budget != null) onSave(budget, 0)
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
