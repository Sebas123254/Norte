package com.sierracode.norte.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sierracode.norte.R
import com.sierracode.norte.ui.theme.ExtendedTheme
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.compose.ui.res.stringResource

@Composable
fun DocumentStatusBadge(expiryDate: LocalDate?) {
    val daysRemaining = expiryDate?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) }
    val (label, backgroundColor, contentColor) = when {
        daysRemaining == null -> Triple(
            stringResource(R.string.document_status_no_expiry),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        daysRemaining < 0L -> Triple(
            stringResource(R.string.document_status_expired_singular),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        daysRemaining == 0L -> Triple(
            stringResource(R.string.document_status_due_today),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        daysRemaining <= 7L -> Triple(
            stringResource(R.string.dashboard_expires_in_days, daysRemaining),
            ExtendedTheme.warningContainer,
            ExtendedTheme.onWarningContainer
        )
        else -> Triple(
            stringResource(R.string.dashboard_expires_in_days, daysRemaining),
            ExtendedTheme.successContainer,
            ExtendedTheme.onSuccessContainer
        )
    }

    Box(
        modifier = Modifier
            .background(backgroundColor, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
    }
}
