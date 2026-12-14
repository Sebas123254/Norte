package com.sierracode.norte.feature.salaries

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.SalaryFrequency
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.feature.expenses.formatMoneyRaw
import com.sierracode.norte.util.parseMoneyToCents
import com.sierracode.norte.util.sanitizeDecimalInput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

enum class SalaryFormError {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    AMOUNT_INVALID,
    AMOUNT_TOO_LARGE,
    TOTAL_TOO_LARGE
}

@HiltViewModel
class AddEditSalaryViewModel @Inject constructor(
    private val repo: SalaryRepository,
    settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val editingId: String? = savedStateHandle["id"]
    val isEditing: Boolean = editingId != null

    var name by mutableStateOf(""); private set
    var origin by mutableStateOf(""); private set
    var amountText by mutableStateOf(""); private set
    var frequency by mutableStateOf(SalaryFrequency.BIWEEKLY); private set
    var payDay by mutableStateOf<Int?>(null); private set
    var startDate by mutableStateOf<LocalDate?>(null); private set
    var notes by mutableStateOf(""); private set

    private var existingActive: Boolean = true
    private var existingLastRemindedDueEpochDay: Long? = null
    private var existingCreatedAt: Long? = null
    private var originalFrequency: SalaryFrequency? = null
    private var originalPayDay: Int? = null
    private var originalStartDateEpochDay: Long? = null

    var error by mutableStateOf<SalaryFormError?>(null); private set
    var savedEvent by mutableStateOf(false); private set

    val baseCurrency = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "MXN")

    init {
        if (editingId != null) {
            viewModelScope.launch {
                repo.getById(editingId)?.let { salary ->
                    name = salary.name
                    origin = salary.origin.orEmpty()
                    amountText = formatMoneyRaw(salary.amountCents)
                    frequency = salary.frequency
                    payDay = salary.payDay
                    startDate = salary.startDateEpochDay?.let(LocalDate::ofEpochDay)
                    notes = salary.notes.orEmpty()
                    existingActive = salary.active
                    existingLastRemindedDueEpochDay = salary.lastRemindedDueEpochDay
                    existingCreatedAt = salary.createdAt
                    originalFrequency = salary.frequency
                    originalPayDay = salary.payDay
                    originalStartDateEpochDay = salary.startDateEpochDay
                }
            }
        }
    }

    fun onNameChange(value: String) {
        if (value.length <= MAX_NAME_LENGTH) {
            name = value
        }
        error = null
    }

    fun onOriginChange(value: String) {
        origin = value
    }

    fun onAmountChange(raw: String) {
        amountText = sanitizeDecimalInput(raw, maxFractionDigits = 2)
        error = null
    }

    fun onFrequencyChange(newFrequency: SalaryFrequency) {
        if (frequency != newFrequency) {
            frequency = newFrequency
            payDay = payDay?.takeIf { day ->
                when (newFrequency) {
                    SalaryFrequency.WEEKLY -> day in 1..7
                    SalaryFrequency.BIWEEKLY -> day in 1..15
                    SalaryFrequency.MONTHLY -> day in 1..31
                }
            }
        }
        error = null
    }

    fun onPayDayChange(day: Int?) {
        payDay = day
    }

    fun onStartDateChange(date: LocalDate?) {
        startDate = date
    }

    fun onNotesChange(value: String) {
        notes = value
    }

    fun consumeSavedEvent() {
        savedEvent = false
    }

    fun attemptSave() {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            error = SalaryFormError.NAME_REQUIRED
            return
        }
        if (trimmedName.length > MAX_NAME_LENGTH) {
            error = SalaryFormError.NAME_TOO_LONG
            return
        }
        val cents = parseMoneyToCents(amountText)
        if (cents == null || cents <= 0L) {
            error = SalaryFormError.AMOUNT_INVALID
            return
        }
        if (cents > frequency.maxSalaryAmountCents) {
            error = SalaryFormError.AMOUNT_TOO_LARGE
            return
        }

        viewModelScope.launch {
            val allSalaries = repo.getAll()
            val totalError = runCatching {
                val candidateMonthly = frequency.monthlyEquivalentCents(cents)
                allSalaries
                    .filter { it.id != editingId && it.active }
                    .fold(candidateMonthly) { acc, salary ->
                        Math.addExact(acc, salary.frequency.monthlyEquivalentCents(salary.amountCents))
                    }
            }.isFailure

            if (totalError) {
                error = SalaryFormError.TOTAL_TOO_LARGE
                return@launch
            }

            val newStartEpochDay = startDate?.toEpochDay()
            val scheduleChanged = isEditing && (
                frequency != originalFrequency ||
                    payDay != originalPayDay ||
                    newStartEpochDay != originalStartDateEpochDay
                )

            val salary = Salary(
                id = editingId ?: UUID.randomUUID().toString(),
                name = trimmedName,
                origin = origin.trim().ifBlank { null },
                amountCents = cents,
                frequency = frequency,
                payDay = payDay,
                active = existingActive,
                startDateEpochDay = newStartEpochDay,
                notes = notes.trim().ifBlank { null },
                lastRemindedDueEpochDay = if (scheduleChanged) null else existingLastRemindedDueEpochDay,
                createdAt = existingCreatedAt ?: System.currentTimeMillis()
            )
            repo.upsert(salary)
            savedEvent = true
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 60
    }
}
