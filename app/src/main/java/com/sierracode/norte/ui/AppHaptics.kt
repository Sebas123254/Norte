package com.sierracode.norte.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import android.view.View

enum class AppHapticEvent { Confirm, Reject, LongPress }

@Composable
fun rememberAppHaptics(): AppHaptics {
    val hapticFeedback = LocalHapticFeedback.current
    val view = LocalView.current
    return remember(hapticFeedback, view) { AppHaptics(hapticFeedback, view) }
}

class AppHaptics internal constructor(
    private val hapticFeedback: HapticFeedback,
    private val view: View
) {
    fun perform(event: AppHapticEvent) {
        if (event == AppHapticEvent.LongPress) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }

        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (event == AppHapticEvent.Confirm) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(constant)
    }
}
