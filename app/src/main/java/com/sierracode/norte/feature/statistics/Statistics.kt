package com.sierracode.norte.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.feature.expenses.color
import com.sierracode.norte.feature.expenses.icon
import com.sierracode.norte.feature.expenses.label
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.theme.ExtendedTheme
import com.sierracode.norte.util.money
import com.sierracode.norte.util.withTabularFigures
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

// shortcut: colors repeat after nine custom categories; expand the palette if that becomes common.
private val customCategoryPalette = listOf(
    ExpenseCategory.COMIDA,
    ExpenseCategory.TRANSPORTE,
    ExpenseCategory.VIVIENDA,
    ExpenseCategory.EDUCACION,
    ExpenseCategory.ENTRETENIMIENTO,
    ExpenseCategory.SALUD,
    ExpenseCategory.ROPA,
    ExpenseCategory.IMPUESTOS_FONDO_EMERGENCIA,
    ExpenseCategory.OTROS
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    nav: NavController,
    vm: StatisticsViewModel = hiltViewModel()
) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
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
            // --- Selector de período ---
            FilterPanelToggle(
                expanded = filtersExpanded,
                activeFilterCount = if (uiState.period == StatisticsPeriod.ALL) 0 else 1,
                onToggle = { filtersExpanded = !filtersExpanded }
            )
            if (filtersExpanded) {
                PeriodSelectorRow(
                    currentPeriod = uiState.period,
                    onPeriodSelected = { selectedPeriod ->
                        vm.setPeriod(
                            if (uiState.period == selectedPeriod && selectedPeriod != StatisticsPeriod.ALL) {
                                StatisticsPeriod.ALL
                            } else {
                                selectedPeriod
                            }
                        )
                    }
                )
            }

            // --- Tarjeta de Total del Período ---
            PeriodSummaryCard(
                totalSpentCents = uiState.totalPeriodSpentCents,
                currency = uiState.baseCurrency,
                period = uiState.period
            )

            // --- Comparación contra el mes anterior (Oculta si no hay datos del mes anterior) ---
            if (uiState.monthComparison != null) {
                MonthComparisonCard(
                    comparison = uiState.monthComparison!!,
                    currency = uiState.baseCurrency
                )
            }

            // --- Gráfica de barras de gasto mensual ---
            MonthlyExpensesBarChartCard(
                monthlyExpenses = uiState.monthlyExpenses,
                currency = uiState.baseCurrency
            )

            // --- Distribución por categoría con porcentajes ---
            CategoryDistributionCard(
                distribution = uiState.categoryDistribution,
                currency = uiState.baseCurrency
            )
        }
    }
}

@Composable
private fun PeriodSelectorRow(
    currentPeriod: StatisticsPeriod,
    onPeriodSelected: (StatisticsPeriod) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = currentPeriod == StatisticsPeriod.SIX_MONTHS,
            onClick = { onPeriodSelected(StatisticsPeriod.SIX_MONTHS) },
            label = { Text(stringResource(R.string.stats_period_6_months)) }
        )
        FilterChip(
            selected = currentPeriod == StatisticsPeriod.TWELVE_MONTHS,
            onClick = { onPeriodSelected(StatisticsPeriod.TWELVE_MONTHS) },
            label = { Text(stringResource(R.string.stats_period_12_months)) }
        )
        FilterChip(
            selected = currentPeriod == StatisticsPeriod.ALL,
            onClick = { onPeriodSelected(StatisticsPeriod.ALL) },
            label = { Text(stringResource(R.string.stats_period_all)) }
        )
    }
}

@Composable
private fun PeriodSummaryCard(
    totalSpentCents: Long,
    currency: String,
    period: StatisticsPeriod
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .semantics(mergeDescendants = true) {}
        ) {
            val periodText = when (period) {
                StatisticsPeriod.SIX_MONTHS -> stringResource(R.string.stats_period_6_months)
                StatisticsPeriod.TWELVE_MONTHS -> stringResource(R.string.stats_period_12_months)
                StatisticsPeriod.ALL -> stringResource(R.string.stats_period_all)
            }
            Text(
                text = stringResource(
                    R.string.stats_total_spent_period_format,
                    stringResource(R.string.stats_total_spent_period),
                    periodText
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = money(totalSpentCents, currency),
                style = MaterialTheme.typography.headlineMedium.withTabularFigures(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun MonthComparisonCard(
    comparison: MonthComparisonData,
    currency: String
) {
    val esLocale = Locale("es", "MX")
    val prevMonthName = comparison.previousMonth.month
        .getDisplayName(TextStyle.FULL, esLocale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(esLocale) else it.toString() }

    val isDecrease = comparison.hasDecrease
    val isIncrease = comparison.hasIncrease

    val icon = when {
        isDecrease -> Icons.AutoMirrored.Filled.TrendingDown
        isIncrease -> Icons.AutoMirrored.Filled.TrendingUp
        else -> Icons.AutoMirrored.Filled.TrendingFlat
    }

    val iconColor = when {
        isDecrease -> ExtendedTheme.success
        isIncrease -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val badgeColor = when {
        isDecrease -> ExtendedTheme.successContainer
        isIncrease -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeContentColor = when {
        isDecrease -> ExtendedTheme.onSuccessContainer
        isIncrease -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stats_month_comparison_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .background(badgeColor, MaterialTheme.shapes.medium)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val percentStr = String.format(Locale.US, "%.1f%%", abs(comparison.percentChange))
                    val label = when {
                        isDecrease -> stringResource(R.string.stats_comparison_decrease_format, percentStr, prevMonthName)
                        isIncrease -> stringResource(R.string.stats_comparison_increase_format, percentStr, prevMonthName)
                        else -> stringResource(R.string.stats_comparison_same_format, prevMonthName)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeContentColor
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(28.dp)
                )
                val diffMoney = money(abs(comparison.diffCents), currency)
                val summaryText = when {
                    isDecrease -> stringResource(R.string.stats_comparison_spent_less, diffMoney)
                    isIncrease -> stringResource(R.string.stats_comparison_spent_more, diffMoney)
                    else -> stringResource(R.string.statistics_ui_same_spending)
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                    fontWeight = FontWeight.Medium
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text(
                        text = stringResource(R.string.stats_previous_month_format, prevMonthName),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = money(comparison.previousSpentCents, currency),
                        style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = stringResource(R.string.statistics_ui_this_month),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = money(comparison.currentSpentCents, currency),
                        style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyExpensesBarChartCard(
    monthlyExpenses: List<MonthlyExpenseItem>,
    currency: String
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val emptyDotColor = MaterialTheme.colorScheme.outlineVariant

    val maxAmount = monthlyExpenses.maxOfOrNull { it.amountCents } ?: 0L
    val chartHeight = 120.dp
    var selectedMonthIndex by remember(monthlyExpenses) { mutableStateOf<Int?>(null) }

    // Descripción accesible para lectores de pantalla
    val monthlyExpenseDescriptions = monthlyExpenses.map { item ->
        stringResource(R.string.stats_chart_month_expense_format, item.fullLabel, money(item.amountCents, currency))
    }
    val maxMonth = monthlyExpenses.maxByOrNull { it.amountCents }
    val maxMonthDescription = maxMonth
        ?.takeIf { it.amountCents > 0L }
        ?.let { stringResource(R.string.stats_chart_max_month_format, it.fullLabel, money(it.amountCents, currency)) }
    val chartContentDescription = buildString {
        append(stringResource(R.string.statistics_ui_monthly_chart_description))
        if (monthlyExpenses.isEmpty() || (maxAmount == 0L)) {
            append(stringResource(R.string.statistics_ui_no_monthly_expenses))
        } else {
            monthlyExpenseDescriptions.forEach { description ->
                append(description)
                append(" ")
            }
            if (maxMonthDescription != null) append(maxMonthDescription)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_monthly_expenses_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (maxAmount > 0L) {
                    stringResource(R.string.stats_max_amount_format, money(maxAmount, currency))
                } else {
                    stringResource(R.string.stats_empty_months_amount_format, money(0L, currency))
                },
                style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .semantics { contentDescription = chartContentDescription },
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                monthlyExpenses.forEachIndexed { index, item ->
                    val isSelected = selectedMonthIndex == index
                    val barHeight = if (item.amountCents > 0L && maxAmount > 0L) {
                        chartHeight * (item.amountCents.toFloat() / maxAmount.toFloat()).coerceIn(0.04f, 1f)
                    } else {
                        3.dp
                    }
                    val barColor = when {
                        item.amountCents <= 0L -> emptyDotColor
                        index == monthlyExpenses.lastIndex -> primaryColor
                        else -> secondaryColor
                    }

                    Column(
                        modifier = Modifier.width(80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(chartHeight + 28.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = monthlyExpenseDescriptions[index]
                                    this.selected = isSelected
                                }
                                .clickable(role = Role.Button) {
                                    selectedMonthIndex = if (isSelected) null else index
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(barHeight)
                                    .background(barColor, MaterialTheme.shapes.small)
                            )
                            if (isSelected) {
                                Text(
                                    text = money(item.amountCents, currency),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .offset(y = -(barHeight + 4.dp)),
                                    style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = item.monthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDistributionCard(
    distribution: List<CategoryDistributionItem>,
    currency: String
) {
    val labels = distribution.map { it.customName ?: it.category.label() }
    val categoryDescriptions = distribution.mapIndexed { index, item ->
        stringResource(
            R.string.stats_chart_category_format,
            labels[index],
            item.percentageFormatted,
            money(item.amountCents, currency)
        )
    }
    val cardContentDescription = buildString {
        append(stringResource(R.string.statistics_ui_category_chart_description))
        if (distribution.isEmpty()) {
            append(stringResource(R.string.statistics_ui_no_period_expenses))
        } else {
            categoryDescriptions.forEach { description ->
                append(description)
                append(" ")
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_category_distribution_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (distribution.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PieChartOutline,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.stats_empty_expenses),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Gráfica de Dona en Canvas con descripción accesible
                val customColors = customCategoryPalette.map { it.color() }
                var customColorIndex = 0
                val categoryColors = distribution.map { item ->
                    if (item.customName != null) {
                        customColors[customColorIndex++ % customColors.size]
                    } else {
                        item.category.color()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                                .semantics {
                                    contentDescription = cardContentDescription
                                }
                        ) {
                            var startAngle = -90f
                            val strokeWidth = 22.dp.toPx()

                            distribution.forEachIndexed { index, item ->
                                val sweep = (item.percentage.toFloat() / 100f) * 360f
                                if (sweep > 0f) {
                                    drawArc(
                                        color = categoryColors[index],
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                    )
                                    startAngle += sweep
                                }
                            }
                        }

                        // Centro de la dona
                        Text(
                            text = stringResource(R.string.stats_category_count_format, distribution.size),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Leyenda de categorías con porcentaje y monto
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        distribution.forEachIndexed { index, item ->
                            CategoryLegendRow(
                                item = item,
                                color = categoryColors[index],
                                currency = currency
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryLegendRow(
    item: CategoryDistributionItem,
    color: Color,
    currency: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Icon(
            imageVector = item.category.icon(),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = color
        )
        Text(
            text = item.customName ?: item.category.label(),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = item.percentageFormatted,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = money(item.amountCents, currency),
            style = MaterialTheme.typography.bodySmall.withTabularFigures(),
            fontWeight = FontWeight.SemiBold
        )
    }
}
