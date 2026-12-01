package com.sierracode.norte.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sierracode.norte.R
import com.sierracode.norte.ui.AppHapticEvent
import com.sierracode.norte.ui.rememberAppHaptics
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.util.formatDate
import java.time.LocalDate

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun DocumentCard(
    doc: Document,
    onClick: () -> Unit,
    selected: Boolean = false,
    onLongClick: () -> Unit = {}
) {
    val haptics = rememberAppHaptics()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.perform(AppHapticEvent.LongPress)
                    onLongClick()
                }
            )
            .semantics { this.selected = selected },
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    doc.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                stringResource(R.string.documents_card_category_owner, doc.category, doc.ownerName),
                style = MaterialTheme.typography.bodySmall
            )
            DocumentStatusBadge(doc.expiryDateEpochDay?.let { LocalDate.ofEpochDay(it) })
            doc.expiryDateEpochDay?.let { expiryDate ->
                Text(
                    stringResource(R.string.documents_card_expires, formatDate(LocalDate.ofEpochDay(expiryDate))),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}