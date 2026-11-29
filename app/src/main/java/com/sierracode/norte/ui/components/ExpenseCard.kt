package com.sierracode.norte.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.feature.expenses.label
import com.sierracode.norte.util.money
import com.sierracode.norte.util.withTabularFigures

@Composable
fun ExpenseCard(expense: Expense, currency: String = "MXN") {
    Card {
        Row(
            Modifier
                .padding(12.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
            ) {
                Text(expense.merchant ?: expense.displayCategory)
                Text(expense.category.label())
            }
            Text(
                money(expense.amountCents, currency),
                style = MaterialTheme.typography.bodyLarge.withTabularFigures()
            )
        }
    }
}