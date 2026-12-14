package com.sierracode.norte.feature.incomes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Income
import com.sierracode.norte.data.local.entity.IncomeCategory

fun IncomeCategory.icon(): ImageVector = when (this) {
    IncomeCategory.SUELDO    -> Icons.Filled.Work
    IncomeCategory.FREELANCE -> Icons.Filled.LaptopMac
    IncomeCategory.VENTAS    -> Icons.Filled.Storefront
    IncomeCategory.REGALO    -> Icons.Filled.CardGiftcard
    IncomeCategory.REEMBOLSO -> Icons.Filled.Replay
    IncomeCategory.INTERESES -> Icons.Filled.Savings
    IncomeCategory.OTROS     -> Icons.Filled.Category
}

@Composable
fun IncomeCategory.label(): String = when (this) {
    IncomeCategory.SUELDO    -> stringResource(R.string.incomes_category_sueldo)
    IncomeCategory.FREELANCE -> stringResource(R.string.incomes_category_freelance)
    IncomeCategory.VENTAS    -> stringResource(R.string.incomes_category_ventas)
    IncomeCategory.REGALO    -> stringResource(R.string.incomes_category_regalo)
    IncomeCategory.REEMBOLSO -> stringResource(R.string.incomes_category_reembolso)
    IncomeCategory.INTERESES -> stringResource(R.string.incomes_category_intereses)
    IncomeCategory.OTROS     -> stringResource(R.string.incomes_category_otros)
}

@Composable
fun Income.categoryLabel(): String =
    if (category == IncomeCategory.OTROS && !customCategoryName.isNullOrBlank()) {
        customCategoryName.trim()
    } else {
        category.label()
    }

@Composable
fun IncomeCategory.color(): Color = when (this) {
    IncomeCategory.SUELDO    -> Color(0xFF2ECC71)
    IncomeCategory.FREELANCE -> Color(0xFF3498DB)
    IncomeCategory.VENTAS    -> Color(0xFF9B59B6)
    IncomeCategory.REGALO    -> Color(0xFFE91E63)
    IncomeCategory.REEMBOLSO -> Color(0xFF1ABC9C)
    IncomeCategory.INTERESES -> Color(0xFFF39C12)
    IncomeCategory.OTROS     -> Color(0xFF607D8B)
}
