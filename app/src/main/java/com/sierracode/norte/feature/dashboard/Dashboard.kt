package com.sierracode.norte.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.*
import com.sierracode.norte.data.local.repository.*
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.ui.Route
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    docRepo: DocumentRepository,
    expenseRepo: ExpenseRepository,
    goalRepo: GoalRepository,
    debtRepo: DebtRepository,
    settingsStore: SettingsStore
) : ViewModel() {

    private val today = LocalDate.now()
    private val startOfMonth = today.withDayOfMonth(1).toEpochDay()
    private val endOfMonth = today.withDayOfMonth(today.lengthOfMonth()).toEpochDay()

    val baseCurrency: StateFlow<String> = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "MXN")

    val spentMonth: StateFlow<Long> = expenseRepo
        .observeTotalExpenses(startOfMonth, endOfMonth)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val incomeMonth: StateFlow<Long> = expenseRepo
        .observeTotalIncome(startOfMonth, endOfMonth)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val balanceMonth: StateFlow<Long> = combine(incomeMonth, spentMonth) { income, spent ->
        income - spent
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    // Documentos por vencer (máximo 3)
    val expiringDocs: StateFlow<List<Document>> = docRepo.observeAll()
        .map { docs ->
            val todayEpoch = LocalDate.now().toEpochDay()
            val withExpiry = docs.filter { it.expiryDateEpochDay != null }
            val upcoming = withExpiry.filter { (it.expiryDateEpochDay ?: 0L) >= todayEpoch }
                .sortedBy { it.expiryDateEpochDay }
            if (upcoming.isNotEmpty()) {
                upcoming.take(3)
            } else {
                // Si no hay futuras, mostrar las más cercanas a hoy
                withExpiry.sortedByDescending { it.expiryDateEpochDay }.take(3)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Meta más próxima
    val nearestGoal: StateFlow<Goal?> = goalRepo.observeAll()
        .map { goals ->
            val active = goals.filter { it.status != GoalStatus.COMPLETADO }
            val todayEpoch = LocalDate.now().toEpochDay()
            val withFutureDate = active.filter { it.targetDateEpochDay != null && it.targetDateEpochDay >= todayEpoch }
                .sortedBy { it.targetDateEpochDay }
            if (withFutureDate.isNotEmpty()) {
                withFutureDate.first()
            } else {
                val withDate = active.filter { it.targetDateEpochDay != null }
                    .sortedBy { it.targetDateEpochDay }
                if (withDate.isNotEmpty()) {
                    withDate.first()
                } else {
                    active.maxByOrNull { it.progressPercent }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val totalDebt: StateFlow<Long> = debtRepo.observeTotalActive()
        .map { it ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val activeDebtsCount: StateFlow<Int> = debtRepo.observeActive()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    nav: NavController,
    vm: DashboardViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    val spent by vm.spentMonth.collectAsStateWithLifecycle()
    val income by vm.incomeMonth.collectAsStateWithLifecycle()
    val balance by vm.balanceMonth.collectAsStateWithLifecycle()
    val expiringDocs by vm.expiringDocs.collectAsStateWithLifecycle()
    val nearestGoal by vm.nearestGoal.collectAsStateWithLifecycle()
    val totalDebt by vm.totalDebt.collectAsStateWithLifecycle()
    val activeDebtsCount by vm.activeDebtsCount.collectAsStateWithLifecycle()
    var amountsVisible by rememberSaveable { mutableStateOf(true) }

    Scaffold(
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.dashboard_summary_month),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            BalanceCard(
                balance = balance,
                income = income,
                spent = spent,
                currency = currency,
                amountsVisible = amountsVisible,
                onToggleAmounts = { amountsVisible = !amountsVisible },
                onClick = { nav.navigate(Route.Expenses.route) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FinancialMetricCard(
                    title = stringResource(R.string.dashboard_card_spent_month),
                    amount = money(spent, currency),
                    icon = Icons.AutoMirrored.Filled.TrendingDown,
                    accentColor = MaterialTheme.colorScheme.error,
                    amountsVisible = amountsVisible,
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate(Route.Expenses.route) }
                )
                FinancialMetricCard(
                    title = stringResource(R.string.dashboard_card_income_month),
                    amount = money(income, currency),
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accentColor = ExtendedTheme.success,
                    amountsVisible = amountsVisible,
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate(Route.Expenses.route) }
                )
            }

            Button(
                onClick = { nav.navigate(Route.Expenses.route) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Filled.Payments, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.dashboard_view_movements))
            }

            StatisticsShortcutCard(
                onClick = { nav.navigate(Route.Statistics.route) }
            )

            ExpiringDocumentsCard(
                docs = expiringDocs,
                onClick = { nav.navigate(Route.Documents.route) },
                onDocumentClick = { docId -> nav.navigate("document/$docId") }
            )

            NearestGoalCard(
                goal = nearestGoal,
                currency = currency,
                amountsVisible = amountsVisible,
                onClick = {
                    if (nearestGoal != null) {
                        nav.navigate("goals/${nearestGoal!!.id}")
                    } else {
                        nav.navigate(Route.Goals.route)
                    }
                }
            )

            TotalDebtCard(
                totalDebt = totalDebt,
                activeCount = activeDebtsCount,
                currency = currency,
                amountsVisible = amountsVisible,
                onClick = { nav.navigate(Route.Debts.route) }
            )
        }
    }
}

// ==========================================
// COMPONENTES DE LAS TARJETAS DEL DASHBOARD
// ==========================================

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dashboard_card_balance),
                        style = MaterialTheme.typography.labelLarge,
                        color = balanceColor
                    )
                    Text(
                        text = if (amountsVisible) money(balance, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = balanceColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleAmounts) {
                    Icon(
                        imageVector = if (amountsVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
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
                    Text(
                        text = stringResource(R.string.dashboard_spending_ratio, (ratio * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = balanceColor
                    )
                    LinearProgressIndicator(
                        progress = { ratio.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = balanceColor,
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
        modifier = modifier,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                Text(
                    text = "Gráficas de gastos, distribución por categoría y comparativas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
    onDocumentClick: (String) -> Unit
) {
    val today = LocalDate.now()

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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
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
            } else {
                docs.forEach { doc ->
                    val expiryEpoch = doc.expiryDateEpochDay
                    val expiryDate = expiryEpoch?.let { LocalDate.ofEpochDay(it) }
                    val daysRemaining = expiryDate?.let { ChronoUnit.DAYS.between(today, it) }

                    val (badgeText, badgeBg, badgeColor) = when {
                        daysRemaining == null -> Triple("Sin fecha", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        daysRemaining < 0L -> Triple("Vencido", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                        daysRemaining == 0L -> Triple("Vence hoy", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                        daysRemaining <= 7L -> Triple("Vence en $daysRemaining d", ExtendedTheme.warningContainer, ExtendedTheme.onWarningContainer)
                        else -> Triple("Vence en $daysRemaining d", ExtendedTheme.successContainer, ExtendedTheme.onSuccessContainer)
                    }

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
                                text = "${doc.ownerName} · ${doc.category}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(badgeBg, MaterialTheme.shapes.small)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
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
    onClick: () -> Unit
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
                Text(
                    text = stringResource(R.string.dashboard_no_goals),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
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
                        text = if (amountsVisible) {
                            "${money(goal.currentAmountCents, currency)} de ${money(goal.targetAmountCents, currency)}"
                        } else {
                            "${stringResource(R.string.dashboard_amount_hidden)} de ${stringResource(R.string.dashboard_amount_hidden)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val percent = (goal.progressPercent * 100).toInt()
                    Text(
                        text = "$percent%",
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
                    val dateLabel = when {
                        daysLeft < 0L -> "Fecha límite vencida"
                        daysLeft == 0L -> "Vence hoy"
                        else -> "Fecha objetivo: $targetDate ($daysLeft días restantes)"
                    }
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (daysLeft < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TotalDebtCard(
    totalDebt: Long,
    activeCount: Int,
    currency: String,
    amountsVisible: Boolean,
    onClick: () -> Unit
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
                Column {
                    Text(
                        text = stringResource(R.string.dashboard_card_total_debt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (amountsVisible) money(totalDebt, currency) else stringResource(R.string.dashboard_amount_hidden),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (totalDebt > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (activeCount > 0) "$activeCount deudas activas" else "Sin deudas activas registradas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
