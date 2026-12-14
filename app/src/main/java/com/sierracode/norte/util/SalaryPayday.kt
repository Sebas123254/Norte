package com.sierracode.norte.util

import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.settings.SalaryFrequency
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

fun lastDueDate(salary: Salary, today: LocalDate = LocalDate.now()): LocalDate? {
    val payDay = salary.payDay ?: return null
    val startDate = salary.startDateEpochDay?.let(LocalDate::ofEpochDay)
    if (startDate != null && today < startDate) return null

    val candidate: LocalDate = when (salary.frequency) {
        SalaryFrequency.WEEKLY -> {
            if (payDay !in 1..7) return null
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(payDay)))
        }
        SalaryFrequency.BIWEEKLY -> {
            if (payDay !in 1..15) return null
            val currentMonth = YearMonth.from(today)
            val previousMonth = currentMonth.minusMonths(1)
            listOf(
                previousMonth.atClampedDay(payDay),
                previousMonth.atClampedDay(payDay + 15),
                currentMonth.atClampedDay(payDay),
                currentMonth.atClampedDay(payDay + 15)
            ).filter { it <= today }.maxOrNull() ?: return null
        }
        SalaryFrequency.MONTHLY -> {
            if (payDay !in 1..31) return null
            val currentMonth = YearMonth.from(today)
            val currentDue = currentMonth.atClampedDay(payDay)
            if (currentDue <= today) {
                currentDue
            } else {
                currentMonth.minusMonths(1).atClampedDay(payDay)
            }
        }
    }

    if (startDate != null && candidate < startDate) return null
    return candidate
}

private fun YearMonth.atClampedDay(dayOfMonth: Int): LocalDate =
    atDay(dayOfMonth.coerceIn(1, lengthOfMonth()))
