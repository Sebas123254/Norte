package com.sierracode.norte.feature.documents

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.allAttachments
import com.sierracode.norte.ui.components.DocumentStatusBadge
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import com.sierracode.norte.util.formatDate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    private val repo: DocumentRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _document = MutableStateFlow<UiState<Document>>(UiState.Loading)
    val document: StateFlow<UiState<Document>> = _document.asStateFlow()
    private var currentId: String? = null

    fun load(id: String) {
        currentId = id
        viewModelScope.launch {
            _document.value = UiState.Loading
            try {
                _document.value = repo.getById(id)?.let { document -> UiState.Loaded(document) } ?: UiState.Empty
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _document.value = UiState.Error(context.getString(R.string.document_load_error))
            }
        }
    }

    fun retry() { currentId?.let(::load) }

    fun delete(doc: Document, onDone: () -> Unit) = viewModelScope.launch {
        repo.delete(doc)
        withContext(Dispatchers.IO) {
            doc.allAttachments().asSequence()
                .filter { it.startsWith("file:") }
                .distinct()
                .forEach { uri ->
                    runCatching {
                        File(Uri.parse(uri).path ?: "").takeIf { it.exists() }?.delete()
                    }
                }
        }
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    nav: NavController,
    documentId: String,
    vm: DocumentDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(documentId) { vm.load(documentId) }
    val documentState by vm.document.collectAsState()
    val currentDoc = (documentState as? UiState.Loaded)?.data
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentDoc?.name ?: stringResource(R.string.documents_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (currentDoc != null) {
                        IconButton(onClick = { nav.navigate("document_form/${currentDoc.id}") }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val state = documentState) {
                UiState.Loading -> UiStateLoadingCards(count = 1)
                is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                UiState.Empty -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.document_detail_not_found), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { nav.popBackStack() }) { Text(stringResource(R.string.action_back)) }
                }
                is UiState.Loaded -> {
                    val document = state.data
                    document.allAttachments().takeIf { it.isNotEmpty() }?.let {
                        AttachmentCard(it)
                    }

                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(document.name, style = MaterialTheme.typography.titleLarge)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    stringResource(R.string.documents_detail_status_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DocumentStatusBadge(document.expiryDateEpochDay?.let(LocalDate::ofEpochDay))
                            }
                            DocumentDetailRow(
                                stringResource(R.string.documents_detail_type_label),
                                document.documentType.formLabel()
                            )
                            DocumentDetailRow(
                                stringResource(R.string.documents_detail_owner_label),
                                document.ownerName
                            )
                            DocumentDetailRow(
                                stringResource(R.string.documents_detail_category_label),
                                document.category
                            )
                            document.issueDateEpochDay?.let {
                                DocumentDetailRow(
                                    stringResource(R.string.documents_detail_issue_date_label),
                                    formatDate(LocalDate.ofEpochDay(it))
                                )
                            }
                            document.expiryDateEpochDay?.let {
                                DocumentDetailRow(
                                    stringResource(R.string.documents_detail_expiry_date_label),
                                    formatDate(LocalDate.ofEpochDay(it))
                                )
                            }
                            document.notes?.let {
                                DocumentDetailRow(stringResource(R.string.documents_detail_notes_label), it)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && currentDoc != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.action_delete)) },
            text = { Text(stringResource(R.string.document_detail_delete_confirmation, currentDoc.name)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(currentDoc) {
                        showDeleteDialog = false
                        nav.popBackStack()
                    }
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DocumentDetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AttachmentCard(uris: List<String>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.document_detail_attachment), style = MaterialTheme.typography.titleMedium)
            uris.forEachIndexed { index, uri ->
                AttachmentItem(uri, index + 1, uris.size)
            }
        }
    }
}

@Composable
private fun AttachmentItem(uri: String, index: Int, total: Int) {
    val context = LocalContext.current
    val isPdf = remember(uri) {
        uri.endsWith(".pdf", ignoreCase = true) ||
                runCatching { context.contentResolver.getType(Uri.parse(uri)) }.getOrNull() == "application/pdf"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.document_detail_attachment_count, index, total),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isPdf) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Description, contentDescription = "PDF")
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.document_detail_pdf_file), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = {
                try {
                    val contentUri = if (uri.startsWith("file:")) {
                        val file = File(Uri.parse(uri).path ?: "")
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } else {
                        Uri.parse(uri)
                    }
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, "application/pdf")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, context.getString(R.string.document_detail_pdf_app_missing), Toast.LENGTH_SHORT).show()
                } catch (_: SecurityException) {
                    Toast.makeText(context, context.getString(R.string.document_detail_pdf_app_missing), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.document_detail_open_pdf))
            }
        } else {
            AsyncImage(
                model = uri,
                contentDescription = stringResource(R.string.document_detail_scanned_image),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }
    }
}

