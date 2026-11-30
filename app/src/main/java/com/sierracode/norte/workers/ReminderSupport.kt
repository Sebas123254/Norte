package com.sierracode.norte.workers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.sierracode.norte.MainActivity
import com.sierracode.norte.R

object ReminderSupport {
    const val CHANNEL_ID = "com.sierracode.norte.documents_channel"
    const val NOTIFICATION_ID = 1001
    const val EXTRA_DOCUMENT_IDS = "documentIds"
    const val ACTION_POSTPONE = "com.sierracode.norte.action.POSTPONE_REMINDER"

    fun title(context: Context, daysUntilExpiry: Int): String = when {
        daysUntilExpiry == 0 -> context.getString(R.string.reminder_title_today)
        daysUntilExpiry == 1 -> context.getString(R.string.reminder_title_tomorrow)
        daysUntilExpiry in 2..7 -> context.getString(R.string.reminder_title_soon)
        else -> context.getString(R.string.reminder_title_default)
    }

    fun body(context: Context, name: String, days: Int): String = when {
        days == 0 -> context.getString(R.string.reminder_body_today, name)
        days == 1 -> context.getString(R.string.reminder_body_tomorrow, name)
        else -> context.getString(R.string.reminder_body_days, name, days)
    }

    fun viewPendingIntent(context: Context, documentIds: List<String>): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putStringArrayListExtra(EXTRA_DOCUMENT_IDS, ArrayList(documentIds))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun postponePendingIntent(context: Context, documentIds: List<String>): PendingIntent {
        val intent = Intent(context, PostponeReceiver::class.java).apply {
            action = ACTION_POSTPONE
            putStringArrayListExtra(EXTRA_DOCUMENT_IDS, ArrayList(documentIds))
        }
        return PendingIntent.getBroadcast(
            context, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
