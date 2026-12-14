package com.sierracode.norte.data

import androidx.room.withTransaction
import com.sierracode.norte.data.local.AppDatabase
import com.sierracode.norte.data.settings.SettingsStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

internal fun convertCurrencyCents(cents: Long, rate: Double): Long = (cents * rate).roundToLong()

@Singleton
class CurrencyConverter @Inject constructor(
    private val db: AppDatabase,
    private val settingsStore: SettingsStore
) {
    suspend fun convertBaseCurrency(newCurrency: String, rate: Double) {
        db.withTransaction {
            val expenses = db.expenseDao().getAll().map {
                it.copy(amountCents = convertCurrencyCents(it.amountCents, rate), currency = newCurrency)
            }
            db.expenseDao().upsertAll(expenses)

            val incomes = db.incomeDao().getAll().map {
                it.copy(amountCents = convertCurrencyCents(it.amountCents, rate), currency = newCurrency)
            }
            db.incomeDao().upsertAll(incomes)

            val salaries = db.salaryDao().getAll().map {
                it.copy(amountCents = convertCurrencyCents(it.amountCents, rate))
            }
            db.salaryDao().upsertAll(salaries)

            val goals = db.goalDao().getAll().map {
                it.copy(
                    targetAmountCents = convertCurrencyCents(it.targetAmountCents, rate),
                    currentAmountCents = convertCurrencyCents(it.currentAmountCents, rate)
                )
            }
            db.goalDao().upsertAll(goals)

            val movements = db.goalDao().getAllMovements().map {
                it.copy(amountCents = convertCurrencyCents(it.amountCents, rate))
            }
            db.goalDao().upsertAllMovements(movements)

            val debts = db.debtDao().getAll().map {
                it.copy(
                    amountCents = convertCurrencyCents(it.amountCents, rate),
                    minimumPaymentCents = convertCurrencyCents(it.minimumPaymentCents, rate)
                )
            }
            db.debtDao().upsertAll(debts)
        }
        val current = settingsStore.settings.first()
        if (current.monthlyDebtBudgetCents > 0) {
            settingsStore.setMonthlyDebtBudget(convertCurrencyCents(current.monthlyDebtBudgetCents, rate))
        }
        settingsStore.setBaseCurrency(newCurrency)
    }
}