package com.sierracode.norte.feature.incomes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Income
import com.sierracode.norte.data.local.entity.IncomeCategory
import com.sierracode.norte.feature.expenses.MonthFilter
import com.sierracode.norte.feature.expenses.formatMoney
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.components.EmptyState
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.ui.components.rememberSelectionState
import com.sierracode.norte.ui.Route
import com.sierracode.norte.ui.components.FinanceSection
import com.sierracode.norte.ui.components.FinanceSectionSwitcher
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.formatDate
import com.sierracode.norte.util.withTabularFigures
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun IncomesScreen(
    nav: NavController,
    vm: IncomesViewModel = hiltViewModel()
) {
    val itemsState by vm.filtered.collectAsState()
    val items = (itemsState as? UiState.Loaded)?.data.orEmpty()
    val query by vm.query.collectAsState()
    val monthFilter by vm.monthFilter.collectAsState()
    val categoryFilter by vm.categoryFilter.collectAsState()
    val monthTotal by vm.monthTotal.collectAsState()
    val filteredTotalState by vm.filteredTotal.collectAsState()
    val filteredTotal = (filteredTotalState as? UiState.Loaded)?.data
    val baseCurrency by vm.baseCurrency.collectAsState()
    val amountsVisible by vm.amountsVisible.collectAsState()
    val pendingUndo by vm.pendingUndo.collectAsState()
    val selection = rememberSelectionState()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val activeFilterCount = listOf(
        monthFilter !is MonthFilter.All,
        categoryFilter != null,
        query.isNotBlank()
    ).count { it }

    val snackbarHost = remember { SnackbarHostState() }
    val undoMessage = if (pendingUndo.size == 1) {
        stringResource(R.string.income_deleted_snackbar)
    } else {
        stringResource(R.string.incomes_deleted_snackbar_many, pendingUndo.size)
    }
    val undoLabel = stringResource(R.string.action_undo)

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(items) {
        selection.retainOnly(items.map { it.id }.toSet())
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
                    onSelectAll = { selection.selectAll(items.map { it.id }) },
                    onEdit = if (selection.count == 1) ({
                        nav.navigate("incomes/edit/${selection.selected.first()}")
                        selection.clear()
                    }) else null,
                    onDelete = {
                        vm.deleteManyWithUndo(items.filter { selection.isSelected(it.id) })
                        selection.clear()
                    }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_incomes)) },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { nav.navigate("salaries") }) {
                            Icon(
                                Icons.Filled.Work,
                                contentDescription = stringResource(R.string.salaries_title)
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("incomes/add") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.incomes_ui_new)) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                FinanceSectionSwitcher(
                    selected = FinanceSection.INGRESOS,
                    onSelect = { nav.navigate(Route.Expenses.route) { launchSingleTop = true } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text(stringResource(R.string.incomes_ui_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.documents_search_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                FilterPanelToggle(
                    expanded = filtersExpanded,
                    activeFilterCount = activeFilterCount,
                    onToggle = { filtersExpanded = !filtersExpanded },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                if (filtersExpanded) {
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IncomeFilterChip(
                            selected = monthFilter is MonthFilter.All,
                            label = stringResource(R.string.expense_ui_all_months),
                            onClick = { vm.setMonth(MonthFilter.All) }
                        )
                        IncomeFilterChip(
                            selected = monthFilter is MonthFilter.ThisMonth,
                            label = stringResource(R.string.expense_ui_this_month),
                            onClick = {
                                vm.setMonth(if (monthFilter is MonthFilter.ThisMonth) MonthFilter.All else MonthFilter.ThisMonth)
                            }
                        )
                        IncomeFilterChip(
                            selected = monthFilter is MonthFilter.LastMonth,
                            label = stringResource(R.string.expense_ui_last_month),
                            onClick = {
                                vm.setMonth(if (monthFilter is MonthFilter.LastMonth) MonthFilter.All else MonthFilter.LastMonth)
                            }
                        )
                    }

                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IncomeFilterChip(
                            selected = categoryFilter == null,
                            label = stringResource(R.string.expense_ui_all_categories),
                            onClick = { vm.setCategory(null) }
                        )
                        IncomeCategory.entries.forEach { cat ->
                            IncomeFilterChip(
                                selected = categoryFilter == cat,
                                label = cat.label(),
                                icon = {
                                    Icon(
                                        cat.icon(),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = { vm.setCategory(if (categoryFilter == cat) null else cat) }
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = itemsState,
                    animationSpec = tween(120),
                    label = "incomes-state",
                    modifier = Modifier.weight(1f)
                ) { state ->
                    when (state) {
                        UiState.Loading -> UiStateLoadingCards()
                        is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                        UiState.Empty -> Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            EmptyState(
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                title = stringResource(
                                    if (activeFilterCount > 0) R.string.incomes_ui_no_filter_matches
                                    else R.string.incomes_ui_empty
                                ),
                                body = "",
                                actionLabel = stringResource(
                                    if (activeFilterCount > 0) R.string.expense_ui_clear_filters
                                    else R.string.incomes_ui_add_income
                                ),
                                onAction = {
                                    if (activeFilterCount > 0) vm.clearFilters()
                                    else nav.navigate("incomes/add")
                                }
                            )
                            TextButton(onClick = { nav.navigate("salaries") }) {
                                Text(stringResource(R.string.incomes_ui_setup_salaries))
                            }
                        }
                        is UiState.Loaded -> {
                            val groupedItems = items.groupBy { LocalDate.ofEpochDay(it.dateEpochDay) }
                            Column(Modifier.fillMaxSize()) {
                                if (activeFilterCount > 0) {
                                    TextButton(
                                        onClick = vm::clearFilters,
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        Text(stringResource(R.string.expense_ui_clear_filters))
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item(key = "month-total") {
                                        IncomeSummaryCard(
                                            monthTotal = monthTotal,
                                            filteredTotal = if (activeFilterCount > 0) filteredTotal else null,
                                            currency = baseCurrency,
                                            amountsVisible = amountsVisible
                                        )
                                    }
                                    groupedItems.forEach { (date, incomesForDate) ->
                                        stickyHeader(key = "date-${date.toEpochDay()}") {
                                            Surface(color = MaterialTheme.colorScheme.background) {
                                                Text(
                                                    text = when (date) {
                                                        LocalDate.now() -> stringResource(R.string.expense_date_today)
                                                        LocalDate.now().minusDays(1) -> stringResource(R.string.expense_date_yesterday)
                                                        else -> formatDate(date)
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp)
                                                )
                                            }
                                        }
                                        items(incomesForDate, key = { it.id }) { income ->
                                            IncomeRow(
                                                income = income,
                                                currency = baseCurrency,
                                                amountsVisible = amountsVisible,
                                                onClick = {
                                                    if (selection.isActive) selection.toggle(income.id)
                                                    else nav.navigate("incomes/edit/${income.id}")
                                                },
                                                selected = selection.isSelected(income.id),
                                                onLongClick = {
                                                    if (!selection.isSelected(income.id)) selection.toggle(income.id)
                                                },
                                                onDelete = { vm.deleteWithUndo(income) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomeFilterChip(
    selected: Boolean,
    label: String,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, leadingIcon = icon)
}

@Composable
private fun IncomeSummaryCard(
    monthTotal: Long,
    filteredTotal: Long?,
    currency: String,
    amountsVisible: Boolean
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .semantics(mergeDescendants = true) {}
        ) {
            Text(
                text = stringResource(R.string.incomes_ui_month_total),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (amountsVisible) formatMoney(monthTotal, currency) else stringResource(R.string.dashboard_amount_hidden),
                style = MaterialTheme.typography.headlineMedium.withTabularFigures(),
                fontWeight = FontWeight.Bold,
                color = ExtendedTheme.success
            )
            if (filteredTotal != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.incomes_ui_filtered_total),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (amountsVisible) formatMoney(filteredTotal, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                        fontWeight = FontWeight.SemiBold,
                        color = ExtendedTheme.success
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun IncomeRow(
    income: Income,
    currency: String,
    amountsVisible: Boolean,
    onClick: () -> Unit,
    selected: Boolean,
    onLongClick: () -> Unit,
    onDelete: () -> Unit
) {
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
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(income.category.color().copy(alpha = 0.15f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                Icon(income.category.icon(), null, tint = income.category.color())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    income.source?.takeIf { it.isNotBlank() } ?: income.categoryLabel(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(
                        R.string.incomes_card_category_date_format,
                        income.categoryLabel(),
                        formatDate(LocalDate.ofEpochDay(income.dateEpochDay))
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                if (amountsVisible) "+" + formatMoney(income.amountCents, currency)
                else stringResource(R.string.dashboard_amount_hidden),
                style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                fontWeight = FontWeight.SemiBold,
                color = ExtendedTheme.success
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.shared_more_options))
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
    }
}
