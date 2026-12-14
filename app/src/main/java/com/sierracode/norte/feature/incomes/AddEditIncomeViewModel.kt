package com.sierracode.norte.feature.incomes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sierracode.norte.data.local.entity.Income
import com.sierracode.norte.data.local.entity.IncomeCategory
import com.sierracode.norte.data.local.repository.IncomeRepository
import com.sierracode.norte.data.local.repository.SalaryRepository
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

enum class IncomeFormError { AMOUNT_REQUIRED, AMOUNT_TOO_LARGE, CATEGORY_NAME_REQUIRED }

@HiltViewModel
class AddEditIncomeViewModel @Inject constructor(
    private val repo: IncomeRepository,
    private val salaryRepo: SalaryRepository,
    settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val editingId: String? = savedStateHandle["incomeId"]
    private val prefillSalaryId: String? = savedStateHandle["salaryId"]
    val isEditing: Boolean = editingId != null

    var amountText by mutableStateOf(""); private set
    var category by mutableStateOf(IncomeCategory.SUELDO); private set
    var customCategoryName by mutableStateOf(""); private set
    var date by mutableStateOf(LocalDate.now()); private set
    var source by mutableStateOf(""); private set
    var notes by mutableStateOf(""); private set

    private var existingSalaryId: String? = null
    private var existingCreatedAt: Long? = null

    var error by mutableStateOf<IncomeFormError?>(null); private set
    var savedEvent by mutableStateOf(false); private set

    val baseCurrency = settingsStore.settings
        .map { it.baseCurrency }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "MXN")

    init {
        if (editingId != null) {
            viewModelScope.launch {
                repo.getById(editingId)?.let { income ->
                    amountText = formatMoneyRaw(income.amountCents)
                    category = income.category
                    customCategoryName = income.customCategoryName.orEmpty()
                    date = LocalDate.ofEpochDay(income.dateEpochDay)
                    source = income.source.orEmpty()
                    notes = income.notes.orEmpty()
                    existingSalaryId = income.salaryId
                    existingCreatedAt = income.createdAt
                }
            }
        } else if (!prefillSalaryId.isNullOrBlank()) {
            viewModelScope.launch {
                salaryRepo.getById(prefillSalaryId)?.let { salary ->
                    amountText = formatMoneyRaw(salary.amountCents)
                    category = IncomeCategory.SUELDO
                    source = salary.name
                    existingSalaryId = salary.id
                }
            }
        }
    }

    fun onAmountChange(raw: String) {
        amountText = sanitizeDecimalInput(raw, maxFractionDigits = 2)
        error = null
    }

    fun onCategoryChange(c: IncomeCategory) {
        category = c
        if (c != IncomeCategory.OTROS) customCategoryName = ""
        error = null
    }

    fun onCustomCategoryNameChange(s: String) {
        customCategoryName = s
        error = null
    }

    fun onDateChange(d: LocalDate) {
        date = d
    }

    fun onSourceChange(s: String) {
        source = s
    }

    fun onNotesChange(s: String) {
        notes = s
    }

    fun consumeSavedEvent() {
        savedEvent = false
    }

    fun attemptSave() {
        val cents = parseMoneyToCents(amountText)
        val validation = validate(cents)
        if (validation != null) {
            error = validation
            return
        }

        viewModelScope.launch {
            val income = Income(
                id = editingId ?: UUID.randomUUID().toString(),
                amountCents = cents!!,
                currency = baseCurrency.value,
                category = category,
                customCategoryName = if (category == IncomeCategory.OTROS) {
                    customCategoryName.trim().ifBlank { null }
                } else {
                    null
                },
                dateEpochDay = date.toEpochDay(),
                source = source.trim().ifBlank { null },
                notes = notes.trim().ifBlank { null },
                salaryId = existingSalaryId,
                createdAt = existingCreatedAt ?: System.currentTimeMillis()
            )
            repo.upsert(income)
            savedEvent = true
        }
    }

    private fun validate(cents: Long?): IncomeFormError? = when {
        cents == null || cents <= 0L -> IncomeFormError.AMOUNT_REQUIRED
        cents > MAX_AMOUNT_CENTS -> IncomeFormError.AMOUNT_TOO_LARGE
        category == IncomeCategory.OTROS && customCategoryName.isBlank() ->
            IncomeFormError.CATEGORY_NAME_REQUIRED
        else -> null
    }

    companion object {
        const val MAX_AMOUNT_CENTS = 10_000_000_000L
    }
}
