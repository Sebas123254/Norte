package com.sierracode.norte.feature.expenses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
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
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.PaymentMethod
import com.sierracode.norte.data.local.entity.TransactionType
import com.sierracode.norte.util.money
import com.sierracode.norte.util.sanitizeDecimalInput
import com.sierracode.norte.util.withTabularFigures
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ExpenseFormError.message(): String = when (this) {
    ExpenseFormError.AMOUNT_REQUIRED -> stringResource(R.string.expense_error_amount_required)
    ExpenseFormError.AMOUNT_TOO_LARGE -> stringResource(
        R.string.expense_error_amount_too_large,
        formatMoney(AddEditExpenseViewModel.MAX_AMOUNT_CENTS)
    )
    ExpenseFormError.CATEGORY_NAME_REQUIRED -> stringResource(R.string.expense_error_category_required)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditExpenseScreen(
    nav: NavController,
    vm: AddEditExpenseViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    var categoryMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var paymentMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var datePickerVisible by rememberSaveable { mutableStateOf(false) }
    val amountHasError = vm.error == ExpenseFormError.AMOUNT_REQUIRED ||
        vm.error == ExpenseFormError.AMOUNT_TOO_LARGE
    val categoryHasError = vm.error == ExpenseFormError.CATEGORY_NAME_REQUIRED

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
                title = { Text(stringResource(if (vm.isEditing) R.string.expense_form_edit_title else R.string.expense_form_new_title)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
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
                    text = stringResource(if (vm.isEditing) R.string.expense_form_edit_subtitle else R.string.expense_form_new_subtitle),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.expense_form_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.expense_form_type_section),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionType.entries.forEach { type ->
                        FilterChip(
                            selected = vm.type == type,
                            onClick = { vm.onTypeChange(type) },
                            label = { Text(type.label()) }
                        )
                    }
                }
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
                        text = stringResource(R.string.expense_form_amount_section),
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
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.expense_form_details_section),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Box {
                    OutlinedButton(
                        onClick = { categoryMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Category, contentDescription = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.expense_form_category), style = MaterialTheme.typography.labelSmall)
                                Text(vm.category.label(), style = MaterialTheme.typography.bodyLarge)
                            }
                            Icon(Icons.Filled.ExpandMore, contentDescription = null)
                        }
                    }
                    DropdownMenu(
                        expanded = categoryMenuExpanded,
                        onDismissRequest = { categoryMenuExpanded = false }
                    ) {
                        ExpenseCategory.entries.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.label()) },
                                onClick = {
                                    vm.onCategoryChange(category)
                                    categoryMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (vm.category == ExpenseCategory.OTROS) {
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
                            Text(stringResource(R.string.expense_form_date), style = MaterialTheme.typography.labelSmall)
                            Text(
                                vm.date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Icon(Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
            }

            OutlinedButton(
                onClick = vm::toggleAdvanced,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(if (vm.showAdvanced) R.string.expense_form_hide_details else R.string.expense_form_add_details),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.expense_form_advanced_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (vm.showAdvanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null
                    )
                }
            }

            if (vm.showAdvanced) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = vm.merchant,
                            onValueChange = vm::onMerchantChange,
                            label = { Text(stringResource(R.string.expense_form_merchant_label)) },
                            placeholder = { Text(stringResource(R.string.expense_form_merchant_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Store, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Box {
                            OutlinedButton(
                                onClick = { paymentMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = null)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.expense_form_payment_method), style = MaterialTheme.typography.labelSmall)
                                        Text(vm.paymentMethod.label(), style = MaterialTheme.typography.bodyLarge)
                                    }
                                    Icon(Icons.Filled.ExpandMore, contentDescription = null)
                                }
                            }
                            DropdownMenu(
                                expanded = paymentMenuExpanded,
                                onDismissRequest = { paymentMenuExpanded = false }
                            ) {
                                PaymentMethod.entries.forEach { method ->
                                    DropdownMenuItem(
                                        text = { Text(method.label()) },
                                        onClick = {
                                            vm.onPaymentMethodChange(method)
                                            paymentMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = vm.notes,
                            onValueChange = vm::onNotesChange,
                            label = { Text(stringResource(R.string.expense_form_notes_label)) },
                            placeholder = { Text(stringResource(R.string.expense_form_notes_hint)) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done
                            ),
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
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
                    when {
                        vm.isEditing -> stringResource(R.string.action_save_changes)
                        vm.type == TransactionType.GASTO -> stringResource(R.string.expense_form_save_expense)
                        else -> stringResource(R.string.expense_form_save_income)
                    }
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
                            vm.onDateChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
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

    vm.duplicateWarning?.let { duplicates ->
        AlertDialog(
            onDismissRequest = vm::dismissDuplicate,
            title = { Text(stringResource(R.string.expense_form_duplicate_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.expense_form_duplicate_message))
                    duplicates.take(3).forEach { expense ->
                        Text(
                            "${expense.categoryLabel()} · ${money(expense.amountCents, currency)}",
                            style = MaterialTheme.typography.bodyMedium.withTabularFigures()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = vm::confirmSaveDespiteDuplicates) {
                    Text(stringResource(R.string.expense_form_save_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDuplicate) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
