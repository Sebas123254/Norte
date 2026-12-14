package com.sierracode.norte.workers

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sierracode.norte.MainActivity
import com.sierracode.norte.Norte
import com.sierracode.norte.R
import com.sierracode.norte.data.local.repository.IncomeRepository
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.util.lastDueDate
import com.sierracode.norte.util.money
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.LocalDate

@HiltWorker
class SalaryReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val salaryRepository: SalaryRepository,
    private val incomeRepository: IncomeRepository,
    private val settingsStore: SettingsStore
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val notificationsEnabled =
            NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
        val permissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!notificationsEnabled || !permissionGranted) return Result.success()

        val activeSalaries = salaryRepository.observeActive().first()
        if (activeSalaries.isEmpty()) return Result.success()

        val today = LocalDate.now()
        val baseCurrency = settingsStore.settings.first().baseCurrency
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        for (salary in activeSalaries) {
            if (salary.payDay == null) continue
            val dueDate = lastDueDate(salary, today) ?: continue
            val dueEpochDay = dueDate.toEpochDay()
            if (salary.lastRemindedDueEpochDay == dueEpochDay) continue

            val minEpochDay = dueDate.minusDays(3).toEpochDay()
            val recentIncomes = incomeRepository
                .observeBySalaryInRange(salary.id, minEpochDay, Long.MAX_VALUE)
                .first()
            if (recentIncomes.isNotEmpty()) continue

            val title = applicationContext.getString(R.string.salary_reminder_title, salary.name)
            val body = applicationContext.getString(
                R.string.salary_reminder_body,
                money(salary.amountCents, baseCurrency)
            )
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                putExtra(EXTRA_SALARY_ID, salary.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val requestCode = salary.id.hashCode()
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(applicationContext, Norte.SALARY_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_norte)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setWhen(System.currentTimeMillis())
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val notificationId = NOTIFICATION_ID_BASE + (requestCode and 0x7FFF)
            manager.notify(notificationId, notification)

            salaryRepository.upsert(salary.copy(lastRemindedDueEpochDay = dueEpochDay))
        }

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "salary_reminders_periodic"
        const val EXTRA_SALARY_ID = "salaryId"
        private const val NOTIFICATION_ID_BASE = 2000
    }
}
