package com.sierracode.norte.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sierracode.norte.R

enum class TransactionSection { EXPENSES, INCOMES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionSectionSwitcher(
    selected: TransactionSection,
    onSelect: (TransactionSection) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        TransactionSection.entries.forEachIndexed { index, section ->
            SegmentedButton(
                selected = selected == section,
                onClick = { if (selected != section) onSelect(section) },
                shape = SegmentedButtonDefaults.itemShape(index, TransactionSection.entries.size),
                label = {
                    Text(
                        stringResource(
                            when (section) {
                                TransactionSection.EXPENSES -> R.string.nav_expenses
                                TransactionSection.INCOMES -> R.string.nav_incomes
                            }
                        )
                    )
                }
            )
        }
    }
}