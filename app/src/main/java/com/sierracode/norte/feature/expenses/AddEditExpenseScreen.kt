package com.sierracode.norte.feature.expenses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.PaymentMethod
import com.sierracode.norte.data.local.entity.TransactionType
import com.sierracode.norte.util.money
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditExpenseScreen(
    nav: NavController,
    vm: AddEditExpenseViewModel = hiltViewModel()
) {
    val currency by vm.baseCurrency.collectAsStateWithLifecycle()
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var paymentMenuExpanded by remember { mutableStateOf(false) }
    var datePickerVisible by remember { mutableStateOf(false) }
    val amountHasError = vm.error?.let { it.startsWith("Ingresa un monto") || it.startsWith("El monto") } == true

    LaunchedEffect(vm.savedEvent) {
        if (vm.savedEvent) {
            vm.consumeSavedEvent()
            nav.popBackStack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isEditing) "Editar movimiento" else "Nuevo movimiento") },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionType.entries.forEach { type ->
                    FilterChip(
                        selected = vm.type == type,
                        onClick = { vm.onTypeChange(type) },
                        label = { Text(type.label()) }
                    )
                }
            }

            OutlinedTextField(
                value = vm.amountText,
                onValueChange = vm::onAmountChange,
                label = { Text("Monto ($currency)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = amountHasError,
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                OutlinedButton(
                    onClick = { categoryMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Categoría: ${vm.category.label()}")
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
                    label = { Text("Nombre de categoría") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedButton(
                onClick = { datePickerVisible = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Fecha: ${vm.date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault()))}")
            }

            OutlinedTextField(
                value = vm.merchant,
                onValueChange = vm::onMerchantChange,
                label = { Text("Comercio o fuente (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                OutlinedButton(
                    onClick = { paymentMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Método de pago: ${vm.paymentMethod.label()}")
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
                label = { Text("Notas (opcional)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            vm.error?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = vm::attemptSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_save))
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
                ) { Text("Aceptar") }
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
            title = { Text("Movimiento posiblemente duplicado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Ya existe un movimiento con el mismo monto, categoría y fecha.")
                    duplicates.take(3).forEach { expense ->
                        Text("${expense.displayCategory} · ${money(expense.amountCents, currency)}")
                    }
                }
            },
            confirmButton = {
                Button(onClick = vm::confirmSaveDespiteDuplicates) {
                    Text("Guardar de todos modos")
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
