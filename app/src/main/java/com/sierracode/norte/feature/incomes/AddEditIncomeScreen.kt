package com.sierracode.norte.feature.incomes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.sierracode.norte.data.local.entity.IncomeCategory
import com.sierracode.norte.feature.expenses.formatMoney
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.util.formatDate
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun IncomeFormError.message(): String = when (this) {
    IncomeFormError.AMOUNT_REQUIRED -> stringResource(R.string.expense_error_amount_required)
    IncomeFormError.AMOUNT_TOO_LARGE -> stringResource(
        R.string.expense_error_amount_too_large,
        formatMoney(AddEditIncomeViewModel.MAX_AMOUNT_CENTS)
    )
    IncomeFormError.CATEGORY_NAME_REQUIRED -> stringResource(R.string.expense_error_category_required)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditIncomeScreen(
    nav: NavController,
    vm: AddEditIncomeViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    val amountFocusRequester = remember { FocusRequester() }
    var datePickerVisible by rememberSaveable { mutableStateOf(false) }

    val amountHasError = vm.error == IncomeFormError.AMOUNT_REQUIRED ||
        vm.error == IncomeFormError.AMOUNT_TOO_LARGE
    val categoryHasError = vm.error == IncomeFormError.CATEGORY_NAME_REQUIRED

    LaunchedEffect(Unit) { amountFocusRequester.requestFocus() }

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
                            if (vm.isEditing) R.string.income_form_edit_title
                            else R.string.income_form_new_title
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        if (vm.isEditing) R.string.income_form_edit_subtitle
                        else R.string.income_form_new_subtitle
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.income_form_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
                    Text(
                        text = stringResource(R.string.income_form_amount_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    OutlinedTextField(
                        value = vm.amountText,
                        onValueChange = vm::onAmountChange,
                        label = { Text(stringResource(R.string.expense_form_amount_label)) },
                        prefix = { Text(currency) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        textStyle = MaterialTheme.typography.headlineSmall,
                        supportingText = {
                            Text(
                                text = if (amountHasError) {
                                    vm.error?.message().orEmpty()
                                } else {
                                    stringResource(R.string.expense_form_amount_hint)
                                }
                            )
                        },
                        singleLine = true,
                        isError = amountHasError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(amountFocusRequester)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.expense_form_details_section),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    stringResource(R.string.expense_form_category),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IncomeCategory.entries.forEach { category ->
                        FilterChip(
                            selected = vm.category == category,
                            onClick = { vm.onCategoryChange(category) },
                            label = { Text(category.label()) },
                            leadingIcon = {
                                Icon(
                                    category.icon(),
                                    contentDescription = null,
                                    tint = category.color()
                                )
                            }
                        )
                    }
                }

                if (vm.category == IncomeCategory.OTROS) {
                    OutlinedTextField(
                        value = vm.customCategoryName,
                        onValueChange = vm::onCustomCategoryNameChange,
                        label = { Text(stringResource(R.string.expense_form_custom_category_label)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        isError = categoryHasError,
                        supportingText = if (categoryHasError) {
                            { Text(vm.error?.message().orEmpty()) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = { datePickerVisible = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.expense_form_date),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                formatDate(vm.date),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Icon(Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }

                OutlinedTextField(
                    value = vm.source,
                    onValueChange = vm::onSourceChange,
                    label = { Text(stringResource(R.string.income_form_source_label)) },
                    placeholder = { Text(stringResource(R.string.income_form_source_hint)) },
                    leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = vm.notes,
                    onValueChange = vm::onNotesChange,
                    label = { Text(stringResource(R.string.expense_form_notes_label)) },
                    placeholder = { Text(stringResource(R.string.income_form_notes_hint)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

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
                        else R.string.income_form_save
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (datePickerVisible) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = vm.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { datePickerVisible = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            vm.onDateChange(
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
