package com.sierracode.norte.feature.documents

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.util.formatDate
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.DocumentType
import com.sierracode.norte.data.local.entity.allAttachments
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.data.settings.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable

private const val MAX_DOCUMENT_ATTACHMENTS = 6

@HiltViewModel
class DocumentFormViewModel @Inject constructor(
    private val repo: DocumentRepository,
    private val settingsStore: SettingsStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    suspend fun load(id: String): Document? = repo.getById(id)

    fun save(
        id: String?,
        name: String, category: String, owner: String, type: DocumentType,
        issue: LocalDate?, expiry: LocalDate?, notes: String, attachmentUris: List<String>,
        onDone: () -> Unit
    ) = viewModelScope.launch {
        val existing = id?.let { repo.getById(it) }
        if (id != null && existing == null) return@launch

        val lead = existing?.reminderLeadDays ?: settingsStore.settings.first().defaultReminderDays
        val savedAttachmentUris = attachmentUris.map { originalUri ->
            if (originalUri.startsWith("file:")) {
                originalUri
            } else {
                try {
                    withContext(Dispatchers.IO) {
                        val uri = Uri.parse(originalUri)
                        val mime = context.contentResolver.getType(uri)
                        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
                        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
                        val dest = File(dir, "doc_${UUID.randomUUID()}.$ext")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { input.copyTo(it) }
                        } ?: throw IOException("No se pudo abrir el archivo adjunto")
                        Uri.fromFile(dest).toString()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    originalUri
                }
            }
        }
        val expiryDateEpochDay = expiry?.toEpochDay()
        val document = if (existing != null) {
            existing.copy(
                ownerName = owner.ifBlank { "Yo" },
                category = category.ifBlank { "Otros" },
                name = name.trim(),
                documentType = type,
                issueDateEpochDay = issue?.toEpochDay(),
                expiryDateEpochDay = expiryDateEpochDay,
                fileUri = savedAttachmentUris.firstOrNull(),
                attachmentUris = savedAttachmentUris,
                notes = notes.ifBlank { null },
                lastNotifiedHito = if (expiryDateEpochDay != existing.expiryDateEpochDay) null
                else existing.lastNotifiedHito
            )
        } else {
            Document(
                ownerName = owner.ifBlank { "Yo" },
                category = category.ifBlank { "Otros" },
                name = name.trim(),
                documentType = type,
                issueDateEpochDay = issue?.toEpochDay(),
                expiryDateEpochDay = expiryDateEpochDay,
                reminderLeadDays = lead,
                fileUri = savedAttachmentUris.firstOrNull(),
                attachmentUris = savedAttachmentUris,
                notes = notes.ifBlank { null }
            )
        }
        repo.upsert(document)
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentFormScreen(
    nav: NavController,
    documentId: String? = null,
    vm: DocumentFormViewModel = hiltViewModel()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = rememberAppHaptics()

    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var owner by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var typeName by rememberSaveable { mutableStateOf(DocumentType.OTRO.name) }
    val type = DocumentType.valueOf(typeName)
    var issueEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var expiryEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var attachmentUris by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var attachmentLimitExceeded by rememberSaveable { mutableStateOf(false) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var typeMenu by rememberSaveable { mutableStateOf(false) }
    var nameSubmitted by rememberSaveable { mutableStateOf(false) }
    var isSaving by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(documentId) {
        if (documentId != null && !loaded) {
            vm.load(documentId)?.let { document ->
                name = document.name
                category = document.category
                owner = document.ownerName
                notes = document.notes.orEmpty()
                typeName = document.documentType.name
                issueEpoch = document.issueDateEpochDay
                expiryEpoch = document.expiryDateEpochDay
                attachmentUris = ArrayList(document.allAttachments())
            }
            loaded = true
        }
    }

    val attachmentNames = remember(attachmentUris) {
        attachmentUris.map { value ->
            val uri = Uri.parse(value)
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: value
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val newUris = uris.map(Uri::toString).distinct().filterNot(attachmentUris::contains)
        val remainingSlots = (MAX_DOCUMENT_ATTACHMENTS - attachmentUris.size).coerceAtLeast(0)
        val acceptedUris = newUris.take(remainingSlots)
        acceptedUris.forEach { uriString ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        attachmentLimitExceeded = newUris.size > remainingSlots
        attachmentUris = ArrayList(attachmentUris + acceptedUris)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (documentId != null) stringResource(R.string.document_form_edit_title)
                        else stringResource(R.string.document_form_new_title)
                    )
                },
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
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.document_form_intro_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    stringResource(R.string.document_form_intro_description),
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.document_form_data_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.semantics { heading() }
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.document_form_name_label)) },
                        placeholder = { Text(stringResource(R.string.document_form_name_hint)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        isError = nameSubmitted && name.isBlank(),
                        supportingText = if (nameSubmitted && name.isBlank()) {
                            { Text(stringResource(R.string.document_form_name_required)) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(R.string.document_form_category_label)) },
                        placeholder = { Text(stringResource(R.string.document_form_category_hint)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = owner,
                        onValueChange = { owner = it },
                        label = { Text(stringResource(R.string.document_form_owner_label)) },
                        placeholder = { Text(stringResource(R.string.document_form_owner_hint)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Box {
                        OutlinedButton(
                            onClick = { typeMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.document_form_type_label), style = MaterialTheme.typography.labelSmall)
                                    Text(type.formLabel(), style = MaterialTheme.typography.bodyLarge)
                                }
                                Icon(Icons.Filled.ExpandMore, contentDescription = null)
                            }
                        }
                        DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                            DocumentType.entries.forEach { documentType ->
                                DropdownMenuItem(
                                    text = { Text(documentType.formLabel()) },
                                    onClick = { typeName = documentType.name; typeMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.document_form_dates_section),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                DateField(stringResource(R.string.document_form_issue_date), issueEpoch?.let { LocalDate.ofEpochDay(it) }) { issueEpoch = it?.toEpochDay() }
                DateField(stringResource(R.string.document_form_expiry_date), expiryEpoch?.let { LocalDate.ofEpochDay(it) }) { expiryEpoch = it?.toEpochDay() }
            }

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
                    Text(
                        stringResource(R.string.document_form_attachment_section),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("image/*", "application/pdf")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (attachmentUris.isEmpty()) stringResource(R.string.document_form_attach_file)
                            else "${stringResource(R.string.document_form_attach_file)} (${attachmentUris.size}/$MAX_DOCUMENT_ATTACHMENTS)"
                        )
                    }
                    if (attachmentLimitExceeded) {
                        Text(
                            stringResource(R.string.document_form_attachment_limit),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if ((type == DocumentType.LICENCIA || type == DocumentType.TARJETA || type == DocumentType.PASAPORTE) && attachmentUris.size < 2) {
                        Text(
                            stringResource(R.string.document_form_front_back_help),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    attachmentUris.forEachIndexed { index, uri ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                attachmentNames.getOrNull(index) ?: uri,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                attachmentUris = ArrayList(attachmentUris.filterIndexed { itemIndex, _ -> itemIndex != index })
                                attachmentLimitExceeded = false
                            }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.document_form_remove_attachment)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.document_form_notes_label)) },
                        placeholder = { Text(stringResource(R.string.document_form_notes_hint)) },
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

            Button(
                onClick = {
                    if (isSaving) return@Button
                    nameSubmitted = true
                    if (name.isBlank()) {
                        haptics.perform(AppHapticEvent.Reject)
                        return@Button
                    }
                    if (expiryEpoch?.let { LocalDate.ofEpochDay(it) } != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                       ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                       notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    isSaving = true
                    vm.save(documentId, name, category, owner, type, issueEpoch?.let { LocalDate.ofEpochDay(it) }, expiryEpoch?.let { LocalDate.ofEpochDay(it) }, notes, attachmentUris) {
                        isSaving = false
                        haptics.perform(AppHapticEvent.Confirm)
                        nav.popBackStack()
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (documentId != null) stringResource(R.string.action_save_changes)
                    else stringResource(R.string.document_form_save)
                )
            }
        }
    }
}

@Composable
internal fun DocumentType.formLabel(): String = stringResource(when (this) {
    DocumentType.LICENCIA -> R.string.document_type_license
    DocumentType.PASAPORTE -> R.string.document_type_passport
    DocumentType.SEGURO_MEDICO -> R.string.document_type_health_insurance
    DocumentType.COLEGIATURA -> R.string.document_type_tuition
    DocumentType.TARJETA -> R.string.document_type_card
    DocumentType.CONTRATO -> R.string.document_type_contract
    DocumentType.OTRO -> R.string.document_type_other
})

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(
                    value?.let(::formatDate)
                        ?: stringResource(R.string.document_form_select_date),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            Icon(Icons.Filled.ExpandMore, contentDescription = null)
        }
    }
    if (show) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (value != null) {
                        TextButton(onClick = {
                            onChange(null)
                            show = false
                        }) {
                            Text(stringResource(R.string.document_form_remove_date))
                        }
                    }
                    TextButton(onClick = {
                        onChange(state.selectedDateMillis?.let {
                            java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        })
                        show = false
                    }) { Text(stringResource(R.string.document_form_accept)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { show = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) { DatePicker(state = state) }
    }
}
