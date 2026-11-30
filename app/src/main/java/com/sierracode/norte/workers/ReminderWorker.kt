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
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.util.NotificationUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val documentRepository: DocumentRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val today = LocalDate.now()

        // ✅ Fix: usa observeAll().first() en vez de getAllDocuments() que no existe
        val documents = documentRepository.observeAll().first()
        if (documents.isEmpty()) return Result.success()

        // Verificar notificaciones habilitadas a nivel de sistema
        val notificationsEnabled =
            NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
        val permissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!notificationsEnabled || !permissionGranted) return Result.success()

        data class DueItem(
            val doc: Document,
            val title: String,
            val body: String,
            val daysUntilExpiry: Int   // ✅ Fix: incluir el hito en el item
        )

        val dueItems = mutableListOf<DueItem>()

        for (doc in documents) {
            val expiryDateEpochDay = doc.expiryDateEpochDay ?: continue
            val expiryDate = LocalDate.ofEpochDay(expiryDateEpochDay)

            // ✅ Fix: .toInt() para evitar Long == Int
            val daysUntilExpiry = ChronoUnit.DAYS.between(today, expiryDate).toInt()

            // ✅ Fix de lógica: solo notificar en hitos concretos (no todos los días)
            if (!isMilestone(daysUntilExpiry, doc.reminderLeadDays)) continue

            // No repetir el mismo hito ya notificado
            if (doc.lastNotifiedHito == daysUntilExpiry) continue

            val title = ReminderSupport.title(applicationContext, daysUntilExpiry)
            val body = ReminderSupport.body(applicationContext, doc.name, daysUntilExpiry)

            dueItems.add(DueItem(doc, title, body, daysUntilExpiry))
        }

        if (dueItems.isEmpty()) return Result.success()

        val ids = dueItems.map { it.doc.id }

        if (dueItems.size == 1) {
            val item = dueItems.first()
            NotificationUtils.showNotification(
                applicationContext,
                ReminderSupport.CHANNEL_ID,
                ReminderSupport.NOTIFICATION_ID,
                item.title,
                item.body,
                android.R.drawable.ic_menu_my_calendar,
                ReminderSupport.viewPendingIntent(applicationContext, ids),
                ReminderSupport.postponePendingIntent(applicationContext, ids)
            )
        } else {
            val summaryTitle = applicationContext.getString(R.string.reminder_summary_title, dueItems.size)
            val summaryBody = dueItems.joinToString("\n") { "• ${it.body}" }
            NotificationUtils.showNotification(
                applicationContext,
                ReminderSupport.CHANNEL_ID,
                ReminderSupport.NOTIFICATION_ID,
                summaryTitle,
                summaryBody,
                android.R.drawable.ic_menu_my_calendar,
                ReminderSupport.viewPendingIntent(applicationContext, ids),
                ReminderSupport.postponePendingIntent(applicationContext, ids)
            )
        }

        // ✅ Fix: actualizar lastNotifiedHito de CADA doc con su propio hito
        dueItems.forEach {
            documentRepository.updateLastNotifiedHito(it.doc.id, it.daysUntilExpiry)
        }

        return Result.success()
    }

    /**
     * Determina si `daysUntilExpiry` corresponde a un hito de notificación.
     *
     * Hitos fijos: 60, 30, 14, 7, 3, 1, 0 días antes del vencimiento.
     * Solo se notifica si el hito cae dentro de la ventana de `reminderLeadDays`
     * del documento. Así evitamos mandar una notificación cada día entre
     * `reminderLeadDays` y 0.
     *
     * Si prefieres el comportamiento "notificar cualquier día dentro del rango"
     * (el que tenías originalmente), reemplaza el cuerpo por:
     *     return daysUntilExpiry in 0..reminderLeadDays
     */
    private fun isMilestone(daysUntilExpiry: Int, reminderLeadDays: Int): Boolean {
        if (daysUntilExpiry < 0) return false            // ya vencido, sin aviso
        if (daysUntilExpiry > reminderLeadDays) return false
        return daysUntilExpiry in MILESTONES
    }

    companion object {
        private val MILESTONES = setOf(0, 1, 3, 7, 14, 30, 60)
    }
}