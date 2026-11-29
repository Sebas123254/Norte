package com.sierracode.norte.feature.documents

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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.DocumentStatus
import com.sierracode.norte.data.local.entity.DocumentType
import com.sierracode.norte.data.local.entity.computedStatus
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.ui.components.DocumentCard
import com.sierracode.norte.ui.components.FilterPanelToggle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val repo: DocumentRepository
) : ViewModel() {
    val documents = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(d: Document) = viewModelScope.launch { repo.delete(d) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsListScreen(nav: NavController, vm: DocumentsViewModel = hiltViewModel()) {
    val docs by vm.documents.collectAsState()
    var searchText by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf<DocumentType?>(null) }
    var statusFilter by rememberSaveable { mutableStateOf<DocumentStatus?>(null) }
    var filtersExpanded by rememberSaveable { mutableStateOf(true) }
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.documents_list_title)) },
                actions = {
                    IconButton(onClick = { nav.navigate("scanner") }) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = stringResource(R.string.documents_scan_action))
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate("document_form") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_add)) }
            )
        }
    ) { p ->
        Column(Modifier.fillMaxSize().padding(p)) {
            FilterPanelToggle(
                expanded = filtersExpanded,
                activeFilterCount = activeFilterCount,
                onToggle = { filtersExpanded = !filtersExpanded }
            )

            if (filtersExpanded) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    placeholder = { Text("Buscar documentos") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchText.isNotEmpty()) {
                            IconButton(onClick = { searchText = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda")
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
                        label = { Text("Todos los tipos") }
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
                        label = { Text("Todos los estados") }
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

            if (filtered.isEmpty()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (docs.isEmpty()) stringResource(R.string.documents_empty)
                        else "No hay documentos que coincidan con los filtros",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { d ->
                        DocumentCard(doc = d, onClick = { nav.navigate("document/${d.id}") })
                    }
                }
            }
        }
    }
}

private fun DocumentType.filterLabel(): String = when (this) {
    DocumentType.LICENCIA -> "Licencia"
    DocumentType.PASAPORTE -> "Pasaporte"
    DocumentType.SEGURO_MEDICO -> "Seguro médico"
    DocumentType.COLEGIATURA -> "Colegiatura"
    DocumentType.TARJETA -> "Tarjeta"
    DocumentType.CONTRATO -> "Contrato"
    DocumentType.OTRO -> "Otro"
}

private fun DocumentStatus.filterLabel(): String = when (this) {
    DocumentStatus.VIGENTE -> "Vigentes"
    DocumentStatus.POR_VENCER -> "Por vencer"
    DocumentStatus.VENCIDO -> "Vencidos"
}