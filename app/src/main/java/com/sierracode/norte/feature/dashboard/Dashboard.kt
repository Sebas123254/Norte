package com.sierracode.norte.feature.dashboard

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalStatus
import com.sierracode.norte.data.local.entity.TransactionType
import com.sierracode.norte.data.local.repository.DebtRepository
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.data.local.repository.ExpenseRepository
import com.sierracode.norte.data.local.repository.GoalRepository
import com.sierracode.norte.data.settings.SalaryFrequency
import com.sierracode.norte.data.settings.SalarySource
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.data.settings.monthlyEquivalentCents
import com.sierracode.norte.feature.expenses.color
import com.sierracode.norte.feature.expenses.icon
import com.sierracode.norte.feature.expenses.label
import com.sierracode.norte.ui.Route
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import com.sierracode.norte.ui.components.DocumentStatusBadge
import com.sierracode.norte.ui.components.InfoTooltip
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.formatDate
import com.sierracode.norte.util.money
import com.sierracode.norte.util.withTabularFigures
import com.sierracode.norte.util.parseMoneyToCents
import com.sierracode.norte.util.sanitizeDecimalInput
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.math.BigDecimal
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

data class MonthlySummary(
    val balance: Long,
    val income: Long,
    val spent: Long,
    val estimatedSalaryIncome: Long
)
data class DashboardDebtSummary(val totalCents: Long, val creditors: List<String>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    docRepo: DocumentRepository,
    private val expenseRepo: ExpenseRepository,
    goalRepo: GoalRepository,
    debtRepo: DebtRepository,
    private val settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {



    val baseCurrency: StateFlow<String> = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "MXN")

    val salarySources: StateFlow<List<SalarySource>> = settingsStore.settings
        .map { it.salarySources }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val amountsVisible: StateFlow<Boolean> = settingsStore.settings
        .map { it.amountsVisible }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setAmountsVisible(visible: Boolean) = viewModelScope.launch {
        settingsStore.setAmountsVisible(visible)
    }

    private val refreshVersion = MutableStateFlow(0)
    private val refreshingSections = MutableStateFlow<Set<String>>(emptySet())
    val isRefreshing: StateFlow<Boolean> = refreshingSections
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val monthlySummary: StateFlow<UiState<MonthlySummary>> = refreshVersion.flatMapLatest {
        val today = LocalDate.now()
        val startOfMonth = today.withDayOfMonth(1).toEpochDay()
        val endOfMonth = today.withDayOfMonth(today.lengthOfMonth()).toEpochDay()
        combine(
            expenseRepo.observeTotalExpenses(startOfMonth, endOfMonth),
            expenseRepo.observeTotalIncome(startOfMonth, endOfMonth),
            settingsStore.settings
        ) { spent, recordedIncome, settings ->
            val estimatedSalaryIncome = settings.salarySources.monthlyEquivalentCents()
            val income = Math.addExact(recordedIncome, estimatedSalaryIncome)
            MonthlySummary(
                balance = income - spent,
                income = income,
                spent = spent,
                estimatedSalaryIncome = estimatedSalaryIncome
            )
        }.asUiState(
                errorMessage = context.getString(R.string.dashboard_month_summary_load_error),
                isEmpty = { it.spent == 0L && it.income == 0L },
                emitLoading = { "monthly" !in refreshingSections.value }
            ).onEach { if (it !is UiState.Loading) finishRefresh("monthly") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val expiringDocs: StateFlow<UiState<List<Document>>> = refreshVersion.flatMapLatest {
        docRepo.observeAll().map { docs ->
            val todayEpoch = LocalDate.now().toEpochDay()
            val withExpiry = docs.filter { it.expiryDateEpochDay != null }
            val upcoming = withExpiry.filter { (it.expiryDateEpochDay ?: 0L) >= todayEpoch }
                .sortedBy { it.expiryDateEpochDay }
            if (upcoming.isNotEmpty()) upcoming.take(3)
            else withExpiry.sortedByDescending { it.expiryDateEpochDay }.take(3)
        }.asUiState(
            errorMessage = context.getString(R.string.dashboard_expiring_documents_load_error),
            isEmpty = { it.isEmpty() },
            emitLoading = { "documents" !in refreshingSections.value }
        ).onEach { if (it !is UiState.Loading) finishRefresh("documents") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val nearestGoal: StateFlow<UiState<Goal?>> = refreshVersion.flatMapLatest {
        goalRepo.observeAll().map { goals ->
            val active = goals.filter { it.status != GoalStatus.COMPLETADO }
            val todayEpoch = LocalDate.now().toEpochDay()
            val withFutureDate = active.filter { it.targetDateEpochDay != null && it.targetDateEpochDay >= todayEpoch }
                .sortedBy { it.targetDateEpochDay }
            if (withFutureDate.isNotEmpty()) withFutureDate.first()
            else {
                val withDate = active.filter { it.targetDateEpochDay != null }.sortedBy { it.targetDateEpochDay }
                withDate.firstOrNull() ?: active.maxByOrNull { it.progressPercent }
            }
        }.asUiState(
            errorMessage = context.getString(R.string.dashboard_nearest_goal_load_error),
            isEmpty = { it == null },
            emitLoading = { "goal" !in refreshingSections.value }
        ).onEach { if (it !is UiState.Loading) finishRefresh("goal") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val debtSummary: StateFlow<UiState<DashboardDebtSummary>> = refreshVersion.flatMapLatest {
        combine(debtRepo.observeTotalActive(), debtRepo.observeActive()) { total, debts ->
            DashboardDebtSummary(total ?: 0L, debts.map { it.creditorName })
        }.asUiState(
            errorMessage = context.getString(R.string.dashboard_debt_summary_load_error),
            isEmpty = { it.creditors.isEmpty() },
            emitLoading = { "debt" !in refreshingSections.value }
        ).onEach { if (it !is UiState.Loading) finishRefresh("debt") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    private fun finishRefresh(section: String) {
        refreshingSections.update { it - section }
    }

    fun refresh() {
        refreshingSections.value = setOf("monthly", "documents", "goal", "debt")
        refreshVersion.update { it + 1 }
    }

    fun saveSalarySources(sources: List<SalarySource>) = viewModelScope.launch {
        settingsStore.setSalarySources(sources)
    }

    fun retry() {
        refreshingSections.value = emptySet()
        refreshVersion.update { it + 1 }
    }

    var quickExpenseSavedEvent by mutableStateOf(false)
        private set
    var quickExpenseSaveErrorEvent by mutableStateOf(false)
        private set
    var quickExpenseSaving by mutableStateOf(false)
        private set

    fun addQuickExpense(amountCents: Long, category: String, name: String) {
        val selectedCategory = ExpenseCategory.entries.firstOrNull { it.name == category }
        if (amountCents <= 0L || selectedCategory == null) {
            quickExpenseSaveErrorEvent = true
            return
        }
        if (quickExpenseSaving) return

        quickExpenseSavedEvent = false
        quickExpenseSaveErrorEvent = false
        quickExpenseSaving = true
        viewModelScope.launch {
            try {
                expenseRepo.upsert(
                    Expense(
                        amountCents = amountCents,
                        currency = baseCurrency.value,
                        category = selectedCategory,
                        merchant = name.trim().ifBlank { null },
                        dateEpochDay = LocalDate.now().toEpochDay(),
                        type = TransactionType.GASTO
                    )
                )
                quickExpenseSavedEvent = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                quickExpenseSaveErrorEvent = true
            } finally {
                quickExpenseSaving = false
            }
        }
    }

    fun consumeQuickExpenseEvents() {
        quickExpenseSavedEvent = false
        quickExpenseSaveErrorEvent = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    nav: NavController,
    vm: DashboardViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    val monthlyState by vm.monthlySummary.collectAsStateWithLifecycle()
    val salarySources by vm.salarySources.collectAsStateWithLifecycle()
    val documentsState by vm.expiringDocs.collectAsStateWithLifecycle()
    val goalState by vm.nearestGoal.collectAsStateWithLifecycle()
    val debtState by vm.debtSummary.collectAsStateWithLifecycle()
    val amountsVisible by vm.amountsVisible.collectAsStateWithLifecycle()
    var showSalarySection by rememberSaveable { mutableStateOf(false) }
    var showQuickActionsSheet by rememberSaveable { mutableStateOf(false) }
    var showQuickExpenseSheet by rememberSaveable { mutableStateOf(false) }
    var pendingQuickAction by remember { mutableStateOf<QuickAction?>(null) }
    var showSalarySourceDialog by rememberSaveable { mutableStateOf(false) }
    var editingSalarySourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingSalarySourceId by rememberSaveable { mutableStateOf<String?>(null) }
    val quickActionsLabel = stringResource(R.string.dashboard_quick_action_open)
    val haptics = rememberAppHaptics()
    val quickActionsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val quickExpenseSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snackbarHostState = remember { SnackbarHostState() }
    val quickExpenseSavedMessage = stringResource(R.string.dashboard_quick_expense_saved)
    val quickExpenseErrorMessage = stringResource(R.string.dashboard_quick_expense_save_error)
    val scrollState = rememberScrollState()
    var showFab by remember { mutableStateOf(true) }

    LaunchedEffect(scrollState) {
        var previousScroll = scrollState.value
        snapshotFlow { scrollState.value }.collect { currentScroll ->
            if (currentScroll > previousScroll) showFab = false
            else if (currentScroll < previousScroll) showFab = true
            previousScroll = currentScroll
        }
    }

    LaunchedEffect(showQuickActionsSheet, pendingQuickAction) {
        if (!showQuickActionsSheet && pendingQuickAction != null) {
            when (pendingQuickAction) {
                QuickAction.EXPENSE -> showQuickExpenseSheet = true
                QuickAction.INCOME -> nav.navigate("expenses/add/INGRESO")
                QuickAction.DOCUMENT -> nav.navigate("document_form")
                QuickAction.GOAL -> nav.navigate("goals/create")
                QuickAction.DEBT -> nav.navigate("debts?add=true") { launchSingleTop = true }
                null -> Unit
            }
            pendingQuickAction = null
        }
    }

    LaunchedEffect(vm.quickExpenseSavedEvent) {
        if (vm.quickExpenseSavedEvent) {
            haptics.perform(AppHapticEvent.Confirm)
            quickExpenseSheetState.hide()
            showQuickExpenseSheet = false
            vm.consumeQuickExpenseEvents()
            snackbarHostState.showSnackbar(quickExpenseSavedMessage)
        }
    }
    LaunchedEffect(vm.quickExpenseSaveErrorEvent) {
        if (vm.quickExpenseSaveErrorEvent) {
            vm.consumeQuickExpenseEvents()
            snackbarHostState.showSnackbar(quickExpenseErrorMessage)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dashboard_title), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { nav.navigate(Route.Statistics.route) }) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = stringResource(R.string.nav_statistics)
                        )
                    }
                    IconButton(onClick = { nav.navigate(Route.Settings.route) }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.dashboard_settings_button)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showFab,
                enter = fadeIn(spring(dampingRatio = 0.8f, stiffness = 300f)),
                exit = fadeOut(spring(dampingRatio = 0.8f, stiffness = 300f))
            ) {
                FloatingActionButton(onClick = { showQuickActionsSheet = true }) {
                    Icon(Icons.Filled.Add, contentDescription = quickActionsLabel)
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val monthName = YearMonth.now().month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            Text(
                text = stringResource(R.string.dashboard_summary_month, monthName),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Crossfade(targetState = monthlyState, animationSpec = tween(120), label = "monthly-summary") { state ->
            when (state) {
                UiState.Loading -> DashboardSkeletonCard(height = 164.dp)
                UiState.Empty -> DashboardFinanceEmptyCard {
                    nav.navigate("expenses/add")
                }
                is UiState.Error -> DashboardErrorCard(state.message, vm::retry)
                is UiState.Loaded -> BalanceCard(
                    balance = state.data.balance,
                    income = state.data.income,
                    spent = state.data.spent,
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onToggleAmounts = { vm.setAmountsVisible(!amountsVisible) },
                    onClick = { nav.navigate(Route.Expenses.route) }
                )
            }
            }

            Crossfade(targetState = monthlyState, animationSpec = tween(120), label = "monthly-metrics") { state ->
            when (state) {
                UiState.Loading -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DashboardSkeletonCard(Modifier.weight(1f), height = 132.dp)
                    DashboardSkeletonCard(Modifier.weight(1f), height = 132.dp)
                }
                is UiState.Loaded -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FinancialMetricCard(
                            title = stringResource(R.string.dashboard_card_spent_month),
                            amount = money(state.data.spent, currency),
                            icon = Icons.AutoMirrored.Filled.TrendingDown,
                            accentColor = MaterialTheme.colorScheme.error,
                            amountsVisible = amountsVisible,
                            modifier = Modifier.weight(1f),
                            onClick = { nav.navigate(Route.Expenses.route) }
                        )
                        FinancialMetricCard(
                            title = stringResource(R.string.dashboard_card_income_month),
                            amount = money(state.data.income, currency),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accentColor = ExtendedTheme.success,
                            amountsVisible = amountsVisible,
                            modifier = Modifier.weight(1f),
                            onClick = { nav.navigate(Route.Expenses.route) }
                        )
                    }
                    if (state.data.estimatedSalaryIncome > 0L) {
                        Text(
                            text = stringResource(
                                R.string.dashboard_salary_income_included,
                                if (amountsVisible) money(state.data.estimatedSalaryIncome, currency)
                                else stringResource(R.string.dashboard_amount_hidden)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                UiState.Empty, is UiState.Error -> Unit
            }
            }

            StatisticsShortcutCard(
                onClick = { nav.navigate(Route.Statistics.route) }
            )

            Crossfade(targetState = documentsState, animationSpec = tween(120), label = "dashboard-documents") { state ->
            when (state) {
                UiState.Loading -> DashboardSkeletonCard(height = 150.dp)
                is UiState.Error -> DashboardErrorCard(state.message, vm::retry)
                UiState.Empty -> ExpiringDocumentsCard(
                    docs = emptyList(),
                    onClick = { nav.navigate(Route.Documents.route) },
                    onDocumentClick = { docId -> nav.navigate("document/$docId") },
                    onCreateClick = { nav.navigate("document_form") }
                )
                is UiState.Loaded -> ExpiringDocumentsCard(
                    docs = state.data,
                    onClick = { nav.navigate(Route.Documents.route) },
                    onDocumentClick = { docId -> nav.navigate("document/$docId") },
                    onCreateClick = { nav.navigate("document_form") }
                )
            }
            }

            Crossfade(targetState = goalState, animationSpec = tween(120), label = "dashboard-goal") { state ->
            when (state) {
                UiState.Loading -> DashboardSkeletonCard(height = 156.dp)
                is UiState.Error -> DashboardErrorCard(state.message, vm::retry)
                UiState.Empty -> NearestGoalCard(
                    goal = null,
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onClick = { nav.navigate(Route.Goals.route) },
                    onCreateClick = { nav.navigate("goals/create") }
                )
                is UiState.Loaded -> NearestGoalCard(
                    goal = state.data,
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onClick = { state.data?.let { nav.navigate("goals/${it.id}") } ?: nav.navigate(Route.Goals.route) },
                    onCreateClick = { nav.navigate("goals/create") }
                )
            }
            }

            Crossfade(targetState = debtState, animationSpec = tween(120), label = "dashboard-debt") { state ->
            when (state) {
                UiState.Loading -> DashboardSkeletonCard(height = 110.dp)
                is UiState.Error -> DashboardErrorCard(state.message, vm::retry)
                UiState.Empty -> TotalDebtCard(
                    totalDebt = 0L,
                    activeCount = 0,
                    creditors = emptyList(),
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onClick = { nav.navigate(Route.Debts.route) },
                    onCreateClick = { nav.navigate("debts?add=true") { launchSingleTop = true } }
                )
                is UiState.Loaded -> TotalDebtCard(
                    totalDebt = state.data.totalCents,
                    activeCount = state.data.creditors.size,
                    creditors = state.data.creditors,
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onClick = { nav.navigate(Route.Debts.route) },
                    onCreateClick = { nav.navigate("debts?add=true") { launchSingleTop = true } }
                )
            }
            }
            val salarySectionState = stringResource(
                if (showSalarySection) R.string.dashboard_salary_section_expanded
                else R.string.dashboard_salary_section_collapsed
            )
            OutlinedButton(
                onClick = { showSalarySection = !showSalarySection },
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = salarySectionState }
            ) {
                Text(stringResource(R.string.dashboard_salary_sources_title), modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (showSalarySection) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            if (showSalarySection) {
                SalaryIncomeCard(
                    sources = salarySources,
                    currency = currency,
                    amountsVisible = amountsVisible,
                    onAdd = {
                        editingSalarySourceId = null
                        showSalarySourceDialog = true
                    },
                    onEdit = { source ->
                        editingSalarySourceId = source.id
                        showSalarySourceDialog = true
                    },
                    onDelete = { source -> deletingSalarySourceId = source.id }
                )
            }
            Spacer(modifier = Modifier.navigationBarsPadding().height(88.dp))
        }
        }
    }

    if (showQuickExpenseSheet) {
        QuickExpenseSheet(
            currency = currency,
            sheetState = quickExpenseSheetState,
            isSaving = vm.quickExpenseSaving,
            onDismissRequest = { showQuickExpenseSheet = false },
            onSave = vm::addQuickExpense
        )
    }
    if (showQuickActionsSheet) {
        QuickActionsSheet(
            sheetState = quickActionsSheetState,
            onDismissRequest = { showQuickActionsSheet = false },
            onAction = { action -> pendingQuickAction = action }
        )
    }

    val editingSalarySource = salarySources.firstOrNull { it.id == editingSalarySourceId }
    if (showSalarySourceDialog) {
        SalarySourceDialog(
            source = editingSalarySource,
            defaultName = stringResource(R.string.dashboard_salary_default_name, salarySources.size + 1),
            currency = currency,
            onDismiss = { showSalarySourceDialog = false },
            onSave = { name, amountCents, frequency ->
                val source = SalarySource(
                    id = editingSalarySource?.id ?: UUID.randomUUID().toString(),
                    name = name,
                    amountCents = amountCents,
                    frequency = frequency
                )
                val updatedSources = if (editingSalarySource == null) {
                    salarySources + source
                } else {
                    salarySources.map { if (it.id == source.id) source else it }
                }
                val totalIsValid = try {
                    updatedSources.monthlyEquivalentCents()
                    true
                } catch (_: ArithmeticException) {
                    false
                }
                if (totalIsValid) {
                    vm.saveSalarySources(updatedSources)
                    showSalarySourceDialog = false
                }
                totalIsValid
            }
        )
    }

    val deletingSalarySource = salarySources.firstOrNull { it.id == deletingSalarySourceId }
    if (deletingSalarySource != null) {
        AlertDialog(
            onDismissRequest = { deletingSalarySourceId = null },
            title = { Text(stringResource(R.string.dashboard_salary_delete_title)) },
            text = { Text(stringResource(R.string.dashboard_salary_delete_message, deletingSalarySource.name.ifBlank { stringResource(R.string.dashboard_salary_legacy_name) })) },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveSalarySources(salarySources.filterNot { it.id == deletingSalarySource.id })
                    deletingSalarySourceId = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingSalarySourceId = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

private fun SalaryFrequency.labelRes(): Int = when (this) {
    SalaryFrequency.WEEKLY -> R.string.salary_frequency_weekly
    SalaryFrequency.BIWEEKLY -> R.string.salary_frequency_biweekly
    SalaryFrequency.MONTHLY -> R.string.salary_frequency_monthly
}

@Composable
private fun SalaryIncomeCard(
    sources: List<SalarySource>,
    currency: String,
    amountsVisible: Boolean,
    onAdd: () -> Unit,
    onEdit: (SalarySource) -> Unit,
    onDelete: (SalarySource) -> Unit
) {
    val monthlyTotal = remember(sources) { sources.monthlyEquivalentCents() }
    val legacyName = stringResource(R.string.dashboard_salary_legacy_name)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.dashboard_salary_sources_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(
                        R.string.dashboard_salary_sources_total,
                        if (amountsVisible) money(monthlyTotal, currency)
                        else stringResource(R.string.dashboard_amount_hidden)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (sources.isEmpty()) {
                Text(
                    stringResource(R.string.dashboard_salary_sources_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                sources.forEachIndexed { index, source ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                source.name.ifBlank { legacyName },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                stringResource(
                                    R.string.dashboard_salary_source_period,
                                    if (amountsVisible) money(source.amountCents, currency)
                                    else stringResource(R.string.dashboard_amount_hidden),
                                    stringResource(source.frequency.labelRes())
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                stringResource(
                                    R.string.dashboard_salary_source_monthly,
                                    if (amountsVisible) money(source.frequency.monthlyEquivalentCents(source.amountCents), currency)
                                    else stringResource(R.string.dashboard_amount_hidden)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        IconButton(onClick = { onEdit(source) }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(
                                    R.string.dashboard_salary_edit_content_description,
                                    source.name.ifBlank { legacyName }
                                )
                            )
                        }
                        IconButton(onClick = { onDelete(source) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(
                                    R.string.dashboard_salary_delete_content_description,
                                    source.name.ifBlank { legacyName }
                                )
                            )
                        }
                    }
                }
            }
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.dashboard_salary_add))
            }
        }
    }
}

@Composable
private fun SalarySourceDialog(
    source: SalarySource?,
    defaultName: String,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (name: String, amountCents: Long, frequency: SalaryFrequency) -> Boolean
) {
    val legacyName = stringResource(R.string.dashboard_salary_legacy_name)
    var name by rememberSaveable(source?.id, defaultName) {
        mutableStateOf(source?.name?.ifBlank { legacyName } ?: defaultName)
    }
    var salaryText by rememberSaveable(source?.id) {
        mutableStateOf(source?.amountCents?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "")
    }
    var frequency by rememberSaveable(source?.id) {
        mutableStateOf(source?.frequency ?: SalaryFrequency.WEEKLY)
    }
    var error by rememberSaveable(source?.id) { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (source == null) R.string.dashboard_salary_add_title else R.string.dashboard_salary_edit_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60); error = null },
                    label = { Text(stringResource(R.string.dashboard_salary_name_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = salaryText,
                    onValueChange = { salaryText = sanitizeDecimalInput(it, 2); error = null },
                    label = { Text(stringResource(R.string.debts_plan_salary_label)) },
                    supportingText = { Text(stringResource(R.string.debts_plan_salary_helper)) },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.debts_plan_frequency_label), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SalaryFrequency.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = frequency == option,
                            onClick = { frequency = option; error = null },
                            shape = SegmentedButtonDefaults.itemShape(index, SalaryFrequency.entries.size),
                            label = { Text(stringResource(option.labelRes())) }
                        )
                    }
                }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = parseMoneyToCents(salaryText)
                error = when {
                    name.isBlank() -> R.string.dashboard_salary_name_invalid
                    amount == null || amount <= 0L -> R.string.debts_plan_salary_invalid
                    amount > frequency.maxSalaryAmountCents -> R.string.debts_plan_salary_too_large
                    else -> null
                }
                if (error == null && amount != null && !onSave(name.trim(), amount, frequency)) {
                    error = R.string.dashboard_salary_total_too_large
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// ==========================================
// COMPONENTES DE LAS TARJETAS DEL DASHBOARD
// ==========================================

@Composable
private fun DashboardSkeletonCard(modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp) {
    Card(modifier.fillMaxWidth().height(height)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(3) { index ->
                Box(
                    Modifier
                        .fillMaxWidth(if (index == 1) 0.62f else 0.88f)
                        .height(if (index == 0) 20.dp else 14.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), MaterialTheme.shapes.small)
                )
            }
        }
    }
}

@Composable
private fun DashboardErrorCard(message: String, onRetry: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        UiStateErrorContent(message, onRetry)
    }
}

@Composable
private fun DashboardFinanceEmptyCard(onCreateClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.dashboard_card_balance), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.dashboard_empty_finances), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onCreateClick) { Text(stringResource(R.string.dashboard_create_movement)) }
        }
    }
}

@Composable
private fun BalanceCard(
    balance: Long,
    income: Long,
    spent: Long,
    currency: String,
    amountsVisible: Boolean,
    onToggleAmounts: () -> Unit,
    onClick: () -> Unit
) {
    val isPositive = balance > 0L
    val isNegative = balance < 0L
    val ratio = if (income > 0L) spent.toDouble() / income.toDouble() else null
    val balanceColor = when {
        isNegative -> MaterialTheme.colorScheme.onErrorContainer
        isPositive -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val containerColor = when {
        isNegative -> MaterialTheme.colorScheme.errorContainer
        isPositive -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_card_balance),
                        style = MaterialTheme.typography.labelLarge,
                        color = balanceColor
                    )
                    Text(
                        text = if (amountsVisible) money(balance, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.headlineMedium.withTabularFigures(),
                        fontWeight = FontWeight.Bold,
                        color = balanceColor,
                    )
                }
                IconButton(onClick = onToggleAmounts) {
                    Icon(
                        imageVector = if (amountsVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = stringResource(
                            if (amountsVisible) R.string.dashboard_hide_amounts else R.string.dashboard_show_amounts
                        ),
                        tint = balanceColor
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        isPositive -> Icons.AutoMirrored.Filled.TrendingUp
                        isNegative -> Icons.AutoMirrored.Filled.TrendingDown
                        else -> Icons.Filled.Remove
                    },
                    contentDescription = null,
                    tint = balanceColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        when {
                            isPositive -> R.string.dashboard_balance_surplus
                            isNegative -> R.string.dashboard_balance_deficit
                            else -> R.string.dashboard_balance_even
                        }
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = balanceColor
                )
            }

            if (ratio != null && amountsVisible) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.dashboard_spending_ratio, (ratio * 100).toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = balanceColor,
                            modifier = Modifier.weight(1f)
                        )
                        InfoTooltip(
                            text = stringResource(R.string.tooltip_balance_ratio),
                            rich = false,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (ratio >= 1.0) MaterialTheme.colorScheme.error else balanceColor,
                        trackColor = balanceColor.copy(alpha = 0.18f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FinancialMetricCard(
    title: String,
    amount: String,
    icon: ImageVector,
    accentColor: Color,
    amountsVisible: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) {},
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .semantics(mergeDescendants = true) {}
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accentColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (amountsVisible) amount else stringResource(R.string.dashboard_amount_hidden),
                style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@Composable
private fun StatisticsShortcutCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dashboard_view_all_stats),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            InfoTooltip(text = stringResource(R.string.tooltip_stats_description))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ExpiringDocumentsCard(
    docs: List<Document>,
    onClick: () -> Unit,
    onDocumentClick: (String) -> Unit,
    onCreateClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.dashboard_card_expiring_docs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (docs.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = ExtendedTheme.success,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.dashboard_no_expiring_docs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = onCreateClick) {
                        Text(stringResource(R.string.dashboard_create_document))
                    }
                }
            } else {
                docs.forEach { doc ->
                    val expiryDate = doc.expiryDateEpochDay?.let { LocalDate.ofEpochDay(it) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onDocumentClick(doc.id) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = doc.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.dashboard_owner_category_format, doc.ownerName, doc.category),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DocumentStatusBadge(expiryDate)
                    }
                }
            }
        }
    }
}

@Composable
private fun NearestGoalCard(
    goal: Goal?,
    currency: String,
    amountsVisible: Boolean,
    onClick: () -> Unit,
    onCreateClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.dashboard_card_nearest_goal),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (goal == null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_no_goals),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onCreateClick) {
                        Text(stringResource(R.string.dashboard_create_goal))
                    }
                }
            } else {
                Text(
                    text = goal.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                // Progreso monetario
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(
                            R.string.common_amount_progress_format,
                            if (amountsVisible) money(goal.currentAmountCents, currency)
                            else stringResource(R.string.dashboard_amount_hidden),
                            if (amountsVisible) money(goal.targetAmountCents, currency)
                            else stringResource(R.string.dashboard_amount_hidden)
                        ),
                        style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val percent = (goal.progressPercent * 100).toInt()
                    Text(
                        text = stringResource(R.string.common_percent_format, percent),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LinearProgressIndicator(
                    progress = { goal.progressPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                )

                goal.targetDateEpochDay?.let { epoch ->
                    val targetDate = LocalDate.ofEpochDay(epoch)
                    val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), targetDate)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when {
                                daysLeft < 0L -> stringResource(R.string.goals_expired)
                                daysLeft == 0L -> stringResource(R.string.document_status_due_today)
                                else -> stringResource(R.string.common_days_left_format, daysLeft)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (daysLeft < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        InfoTooltip(
                            text = stringResource(R.string.tooltip_goal_target_date, formatDate(targetDate)) +
                                " " + stringResource(R.string.tooltip_goal_days_left),
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalDebtCard(
    totalDebt: Long,
    activeCount: Int,
    creditors: List<String>,
    currency: String,
    amountsVisible: Boolean,
    onClick: () -> Unit,
    onCreateClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.dashboard_card_total_debt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        InfoTooltip(
                            text = buildString {
                                append(stringResource(R.string.tooltip_debt_breakdown))
                                if (creditors.isNotEmpty()) append(" ").append(creditors.joinToString())
                            },
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    Text(
                        text = if (amountsVisible) money(totalDebt, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                        fontWeight = FontWeight.Bold,
                        color = if (totalDebt > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (activeCount > 0) {
                            stringResource(R.string.dashboard_active_debts_count, activeCount)
                        } else {
                            stringResource(R.string.dashboard_no_active_debts)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeCount == 0) {
                        Button(onClick = onCreateClick) {
                            Text(stringResource(R.string.dashboard_create_debt))
                        }
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuickExpenseSheet(
    currency: String,
    sheetState: SheetState,
    isSaving: Boolean,
    onDismissRequest: () -> Unit,
    onSave: (Long, String, String) -> Unit
) {
    var nameText by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf(ExpenseCategory.COMIDA.name) }
    var amountError by rememberSaveable { mutableStateOf(false) }
    val amountFocusRequester = remember { FocusRequester() }
    val haptics = rememberAppHaptics()
    val amountCents = remember(amountText) { parseMoneyToCents(amountText) }
    val selectedCategory = ExpenseCategory.entries.first { it.name == categoryName }

    LaunchedEffect(Unit) { amountFocusRequester.requestFocus() }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.dashboard_quick_expense_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = sanitizeDecimalInput(it, 2)
                    amountError = false
                },
                label = { Text(stringResource(R.string.dashboard_quick_expense_amount_label)) },
                prefix = { Text(currency) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                isError = amountError,
                supportingText = if (amountError) {
                    { Text(stringResource(R.string.amount_positive_required)) }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocusRequester)
            )
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it.take(60) },
                label = { Text(stringResource(R.string.dashboard_quick_expense_name_label)) },
                placeholder = { Text(stringResource(R.string.dashboard_quick_expense_name_hint)) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    if (!isSaving) {
                        if (amountCents == null || amountCents <= 0L) {
                            amountError = true
                            haptics.perform(AppHapticEvent.Reject)
                        } else onSave(amountCents, categoryName, nameText)
                    }
                }),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Column {
                Text(
                    text = stringResource(R.string.dashboard_quick_expense_category_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpenseCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { categoryName = category.name },
                            label = { Text(category.label()) },
                            leadingIcon = {
                                Icon(category.icon(), contentDescription = null, tint = category.color())
                            }
                        )
                    }
                }
            }
            Button(
                enabled = !isSaving,
                onClick = {
                    if (amountCents == null || amountCents <= 0L) {
                        amountError = true
                        haptics.perform(AppHapticEvent.Reject)
                    }
                    else onSave(amountCents, categoryName, nameText)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.dashboard_quick_expense_save))
            }
        }
    }
}

private enum class QuickAction {
    EXPENSE,
    INCOME,
    DOCUMENT,
    GOAL,
    DEBT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickActionsSheet(
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    onAction: (QuickAction) -> Unit
) {
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.dashboard_quick_actions_title)

    fun selectAction(action: QuickAction) {
        onAction(action)
        scope.launch {
            sheetState.hide()
            onDismissRequest()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.headlineSmall
            )
            QuickActionRow(
                title = stringResource(R.string.dashboard_quick_action_new_expense),
                icon = Icons.Filled.Payments,
                onClick = { selectAction(QuickAction.EXPENSE) }
            )
            QuickActionRow(
                title = stringResource(R.string.dashboard_quick_action_new_income),
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                tint = ExtendedTheme.success,
                onClick = { selectAction(QuickAction.INCOME) }
            )
            QuickActionRow(
                title = stringResource(R.string.dashboard_quick_action_new_document),
                icon = Icons.Filled.Description,
                onClick = { selectAction(QuickAction.DOCUMENT) }
            )
            QuickActionRow(
                title = stringResource(R.string.dashboard_quick_action_new_goal),
                icon = Icons.Filled.Flag,
                onClick = { selectAction(QuickAction.GOAL) }
            )
            QuickActionRow(
                title = stringResource(R.string.dashboard_quick_action_new_debt),
                icon = Icons.Filled.AccountBalance,
                onClick = { selectAction(QuickAction.DEBT) }
            )
        }
    }
}

@Composable
private fun QuickActionRow(
    title: String,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
