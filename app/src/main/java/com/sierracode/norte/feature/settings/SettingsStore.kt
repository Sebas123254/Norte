package com.sierracode.norte.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.sierracode.norte.data.local.entity.DebtStrategy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets.UTF_8
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

enum class AppThemeConfig { SYSTEM, LIGHT, DARK }

enum class PaymentStrategy { SNOWBALL, AVALANCHE }

enum class SalaryFrequency {
    WEEKLY, BIWEEKLY, MONTHLY;

    val maxSalaryAmountCents: Long
        get() = when (this) {
            WEEKLY -> Long.MAX_VALUE / 13L
            BIWEEKLY -> Long.MAX_VALUE / 2L
            MONTHLY -> Long.MAX_VALUE
        }

    fun monthlyEquivalentCents(amountCents: Long): Long {
        require(amountCents in 0L..maxSalaryAmountCents)
        return when (this) {
            WEEKLY -> (amountCents / 3L) * 13L + ((amountCents % 3L) * 13L + 1L) / 3L
            BIWEEKLY -> amountCents * 2L
            MONTHLY -> amountCents
        }
    }
}

data class SalarySource(
    val id: String,
    val name: String,
    val amountCents: Long,
    val frequency: SalaryFrequency
)

fun List<SalarySource>.monthlyEquivalentCents(): Long = fold(0L) { total, source ->
    Math.addExact(total, source.frequency.monthlyEquivalentCents(source.amountCents))
}

data class AppSettings(
    val themeConfig: AppThemeConfig = AppThemeConfig.SYSTEM,
    val baseCurrency: String = "MXN",
    val defaultReminderDays: Int = 30,
    val onboardingCompleted: Boolean = false,
    val debtStrategy: DebtStrategy? = null,
    val paymentStrategy: PaymentStrategy? = null,
    val salarySources: List<SalarySource> = emptyList(),
    val monthlyDebtBudgetCents: Long = 0L,
    val monthlyDebtBudgetPercent: Int = 0,
    val appLockEnabled: Boolean = false,
    val amountsVisible: Boolean = true
)

internal fun encodeSalarySources(sources: List<SalarySource>): String = sources.joinToString("\n") { source ->
    val encodedName = Base64.getUrlEncoder().withoutPadding().encodeToString(source.name.toByteArray(UTF_8))
    "${source.id}|${source.amountCents}|${source.frequency.name}|$encodedName"
}

internal fun decodeSalarySources(encoded: String): List<SalarySource> {
    if (encoded.isEmpty()) return emptyList()
    val sources = encoded.split('\n').map { row ->
        val fields = row.split('|')
        require(fields.size == 4) { "Invalid stored salary source" }
        val amount = fields[1].toLongOrNull() ?: error("Invalid stored salary amount")
        val frequency = SalaryFrequency.valueOf(fields[2])
        val name = String(Base64.getUrlDecoder().decode(fields[3]), UTF_8)
        require(fields[0].isNotBlank()) { "Invalid stored salary source id" }
        require(amount in 1L..frequency.maxSalaryAmountCents) { "Invalid stored salary amount" }
        require((name.isNotBlank() || fields[0] == "legacy_salary") && name.length <= 60) {
            "Invalid stored salary source name"
        }
        SalarySource(fields[0], name, amount, frequency)
    }
    require(sources.map { it.id }.distinct().size == sources.size) { "Duplicate stored salary source id" }
    sources.monthlyEquivalentCents()
    return sources
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "norte_settings")

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val CURRENCY = stringPreferencesKey("base_currency")
        val REMINDER_DAYS = intPreferencesKey("reminder_days")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val AMOUNTS_VISIBLE = booleanPreferencesKey("amounts_visible")
        val DEBT_STRATEGY = stringPreferencesKey("debt_strategy")
        val PAYMENT_STRATEGY = stringPreferencesKey("payment_strategy")
        val SALARY_SOURCES = stringPreferencesKey("salary_sources")
        val SALARY_AMOUNT_CENTS = longPreferencesKey("salary_amount_cents")
        val LEGACY_SALARY_PER_FORTNIGHT_CENTS = longPreferencesKey("salary_per_fortnight_cents")
        val SALARY_FREQUENCY = stringPreferencesKey("salary_frequency")
        val MONTHLY_DEBT_BUDGET_CENTS = longPreferencesKey("monthly_debt_budget_cents")
        val MONTHLY_DEBT_BUDGET_PERCENT = intPreferencesKey("monthly_debt_budget_percent")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeConfig = runCatching { AppThemeConfig.valueOf(p[Keys.THEME] ?: "") }
                .getOrDefault(AppThemeConfig.SYSTEM),
            baseCurrency = p[Keys.CURRENCY] ?: "MXN",
            defaultReminderDays = p[Keys.REMINDER_DAYS] ?: 30,
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            debtStrategy = p[Keys.DEBT_STRATEGY]?.let { stored ->
                runCatching { DebtStrategy.valueOf(stored) }.getOrNull()
            },
            paymentStrategy = p[Keys.PAYMENT_STRATEGY]?.let { stored ->
                runCatching { PaymentStrategy.valueOf(stored) }.getOrNull()
            },
            salarySources = p[Keys.SALARY_SOURCES]?.let { raw -> runCatching { decodeSalarySources(raw) }.getOrDefault(emptyList()) } ?: run {
                val legacyAmount = (p[Keys.SALARY_AMOUNT_CENTS]
                    ?: p[Keys.LEGACY_SALARY_PER_FORTNIGHT_CENTS]
                    ?: 0L).coerceAtLeast(0L)
                val legacyFrequency = p[Keys.SALARY_FREQUENCY]?.let { stored ->
                    runCatching { SalaryFrequency.valueOf(stored) }.getOrNull()
                } ?: SalaryFrequency.BIWEEKLY
                val validLegacyAmount = legacyAmount.coerceAtMost(legacyFrequency.maxSalaryAmountCents)
                if (validLegacyAmount == 0L) emptyList() else listOf(
                    SalarySource("legacy_salary", "", validLegacyAmount, legacyFrequency)
                )
            },
            monthlyDebtBudgetCents = (p[Keys.MONTHLY_DEBT_BUDGET_CENTS] ?: 0L).coerceAtLeast(0L),
            monthlyDebtBudgetPercent = (p[Keys.MONTHLY_DEBT_BUDGET_PERCENT] ?: 0).coerceIn(0, 100),
            appLockEnabled = p[Keys.APP_LOCK] ?: false,
            amountsVisible = p[Keys.AMOUNTS_VISIBLE] ?: true
        )
    }

    suspend fun setThemeConfig(theme: AppThemeConfig) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setBaseCurrency(code: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = code }
    }

    suspend fun setDefaultReminderDays(days: Int) {
        context.dataStore.edit { it[Keys.REMINDER_DAYS] = days }
    }

    suspend fun setDebtStrategy(strategy: DebtStrategy) {
        context.dataStore.edit { it[Keys.DEBT_STRATEGY] = strategy.name }
    }

    suspend fun setPaymentStrategy(strategy: PaymentStrategy) {
        context.dataStore.edit { it[Keys.PAYMENT_STRATEGY] = strategy.name }
    }

    suspend fun setSalarySources(sources: List<SalarySource>) {
        require(sources.map { it.id }.distinct().size == sources.size)
        sources.forEach { source ->
            require(source.id.isNotBlank() && '|' !in source.id && '\n' !in source.id)
            require((source.name.isNotBlank() || source.id == "legacy_salary") && source.name.length <= 60)
            require(source.amountCents in 1L..source.frequency.maxSalaryAmountCents)
        }
        sources.monthlyEquivalentCents()
        context.dataStore.edit { preferences ->
            preferences[Keys.SALARY_SOURCES] = encodeSalarySources(sources)
            preferences.remove(Keys.SALARY_AMOUNT_CENTS)
            preferences.remove(Keys.SALARY_FREQUENCY)
            preferences.remove(Keys.LEGACY_SALARY_PER_FORTNIGHT_CENTS)
        }
    }

    suspend fun setMonthlyDebtBudget(monthlyDebtBudgetCents: Long) {
        require(monthlyDebtBudgetCents >= 0L)
        context.dataStore.edit { preferences ->
            preferences[Keys.MONTHLY_DEBT_BUDGET_CENTS] = monthlyDebtBudgetCents
        }
    }

    suspend fun setMonthlyDebtBudgetPercent(percent: Int) {
        require(percent in 0..100)
        context.dataStore.edit { preferences ->
            preferences[Keys.MONTHLY_DEBT_BUDGET_PERCENT] = percent
        }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setAmountsVisible(visible: Boolean) {
        context.dataStore.edit { it[Keys.AMOUNTS_VISIBLE] = visible }
    }

    companion object {
        val SUPPORTED_CURRENCIES = listOf("MXN", "USD", "EUR", "CAD")
    }
}