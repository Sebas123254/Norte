package com.sierracode.norte.feature.statistics

import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.TransactionType
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StatisticsTest {

    private val refMonth = YearMonth.of(2026, 11) // Noviembre 2026

    private fun createExpense(
        amountCents: Long,
        category: ExpenseCategory = ExpenseCategory.COMIDA,
        customCategoryName: String? = null,
        yearMonth: YearMonth = refMonth,
        day: Int = 15,
        type: TransactionType = TransactionType.GASTO
    ): Expense {
        val date = LocalDate.of(yearMonth.year, yearMonth.monthValue, day)
        return Expense(
            amountCents = amountCents,
            category = category,
            customCategoryName = customCategoryName,
            dateEpochDay = date.toEpochDay(),
            type = type
        )
    }

    // ==========================================
    // ESCENARIO 1: 0 REGISTROS
    // ==========================================

    @Test
    fun zeroRecords_sixMonths_allMonthsAreZero() {
        val expenses = emptyList<Expense>()
        val result = StatisticsCalculator.calculateMonthlyExpenses(expenses, StatisticsPeriod.SIX_MONTHS, refMonth)

        assertEquals(6, result.size)
        // All months should have 0 amount
        assertTrue(result.all { it.amountCents == 0L })
        // Verify sequence ends in November 2026
        assertEquals(refMonth, result.last().yearMonth)
        assertEquals(refMonth.minusMonths(5), result.first().yearMonth)
    }

    @Test
    fun zeroRecords_twelveMonths_allTwelveMonthsAreZero() {
        val expenses = emptyList<Expense>()
        val result = StatisticsCalculator.calculateMonthlyExpenses(expenses, StatisticsPeriod.TWELVE_MONTHS, refMonth)

        assertEquals(12, result.size)
        assertTrue(result.all { it.amountCents == 0L })
        assertEquals(refMonth, result.last().yearMonth)
        assertEquals(refMonth.minusMonths(11), result.first().yearMonth)
    }

    @Test
    fun zeroRecords_categoryDistribution_isEmpty() {
        val expenses = emptyList<Expense>()
        val result = StatisticsCalculator.calculateCategoryDistribution(expenses)

        assertTrue(result.isEmpty())
    }

    @Test
    fun zeroRecords_monthComparison_isNull() {
        val expenses = emptyList<Expense>()
        val result = StatisticsCalculator.calculateMonthComparison(expenses, refMonth)

        // Requirement 4: No mostrar comparaciones si no hay datos del mes anterior
        assertNull(result)
    }

    @Test
    fun zeroRecords_uiState_hasCorrectDefaults() {
        val state = StatisticsCalculator.calculateUiState(emptyList(), StatisticsPeriod.SIX_MONTHS, "MXN", refMonth)

        assertEquals(6, state.monthlyExpenses.size)
        assertEquals(0L, state.totalPeriodSpentCents)
        assertTrue(state.categoryDistribution.isEmpty())
        assertNull(state.monthComparison)
        assertFalse(state.hasAnyData)
    }

    // ==========================================
    // ESCENARIO 2: 1 REGISTRO
    // ==========================================

    @Test
    fun oneRecord_currentMonth_monthlyExpenses_otherMonthsAreZero() {
        val expense = createExpense(amountCents = 15_000L, category = ExpenseCategory.COMIDA, yearMonth = refMonth)
        val result = StatisticsCalculator.calculateMonthlyExpenses(listOf(expense), StatisticsPeriod.SIX_MONTHS, refMonth)

        assertEquals(6, result.size)
        // Current month has 15000L
        assertEquals(15_000L, result.last().amountCents)
        // All other 5 months must be 0L ("meses vacíos = 0")
        for (i in 0 until 5) {
            assertEquals(0L, result[i].amountCents)
        }
    }

    @Test
    fun allPeriod_ignoresExpenseWithEpochDayZero_whenCurrentMonthExpenseExists() {
        val expenses = listOf(
            createExpense(amountCents = 1_000L).copy(dateEpochDay = 0L),
            createExpense(amountCents = 2_000L, yearMonth = refMonth)
        )

        val result = StatisticsCalculator.calculateMonthlyExpenses(expenses, StatisticsPeriod.ALL, refMonth)

        assertTrue(result.size <= 6)
        assertTrue(result.none { it.yearMonth.year == 1970 })
    }

    @Test
    fun oneRecord_currentMonth_categoryDistribution_is100Percent() {
        val expense = createExpense(amountCents = 5_000L, category = ExpenseCategory.TRANSPORTE, yearMonth = refMonth)
        val result = StatisticsCalculator.calculateCategoryDistribution(listOf(expense))

        assertEquals(1, result.size)
        assertEquals(ExpenseCategory.TRANSPORTE, result[0].category)
        assertEquals(5_000L, result[0].amountCents)
        assertEquals(100.0, result[0].percentage, 0.001)
        assertEquals("100.0%", result[0].percentageFormatted)
    }

    @Test
    fun oneRecord_currentMonthOnly_monthComparison_isNullBecauseNoPrevData() {
        // Record is in November 2026. Previous month (October 2026) has NO data.
        val expense = createExpense(amountCents = 20_000L, yearMonth = refMonth)
        val result = StatisticsCalculator.calculateMonthComparison(listOf(expense), refMonth)

        // Must NOT show comparison
        assertNull(result)
    }

    @Test
    fun oneRecord_previousMonthOnly_monthComparison_isCalculated() {
        // Record is in October 2026 ($100). Current month (November 2026) has $0.
        val prevMonth = refMonth.minusMonths(1)
        val expense = createExpense(amountCents = 10_000L, yearMonth = prevMonth)
        val result = StatisticsCalculator.calculateMonthComparison(listOf(expense), refMonth)

        assertNotNull(result)
        assertEquals(0L, result!!.currentSpentCents)
        assertEquals(10_000L, result.previousSpentCents)
        assertEquals(-10_000L, result.diffCents)
        assertEquals(-100.0, result.percentChange, 0.001)
        assertTrue(result.hasDecrease)
        assertFalse(result.hasIncrease)
    }

    // ==========================================
    // ESCENARIO 3: MUCHOS REGISTROS
    // ==========================================

    @Test
    fun manyRecords_monthlyExpenses_calculatesTotalsAndFillsEmptyMonthsWithZero() {
        val expenses = listOf(
            // Noviembre 2026: 2 gastos = 1000 + 2000 = 3000
            createExpense(amountCents = 1_000L, yearMonth = refMonth, day = 2),
            createExpense(amountCents = 2_000L, yearMonth = refMonth, day = 10),
            // Septiembre 2026 (hace 2 meses): 1 gasto = 4000
            createExpense(amountCents = 4_000L, yearMonth = refMonth.minusMonths(2), day = 5),
            // Julio 2026 (hace 4 meses): 1 gasto = 5000
            createExpense(amountCents = 5_000L, yearMonth = refMonth.minusMonths(4), day = 20),
            // Ingreso (debe ignorarse para gráfica de gasto)
            createExpense(amountCents = 50_000L, yearMonth = refMonth, type = TransactionType.INGRESO)
        )

        val result = StatisticsCalculator.calculateMonthlyExpenses(expenses, StatisticsPeriod.SIX_MONTHS, refMonth)
        assertEquals(6, result.size)

        // Month 5 (Nov): 3000
        assertEquals(3_000L, result[5].amountCents)
        // Month 4 (Oct): 0 (mes vacío = 0)
        assertEquals(0L, result[4].amountCents)
        // Month 3 (Sep): 4000
        assertEquals(4_000L, result[3].amountCents)
        // Month 2 (Ago): 0 (mes vacío = 0)
        assertEquals(0L, result[2].amountCents)
        // Month 1 (Jul): 5000
        assertEquals(5_000L, result[1].amountCents)
        // Month 0 (Jun): 0 (mes vacío = 0)
        assertEquals(0L, result[0].amountCents)
    }

    @Test
    fun manyRecords_categoryDistribution_sumsAndPercentagesAreCorrect() {
        val expenses = listOf(
            createExpense(amountCents = 5_000L, category = ExpenseCategory.COMIDA),
            createExpense(amountCents = 3_000L, category = ExpenseCategory.TRANSPORTE),
            createExpense(amountCents = 2_000L, category = ExpenseCategory.ENTRETENIMIENTO)
        )
        // Total = 10,000 cents ($100)
        val result = StatisticsCalculator.calculateCategoryDistribution(expenses)

        assertEquals(3, result.size)
        assertEquals(ExpenseCategory.COMIDA, result[0].category)
        assertEquals(5_000L, result[0].amountCents)
        assertEquals(50.0, result[0].percentage, 0.001)
        assertEquals("50.0%", result[0].percentageFormatted)

        assertEquals(ExpenseCategory.TRANSPORTE, result[1].category)
        assertEquals(3_000L, result[1].amountCents)
        assertEquals(30.0, result[1].percentage, 0.001)

        assertEquals(ExpenseCategory.ENTRETENIMIENTO, result[2].category)
        assertEquals(2_000L, result[2].amountCents)
        assertEquals(20.0, result[2].percentage, 0.001)

        // Percentages sum to 100%
        val totalPercentage = result.sumOf { it.percentage }
        assertEquals(100.0, totalPercentage, 0.001)
    }

    @Test
    fun customOtherCategories_areGroupedByTrimmedName() {
        val expenses = listOf(
            createExpense(
                amountCents = 1_000L,
                category = ExpenseCategory.OTROS,
                customCategoryName = " Viajes "
            ),
            createExpense(
                amountCents = 2_000L,
                category = ExpenseCategory.OTROS,
                customCategoryName = "Mascotas"
            )
        )

        val result = StatisticsCalculator.calculateCategoryDistribution(expenses)

        assertEquals(2, result.size)
        assertTrue(result.all { it.category == ExpenseCategory.OTROS })
        assertEquals(setOf("Viajes", "Mascotas"), result.mapNotNull { it.customName }.toSet())
    }

    @Test
    fun manyRecords_monthComparison_showsIncreaseWhenCurrentIsHigher() {
        val prevMonth = refMonth.minusMonths(1)
        val expenses = listOf(
            // Octubre: 10,000 cents ($100)
            createExpense(amountCents = 10_000L, yearMonth = prevMonth),
            // Noviembre: 15,000 cents ($150)
            createExpense(amountCents = 15_000L, yearMonth = refMonth)
        )

        val result = StatisticsCalculator.calculateMonthComparison(expenses, refMonth)
        assertNotNull(result)
        assertEquals(15_000L, result!!.currentSpentCents)
        assertEquals(10_000L, result.previousSpentCents)
        assertEquals(5_000L, result.diffCents)
        assertEquals(50.0, result.percentChange, 0.001)
        assertTrue(result.hasIncrease)
        assertFalse(result.hasDecrease)
    }

    @Test
    fun manyRecords_monthComparison_showsDecreaseWhenCurrentIsLower() {
        val prevMonth = refMonth.minusMonths(1)
        val expenses = listOf(
            // Octubre: 20,000 cents ($200)
            createExpense(amountCents = 20_000L, yearMonth = prevMonth),
            // Noviembre: 15,000 cents ($150)
            createExpense(amountCents = 15_000L, yearMonth = refMonth)
        )

        val result = StatisticsCalculator.calculateMonthComparison(expenses, refMonth)
        assertNotNull(result)
        assertEquals(15_000L, result!!.currentSpentCents)
        assertEquals(20_000L, result.previousSpentCents)
        assertEquals(-5_000L, result.diffCents)
        assertEquals(-25.0, result.percentChange, 0.001)
        assertFalse(result.hasIncrease)
        assertTrue(result.hasDecrease)
    }
}
