package com.sierracode.norte.feature.statistics

import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

enum class StatisticsPeriod {
    SIX_MONTHS,
    TWELVE_MONTHS,
    ALL
}

data class MonthlyExpenseItem(
    val yearMonth: YearMonth,
    val monthLabel: String,
    val fullLabel: String,
    val amountCents: Long
)

data class CategoryDistributionItem(
    val category: ExpenseCategory,
    val amountCents: Long,
    val percentage: Double,
    val percentageFormatted: String,
    val customName: String? = null
)

data class MonthComparisonData(
    val currentMonth: YearMonth,
    val previousMonth: YearMonth,
    val currentSpentCents: Long,
    val previousSpentCents: Long,
    val diffCents: Long,
    val percentChange: Double,
    val hasIncrease: Boolean,
    val hasDecrease: Boolean
)

data class StatisticsUiState(
    val period: StatisticsPeriod = StatisticsPeriod.SIX_MONTHS,
    val monthlyExpenses: List<MonthlyExpenseItem> = emptyList(),
    val totalPeriodSpentCents: Long = 0L,
    val categoryDistribution: List<CategoryDistributionItem> = emptyList(),
    val monthComparison: MonthComparisonData? = null,
    val hasAnyData: Boolean = false,
    val baseCurrency: String = "MXN"
)

object StatisticsCalculator {

    fun calculateMonthlyExpenses(
        expenses: List<Expense>,
        period: StatisticsPeriod,
        referenceMonth: YearMonth = YearMonth.now()
    ): List<MonthlyExpenseItem> {
        val expensesOnly = expenses.filter {
            it.type == TransactionType.GASTO && it.dateEpochDay > 0
        }
        val sumByMonth = expensesOnly
            .groupBy { YearMonth.from(LocalDate.ofEpochDay(it.dateEpochDay)) }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        val targetMonths: List<YearMonth> = when (period) {
            StatisticsPeriod.SIX_MONTHS -> {
                (0L..5L).reversed().map { referenceMonth.minusMonths(it) }
            }
            StatisticsPeriod.TWELVE_MONTHS -> {
                (0L..11L).reversed().map { referenceMonth.minusMonths(it) }
            }
            StatisticsPeriod.ALL -> {
                if (sumByMonth.isEmpty()) {
                    (0L..5L).reversed().map { referenceMonth.minusMonths(it) }
                } else {
                    val minExpenseMonth = sumByMonth.keys.minOrNull() ?: referenceMonth
                    val start = if (minExpenseMonth.isAfter(referenceMonth.minusMonths(5))) {
                        referenceMonth.minusMonths(5)
                    } else {
                        minExpenseMonth
                    }
                    val maxMonth = sumByMonth.keys.maxOrNull() ?: referenceMonth
                    val end = if (maxMonth.isAfter(referenceMonth)) maxMonth else referenceMonth
                    val totalMonths = java.time.temporal.ChronoUnit.MONTHS.between(start, end)
                    (0L..totalMonths).map { start.plusMonths(it) }
                }
            }
        }

        val esLocale = Locale("es", "MX")
        return targetMonths.map { ym ->
            val amount = sumByMonth[ym] ?: 0L
            val monthLabel = ym.month.getDisplayName(TextStyle.SHORT, esLocale)
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(esLocale) else it.toString() }
            val fullLabel = "${ym.month.getDisplayName(TextStyle.FULL, esLocale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(esLocale) else it.toString() }} ${ym.year}"
            MonthlyExpenseItem(
                yearMonth = ym,
                monthLabel = monthLabel,
                fullLabel = fullLabel,
                amountCents = amount
            )
        }
    }

    fun calculateCategoryDistribution(
        expenses: List<Expense>,
        periodMonths: Set<YearMonth>? = null
    ): List<CategoryDistributionItem> {
        val filtered = expenses.filter { e ->
            e.type == TransactionType.GASTO &&
                (periodMonths == null || YearMonth.from(LocalDate.ofEpochDay(e.dateEpochDay)) in periodMonths)
        }
        if (filtered.isEmpty()) return emptyList()

        val totalCents = filtered.sumOf { it.amountCents }
        if (totalCents <= 0L) return emptyList()

        return filtered.groupBy { expense ->
            val customName = if (expense.category == ExpenseCategory.OTROS) {
                expense.customCategoryName?.trim()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            expense.category to customName
        }
            .map { (key, list) ->
                val (category, customName) = key
                val categoryAmount = list.sumOf { it.amountCents }
                val percentage = (categoryAmount.toDouble() / totalCents.toDouble()) * 100.0
                val formatted = String.format(Locale.US, "%.1f%%", percentage)
                CategoryDistributionItem(
                    category = category,
                    amountCents = categoryAmount,
                    percentage = percentage,
                    percentageFormatted = formatted,
                    customName = customName
                )
            }
            .sortedByDescending { it.amountCents }
    }

    fun calculateMonthComparison(
        expenses: List<Expense>,
        referenceMonth: YearMonth = YearMonth.now()
    ): MonthComparisonData? {
        val prevMonth = referenceMonth.minusMonths(1)
        val prevExpenses = expenses.filter {
            it.type == TransactionType.GASTO &&
                YearMonth.from(LocalDate.ofEpochDay(it.dateEpochDay)) == prevMonth
        }

        // Si no hay datos del mes anterior, no mostrar comparaciones
        if (prevExpenses.isEmpty()) {
            return null
        }

        val currentExpenses = expenses.filter {
            it.type == TransactionType.GASTO &&
                YearMonth.from(LocalDate.ofEpochDay(it.dateEpochDay)) == referenceMonth
        }

        val currentSpent = currentExpenses.sumOf { it.amountCents }
        val prevSpent = prevExpenses.sumOf { it.amountCents }
        val diff = currentSpent - prevSpent

        val percentChange = if (prevSpent > 0L) {
            ((currentSpent.toDouble() - prevSpent.toDouble()) / prevSpent.toDouble()) * 100.0
        } else {
            if (currentSpent > 0L) 100.0 else 0.0
        }

        return MonthComparisonData(
            currentMonth = referenceMonth,
            previousMonth = prevMonth,
            currentSpentCents = currentSpent,
            previousSpentCents = prevSpent,
            diffCents = diff,
            percentChange = percentChange,
            hasIncrease = diff > 0L,
            hasDecrease = diff < 0L
        )
    }

    fun calculateUiState(
        expenses: List<Expense>,
        period: StatisticsPeriod,
        baseCurrency: String,
        referenceMonth: YearMonth = YearMonth.now()
    ): StatisticsUiState {
        val monthly = calculateMonthlyExpenses(expenses, period, referenceMonth)
        val periodMonths = monthly.map { it.yearMonth }.toSet()
        val distribution = calculateCategoryDistribution(expenses, periodMonths)
        val comparison = calculateMonthComparison(expenses, referenceMonth)
        val totalSpent = monthly.sumOf { it.amountCents }
        val hasAny = expenses.any { it.type == TransactionType.GASTO }

        return StatisticsUiState(
            period = period,
            monthlyExpenses = monthly,
            totalPeriodSpentCents = totalSpent,
            categoryDistribution = distribution,
            monthComparison = comparison,
            hasAnyData = hasAny,
            baseCurrency = baseCurrency
        )
    }
}
