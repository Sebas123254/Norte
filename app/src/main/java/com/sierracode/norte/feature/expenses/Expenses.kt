package com.sierracode.norte.feature.expenses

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.withTabularFigures
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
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
    val isRefreshing by vm.isRefreshing.collectAsState()
    val pendingUndo by vm.pendingUndo.collectAsState()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val activeFilterCount = listOf(
        monthFilter !is MonthFilter.All,
        categoryFilter != null,
        query.isNotBlank()
    ).count { it }

    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoMessage = stringResource(R.string.expense_deleted_snackbar)
    val undoLabel = stringResource(R.string.action_undo)

    // Mostrar snackbar con "Deshacer"
    LaunchedEffect(pendingUndo) {
        val pending = pendingUndo ?: return@LaunchedEffect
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
            TopAppBar(
                title = { Text("Gastos") },
                actions = {
                    IconButton(onClick = { nav.navigate(com.sierracode.norte.ui.Route.Statistics.route) }) {
                        Icon(Icons.Filled.BarChart, contentDescription = "Estadísticas")
                    }
                    totals?.let { value ->
                        Text(
                            text = formatMoney(value.balance, baseCurrency),
                            style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                            color = if (value.balance >= 0) ExtendedTheme.success else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 16.dp)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate("expenses/add") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nuevo") }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
        Column(
            Modifier
                .fillMaxSize()
        ) {
            FilterPanelToggle(
                expanded = filtersExpanded,
                activeFilterCount = activeFilterCount,
                onToggle = { filtersExpanded = !filtersExpanded }
            )

            if (filtersExpanded) {
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text("Buscar por texto o monto…") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Close, null)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(monthFilter is MonthFilter.All, "Todos") { vm.setMonth(MonthFilter.All) }
                    FilterChip(monthFilter is MonthFilter.ThisMonth, "Este mes") {
                        vm.setMonth(if (monthFilter is MonthFilter.ThisMonth) MonthFilter.All else MonthFilter.ThisMonth)
                    }
                    FilterChip(monthFilter is MonthFilter.LastMonth, "Mes anterior") {
                        vm.setMonth(if (monthFilter is MonthFilter.LastMonth) MonthFilter.All else MonthFilter.LastMonth)
                    }
                }

                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(categoryFilter == null, "Todas") { vm.setCategory(null) }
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

            Crossfade(targetState = itemsState, animationSpec = tween(120), label = "expenses-state") { state ->
            when (state) {
                UiState.Loading -> UiStateLoadingCards()
                is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                UiState.Empty -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            if (activeFilterCount > 0) "No hay movimientos que coincidan"
                            else "Aún no tienes movimientos",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Button(onClick = {
                            if (activeFilterCount > 0) vm.clearFilters()
                            else nav.navigate("expenses/add")
                        }) {
                            Text(if (activeFilterCount > 0) "Limpiar filtros" else "Agregar movimiento")
                        }
                    }
                }
                is UiState.Loaded -> {
                    totals?.let { TotalsCard(it, baseCurrency) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.id }) { exp ->
                            ExpenseRow(
                                expense = exp,
                                currency = baseCurrency,
                                onClick = { nav.navigate("expenses/edit/${exp.id}") },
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
private fun TotalsCard(totals: FilterTotals, currency: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Total del filtro", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text("Gastos", style = MaterialTheme.typography.labelSmall)
                    Text(
                        formatMoney(totals.expenses, currency),
                        style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text("Ingresos", style = MaterialTheme.typography.labelSmall)
                    Text(
                        formatMoney(totals.incomes, currency),
                        style = MaterialTheme.typography.titleMedium.withTabularFigures(),
                        color = ExtendedTheme.success
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.End
                ) {
                    Text("Balance", style = MaterialTheme.typography.labelSmall)
                    Text(
                        formatMoney(totals.balance, currency),
                        style = MaterialTheme.typography.titleMedium.withTabularFigures(),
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
    onClick: () -> Unit,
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
                onLongClick = { haptics.perform(AppHapticEvent.LongPress) }
            )
            .semantics(mergeDescendants = true) {}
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
                    expense.merchant?.takeIf { it.isNotBlank() } ?: expense.displayCategory,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${expense.displayCategory} · ${LocalDate.ofEpochDay(expense.dateEpochDay)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                (if (isIncome) "+" else "-") + formatMoney(expense.amountCents, currency),
                style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                fontWeight = FontWeight.SemiBold,
                color = if (isIncome) ExtendedTheme.success else MaterialTheme.colorScheme.error
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Editar") },
                        onClick = { menuOpen = false; onClick() },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Eliminar") },
                        onClick = { menuOpen = false; onDelete() },
                        leadingIcon = { Icon(Icons.Filled.Delete, null) }
                    )
                }
            }
        }
    }
}