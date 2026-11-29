package com.sierracode.norte.workers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class PostponeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderSupport.ACTION_POSTPONE) return
        val ids = intent.getStringArrayListExtra(ReminderSupport.EXTRA_DOCUMENT_IDS) ?: return
        if (ids.isEmpty()) return

        val request = OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInitialDelay(1, TimeUnit.DAYS)
            .setInputData(workDataOf(SnoozeWorker.KEY_IDS to ids.toTypedArray()))
            .build()
        WorkManager.getInstance(context).enqueue(request)

        NotificationManagerCompat.from(context).cancel(ReminderSupport.NOTIFICATION_ID)
    }
}
