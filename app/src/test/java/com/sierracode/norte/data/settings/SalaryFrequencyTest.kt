package com.sierracode.norte.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SalaryFrequencyTest {

    @Test
    fun weeklySalaryIsConvertedToAverageMonthlyIncome() {
        assertEquals(43_333L, SalaryFrequency.WEEKLY.monthlyEquivalentCents(10_000L))
        assertEquals(4L, SalaryFrequency.WEEKLY.monthlyEquivalentCents(1L))
    }

    @Test
    fun biweeklySalaryIsCountedTwicePerMonth() {
        assertEquals(20_000L, SalaryFrequency.BIWEEKLY.monthlyEquivalentCents(10_000L))
    }

    @Test
    fun monthlySalaryIsNotScaled() {
        assertEquals(10_000L, SalaryFrequency.MONTHLY.monthlyEquivalentCents(10_000L))
    }

    @Test
    fun multipleSalarySourcesAreSummedUsingTheirIndividualFrequencies() {
        val sources = listOf(
            SalarySource("job-1", "Main job", 10_000L, SalaryFrequency.WEEKLY),
            SalarySource("job-2", "Part-time", 10_000L, SalaryFrequency.BIWEEKLY),
            SalarySource("job-3", "Contract", 10_000L, SalaryFrequency.MONTHLY)
        )

        assertEquals(73_333L, sources.monthlyEquivalentCents())
    }

    @Test
    fun emptySalarySourceListHasNoEstimatedIncome() {
        assertEquals(0L, emptyList<SalarySource>().monthlyEquivalentCents())
    }

    @Test
    fun salarySourcesRoundTripWithNamesContainingSeparatorsAndUnicode() {
        val sources = listOf(
            SalarySource("job-1", "Trabajo | principal\n💼", 45_000L, SalaryFrequency.MONTHLY),
            SalarySource("job-2", "Freelance", 12_500L, SalaryFrequency.BIWEEKLY)
        )

        assertEquals(sources, decodeSalarySources(encodeSalarySources(sources)))
    }

    @Test(expected = ArithmeticException::class)
    fun salarySourceTotalRejectsOverflow() {
        listOf(
            SalarySource("job-1", "First", Long.MAX_VALUE, SalaryFrequency.MONTHLY),
            SalarySource("job-2", "Second", 1L, SalaryFrequency.MONTHLY)
        ).monthlyEquivalentCents()
    }
}
