package com.sierracode.norte.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.sierracode.norte.R

enum class FinanceSection { GASTOS, INGRESOS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceSectionSwitcher(
    selected: FinanceSection,
    onSelect: (FinanceSection) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        FinanceSection.entries.forEachIndexed { index, section ->
            SegmentedButton(
                selected = selected == section,
                onClick = { if (selected != section) onSelect(section) },
                shape = SegmentedButtonDefaults.itemShape(index, FinanceSection.entries.size),
                label = {
                    Text(
                        stringResource(
                            when (section) {
                                FinanceSection.GASTOS -> R.string.nav_expenses
                                FinanceSection.INGRESOS -> R.string.nav_incomes
                            }
                        )
                    )
                }
            )
        }
    }
}
