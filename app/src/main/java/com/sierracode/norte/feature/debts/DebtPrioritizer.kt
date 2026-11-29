package com.sierracode.norte.feature.debts

import com.sierracode.norte.data.local.entity.Debt
import com.sierracode.norte.data.local.entity.DebtStatus
import com.sierracode.norte.data.local.entity.DebtStrategy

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
