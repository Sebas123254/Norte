package com.sierracode.norte.feature.dashboard

import com.sierracode.norte.data.local.entity.Salary

internal fun calculatePendingSalaryIncome(
    activeSalaries: List<Salary>,
    collectedBySalaryId: Map<String, Long>
): Long = activeSalaries.fold(0L) { total, salary ->
    val monthlyEquivalentCents = salary.frequency.monthlyEquivalentCents(salary.amountCents)
    val collected = collectedBySalaryId[salary.id] ?: 0L
    val pending = (monthlyEquivalentCents - collected).coerceAtLeast(0L)
    Math.addExact(total, pending)
}
