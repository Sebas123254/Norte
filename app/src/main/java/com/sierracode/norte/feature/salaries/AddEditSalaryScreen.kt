package com.sierracode.norte.feature.salaries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.settings.SalaryFrequency
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.util.formatDate
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@Composable
private fun SalaryFormError.message(): String = when (this) {
    SalaryFormError.NAME_REQUIRED -> stringResource(R.string.salary_error_name_required)
    SalaryFormError.NAME_TOO_LONG -> stringResource(R.string.salary_error_name_too_long)
    SalaryFormError.AMOUNT_INVALID -> stringResource(R.string.salary_error_amount_invalid)
    SalaryFormError.AMOUNT_TOO_LARGE -> stringResource(R.string.salary_error_amount_too_large)
    SalaryFormError.TOTAL_TOO_LARGE -> stringResource(R.string.salary_error_total_too_large)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditSalaryScreen(
    nav: NavController,
    vm: AddEditSalaryViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    val nameFocusRequester = remember { FocusRequester() }
    var payDayMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var datePickerVisible by rememberSaveable { mutableStateOf(false) }

    val nameHasError = vm.error == SalaryFormError.NAME_REQUIRED ||
        vm.error == SalaryFormError.NAME_TOO_LONG
    val amountHasError = vm.error == SalaryFormError.AMOUNT_INVALID ||
        vm.error == SalaryFormError.AMOUNT_TOO_LARGE ||
        vm.error == SalaryFormError.TOTAL_TOO_LARGE

    LaunchedEffect(Unit) {
        if (!vm.isEditing) nameFocusRequester.requestFocus()
    }

    LaunchedEffect(vm.savedEvent) {
        if (vm.savedEvent) {
            haptics.perform(AppHapticEvent.Confirm)
            vm.consumeSavedEvent()
            nav.popBackStack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (vm.isEditing) R.string.salary_form_edit_title
                            else R.string.salary_form_new_title
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(
                    if (vm.isEditing) R.string.salary_form_edit_subtitle
                    else R.string.salary_form_new_subtitle
                ),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )

            OutlinedTextField(
                value = vm.name,
                onValueChange = vm::onNameChange,
                label = { Text(stringResource(R.string.salary_form_name_label)) },
                placeholder = { Text(stringResource(R.string.salary_form_name_hint)) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                isError = nameHasError,
                supportingText = {
                    Text(
                        if (nameHasError) vm.error?.message().orEmpty()
                        else "${vm.name.length}/${AddEditSalaryViewModel.MAX_NAME_LENGTH}"
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocusRequester)
            )

            OutlinedTextField(
                value = vm.origin,
                onValueChange = vm::onOriginChange,
                label = { Text(stringResource(R.string.salary_form_origin_label)) },
                placeholder = { Text(stringResource(R.string.salary_form_origin_hint)) },
                leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = vm.amountText,
                        onValueChange = vm::onAmountChange,
                        label = { Text(stringResource(R.string.salary_form_amount_label)) },
                        prefix = { Text(currency) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        textStyle = MaterialTheme.typography.headlineSmall,
                        isError = amountHasError,
                        supportingText = if (amountHasError) {
                            { Text(vm.error?.message().orEmpty()) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.salary_form_frequency_label),
                    style = MaterialTheme.typography.labelLarge
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SalaryFrequency.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = vm.frequency == option,
                            onClick = { vm.onFrequencyChange(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, SalaryFrequency.entries.size),
                            label = { Text(stringResource(option.labelRes())) }
                        )
                    }
                }
            }

            Box {
                OutlinedButton(
                    onClick = { payDayMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.EventRepeat, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.salary_form_payday_label),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                payDayOptionLabel(vm.frequency, vm.payDay),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Icon(Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
                DropdownMenu(
                    expanded = payDayMenuExpanded,
                    onDismissRequest = { payDayMenuExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.salary_form_payday_none)) },
                        onClick = {
                            vm.onPayDayChange(null)
                            payDayMenuExpanded = false
                        }
                    )
                    payDayRange(vm.frequency).forEach { day ->
                        DropdownMenuItem(
                            text = { Text(payDayOptionLabel(vm.frequency, day)) },
                            onClick = {
                                vm.onPayDayChange(day)
                                payDayMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { datePickerVisible = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.salary_form_start_date_label),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                vm.startDate?.let(::formatDate)
                                    ?: stringResource(R.string.salary_form_start_date_none),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Icon(Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
                if (vm.startDate != null) {
                    IconButton(onClick = { vm.onStartDateChange(null) }) {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.salary_form_clear_date)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = vm.notes,
                onValueChange = vm::onNotesChange,
                label = { Text(stringResource(R.string.salary_form_notes_label)) },
                placeholder = { Text(stringResource(R.string.salary_form_notes_hint)) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    vm.attemptSave()
                    if (vm.error != null) haptics.perform(AppHapticEvent.Reject)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(
                        if (vm.isEditing) R.string.action_save_changes
                        else R.string.salary_form_save
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (datePickerVisible) {
        val initialMillis = vm.startDate
            ?.atStartOfDay(ZoneOffset.UTC)
            ?.toInstant()
            ?.toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerVisible = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            vm.onStartDateChange(
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            )
                        }
                        datePickerVisible = false
                    }
                ) { Text(stringResource(R.string.expense_form_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { datePickerVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) { DatePicker(state = state) }
    }
}

private fun payDayRange(frequency: SalaryFrequency): IntRange = when (frequency) {
    SalaryFrequency.WEEKLY -> 1..7
    SalaryFrequency.BIWEEKLY -> 1..15
    SalaryFrequency.MONTHLY -> 1..31
}

@Composable
private fun payDayOptionLabel(frequency: SalaryFrequency, day: Int?): String {
    if (day == null) return stringResource(R.string.salary_form_payday_none)
    return when (frequency) {
        SalaryFrequency.WEEKLY -> DayOfWeek.of(day)
            .getDisplayName(TextStyle.FULL, Locale.getDefault())
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        SalaryFrequency.BIWEEKLY -> stringResource(R.string.salary_form_payday_biweekly_format, day, day + 15)
        SalaryFrequency.MONTHLY -> stringResource(R.string.salary_form_payday_day_format, day)
    }
}
