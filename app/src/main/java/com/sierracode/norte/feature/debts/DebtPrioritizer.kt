package com.sierracode.norte.feature.debts

import com.sierracode.norte.data.local.entity.Debt
import com.sierracode.norte.data.local.entity.DebtStatus
import com.sierracode.norte.data.local.entity.DebtStrategy
import kotlin.math.roundToLong

internal fun prioritizeDebts(debts: List<Debt>, strategy: DebtStrategy): List<Debt> {
    val unpaid = debts.filter { it.status != DebtStatus.PAGADA }
    val paid = debts.filter { it.status == DebtStatus.PAGADA }
    val prioritized = when (strategy) {
        DebtStrategy.SNOWBALL -> unpaid.sortedWith(
            compareBy<Debt> { it.amountCents }
                .thenByDescending { it.interestRatePercent.validInterestRate() }
        )
        DebtStrategy.AVALANCHE -> unpaid.sortedWith(
            compareByDescending<Debt> { it.interestRatePercent.validInterestRate() }
                .thenBy { it.amountCents }
        )
    }
    return prioritized + paid
}

internal fun inferLegacyDebtStrategy(debts: List<Debt>): DebtStrategy {
    val counts = debts.asSequence()
        .filter { it.status != DebtStatus.PAGADA }
        .groupingBy { it.strategy }
        .eachCount()
    val snowballCount = counts[DebtStrategy.SNOWBALL] ?: 0
    val avalancheCount = counts[DebtStrategy.AVALANCHE] ?: 0
    return if (snowballCount >= avalancheCount) DebtStrategy.SNOWBALL else DebtStrategy.AVALANCHE
}

private fun Float.validInterestRate(): Float = takeIf { isFinite() && this >= 0f } ?: 0f

internal data class DebtPaymentPlan(
    val minimumRequiredCents: Long,
    val paymentsCentsByDebtId: Map<String, Long>,
    val isUnderfunded: Boolean
)

internal fun calculateDebtPayments(
    debts: List<Debt>,
    strategy: DebtStrategy,
    monthlyBudgetCents: Long
): DebtPaymentPlan {
    val prioritized = prioritizeDebts(debts.filter { it.status != DebtStatus.PAGADA }, strategy)
    val payments = prioritized.associate { debt ->
        debt.id to minOf(debt.minimumPaymentCents.coerceAtLeast(0L), debt.amountCents.coerceAtLeast(0L))
    }.toMutableMap()
    var minimumRequired = 0L
    var minimumOverflow = false
    payments.values.forEach { amount ->
        if (Long.MAX_VALUE - minimumRequired < amount) {
            minimumOverflow = true
        } else {
            minimumRequired += amount
        }
    }
    val budget = monthlyBudgetCents.coerceAtLeast(0L)

    if (minimumOverflow || budget < minimumRequired) {
        return DebtPaymentPlan(minimumRequired, emptyMap(), isUnderfunded = true)
    }

    // shortcut: allocates one month without future interest accrual; upgrade when payoff forecasts are modeled.
    var extra = budget - minimumRequired
    prioritized.forEach { debt ->
        val currentPayment = payments.getValue(debt.id)
        val remainingBalance = debt.amountCents.coerceAtLeast(0L) - currentPayment
        val additionalPayment = minOf(extra, remainingBalance)
        payments[debt.id] = currentPayment + additionalPayment
        extra -= additionalPayment
    }

    return DebtPaymentPlan(minimumRequired, payments, isUnderfunded = false)
}

internal data class DebtProjection(
    val monthsToPayoff: Int?,
    val totalInterestCents: Long,
    val payoffByDebtId: Map<String, Int>
)

internal fun projectDebtPayoff(
    debts: List<Debt>,
    strategy: DebtStrategy,
    monthlyBudgetCents: Long
): DebtProjection {
    val prioritized = prioritizeDebts(debts, strategy)
        .filter { it.status != DebtStatus.PAGADA }
    val balances = prioritized.associate { it.id to it.amountCents.coerceAtLeast(0L) }.toMutableMap()
    val payoffByDebtId = mutableMapOf<String, Int>()
    balances.filterValues { it == 0L }.keys.forEach { payoffByDebtId[it] = 0 }
    if (balances.values.all { it == 0L }) {
        return DebtProjection(0, 0L, payoffByDebtId.toMap())
    }

    val budget = monthlyBudgetCents.coerceAtLeast(0L)
    fun minimumRequiredCents(): Long? {
        var total = 0L
        for (debt in prioritized) {
            val balance = balances.getValue(debt.id)
            if (balance == 0L) continue
            val minimum = minOf(debt.minimumPaymentCents.coerceAtLeast(0L), balance)
            if (minimum > Long.MAX_VALUE - total) return null
            total += minimum
        }
        return total
    }

    val initialMinimumRequired = minimumRequiredCents()
    if (initialMinimumRequired == null || initialMinimumRequired > budget) {
        return DebtProjection(null, 0L, payoffByDebtId.toMap())
    }

    var totalInterestCents = 0L
    for (month in 1..600) {
        for (debt in prioritized) {
            val balance = balances.getValue(debt.id)
            if (balance == 0L) continue
            val monthlyRate = debt.interestRatePercent.validInterestRate().toDouble() / 100.0 / 12.0
            val interest = (balance.toDouble() * monthlyRate).roundToLong().coerceAtLeast(0L)
            balances[debt.id] = addCentsSaturated(balance, interest)
            totalInterestCents = addCentsSaturated(totalInterestCents, interest)
        }

        val minimumRequired = minimumRequiredCents()
        if (minimumRequired == null || minimumRequired > budget) {
            return DebtProjection(null, totalInterestCents, payoffByDebtId.toMap())
        }

        var available = budget
        for (debt in prioritized) {
            val balance = balances.getValue(debt.id)
            if (balance == 0L) continue
            val payment = minOf(debt.minimumPaymentCents.coerceAtLeast(0L), balance)
            val remaining = balance - payment
            balances[debt.id] = remaining
            available -= payment
            if (remaining == 0L) payoffByDebtId[debt.id] = month
        }

        val extraPriority = prioritizeDebts(
            prioritized.mapNotNull { debt ->
                val balance = balances.getValue(debt.id)
                if (balance == 0L) null else debt.copy(amountCents = balance)
            },
            strategy
        )
        for (debt in extraPriority) {
            if (available == 0L) break
            val balance = balances.getValue(debt.id)
            val payment = minOf(balance, available)
            val remaining = balance - payment
            balances[debt.id] = remaining
            available -= payment
            if (remaining == 0L) payoffByDebtId[debt.id] = month
        }

        if (balances.values.all { it == 0L }) {
            return DebtProjection(month, totalInterestCents, payoffByDebtId.toMap())
        }
    }

    return DebtProjection(null, totalInterestCents, payoffByDebtId.toMap())
}

private fun addCentsSaturated(balance: Long, amount: Long): Long =
    if (amount > Long.MAX_VALUE - balance) Long.MAX_VALUE else balance + amount
