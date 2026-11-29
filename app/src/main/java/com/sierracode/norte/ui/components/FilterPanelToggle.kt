package com.sierracode.norte.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun FilterPanelToggle(
    expanded: Boolean,
    activeFilterCount: Int,
    onToggle: () -> Unit
) {
    val activeFilterLabel = if (activeFilterCount == 1) {
        "1 filtro activo"
    } else {
        "$activeFilterCount filtros activos"
    }

    TextButton(
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Filled.FilterList, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(if (expanded) "Ocultar filtros" else "Mostrar filtros")
        if (activeFilterCount > 0) {
            Spacer(Modifier.width(8.dp))
            Text("· $activeFilterLabel")
        }
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null
        )
    }
}
