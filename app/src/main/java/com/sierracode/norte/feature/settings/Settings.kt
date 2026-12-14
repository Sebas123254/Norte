package com.sierracode.norte.feature.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.CurrencyConverter
import com.sierracode.norte.data.convertCurrencyCents
import com.sierracode.norte.data.backup.BackupManager
import com.sierracode.norte.data.settings.AppSettings
import com.sierracode.norte.data.settings.AppThemeConfig
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.util.canUseAppLock
import com.sierracode.norte.util.money
import com.sierracode.norte.util.sanitizeDecimalInput
import com.sierracode.norte.util.withTabularFigures
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val currencyConverter: CurrencyConverter,
    private val backupManager: BackupManager
) : ViewModel() {

    val settings = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    var isConverting by mutableStateOf(false)
        private set

    var isProcessingBackup by mutableStateOf(false)
        private set

    fun setTheme(theme: AppThemeConfig) = viewModelScope.launch {
        settingsStore.setThemeConfig(theme)
    }

    fun setReminderDays(days: Int) = viewModelScope.launch {
        settingsStore.setDefaultReminderDays(days)
    }

    fun setAppLock(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setAppLockEnabled(enabled)
    }

    fun convertCurrency(newCurrency: String, rate: Double, onFinished: () -> Unit) = viewModelScope.launch {
        isConverting = true
        try {
            currencyConverter.convertBaseCurrency(newCurrency, rate)
            onFinished()
        } finally {
            isConverting = false
        }
    }

    fun exportBackup(uri: Uri, context: Context, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            isProcessingBackup = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        backupManager.exportBackup(os)
                    } ?: throw IOException("No se pudo abrir el destino de archivo.")
                }
            }
            isProcessingBackup = false
            onComplete(result)
        }
    }

    fun importBackup(uri: Uri, context: Context, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            isProcessingBackup = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        backupManager.importBackup(inputStream)
                    } ?: throw IOException("No se pudo leer el archivo seleccionado.")
                }
            }
            isProcessingBackup = false
            onComplete(result)
        }
    }

    fun exportExpensesCsv(uri: Uri, context: Context, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            isProcessingBackup = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        backupManager.exportExpensesToCsv(os)
                    } ?: throw IOException("No se pudo abrir el destino de archivo.")
                }
            }
            isProcessingBackup = false
            onComplete(result)
        }
    }

    fun exportIncomesCsv(uri: Uri, context: Context, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            isProcessingBackup = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        backupManager.exportIncomesToCsv(os)
                    } ?: throw IOException("No se pudo abrir el destino de archivo.")
                }
            }
            isProcessingBackup = false
            onComplete(result)
        }
    }

    fun clearAllData(onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            isProcessingBackup = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    backupManager.clearAllData()
                }
            }
            isProcessingBackup = false
            onComplete(result)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    nav: NavController,
    vm: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val appLockAvailable = canUseAppLock(context)
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by vm.settings.collectAsState()
    var targetCurrencyForChange by rememberSaveable { mutableStateOf<String?>(null) }
    var showReminderDialog by rememberSaveable { mutableStateOf(false) }
    var showClearConfirmationDialog by rememberSaveable { mutableStateOf(false) }

    val successExportBackupMsg = stringResource(R.string.settings_backup_export_success)
    val successRestoreBackupMsg = stringResource(R.string.settings_backup_restore_success)
    val successExportCsvMsg = stringResource(R.string.settings_csv_export_success)
    val successExportIncomesCsvMsg = stringResource(R.string.settings_incomes_csv_export_success)
    val successClearDataMsg = stringResource(R.string.settings_data_cleared_success)
    val unknownErrorMsg = stringResource(R.string.settings_error_unknown)
    val errorExportMsg = stringResource(R.string.settings_error_export)
    val errorRestoreMsg = stringResource(R.string.settings_error_restore)
    val errorCsvMsg = stringResource(R.string.settings_error_csv)
    val errorClearMsg = stringResource(R.string.settings_error_clear)

    // Lanzador para Exportar ZIP de Respaldo
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            vm.exportBackup(uri, context) { result ->
                coroutineScope.launch {
                    val message = if (result.isSuccess) {
                        successExportBackupMsg
                    } else {
                        String.format(errorExportMsg, result.exceptionOrNull()?.localizedMessage ?: unknownErrorMsg)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    // Lanzador para Restaurar ZIP de Respaldo
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importBackup(uri, context) { result ->
                coroutineScope.launch {
                    val message = if (result.isSuccess) {
                        successRestoreBackupMsg
                    } else {
                        String.format(errorRestoreMsg, result.exceptionOrNull()?.localizedMessage ?: unknownErrorMsg)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    // Lanzador para Exportar Gastos a CSV
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            vm.exportExpensesCsv(uri, context) { result ->
                coroutineScope.launch {
                    val message = if (result.isSuccess) {
                        successExportCsvMsg
                    } else {
                        String.format(errorCsvMsg, result.exceptionOrNull()?.localizedMessage ?: unknownErrorMsg)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    // Lanzador para Exportar Ingresos a CSV
    val exportIncomesCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            vm.exportIncomesCsv(uri, context) { result ->
                coroutineScope.launch {
                    val message = if (result.isSuccess) {
                        successExportIncomesCsvMsg
                    } else {
                        String.format(errorCsvMsg, result.exceptionOrNull()?.localizedMessage ?: unknownErrorMsg)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Sección de Tema
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.BrightnessMedium, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_theme_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppThemeConfig.entries.forEachIndexed { index, config ->
                            val label = when (config) {
                                AppThemeConfig.SYSTEM -> stringResource(R.string.settings_theme_system)
                                AppThemeConfig.LIGHT -> stringResource(R.string.settings_theme_light)
                                AppThemeConfig.DARK -> stringResource(R.string.settings_theme_dark)
                            }
                            SegmentedButton(
                                selected = settings.themeConfig == config,
                                onClick = { vm.setTheme(config) },
                                shape = SegmentedButtonDefaults.itemShape(index, AppThemeConfig.entries.size),
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Sección de Moneda Base
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Paid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_currency_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.settings_currency_current, settings.baseCurrency),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingsStore.SUPPORTED_CURRENCIES.forEach { currency ->
                            val isCurrent = settings.baseCurrency == currency
                            ElevatedFilterChip(
                                selected = isCurrent,
                                onClick = {
                                    if (!isCurrent) {
                                        targetCurrencyForChange = currency
                                    }
                                },
                                label = { Text(currency) }
                            )
                        }
                    }
                }
            }

            // Sección de Anticipación de Avisos
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showReminderDialog = true }
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_reminders_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_reminders_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.settings_reminders_days_format, settings.defaultReminderDays),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_app_lock_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.settings_app_lock_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.appLockEnabled,
                            enabled = appLockAvailable,
                            onCheckedChange = vm::setAppLock
                        )
                    }
                    if (!appLockAvailable) {
                        Text(
                            text = stringResource(R.string.app_lock_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Sección de Respaldo y Restauración
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_backup_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now())
                            exportBackupLauncher.launch("norte_backup_$timestamp.zip")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.isProcessingBackup
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_export_backup_btn))
                    }

                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.isProcessingBackup
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_restore_backup_btn))
                    }

                    OutlinedButton(
                        onClick = {
                            val date = DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now())
                            exportCsvLauncher.launch("gastos_norte_$date.csv")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.isProcessingBackup
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_export_csv_btn))
                    }

                    OutlinedButton(
                        onClick = {
                            val date = DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now())
                            exportIncomesCsvLauncher.launch("ingresos_norte_$date.csv")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.isProcessingBackup
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_export_incomes_csv_btn))
                    }
                }
            }

            // Sección de Zona de Peligro (Borrar todos los datos)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_danger_zone_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_danger_zone_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = { showClearConfirmationDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.isProcessingBackup
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_clear_all_data_btn))
                    }
                }
            }
        }
    }

    // Diálogo de Progreso al Procesar Respaldo / Restauración / Limpieza
    if (vm.isProcessingBackup) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Card(
                modifier = Modifier.padding(16.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.settings_processing), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    // Diálogo de Confirmación para "Borrar todos los datos"
    if (showClearConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmationDialog = false },
            icon = {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            title = {
                Text(stringResource(R.string.settings_clear_dialog_title))
            },
            text = {
                Text(stringResource(R.string.settings_clear_dialog_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmationDialog = false
                        vm.clearAllData { result ->
                            coroutineScope.launch {
                                val message = if (result.isSuccess) {
                                    successClearDataMsg
                                } else {
                                    String.format(errorClearMsg, result.exceptionOrNull()?.localizedMessage ?: unknownErrorMsg)
                                }
                                snackbarHostState.showSnackbar(message)
                            }
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_dialog_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmationDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Diálogo de Días de Anticipación
    if (showReminderDialog) {
        var daysText by remember { mutableStateOf(settings.defaultReminderDays.toString()) }
        var daysError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text(stringResource(R.string.settings_reminders_days_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it.filter { ch -> ch.isDigit() }; daysError = false },
                    label = { Text(stringResource(R.string.settings_reminders_days_label)) },
                    isError = daysError,
                    supportingText = if (daysError) {
                        { Text(stringResource(R.string.amount_positive_required)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val days = daysText.toIntOrNull() ?: 0
                        if (days > 0) {
                            vm.setReminderDays(days)
                            showReminderDialog = false
                        } else {
                            daysError = true
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Diálogo de Cambio de Moneda Base con advertencia y tasa
    targetCurrencyForChange?.let { newCurrency ->
        ChangeCurrencyDialog(
            currentCurrency = settings.baseCurrency,
            newCurrency = newCurrency,
            isConverting = vm.isConverting,
            onDismiss = { targetCurrencyForChange = null },
            onConfirm = { rate ->
                vm.convertCurrency(newCurrency, rate) {
                    targetCurrencyForChange = null
                }
            }
        )
    }
}

@Composable
private fun ChangeCurrencyDialog(
    currentCurrency: String,
    newCurrency: String,
    isConverting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var rateText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val invalidRateMsg = stringResource(R.string.settings_currency_error_invalid_rate)
    val rate = rateText.replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }
    val previewCents = rate?.let { convertCurrencyCents(10_000L, it) }

    AlertDialog(
        onDismissRequest = { if (!isConverting) onDismiss() },
        icon = {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = {
            Text(stringResource(R.string.settings_currency_change_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.settings_currency_change_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )

                Text(
                    text = stringResource(R.string.settings_currency_rate_label, currentCurrency, newCurrency),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedTextField(
                    value = rateText,
                    onValueChange = {
                        rateText = sanitizeDecimalInput(it)
                        errorMessage = null
                    },
                    label = { Text(newCurrency) },
                    placeholder = { Text(stringResource(R.string.settings_currency_rate_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isConverting
                )

                previewCents?.let { convertedCents ->
                    Text(
                        text = stringResource(
                            R.string.settings_currency_preview,
                            String.format(Locale.US, "%s %.2f", currentCurrency, 100.0),
                            String.format(Locale.US, "%s %.2f", newCurrency, convertedCents / 100.0)
                        ),
                        style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isConverting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.settings_currency_converting))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isConverting,
                onClick = {
                    if (rate == null) {
                        errorMessage = invalidRateMsg
                    } else {
                        onConfirm(rate)
                    }
                }
            ) {
                Text(stringResource(R.string.settings_currency_confirm_btn), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isConverting,
                onClick = onDismiss
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
