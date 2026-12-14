package com.sierracode.norte

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sierracode.norte.data.local.entity.Salary
import com.sierracode.norte.data.local.repository.SalaryRepository
import com.sierracode.norte.data.settings.SettingsStore
import com.sierracode.norte.workers.ReminderScheduler
import com.sierracode.norte.workers.SalaryReminderWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class Norte : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settingsStore: SettingsStore
    @Inject lateinit var salaryRepository: SalaryRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        ReminderScheduler.scheduleDailyReminders(this)
        scheduleSalaryReminders()
        migrateSalariesFromDataStore()
    }

    private fun scheduleSalaryReminders() {
        val request = PeriodicWorkRequestBuilder<SalaryReminderWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            SalaryReminderWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun migrateSalariesFromDataStore() {
        appScope.launch {
            runCatching {
                if (settingsStore.isSalariesMigrated()) return@launch
                val sources = settingsStore.legacySalarySources()
                if (sources.isNotEmpty()) {
                    val salaries = sources.map { source ->
                        Salary(
                            id = source.id,
                            name = source.name,
                            amountCents = source.amountCents,
                            frequency = source.frequency,
                            payDay = null
                        )
                    }
                    salaryRepository.upsertAll(salaries)
                }
                settingsStore.markSalariesMigrated()
                settingsStore.clearLegacySalarySources()
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val documentsChannel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name_documentos),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_description_documentos)
            }
            val salaryChannel = NotificationChannel(
                SALARY_CHANNEL_ID,
                getString(R.string.channel_name_salaries),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_description_salaries)
            }
            manager?.createNotificationChannel(documentsChannel)
            manager?.createNotificationChannel(salaryChannel)
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    companion object {
        const val CHANNEL_ID = "com.sierracode.norte.documents_channel"
        const val SALARY_CHANNEL_ID = "salary_channel"
    }
}
