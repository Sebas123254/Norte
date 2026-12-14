package com.sierracode.norte.feature.dashboard

import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.settings.SalaryFrequency
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardCalculationsTest {

    @Test
    fun pendingSalaryIncomeWithoutCollectionsEqualsMonthlyEquivalent() {
        val salary = salary(amountCents = 45_000L)

        assertEquals(45_000L, calculatePendingSalaryIncome(listOf(salary), emptyMap()))
    }

    @Test
    fun pendingSalaryIncomeSubtractsPartialCollection() {
        val salary = salary(amountCents = 100_000L)

        assertEquals(
            65_000L,
            calculatePendingSalaryIncome(listOf(salary), mapOf(salary.id to 35_000L))
        )
    }

    @Test
    fun pendingSalaryIncomeIsZeroWhenCollectionExceedsMonthlyEquivalent() {
        val salary = salary(amountCents = 100_000L)

        assertEquals(
            0L,
            calculatePendingSalaryIncome(listOf(salary), mapOf(salary.id to 120_000L))
        )
    }

    @Test
    fun pendingSalaryIncomeDoublesBiweeklyAmount() {
        val salary = salary(amountCents = 25_000L, frequency = SalaryFrequency.BIWEEKLY)

        assertEquals(50_000L, calculatePendingSalaryIncome(listOf(salary), emptyMap()))
    }

    @Test
    fun pendingSalaryIncomeIsZeroForEmptySalaryList() {
        assertEquals(0L, calculatePendingSalaryIncome(emptyList(), emptyMap()))
    }

    private fun salary(
        amountCents: Long,
        frequency: SalaryFrequency = SalaryFrequency.MONTHLY
    ) = Salary(
        id = "salary-1",
        name = "Trabajo",
        amountCents = amountCents,
        frequency = frequency
    )
}
