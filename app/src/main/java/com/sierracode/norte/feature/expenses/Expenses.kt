package com.sierracode.norte.feature.expenses

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.TransactionType
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.components.EmptyState
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.rememberSelectionState
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.formatDate
import com.sierracode.norte.util.withTabularFigures
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExpensesScreen(
    nav: NavController,
    vm: ExpensesViewModel = hiltViewModel()
) {
    val itemsState by vm.filtered.collectAsState()
    val items = (itemsState as? UiState.Loaded)?.data.orEmpty()
    val query by vm.query.collectAsState()
    val monthFilter by vm.monthFilter.collectAsState()
    val categoryFilter by vm.categoryFilter.collectAsState()
    val totalsState by vm.totals.collectAsState()
    val totals = (totalsState as? UiState.Loaded)?.data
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
        stringResource(R.string.expense_deleted_snackbar)
    } else {
        stringResource(R.string.expenses_deleted_snackbar_many, pendingUndo.size)
    }
    val undoLabel = stringResource(R.string.action_undo)

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(items) {
        selection.retainOnly(items.map { it.id }.toSet())
    }

    // Mostrar snackbar con "Deshacer"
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
                        nav.navigate("expenses/edit/${selection.selected.first()}")
                        selection.clear()
                    }) else null,
                    onDelete = {
                        vm.deleteManyWithUndo(items.filter { selection.isSelected(it.id) })
                        selection.clear()
                    }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_expenses)) },
                    actions = {
                        IconButton(onClick = { nav.navigate("incomes") }) {
                            Icon(
                                Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = stringResource(R.string.nav_incomes)
                            )
                        }
                        IconButton(onClick = { nav.navigate(com.sierracode.norte.ui.Route.Statistics.route) }) {
                            Icon(Icons.Filled.BarChart, contentDescription = stringResource(R.string.expense_ui_statistics))
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("expenses/add") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.expense_ui_new)) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        Column(
            Modifier
                .fillMaxSize()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::setQuery,
                placeholder = { Text(stringResource(R.string.expense_ui_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.setQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.documents_search_clear))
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
                    FilterChip(monthFilter is MonthFilter.All, stringResource(R.string.expense_ui_all_months)) { vm.setMonth(MonthFilter.All) }
                    FilterChip(monthFilter is MonthFilter.ThisMonth, stringResource(R.string.expense_ui_this_month)) {
                        vm.setMonth(if (monthFilter is MonthFilter.ThisMonth) MonthFilter.All else MonthFilter.ThisMonth)
                    }
                    FilterChip(monthFilter is MonthFilter.LastMonth, stringResource(R.string.expense_ui_last_month)) {
                        vm.setMonth(if (monthFilter is MonthFilter.LastMonth) MonthFilter.All else MonthFilter.LastMonth)
                    }
                }

                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(categoryFilter == null, stringResource(R.string.expense_ui_all_categories)) { vm.setCategory(null) }
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = categoryFilter == cat,
                            label = cat.label(),
                            icon = {
                                Icon(
                                    cat.icon(), contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        ) { vm.setCategory(if (categoryFilter == cat) null else cat) }
                    }
                }
            }

            Crossfade(
                targetState = itemsState,
                animationSpec = tween(120),
                label = "expenses-state",
                modifier = Modifier.weight(1f)
            ) { state ->
            when (state) {
                UiState.Loading -> UiStateLoadingCards()
                is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                UiState.Empty -> EmptyState(
                    icon = Icons.Filled.Payments,
                    title = stringResource(
                        if (activeFilterCount > 0) R.string.expense_ui_no_filter_matches
                        else R.string.expense_ui_empty
                    ),
                    body = "",
                    actionLabel = stringResource(
                        if (activeFilterCount > 0) R.string.expense_ui_clear_filters
                        else R.string.expense_ui_add_transaction
                    ),
                    onAction = {
                        if (activeFilterCount > 0) vm.clearFilters()
                        else nav.navigate("expenses/add")
                    }
                )
                is UiState.Loaded -> {
                    val groupedItems = items.groupBy { LocalDate.ofEpochDay(it.dateEpochDay) }
                    Column(Modifier.fillMaxSize()) {
                        if (activeFilterCount > 0) {
                            TextButton(
                                onClick = vm::clearFilters,
                                modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp)
                            ) {
                                Text(stringResource(R.string.expense_ui_clear_filters))
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (activeFilterCount > 0) {
                                item(key = "totals") {
                                    totals?.let { TotalsCard(it, baseCurrency, amountsVisible) }
                                }
                            }
                            groupedItems.forEach { (date, expensesForDate) ->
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
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                        )
                                    }
                                }
                                items(expensesForDate, key = { it.id }) { exp ->
                                    ExpenseRow(
                                        expense = exp,
                                        currency = baseCurrency,
                                        amountsVisible = amountsVisible,
                                        onClick = {
                                            if (selection.isActive) selection.toggle(exp.id)
                                            else nav.navigate("expenses/edit/${exp.id}")
                                        },
                                        selected = selection.isSelected(exp.id),
                                        onLongClick = {
                                            if (!selection.isSelected(exp.id)) selection.toggle(exp.id)
                                        },
                                        onDelete = { vm.deleteWithUndo(exp) }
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
private fun FilterChip(
    selected: Boolean,
    label: String,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, leadingIcon = icon)
}

@Composable
private fun TotalsCard(totals: FilterTotals, currency: String, amountsVisible: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.expense_ui_filtered_total), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text(stringResource(R.string.expense_ui_expenses), style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (amountsVisible) formatMoney(totals.expenses, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text(stringResource(R.string.expense_ui_income), style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (amountsVisible) formatMoney(totals.incomes, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                        color = ExtendedTheme.success
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.End
                ) {
                    Text(stringResource(R.string.expense_ui_balance), style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (amountsVisible) formatMoney(totals.balance, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                        fontWeight = FontWeight.Bold,
                        color = if (totals.balance >= 0) ExtendedTheme.success else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ExpenseRow(
    expense: Expense,
    currency: String,
    amountsVisible: Boolean,
    onClick: () -> Unit,
    selected: Boolean,
    onLongClick: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val isIncome = expense.type == TransactionType.INGRESO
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
                    .background(expense.category.color().copy(alpha = 0.15f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                Icon(expense.category.icon(), null, tint = expense.category.color())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    expense.merchant?.takeIf { it.isNotBlank() } ?: expense.categoryLabel(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(
                        R.string.expenses_card_category_date_format,
                        expense.categoryLabel(),
                        formatDate(LocalDate.ofEpochDay(expense.dateEpochDay))
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                if (amountsVisible) (if (isIncome) "+" else "-") + formatMoney(expense.amountCents, currency)
                else stringResource(R.string.dashboard_amount_hidden),
                style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                fontWeight = FontWeight.SemiBold,
                color = if (isIncome) ExtendedTheme.success else MaterialTheme.colorScheme.error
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