package com.sierracode.norte.feature.debts

import com.sierracode.norte.data.local.entity.Debt
import com.sierracode.norte.data.local.entity.DebtStatus
import com.sierracode.norte.data.local.entity.DebtStrategy
import org.junit.Assert.assertEquals
import org.junit.Test

class DebtPrioritizerTest {

    @Test
    fun snowballPrioritizesSmallestUnpaidBalanceAndKeepsPaidLast() {
        val debts = listOf(
            debt("large", amount = 900_00L, rate = 4f),
            debt("paid", amount = 10_00L, rate = 30f, status = DebtStatus.PAGADA),
            debt("small", amount = 100_00L, rate = 10f)
        )

        assertEquals(
            listOf("small", "large", "paid"),
            prioritizeDebts(debts, DebtStrategy.SNOWBALL).map { it.id }
        )
    }

    @Test
    fun avalanchePrioritizesHighestInterestThenLowestBalance() {
        val debts = listOf(
            debt("low-rate", amount = 100_00L, rate = 3f),
            debt("high-rate-large", amount = 900_00L, rate = 24f),
            debt("high-rate-small", amount = 200_00L, rate = 24f)
        )

        assertEquals(
            listOf("high-rate-small", "high-rate-large", "low-rate"),
            prioritizeDebts(debts, DebtStrategy.AVALANCHE).map { it.id }
        )
    }

    @Test
    fun debtUiStateDistinguishesUnregisteredDebtsFromEmptyFilters() {
        val paidDebt = debt("paid", 100_00L, 10f, status = DebtStatus.PAGADA)

        assertEquals(
            DebtsUiState.EmptyNoDebts,
            emptyList<Debt>().toDebtsUiState(DebtFilter.ACTIVAS, DebtStrategy.SNOWBALL)
        )
        assertEquals(
            DebtsUiState.EmptyFiltered(activeFilters = 1),
            listOf(paidDebt).toDebtsUiState(DebtFilter.ACTIVAS, DebtStrategy.SNOWBALL)
        )
        assertEquals(
            DebtsUiState.Loaded(listOf(paidDebt)),
            listOf(paidDebt).toDebtsUiState(DebtFilter.TODAS, DebtStrategy.SNOWBALL)
        )
    }

    @Test
    fun legacyStrategyUsesMajorityOfUnpaidDebtsAndDefaultsTiesToSnowball() {
        val debts = listOf(
            debt("one", 100_00L, 10f, strategy = DebtStrategy.AVALANCHE),
            debt("two", 200_00L, 10f, strategy = DebtStrategy.AVALANCHE),
            debt("three", 300_00L, 10f, strategy = DebtStrategy.SNOWBALL)
        )

        assertEquals(DebtStrategy.AVALANCHE, inferLegacyDebtStrategy(debts))
        assertEquals(
            DebtStrategy.SNOWBALL,
            inferLegacyDebtStrategy(listOf(debts.first(), debts.last()))
        )
    }

    @Test
    fun paymentPlanCoversEveryMinimumThenAppliesExtraByPriority() {
        val debts = listOf(
            debt("small", amount = 100L, rate = 3f, minimum = 20L),
            debt("large", amount = 200L, rate = 24f, minimum = 30L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.SNOWBALL, monthlyBudgetCents = 100L)

        assertEquals(50L, plan.minimumRequiredCents)
        assertEquals(mapOf("small" to 70L, "large" to 30L), plan.paymentsCentsByDebtId)
        assertEquals(false, plan.isUnderfunded)
    }

    @Test
    fun avalanchePaymentPlanAppliesExtraToHighestInterestDebtFirst() {
        val debts = listOf(
            debt("small-low-rate", amount = 100L, rate = 3f, minimum = 10L),
            debt("large-high-rate", amount = 200L, rate = 24f, minimum = 10L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.AVALANCHE, monthlyBudgetCents = 50L)

        assertEquals(mapOf("small-low-rate" to 10L, "large-high-rate" to 40L), plan.paymentsCentsByDebtId)
    }

    @Test
    fun paymentPlanDoesNotSuggestPaymentsWhenBudgetCannotCoverMinimums() {
        val debts = listOf(
            debt("first", amount = 100L, rate = 10f, minimum = 40L),
            debt("second", amount = 200L, rate = 20f, minimum = 30L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.AVALANCHE, monthlyBudgetCents = 69L)

        assertEquals(70L, plan.minimumRequiredCents)
        assertEquals(emptyMap<String, Long>(), plan.paymentsCentsByDebtId)
        assertEquals(true, plan.isUnderfunded)
    }

    @Test
    fun paymentPlanExcludesPaidDebts() {
        val debts = listOf(
            debt("active", amount = 100L, rate = 3f, minimum = 10L),
            debt("paid", amount = 20L, rate = 20f, status = DebtStatus.PAGADA, minimum = 20L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.SNOWBALL, monthlyBudgetCents = 20L)

        assertEquals(10L, plan.minimumRequiredCents)
        assertEquals(mapOf("active" to 20L), plan.paymentsCentsByDebtId)
    }

    @Test
    fun paymentPlanTreatsOverflowingMinimumTotalAsUnderfunded() {
        val debts = listOf(
            debt("max", amount = Long.MAX_VALUE, rate = 3f, minimum = Long.MAX_VALUE),
            debt("extra", amount = 1L, rate = 2f, minimum = 1L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.SNOWBALL, monthlyBudgetCents = Long.MAX_VALUE)

        assertEquals(true, plan.isUnderfunded)
        assertEquals(emptyMap<String, Long>(), plan.paymentsCentsByDebtId)
    }

    @Test
    fun paymentPlanNeverRecommendsMoreThanOutstandingBalances() {
        val debts = listOf(
            debt("first", amount = 20L, rate = 10f, minimum = 50L),
            debt("second", amount = 30L, rate = 5f, minimum = 10L)
        )

        val plan = calculateDebtPayments(debts, DebtStrategy.SNOWBALL, monthlyBudgetCents = 100L)

        assertEquals(mapOf("first" to 20L, "second" to 30L), plan.paymentsCentsByDebtId)
    }

    private fun debt(
        id: String,
        amount: Long,
        rate: Float,
        status: DebtStatus = DebtStatus.ACTIVA,
        strategy: DebtStrategy = DebtStrategy.SNOWBALL,
        minimum: Long = 0L
    ) = Debt(
        id = id,
        creditorName = id,
        description = "",
        amountCents = amount,
        interestRatePercent = rate,
        minimumPaymentCents = minimum,
        status = status,
        strategy = strategy
    )
}
