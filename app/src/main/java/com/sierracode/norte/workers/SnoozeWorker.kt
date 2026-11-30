package com.sierracode.norte.workers

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sierracode.norte.R
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.util.NotificationUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@HiltWorker
class SnoozeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val documentRepository: DocumentRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ids = inputData.getStringArray(KEY_IDS)?.toList().orEmpty()
        if (ids.isEmpty()) return Result.success()

        val notificationsEnabled =
            NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
        val permissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!notificationsEnabled || !permissionGranted) return Result.success()

        val today = LocalDate.now()
        val dueItems = ids.mapNotNull { id ->
            val doc = documentRepository.getById(id) ?: return@mapNotNull null
            val expiry = doc.expiryDateEpochDay ?: return@mapNotNull null
            val days = ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(expiry)).toInt()
            if (days < 0) return@mapNotNull null
            doc to days
        }
        if (dueItems.isEmpty()) return Result.success()

        val title: String
        val message: String
        if (dueItems.size == 1) {
            val (doc, days) = dueItems.first()
            title = ReminderSupport.title(applicationContext, days)
            message = ReminderSupport.body(applicationContext, doc.name, days)
        } else {
            title = applicationContext.getString(R.string.reminder_summary_title, dueItems.size)
            message = dueItems.joinToString("\n") { (doc, days) ->
                "• ${ReminderSupport.body(applicationContext, doc.name, days)}"
            }
        }

        val validIds = dueItems.map { (doc, _) -> doc.id }
        NotificationUtils.showNotification(
            applicationContext,
            ReminderSupport.CHANNEL_ID,
            ReminderSupport.NOTIFICATION_ID,
            title,
            message,
            android.R.drawable.ic_menu_my_calendar,
            ReminderSupport.viewPendingIntent(applicationContext, validIds),
            ReminderSupport.postponePendingIntent(applicationContext, validIds)
        )

        dueItems.forEach { (doc, days) ->
            documentRepository.updateLastNotifiedHito(doc.id, days)
        }

        return Result.success()
    }

    companion object {
        const val KEY_IDS = "documentIds"
    }
}
