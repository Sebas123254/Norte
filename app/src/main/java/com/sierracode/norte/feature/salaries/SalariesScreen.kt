package com.sierracode.norte.feature.salaries

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.settings.SalaryFrequency
import com.sierracode.norte.feature.expenses.formatMoney
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.components.EmptyState
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.ui.components.rememberSelectionState
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.withTabularFigures
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalariesScreen(
    nav: NavController,
    vm: SalariesViewModel = hiltViewModel()
) {
    val itemsState by vm.items.collectAsState()
    val items = (itemsState as? UiState.Loaded)?.data.orEmpty()
    val estimatedMonthlyTotal by vm.estimatedMonthlyTotal.collectAsState()
    val baseCurrency by vm.baseCurrency.collectAsState()
    val amountsVisible by vm.amountsVisible.collectAsState()
    val pendingUndo by vm.pendingUndo.collectAsState()
    val selection = rememberSelectionState()

    val snackbarHost = remember { SnackbarHostState() }
    val undoMessage = if (pendingUndo.size == 1) {
        stringResource(R.string.salary_deleted_snackbar)
    } else {
        stringResource(R.string.salaries_deleted_snackbar_many, pendingUndo.size)
    }
    val undoLabel = stringResource(R.string.action_undo)

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(items) {
        selection.retainOnly(items.map { it.salary.id }.toSet())
    }

    LaunchedEffect(pendingUndo) {
        if (pendingUndo.isEmpty()) return@LaunchedEffect
        val result = snackbarHost.showSnackbar(
            message = undoMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) vm.undoDelete()
        else vm.consumeUndo()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { selection.selectAll(items.map { it.salary.id }) },
                    onEdit = if (selection.count == 1) ({
                        nav.navigate("salaries/edit/${selection.selected.first()}")
                        selection.clear()
                    }) else null,
                    onDelete = {
                        vm.deleteManyWithUndo(
                            items.map { it.salary }.filter { selection.isSelected(it.id) }
                        )
                        selection.clear()
                    }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.salaries_title)) },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("salaries/add") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.salaries_new)) }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            EstimatedMonthlyTotalCard(
                totalCents = estimatedMonthlyTotal,
                currency = baseCurrency,
                amountsVisible = amountsVisible,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )

            Crossfade(
                targetState = itemsState,
                animationSpec = tween(120),
                label = "salaries-state",
                modifier = Modifier.weight(1f)
            ) { state ->
                when (state) {
                    UiState.Loading -> UiStateLoadingCards()
                    is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                    UiState.Empty -> EmptyState(
                        icon = Icons.Filled.Work,
                        title = stringResource(R.string.salaries_empty_title),
                        body = stringResource(R.string.salaries_empty_body),
                        actionLabel = stringResource(R.string.salaries_add_action),
                        onAction = { nav.navigate("salaries/add") }
                    )
                    is UiState.Loaded -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(items, key = { it.salary.id }) { item ->
                                SalaryCard(
                                    item = item,
                                    currency = baseCurrency,
                                    amountsVisible = amountsVisible,
                                    selected = selection.isSelected(item.salary.id),
                                    onClick = {
                                        if (selection.isActive) selection.toggle(item.salary.id)
                                        else nav.navigate("salaries/edit/${item.salary.id}")
                                    },
                                    onLongClick = {
                                        if (!selection.isSelected(item.salary.id)) {
                                            selection.toggle(item.salary.id)
                                        }
                                    },
                                    onToggleActive = { active -> vm.toggleActive(item.salary, active) },
                                    onDelete = { vm.deleteWithUndo(item.salary) },
                                    onRegisterCollection = {
                                        nav.navigate("incomes/add?salaryId=${item.salary.id}")
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EstimatedMonthlyTotalCard(
    totalCents: Long,
    currency: String,
    amountsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .semantics(mergeDescendants = true) {}
        ) {
            Text(
                text = stringResource(R.string.salaries_estimated_monthly_total),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (amountsVisible) formatMoney(totalCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                style = MaterialTheme.typography.headlineMedium.withTabularFigures(),
                fontWeight = FontWeight.Bold,
                color = ExtendedTheme.success
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SalaryCard(
    item: SalaryItemUi,
    currency: String,
    amountsVisible: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onRegisterCollection: () -> Unit
) {
    val salary = item.salary
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()

    val monthlyCents = runCatching {
        salary.frequency.monthlyEquivalentCents(salary.amountCents)
    }.getOrDefault(0L)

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
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = salary.name.ifBlank { stringResource(R.string.dashboard_salary_legacy_name) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!salary.origin.isNullOrBlank()) {
                        Text(
                            text = salary.origin,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = salary.active,
                    onCheckedChange = onToggleActive
                )
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.shared_more_options)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            onClick = { menuOpen = false; onClick() },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = { menuOpen = false; onDelete() },
                            leadingIcon = { Icon(Icons.Filled.Delete, null) }
                        )
                    }
                }
            }

            Text(
                text = stringResource(
                    R.string.salaries_amount_frequency_format,
                    if (amountsVisible) formatMoney(salary.amountCents, currency) else stringResource(R.string.dashboard_amount_hidden),
                    stringResource(salary.frequency.labelRes())
                ),
                style = MaterialTheme.typography.bodyLarge.withTabularFigures(),
                fontWeight = FontWeight.Medium
            )

            paydayLabel(salary)?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = stringResource(
                    R.string.salaries_monthly_equivalent_format,
                    if (amountsVisible) formatMoney(monthlyCents, currency) else stringResource(R.string.dashboard_amount_hidden)
                ),
                style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                color = if (salary.active) ExtendedTheme.success else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (item.isPendingCollection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onRegisterCollection,
                        label = { Text(stringResource(R.string.salaries_pending_collection)) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            leadingIconContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(onClick = onRegisterCollection) {
                        Icon(
                            Icons.Filled.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.salaries_register_collection))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SalaryFrequency.labelRes(): Int = when (this) {
    SalaryFrequency.WEEKLY -> R.string.salary_frequency_weekly
    SalaryFrequency.BIWEEKLY -> R.string.salary_frequency_biweekly
    SalaryFrequency.MONTHLY -> R.string.salary_frequency_monthly
}

@Composable
private fun paydayLabel(salary: Salary): String? {
    val day = salary.payDay ?: return null
    return when (salary.frequency) {
        SalaryFrequency.WEEKLY -> {
            if (day !in 1..7) return null
            val dayName = DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale.getDefault())
            stringResource(R.string.salaries_payday_weekly, dayName)
        }
        SalaryFrequency.BIWEEKLY -> {
            if (day !in 1..15) return null
            stringResource(R.string.salaries_payday_biweekly, day, day + 15)
        }
        SalaryFrequency.MONTHLY -> {
            if (day !in 1..31) return null
            stringResource(R.string.salaries_payday_monthly, day)
        }
    }
}
