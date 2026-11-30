package com.sierracode.norte.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sierracode.norte.R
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
                    else -> "Mismo gasto registrado que el mes anterior."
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
                        text = "Este mes",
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val emptyDotColor = MaterialTheme.colorScheme.outlineVariant

    val maxAmount = monthlyExpenses.maxOfOrNull { it.amountCents } ?: 0L

    // Descripción accesible para lectores de pantalla
    val monthlyExpenseDescriptions = monthlyExpenses.map { item ->
        stringResource(R.string.stats_chart_month_expense_format, item.fullLabel, money(item.amountCents, currency))
    }
    val maxMonth = monthlyExpenses.maxByOrNull { it.amountCents }
    val maxMonthDescription = maxMonth
        ?.takeIf { it.amountCents > 0L }
        ?.let { stringResource(R.string.stats_chart_max_month_format, it.fullLabel, money(it.amountCents, currency)) }
    val chartContentDescription = buildString {
        append("Gráfica de barras de gasto mensual. ")
        if (monthlyExpenses.isEmpty() || (maxAmount == 0L)) {
            append("Sin gastos registrados en el período seleccionado.")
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

            // Canvas para la gráfica de barras
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics {
                            contentDescription = chartContentDescription
                        }
                ) {
                    val width = size.width
                    val height = size.height

                    // 1. Líneas de guía horizontal (0%, 50%, 100%)
                    val steps = 3
                    for (i in 0 until steps) {
                        val y = height * (i.toFloat() / (steps - 1))
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    if (monthlyExpenses.isNotEmpty()) {
                        val count = monthlyExpenses.size
                        val totalGap = (count + 1) * 8.dp.toPx()
                        val availableForBars = (width - totalGap).coerceAtLeast(count * 6.dp.toPx())
                        val barWidth = (availableForBars / count).coerceIn(10.dp.toPx(), 44.dp.toPx())
                        val effectiveSpacing = (width - (barWidth * count)) / (count + 1)

                        val maxCents = if (maxAmount > 0L) maxAmount.toFloat() else 1f

                        monthlyExpenses.forEachIndexed { index, item ->
                            val x = effectiveSpacing + index * (barWidth + effectiveSpacing)
                            val isLastMonth = index == monthlyExpenses.lastIndex
                            val barColor = if (isLastMonth) primaryColor else secondaryColor

                            if (item.amountCents > 0L) {
                                val proportion = (item.amountCents.toFloat() / maxCents).coerceIn(0.04f, 1f)
                                val barHeight = proportion * (height - 6.dp.toPx())
                                val yTop = height - barHeight

                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, yTop),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                            } else {
                                // Mes vacío = 0: dibujar indicador sutil en la línea base
                                drawRoundRect(
                                    color = emptyDotColor,
                                    topLeft = Offset(x, height - 3.dp.toPx()),
                                    size = Size(barWidth, 3.dp.toPx()),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Etiquetas de meses debajo de las barras
            if (monthlyExpenses.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    monthlyExpenses.forEach { item ->
                        Text(
                            text = item.monthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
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
        append("Gráfica circular de distribución de gastos por categoría. ")
        if (distribution.isEmpty()) {
            append("Sin gastos registrados en el período.")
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
                // Preparar colores de cada categoría en el contexto Composable
                val categoryColors = distribution.map { it.category.color() }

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
