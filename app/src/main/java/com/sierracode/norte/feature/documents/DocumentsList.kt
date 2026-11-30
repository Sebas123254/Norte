package com.sierracode.norte.feature.documents

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.DocumentStatus
import com.sierracode.norte.data.local.entity.DocumentType
import com.sierracode.norte.data.local.entity.computedStatus
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.ui.components.ConfirmDeleteDialog
import com.sierracode.norte.ui.components.DocumentCard
import com.sierracode.norte.ui.components.SelectionTopBar
import com.sierracode.norte.ui.components.rememberSelectionState
import com.sierracode.norte.ui.UiState
import com.sierracode.norte.ui.asUiState
import com.sierracode.norte.ui.components.FilterPanelToggle
import com.sierracode.norte.ui.components.UiStateErrorContent
import com.sierracode.norte.ui.components.UiStateLoadingCards
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val repo: DocumentRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val refreshVersion = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    val documents = refreshVersion.flatMapLatest {
        repo.observeAll().asUiState(
            errorMessage = context.getString(R.string.documents_load_error),
            isEmpty = { it.isEmpty() },
            emitLoading = { !_isRefreshing.value }
        ).onEach { state ->
            if (state !is UiState.Loading) _isRefreshing.value = false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun refresh() {
        _isRefreshing.value = true
        refreshVersion.update { it + 1 }
    }

    fun retry() {
        _isRefreshing.value = false
        refreshVersion.update { it + 1 }
    }

    fun delete(d: Document) = viewModelScope.launch { repo.delete(d) }

    fun deleteMany(docs: List<Document>) = viewModelScope.launch {
        docs.forEach { repo.delete(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsListScreen(nav: NavController, vm: DocumentsViewModel = hiltViewModel()) {
    val documentsState by vm.documents.collectAsStateWithLifecycle()
    val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val docs = (documentsState as? UiState.Loaded<List<Document>>)?.data.orEmpty()
    var searchText by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf<DocumentType?>(null) }
    var statusFilter by rememberSaveable { mutableStateOf<DocumentStatus?>(null) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSelectionState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    val activeFilterCount = listOf(
        searchText.isNotBlank(),
        typeFilter != null,
        statusFilter != null
    ).count { it }

    val filtered = docs.filter { d ->
        d.name.contains(searchText, ignoreCase = true) &&
                (typeFilter == null || d.documentType == typeFilter) &&
                (statusFilter == null || d.computedStatus() == statusFilter)
    }

    BackHandler(enabled = selection.isActive) { selection.clear() }
    LaunchedEffect(filtered) {
        selection.retainOnly(filtered.map { it.id }.toSet())
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (selection.isActive) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { selection.selectAll(filtered.map { it.id }) },
                    onEdit = if (selection.count == 1) ({
                        nav.navigate("document_form/${selection.selected.first()}")
                        selection.clear()
                    }) else null,
                    onDelete = { showDeleteDialog = true }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.documents_list_title)) },
                    actions = {
                        IconButton(onClick = { nav.navigate("scanner") }) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = stringResource(R.string.documents_scan_action))
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("document_form") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_add)) }
                )
            }
        }
    ) { p ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize().padding(p)
        ) {
        Column(Modifier.fillMaxSize()) {
            FilterPanelToggle(
                expanded = filtersExpanded,
                activeFilterCount = activeFilterCount,
                onToggle = { filtersExpanded = !filtersExpanded }
            )

            if (filtersExpanded) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    placeholder = { Text(stringResource(R.string.documents_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    trailingIcon = {
                        if (searchText.isNotEmpty()) {
                            IconButton(onClick = { searchText = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.documents_search_clear))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = typeFilter == null,
                        onClick = { typeFilter = null },
                        label = { Text(stringResource(R.string.documents_filter_all_types)) }
                    )
                    DocumentType.entries.forEach { type ->
                        FilterChip(
                            selected = typeFilter == type,
                            onClick = { typeFilter = if (typeFilter == type) null else type },
                            label = { Text(type.filterLabel()) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text(stringResource(R.string.documents_filter_all_statuses)) }
                    )
                    DocumentStatus.entries.forEach { status ->
                        FilterChip(
                            selected = statusFilter == status,
                            onClick = { statusFilter = if (statusFilter == status) null else status },
                            label = { Text(status.filterLabel()) }
                        )
                    }
                }
            }

            Crossfade(targetState = documentsState, animationSpec = tween(120), label = "documents-state") { state ->
            when (state) {
                UiState.Loading -> UiStateLoadingCards()
                is UiState.Error -> UiStateErrorContent(state.message, vm::retry)
                UiState.Empty -> Column(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.documents_empty), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { nav.navigate("document_form") }) {
                        Text(stringResource(R.string.dashboard_create_document))
                    }
                }
                is UiState.Loaded<*> -> if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.documents_filter_no_matches), style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = {
                            searchText = ""
                            typeFilter = null
                            statusFilter = null
                        }) { Text(stringResource(R.string.documents_filter_clear)) }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { d ->
                            DocumentCard(
                                doc = d,
                                onClick = {
                                    if (selection.isActive) selection.toggle(d.id)
                                    else nav.navigate("document/${d.id}")
                                },
                                selected = selection.isSelected(d.id),
                                onLongClick = {
                                    if (!selection.isSelected(d.id)) selection.toggle(d.id)
                                }
                            )
                        }
                    }
                    }
                }
                }
            }
        }
    }

    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            count = selection.count,
            onConfirm = {
                vm.deleteMany(filtered.filter { selection.isSelected(it.id) })
                selection.clear()
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun DocumentType.filterLabel(): String = stringResource(when (this) {
    DocumentType.LICENCIA -> R.string.document_type_license
    DocumentType.PASAPORTE -> R.string.document_type_passport
    DocumentType.SEGURO_MEDICO -> R.string.document_type_health_insurance
    DocumentType.COLEGIATURA -> R.string.document_type_tuition
    DocumentType.TARJETA -> R.string.document_type_card
    DocumentType.CONTRATO -> R.string.document_type_contract
    DocumentType.OTRO -> R.string.document_type_other
})

@Composable
private fun DocumentStatus.filterLabel(): String = stringResource(when (this) {
    DocumentStatus.VIGENTE -> R.string.document_status_current
    DocumentStatus.POR_VENCER -> R.string.document_status_expiring
    DocumentStatus.VENCIDO -> R.string.document_status_expired
})