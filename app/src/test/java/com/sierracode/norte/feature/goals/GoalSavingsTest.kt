package com.sierracode.norte.feature.goals

import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class GoalSavingsTest {

    private fun calculateSuggestedMonthlySavings(goal: Goal, today: LocalDate = LocalDate.now()): Long? {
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

    @Test
    fun suggestedSavings_returnsNull_whenNoTargetDate() {
        val goal = Goal(
            title = "Ahorro",
            targetAmountCents = 100_000L,
            currentAmountCents = 20_000L,
            targetDateEpochDay = null
        )
        assertNull(calculateSuggestedMonthlySavings(goal))
    }

    @Test
    fun suggestedSavings_returnsNull_whenFewerThan30Days() {
        val today = LocalDate.now()
        val targetDate = today.plusDays(20)
        val goal = Goal(
            title = "Ahorro urgente",
            targetAmountCents = 100_000L,
            currentAmountCents = 20_000L,
            targetDateEpochDay = targetDate.toEpochDay()
        )
        assertNull(calculateSuggestedMonthlySavings(goal, today))
    }

    @Test
    fun suggestedSavings_calculatesCorrectly_whenAtLeast30Days() {
        val today = LocalDate.now()
        // 90 days = 3 months
        val targetDate = today.plusDays(90)
        val goal = Goal(
            title = "Vacaciones",
            targetAmountCents = 120_000L,
            currentAmountCents = 30_000L, // Restan 90,000 en 3 meses = 30,000 por mes
            targetDateEpochDay = targetDate.toEpochDay()
        )
        val result = calculateSuggestedMonthlySavings(goal, today)
        assertEquals(30_000L, result)
    }

    @Test
    fun suggestedSavings_returnsNull_whenGoalIsCompleted() {
        val today = LocalDate.now()
        val targetDate = today.plusDays(60)
        val goal = Goal(
            title = "Laptop",
            targetAmountCents = 200_000L,
            currentAmountCents = 200_000L,
            targetDateEpochDay = targetDate.toEpochDay(),
            status = GoalStatus.COMPLETADO
        )
        assertNull(calculateSuggestedMonthlySavings(goal, today))
    }

    @Test
    fun goalProgress_calculatesCorrectly() {
        val goal = Goal(
            title = "Auto",
            targetAmountCents = 100_000L,
            currentAmountCents = 50_000L
        )
        assertEquals(0.5f, goal.progressPercent, 0.001f)
    }
}
