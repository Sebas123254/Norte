package com.sierracode.norte.feature.goals

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalMovement
import com.sierracode.norte.data.local.entity.GoalPriority
import com.sierracode.norte.data.local.entity.GoalStatus
import com.sierracode.norte.data.local.repository.GoalRepository
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import com.sierracode.norte.ui.components.EmptyState
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.rememberSelectionState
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

// =============================================================
// ENUMS & HELPERS
// =============================================================

enum class GoalStatusFilter {
    TODAS,
    PENDIENTES,
    COMPLETADAS
}

@Composable
fun GoalPriority.label(): String = stringResource(when (this) {
    GoalPriority.ALTA -> R.string.goal_ui_priority_high
    GoalPriority.MEDIA -> R.string.goal_ui_priority_medium
    GoalPriority.BAJA -> R.string.goal_ui_priority_low
})

@Composable
fun GoalPriority.color(): Color = when (this) {
    GoalPriority.ALTA -> MaterialTheme.colorScheme.onErrorContainer
    GoalPriority.MEDIA -> ExtendedTheme.onWarningContainer
    GoalPriority.BAJA -> ExtendedTheme.onSuccessContainer
}

@Composable
fun GoalPriority.containerColor(): Color = when (this) {
    GoalPriority.ALTA -> MaterialTheme.colorScheme.errorContainer
    GoalPriority.MEDIA -> ExtendedTheme.warningContainer
    GoalPriority.BAJA -> ExtendedTheme.successContainer
}

@Composable
fun GoalStatus.label(): String = stringResource(when (this) {
    GoalStatus.PENDIENTE -> R.string.goal_ui_status_pending
    GoalStatus.EN_PROGRESO -> R.string.goal_ui_status_in_progress
    GoalStatus.COMPLETADO -> R.string.goal_ui_status_completed
})

@Composable
fun GoalStatus.color(): Color = when (this) {
    GoalStatus.PENDIENTE -> MaterialTheme.colorScheme.onSurfaceVariant
    GoalStatus.EN_PROGRESO -> MaterialTheme.colorScheme.onPrimaryContainer
    GoalStatus.COMPLETADO -> ExtendedTheme.onSuccessContainer
}

@Composable
fun GoalStatus.containerColor(): Color = when (this) {
    GoalStatus.PENDIENTE -> MaterialTheme.colorScheme.surfaceVariant
    GoalStatus.EN_PROGRESO -> MaterialTheme.colorScheme.primaryContainer
    GoalStatus.COMPLETADO -> ExtendedTheme.successContainer
}

private fun formatTimestamp(epochMillis: Long): String {
    val ldt = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    return "${formatDate(ldt.toLocalDate())} ${ldt.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))}"
}

private fun formatEpochDay(epochDay: Long): String {
    val date = LocalDate.ofEpochDay(epochDay)
    return formatDate(date)
}

private fun centsToInputString(cents: Long): String {
    if (cents <= 0L) return ""
    val amount = cents / 100.0
    return if (amount % 1.0 == 0.0) amount.toLong().toString() else "%.2f".format(Locale.US, amount)
}

internal fun suggestedSavingsIncomePercentage(suggestedSavingsCents: Long, monthlyIncomeCents: Long): Int =
    (suggestedSavingsCents.toDouble() * 100.0 / monthlyIncomeCents.toDouble()).roundToInt()

// =============================================================
// VIEW MODEL
// =============================================================

data class DeletedGoalUndo(
    val goal: Goal,
    val movements: List<GoalMovement>
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val repo: GoalRepository,
    salaryRepo: SalaryRepository,
    private val settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val baseCurrency: StateFlow<String> =
        settingsStore.settings
            .map { it.baseCurrency }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = "MXN"
            )

    val amountsVisible: StateFlow<Boolean> = settingsStore.settings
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

    private val refreshVersion = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val goals: StateFlow<UiState<List<Goal>>> = refreshVersion
        .flatMapLatest {
            repo.observeAll().asUiState(
                errorMessage = context.getString(R.string.goals_load_error),
                isEmpty = { it.isEmpty() },
                emitLoading = { !_isRefreshing.value }
            ).onEach { state ->
                if (state !is UiState.Loading) _isRefreshing.value = false
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun refresh() {
        _isRefreshing.value = true
        refreshVersion.update { it + 1 }
    }

    fun retry() {
        _isRefreshing.value = false
        refreshVersion.update { it + 1 }
    }

    private val _filterStatus = MutableStateFlow(GoalStatusFilter.TODAS)
    val filterStatus: StateFlow<GoalStatusFilter> = _filterStatus.asStateFlow()

    private val _filterPriority = MutableStateFlow<GoalPriority?>(null)
    val filterPriority: StateFlow<GoalPriority?> = _filterPriority.asStateFlow()

    fun setFilterStatus(status: GoalStatusFilter) {
        _filterStatus.value = status
    }

    fun setFilterPriority(priority: GoalPriority?) {
        _filterPriority.value = priority
    }

    // --- Undo ---
    private val _pendingUndo = MutableStateFlow<List<DeletedGoalUndo>>(emptyList())
    val pendingUndo: StateFlow<List<DeletedGoalUndo>> = _pendingUndo.asStateFlow()

    fun deleteGoalsWithUndo(goals: List<Goal>) = viewModelScope.launch {
        val undo = goals.map { DeletedGoalUndo(it, repo.deleteWithMovements(it)) }
        _pendingUndo.value = undo
    }

    fun deleteGoalWithUndo(goal: Goal) = deleteGoalsWithUndo(listOf(goal))

    fun undoDelete() = viewModelScope.launch {
        _pendingUndo.value.forEach { undo ->
            repo.restoreGoalWithMovements(undo.goal, undo.movements)
        }
        _pendingUndo.value = emptyList()
    }

    fun consumeUndo() {
        _pendingUndo.value = emptyList()
    }

    // --- Goal Operations ---
    fun observeGoal(goalId: String): Flow<Goal?> = repo.observeById(goalId)

    fun observeMovements(goalId: String): Flow<List<GoalMovement>> = repo.observeMovements(goalId)

    suspend fun getGoalById(goalId: String): Goal? = repo.getById(goalId)

    fun saveGoal(
        id: String?,
        title: String,
        description: String?,
        targetAmountCents: Long,
        currentAmountCents: Long,
        priority: GoalPriority,
        status: GoalStatus,
        targetDateEpochDay: Long?,
        onDone: () -> Unit
    ) = viewModelScope.launch {
        val existing = id?.let { repo.getById(it) }
        val goal = existing?.copy(
            title = title.trim(),
            description = description?.trim()?.ifBlank { null },
            targetAmountCents = targetAmountCents,
            currentAmountCents = currentAmountCents,
            priority = priority,
            status = status,
            targetDateEpochDay = targetDateEpochDay
        ) ?: Goal(
            id = id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            description = description?.trim()?.ifBlank { null },
            targetAmountCents = targetAmountCents,
            currentAmountCents = currentAmountCents,
            priority = priority,
            status = status,
            targetDateEpochDay = targetDateEpochDay
        )
        repo.upsert(goal)
        onDone()
    }

    fun addSavingsMovement(
        goalId: String,
        amountCents: Long,
        description: String?
    ) = viewModelScope.launch {
        repo.addMovement(goalId, amountCents, description)
    }

    fun completeGoalWithExpense(
        goalId: String,
        currency: String
    ) = viewModelScope.launch {
        repo.completeGoalWithExpense(goalId, currency)
    }

    // --- Ahorro mensual sugerido (solo si faltan al menos 30 días) ---
    fun getSuggestedMonthlySavings(goal: Goal): Long? {
        return calculateSuggestedMonthlySavings(goal)
    }
}

// =============================================================
// PANTALLA: LISTA DE METAS
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    nav: NavController,
    vm: GoalsViewModel = hiltViewModel()
) {
    val goalsState by vm.goals.collectAsState()
    val items = (goalsState as? UiState.Loaded<List<Goal>>)?.data.orEmpty()
    val currency by vm.baseCurrency.collectAsState()
    val amountsVisible by vm.amountsVisible.collectAsState()
    val monthlyIncomeCents by vm.monthlyIncomeCents.collectAsState()
    val filterStatus by vm.filterStatus.collectAsState()
    val filterPriority by vm.filterPriority.collectAsState()
    val pendingUndo by vm.pendingUndo.collectAsState()
    val selection = rememberSelectionState()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var depositingGoal by remember { mutableStateOf<Goal?>(null) }
    val defaultDepositNote = stringResource(R.string.goal_default_deposit_note)
    val activeFilterCount =
        (if (filterStatus == GoalStatusFilter.TODAS) 0 else 1) +
            (if (filterPriority == null) 0 else 1)

    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val undoMessage = when {
        pendingUndo.isEmpty() -> null
        pendingUndo.size == 1 -> stringResource(R.string.goal_deleted_snackbar, pendingUndo.single().goal.title)
        else -> stringResource(R.string.goals_deleted_snackbar_many, pendingUndo.size)
    }

    LaunchedEffect(pendingUndo) {
        if (pendingUndo.isEmpty()) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = undoMessage ?: return@LaunchedEffect,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            vm.undoDelete()
        } else {
            vm.consumeUndo()
        }
    }

    val filteredItems = items.filter { goal ->
        val matchesStatus = when (filterStatus) {
            GoalStatusFilter.TODAS -> true
            GoalStatusFilter.PENDIENTES -> goal.status != GoalStatus.COMPLETADO
            GoalStatusFilter.COMPLETADAS -> goal.status == GoalStatus.COMPLETADO
        }
        val matchesPriority = filterPriority == null || goal.priority == filterPriority
        matchesStatus && matchesPriority
    }

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(filteredItems) {
        selection.retainOnly(filteredItems.map { it.id }.toSet())
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { selection.selectAll(filteredItems.map { it.id }) },
                    onEdit = if (selection.count == 1) ({
                        nav.navigate("goals/edit/${selection.selected.first()}")
                        selection.clear()
                    }) else null,
                    onDelete = {
                        vm.deleteGoalsWithUndo(filteredItems.filter { selection.isSelected(it.id) })
                        selection.clear()
                    }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.goal_ui_screen_title)) }
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("goals/create") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.goal_ui_new_goal)) },
                    text = { Text(stringResource(R.string.goal_ui_new_goal)) }
                )
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            FilterPanelToggle(
                expanded = filtersExpanded,
                activeFilterCount = activeFilterCount,
                onToggle = { filtersExpanded = !filtersExpanded },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            if (filtersExpanded) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState(initial = Int.MAX_VALUE))
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterStatus == GoalStatusFilter.TODAS,
                        onClick = { vm.setFilterStatus(GoalStatusFilter.TODAS) },
                        label = { Text(stringResource(R.string.goals_filter_all_count, items.size)) }
                    )
                    FilterChip(
                        selected = filterStatus == GoalStatusFilter.PENDIENTES,
                        onClick = {
                            vm.setFilterStatus(
                                if (filterStatus == GoalStatusFilter.PENDIENTES) GoalStatusFilter.TODAS
                                else GoalStatusFilter.PENDIENTES
                            )
                        },
                        label = {
                            val count = items.count { it.status != GoalStatus.COMPLETADO }
                            Text(stringResource(R.string.goals_filter_pending_count, count))
                        }
                    )
                    FilterChip(
                        selected = filterStatus == GoalStatusFilter.COMPLETADAS,
                        onClick = {
                            vm.setFilterStatus(
                                if (filterStatus == GoalStatusFilter.COMPLETADAS) GoalStatusFilter.TODAS
                                else GoalStatusFilter.COMPLETADAS
                            )
                        },
                        label = {
                            val count = items.count { it.status == GoalStatus.COMPLETADO }
                            Text(stringResource(R.string.goals_filter_completed_count, count))
                        }
                    )
                }

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState(initial = Int.MAX_VALUE))
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterPriority == null,
                        onClick = { vm.setFilterPriority(null) },
                        label = { Text(stringResource(R.string.goal_ui_any_priority)) }
                    )
                    GoalPriority.entries.forEach { priority ->
                        FilterChip(
                            selected = filterPriority == priority,
                            onClick = {
                                vm.setFilterPriority(if (filterPriority == priority) null else priority)
                            },
                            label = { Text(stringResource(R.string.goals_priority_format, priority.label())) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // --- Lista de Metas ---
            Crossfade(targetState = goalsState, animationSpec = tween(120), label = "goals-state") { state ->
            when (state) {
                UiState.Loading -> UiStateLoadingCards()
                is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                UiState.Empty -> EmptyState(
                    icon = Icons.Filled.Savings,
                    title = stringResource(R.string.goal_ui_empty),
                    body = "",
                    actionLabel = stringResource(R.string.goal_ui_create_goal),
                    onAction = { nav.navigate("goals/create") }
                )
                is UiState.Loaded<*> -> if (filteredItems.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.FilterAltOff,
                        title = stringResource(R.string.goal_ui_no_filter_matches),
                        body = "",
                        actionLabel = stringResource(R.string.goal_ui_clear_filters),
                        onAction = {
                            vm.setFilterStatus(GoalStatusFilter.TODAS)
                            vm.setFilterPriority(null)
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items = filteredItems, key = { goal -> goal.id }) { goal ->
                            GoalCard(
                                goal = goal,
                                currency = currency,
                                amountsVisible = amountsVisible,
                                monthlyIncomeCents = monthlyIncomeCents,
                                suggestedSavings = vm.getSuggestedMonthlySavings(goal),
                                onDeposit = { depositingGoal = goal },
                                onClick = {
                                    if (selection.isActive) selection.toggle(goal.id)
                                    else nav.navigate("goals/${goal.id}")
                                },
                                onEdit = { nav.navigate("goals/edit/${goal.id}") },
                                onDelete = { vm.deleteGoalWithUndo(goal) },
                                onLongClick = {
                                    if (!selection.isSelected(goal.id)) selection.toggle(goal.id)
                                },
                                selected = selection.isSelected(goal.id)
                            )
                        }
                    }
                    }
                }
                }
            }
        }
    }

    depositingGoal?.let { goal ->
        SavingsMovementDialog(
            title = stringResource(R.string.goal_ui_deposit_dialog_title),
            confirmButtonText = stringResource(R.string.goal_ui_deposit_action),
            currency = currency,
            onDismiss = { depositingGoal = null },
            onConfirm = { amountCents, note ->
                vm.addSavingsMovement(goal.id, amountCents, note.ifBlank { defaultDepositNote })
                depositingGoal = null
            }
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun GoalCard(
    goal: Goal,
    currency: String,
    amountsVisible: Boolean,
    monthlyIncomeCents: Long,
    suggestedSavings: Long?,
    onDeposit: () -> Unit,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val isCompleted = goal.status == GoalStatus.COMPLETADO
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
                isCompleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Título + Chips + Menú
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!goal.description.isNullOrBlank()) {
                        Text(
                            text = goal.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                            text = { Text(stringResource(R.string.goal_ui_view_details)) },
                            onClick = {
                                menuOpen = false
                                onClick()
                            },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Badges de prioridad y estado
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (goal.priority == GoalPriority.ALTA) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = goal.priority.containerColor()
                    ) {
                        Text(
                            text = stringResource(R.string.goals_priority_format, goal.priority.label()),
                            color = goal.priority.color(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (goal.status != GoalStatus.PENDIENTE) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = goal.status.containerColor()
                    ) {
                        Text(
                            text = goal.status.label(),
                            color = goal.status.color(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!isCompleted && goal.targetDateEpochDay != null) {
                    val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.ofEpochDay(goal.targetDateEpochDay))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (daysLeft >= 0) ExtendedTheme.successContainer
                        else ExtendedTheme.warningContainer
                    ) {
                        Text(
                            text = if (daysLeft >= 0) stringResource(R.string.common_days_left_format, daysLeft) else stringResource(R.string.goal_ui_expired),
                            color = if (daysLeft >= 0) ExtendedTheme.onSuccessContainer
                            else ExtendedTheme.onWarningContainer,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Barra de progreso
            LinearProgressIndicator(
                progress = { goal.progressPercent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
                color = if (isCompleted) ExtendedTheme.success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Avance monetario y porcentaje
            val percentInt = (goal.progressPercent.coerceIn(0f, 1f) * 100).toInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.common_amount_progress_format,
                        if (amountsVisible) money(goal.currentAmountCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                        if (amountsVisible) money(goal.targetAmountCents, currency) else stringResource(R.string.dashboard_amount_hidden)
                    ),
                    style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.common_percent_format, percentInt),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isCompleted) ExtendedTheme.success else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Ahorro mensual sugerido (si faltan >= 30 días)
            if (suggestedSavings != null && suggestedSavings > 0L && !isCompleted) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            MaterialTheme.shapes.small
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = stringResource(
                                R.string.goals_suggested_saving_labeled,
                                if (amountsVisible) money(suggestedSavings, currency) else stringResource(R.string.dashboard_amount_hidden)
                            ),
                            style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                        if (amountsVisible && monthlyIncomeCents > 0L) {
                            val incomePercentage = suggestedSavingsIncomePercentage(suggestedSavings, monthlyIncomeCents)
                            Text(
                                text = stringResource(R.string.goals_suggested_saving_income_percent, incomePercentage),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (incomePercentage > 50) ExtendedTheme.warning
                                else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (!isCompleted) {
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(onClick = onDeposit, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.goal_ui_deposit_action))
                }
            }
        }
    }
}

// =============================================================
// PANTALLA: DETALLE DE META
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailScreen(
    nav: NavController,
    goalId: String,
    vm: GoalsViewModel = hiltViewModel()
) {
    val goalFlow = remember(goalId) { vm.observeGoal(goalId) }
    val goal by goalFlow.collectAsState(initial = null)
    val movementsFlow = remember(goalId) { vm.observeMovements(goalId) }
    val movements by movementsFlow.collectAsState(initial = emptyList())
    val currency by vm.baseCurrency.collectAsState()
    val amountsVisible by vm.amountsVisible.collectAsState()
    val monthlyIncomeCents by vm.monthlyIncomeCents.collectAsState()

    var showDepositDialog by rememberSaveable { mutableStateOf(false) }
    var showWithdrawDialog by rememberSaveable { mutableStateOf(false) }
    var showBuyConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var deletionPending by rememberSaveable { mutableStateOf(false) }
    var deletedGoalSnapshot by remember { mutableStateOf<Goal?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val currentGoal = goal ?: deletedGoalSnapshot
    val undoLabel = stringResource(R.string.action_undo)
    val purchaseCompletedMessage = stringResource(R.string.goal_ui_purchase_completed)
    val defaultDepositNote = stringResource(R.string.goal_default_deposit_note)
    val defaultWithdrawalNote = stringResource(R.string.goal_default_withdrawal_note)

    if (currentGoal == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.goal_ui_detail_title)) },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val isCompleted = currentGoal.status == GoalStatus.COMPLETADO
    val suggestedSavings = vm.getSuggestedMonthlySavings(currentGoal)
    val undoMessage = stringResource(R.string.goal_deleted_snackbar, currentGoal.title)
    val depositMessageFormat = stringResource(R.string.goals_deposit_registered_format)
    val withdrawalMessageFormat = stringResource(R.string.goals_withdrawal_registered_format)
    val hiddenAmount = stringResource(R.string.dashboard_amount_hidden)

    fun deleteGoalWithUndo() {
        if (deletionPending) return
        deletionPending = true
        deletedGoalSnapshot = currentGoal
        coroutineScope.launch {
            vm.deleteGoalWithUndo(currentGoal).join()
            val result = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                vm.undoDelete().join()
                deletedGoalSnapshot = null
                deletionPending = false
            } else {
                vm.consumeUndo()
                nav.popBackStack()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.goal_ui_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (!deletionPending) {
                        IconButton(onClick = { nav.navigate("goals/edit/${currentGoal.id}") }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = ::deleteGoalWithUndo) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Tarjeta Principal con Título y Estado ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentGoal.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (!currentGoal.description.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = currentGoal.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = currentGoal.priority.containerColor()
                        ) {
                            Text(
                                text = stringResource(R.string.goals_priority_format, currentGoal.priority.label()),
                                color = currentGoal.priority.color(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = currentGoal.status.containerColor()
                        ) {
                            Text(
                                text = currentGoal.status.label(),
                                color = currentGoal.status.color(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (currentGoal.targetDateEpochDay != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val targetDate = LocalDate.ofEpochDay(currentGoal.targetDateEpochDay)
                        val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), targetDate)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.goals_target_date_summary,
                                    formatEpochDay(currentGoal.targetDateEpochDay),
                                    if (daysLeft >= 0) {
                                        stringResource(R.string.goals_days_remaining_detail, daysLeft)
                                    } else {
                                        stringResource(R.string.goals_expired)
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // --- Progreso y Montos ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val percentInt = (currentGoal.progressPercent.coerceIn(0f, 1f) * 100).toInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.goal_ui_savings_progress),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.common_percent_format, percentInt),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCompleted) ExtendedTheme.success else MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { currentGoal.progressPercent.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(MaterialTheme.shapes.small),
                        color = if (isCompleted) ExtendedTheme.success else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.goal_ui_saved_amount), style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = if (amountsVisible) money(currentGoal.currentAmountCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                                style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                                fontWeight = FontWeight.Bold,
                                color = if (isCompleted) ExtendedTheme.success else MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val remaining = maxOf(0L, currentGoal.targetAmountCents - currentGoal.currentAmountCents)
                            Text(stringResource(R.string.goal_ui_remaining_amount), style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = if (amountsVisible) money(remaining, currency) else stringResource(R.string.dashboard_amount_hidden),
                                style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.goal_ui_target_amount), style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = if (amountsVisible) money(currentGoal.targetAmountCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                                style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // --- Ahorro sugerido por mes (solo si faltan al menos 30 días) ---
            if (suggestedSavings != null && suggestedSavings > 0L && !isCompleted) {
                val targetDate = LocalDate.ofEpochDay(currentGoal.targetDateEpochDay!!)
                val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), targetDate)
                val monthsApprox = (daysLeft / 30.0).let { "%.1f".format(Locale.US, it) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Savings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.goal_ui_suggested_savings),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(
                                    R.string.goals_suggested_saving_month,
                                    if (amountsVisible) money(suggestedSavings, currency) else stringResource(R.string.dashboard_amount_hidden)
                                ),
                                style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (amountsVisible && monthlyIncomeCents > 0L) {
                                val incomePercentage = suggestedSavingsIncomePercentage(suggestedSavings, monthlyIncomeCents)
                                Text(
                                    text = stringResource(R.string.goals_suggested_saving_income_percent, incomePercentage),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (incomePercentage > 50) ExtendedTheme.warning
                                    else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = stringResource(R.string.goals_days_to_target_format, daysLeft, monthsApprox),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // --- Acciones de Ahorro: Abonar, Retirar y "Ya la compré" ---
            if (!isCompleted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { showDepositDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.goal_ui_deposit_action))
                    }

                    OutlinedButton(
                        onClick = { showWithdrawDialog = true },
                        modifier = Modifier.weight(1f),
                        enabled = currentGoal.currentAmountCents > 0L
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.goal_ui_withdraw_action))
                    }
                }

                FilledTonalButton(
                    onClick = { showBuyConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.goal_ui_already_purchased), fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ExtendedTheme.successContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = ExtendedTheme.success,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.goal_ui_goal_completed_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ExtendedTheme.onSuccessContainer
                            )
                            Text(
                                text = stringResource(R.string.goal_ui_goal_completed_message),
                                style = MaterialTheme.typography.bodySmall,
                                color = ExtendedTheme.success
                            )
                        }
                    }
                }
            }

            // --- Tabla de Movimientos de Ahorro ---
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.goals_movement_count, movements.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (movements.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                ) {
                    Text(
                        text = stringResource(R.string.goal_ui_empty_movements),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        // Encabezado de la tabla
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.goal_ui_date_and_concept),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.goal_ui_amount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()

                        movements.forEach { movement ->
                            val isPositive = movement.amountCents >= 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(
                                            if (isPositive) ExtendedTheme.successContainer else MaterialTheme.colorScheme.errorContainer,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPositive) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                                        contentDescription = null,
                                        tint = if (isPositive) ExtendedTheme.success else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = movement.description?.takeIf { it.isNotBlank() }
                                            ?: stringResource(if (isPositive) R.string.goal_ui_savings_deposit else R.string.goal_ui_savings_withdrawal),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = formatTimestamp(movement.timestamp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (amountsVisible) (if (isPositive) "+" else "-") + money(abs(movement.amountCents), currency)
                                    else stringResource(R.string.dashboard_amount_hidden),
                                    style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPositive) ExtendedTheme.success else MaterialTheme.colorScheme.error
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }

    // =========================================================
    // DIÁLOGOS
    // =========================================================

    // Diálogo Abonar
    if (showDepositDialog) {
        SavingsMovementDialog(
            title = stringResource(R.string.goal_ui_deposit_dialog_title),
            confirmButtonText = stringResource(R.string.goal_ui_deposit_action),
            currency = currency,
            onDismiss = { showDepositDialog = false },
            onConfirm = { amountCents, note ->
                vm.addSavingsMovement(currentGoal.id, amountCents, note.ifBlank { defaultDepositNote })
                showDepositDialog = false
                val message = String.format(
                    Locale.getDefault(),
                    depositMessageFormat,
                    if (amountsVisible) money(amountCents, currency) else hiddenAmount
                )
                coroutineScope.launch { snackbarHostState.showSnackbar(message) }
            }
        )
    }

    // Diálogo Retirar
    if (showWithdrawDialog) {
        SavingsMovementDialog(
            title = stringResource(R.string.goal_ui_withdraw_dialog_title),
            confirmButtonText = stringResource(R.string.goal_ui_withdraw_action),
            currency = currency,
            maxAmountCents = currentGoal.currentAmountCents,
            onDismiss = { showWithdrawDialog = false },
            onConfirm = { amountCents, note ->
                vm.addSavingsMovement(currentGoal.id, -amountCents, note.ifBlank { defaultWithdrawalNote })
                showWithdrawDialog = false
                val message = String.format(
                    Locale.getDefault(),
                    withdrawalMessageFormat,
                    if (amountsVisible) money(amountCents, currency) else hiddenAmount
                )
                coroutineScope.launch { snackbarHostState.showSnackbar(message) }
            }
        )
    }

    // Diálogo Confirmar "Ya la compré"
    if (showBuyConfirmDialog) {
        val expenseAmount = if (currentGoal.targetAmountCents > 0L) currentGoal.targetAmountCents else currentGoal.currentAmountCents
        AlertDialog(
            onDismissRequest = { showBuyConfirmDialog = false },
            icon = { Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = ExtendedTheme.success) },
            title = { Text(stringResource(R.string.goal_ui_mark_purchased_title)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.goals_buy_confirm_body_format,
                            if (amountsVisible) money(expenseAmount, currency) else stringResource(R.string.dashboard_amount_hidden)
                        ),
                        style = MaterialTheme.typography.bodyMedium.withTabularFigures()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.completeGoalWithExpense(currentGoal.id, currency)
                        showBuyConfirmDialog = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(purchaseCompletedMessage)
                        }
                    },
                ) {
                    Text(stringResource(R.string.goal_ui_confirm_purchase))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBuyConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

// =============================================================
// COMPONENTE: DIÁLOGO DE ABONO / RETIRO
// =============================================================

@Composable
private fun SavingsMovementDialog(
    title: String,
    confirmButtonText: String,
    currency: String,
    maxAmountCents: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long, note: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val invalidAmountMessage = stringResource(R.string.goal_ui_invalid_amount)
    val amountExceedsMessage = stringResource(R.string.goal_ui_withdraw_amount_exceeds)
    val haptics = rememberAppHaptics()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = sanitizeDecimalInput(it, 2)
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.goal_ui_amount)) },
                    prefix = { Text(currency) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Botones de monto rápido
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(100L, 200L, 500L, 1000L).forEach { quickAmount ->
                        OutlinedButton(
                            onClick = { amountText = quickAmount.toString() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                money(quickAmount * 100L, currency),
                                style = MaterialTheme.typography.labelSmall.withTabularFigures()
                            )
                        }
                    }
                }

                if (maxAmountCents != null) {
                    Text(
                        text = stringResource(
                            R.string.goals_available_to_withdraw_format,
                            money(maxAmountCents, currency)
                        ),
                        style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.goal_ui_note_optional)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = parseMoneyToCents(amountText)
                    if (cents == null || cents <= 0L) {
                        errorText = invalidAmountMessage
                        haptics.perform(AppHapticEvent.Reject)
                        return@Button
                    }
                    if (maxAmountCents != null && cents > maxAmountCents) {
                        errorText = amountExceedsMessage
                        haptics.perform(AppHapticEvent.Reject)
                        return@Button
                    }
                    haptics.perform(AppHapticEvent.Confirm)
                    onConfirm(cents, noteText.trim())
                }
            ) {
                Text(confirmButtonText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

// =============================================================
// PANTALLA: CREAR / EDITAR META
// =============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditGoalScreen(
    nav: NavController,
    goalId: String? = null,
    vm: GoalsViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsState()
    val haptics = rememberAppHaptics()

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var targetAmountText by rememberSaveable { mutableStateOf("") }
    var currentAmountText by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableStateOf(GoalPriority.MEDIA) }
    var status by rememberSaveable { mutableStateOf(GoalStatus.PENDIENTE) }
    var hasTargetDate by rememberSaveable { mutableStateOf(false) }
    var targetDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var isSaving by rememberSaveable { mutableStateOf(false) }

    var titleError by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }
    var currentAmountError by remember { mutableStateOf(false) }

    // Cargar datos si es edición
    LaunchedEffect(goalId) {
        if (goalId != null && !loaded) {
            val existing = vm.getGoalById(goalId)
            if (existing != null) {
                title = existing.title
                description = existing.description ?: ""
                targetAmountText = centsToInputString(existing.targetAmountCents)
                currentAmountText = centsToInputString(existing.currentAmountCents)
                priority = existing.priority
                status = existing.status
                if (existing.targetDateEpochDay != null) {
                    hasTargetDate = true
                    targetDate = LocalDate.ofEpochDay(existing.targetDateEpochDay)
                }
            }
            loaded = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (goalId == null) R.string.goal_ui_new_goal else R.string.goal_ui_edit_goal)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(if (goalId == null) R.string.goal_ui_new_headline else R.string.goal_ui_edit_headline),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    stringResource(R.string.goal_ui_form_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.goal_ui_objective_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.semantics { heading() }
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            titleError = false
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        label = { Text(stringResource(R.string.goal_ui_title_label)) },
                        placeholder = { Text(stringResource(R.string.goal_ui_title_hint)) },
                        isError = titleError,
                        supportingText = if (titleError) {
                            { Text(stringResource(R.string.goal_ui_title_required), color = MaterialTheme.colorScheme.error) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetAmountText,
                        onValueChange = {
                            targetAmountText = sanitizeDecimalInput(it, 2)
                            amountError = false
                        },
                        label = { Text(stringResource(R.string.goal_ui_target_label)) },
                        prefix = { Text(currency) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        textStyle = MaterialTheme.typography.headlineSmall,
                        isError = amountError,
                        supportingText = {
                            Text(
                                if (amountError) {
                                    stringResource(R.string.goal_ui_target_amount_invalid)
                                } else {
                                    stringResource(R.string.goal_ui_target_amount_helper)
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.goal_ui_initial_savings_section),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    OutlinedTextField(
                        value = currentAmountText,
                        onValueChange = {
                            currentAmountText = sanitizeDecimalInput(it, 2)
                            currentAmountError = false
                        },
                        label = { Text(stringResource(R.string.goal_ui_current_savings_label)) },
                        placeholder = { Text("0") },
                        prefix = { Text(currency) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        isError = currentAmountError,
                        supportingText = {
                            Text(
                                if (currentAmountError) {
                                    stringResource(R.string.goal_ui_current_savings_invalid)
                                } else {
                                    stringResource(R.string.goal_ui_current_savings_helper)
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.goal_ui_customize_section),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Text(stringResource(R.string.goal_ui_priority), style = MaterialTheme.typography.labelMedium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GoalPriority.entries.forEachIndexed { index, selectedPriority ->
                        SegmentedButton(
                            selected = priority == selectedPriority,
                            onClick = { priority = selectedPriority },
                            shape = SegmentedButtonDefaults.itemShape(index, GoalPriority.entries.size),
                            label = { Text(selectedPriority.label()) }
                        )
                    }
                }

                if (goalId != null) {
                    Text(stringResource(R.string.goal_ui_status), style = MaterialTheme.typography.labelMedium)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        GoalStatus.entries.forEachIndexed { index, selectedStatus ->
                            SegmentedButton(
                                selected = status == selectedStatus,
                                onClick = { status = selectedStatus },
                                shape = SegmentedButtonDefaults.itemShape(index, GoalStatus.entries.size),
                                label = { Text(selectedStatus.label()) }
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.goal_ui_target_date), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.goal_ui_target_date_helper),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = hasTargetDate,
                            onCheckedChange = { checked ->
                                hasTargetDate = checked
                                if (checked && targetDate == null) {
                                    targetDate = LocalDate.now().plusMonths(3)
                                }
                            }
                        )
                    }

                    if (hasTargetDate) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                targetDate?.let {
                                    stringResource(
                                        R.string.goals_date_display_format,
                                        formatDate(it)
                                    )
                                } ?: stringResource(R.string.goal_ui_select_date)
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.goal_ui_motivation_section),
                        style = MaterialTheme.typography.titleSmall
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.goal_ui_description_label)) },
                        placeholder = { Text(stringResource(R.string.goal_ui_description_hint)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val targetCents = parseMoneyToCents(targetAmountText)
                    val currentCents = if (currentAmountText.isBlank()) 0L else parseMoneyToCents(currentAmountText)

                    var hasError = false
                    if (title.isBlank()) {
                        titleError = true
                        hasError = true
                    }
                    if (targetCents == null || targetCents <= 0L) {
                        amountError = true
                        hasError = true
                    }
                    if (currentCents == null || currentCents < 0L) {
                        currentAmountError = true
                        hasError = true
                    }

                    if (!hasError && targetCents != null && currentCents != null) {
                        isSaving = true
                        vm.saveGoal(
                            id = goalId,
                            title = title,
                            description = description,
                            targetAmountCents = targetCents,
                            currentAmountCents = currentCents,
                            priority = priority,
                            status = status,
                            targetDateEpochDay = if (hasTargetDate) targetDate?.toEpochDay() else null,
                            onDone = {
                                isSaving = false
                                haptics.perform(AppHapticEvent.Confirm)
                                nav.popBackStack()
                            }
                        )
                    } else {
                        haptics.perform(AppHapticEvent.Reject)
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(if (goalId == null) R.string.goal_ui_create_goal else R.string.action_save_changes))
            }
        }
    }

    // Selector de Fecha
    if (showDatePicker) {
        val initialEpochMillis = targetDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
            ?: System.currentTimeMillis()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialEpochMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            targetDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.goal_ui_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
