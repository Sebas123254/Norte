package com.sierracode.norte.feature.goals

import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun calculateSuggestedMonthlySavings(goal: Goal, today: LocalDate = LocalDate.now()): Long? {
    if (goal.status == GoalStatus.COMPLETADO) return null
    val targetEpochDay = goal.targetDateEpochDay ?: return null

    val targetDate = LocalDate.ofEpochDay(targetEpochDay)
    val daysRemaining = ChronoUnit.DAYS.between(today, targetDate)

    if (daysRemaining < 30) return null

    val remainingAmount = goal.targetAmountCents - goal.currentAmountCents
    if (remainingAmount <= 0L) return 0L

    val monthsRemaining = daysRemaining / 30.0
    return if (monthsRemaining > 0) (remainingAmount / monthsRemaining).toLong() else 0L
}
