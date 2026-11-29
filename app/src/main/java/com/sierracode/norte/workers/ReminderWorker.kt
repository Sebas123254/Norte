package com.sierracode.norte.workers

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sierracode.norte.MainActivity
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

            val title = when {
                daysUntilExpiry == 0 -> "⚠️ VENCIMIENTO HOY"
                daysUntilExpiry == 1 -> "📅 Documento vence mañana"
                daysUntilExpiry in 2..7 -> "📋 Documento por vencer pronto"
                else -> "🔔 Recordatorio de documento"
            }
            val body = when {
                daysUntilExpiry == 0 -> "${doc.name} vence HOY"
                daysUntilExpiry == 1 -> "${doc.name} vence mañana"
                else -> "${doc.name} vence en $daysUntilExpiry días"
            }

            dueItems.add(DueItem(doc, title, body, daysUntilExpiry))
        }

        if (dueItems.isEmpty()) return Result.success()

        // ✅ Fix: ArrayList<String> para que putExtra acepte la lista
        val intentView = Intent(applicationContext, MainActivity::class.java).apply {
            putStringArrayListExtra("documentIds", ArrayList(dueItems.map { it.doc.id }))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val intentPostpone = Intent(applicationContext, MainActivity::class.java).apply {
            action = "postpone"
            putExtra("postponeDays", 1)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val pendingIntentView = PendingIntent.getActivity(
            applicationContext,
            0,
            intentView,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pendingIntentPostpone = PendingIntent.getActivity(
            applicationContext,
            1,
            intentPostpone,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (dueItems.size == 1) {
            val item = dueItems.first()
            NotificationUtils.showNotification(
                applicationContext,
                CHANNEL_ID,
                NOTIFICATION_ID,
                item.title,
                item.body,
                android.R.drawable.ic_menu_my_calendar,
                pendingIntentView,
                pendingIntentPostpone
            )
        } else {
            val summaryTitle = "${dueItems.size} documentos por vencer"
            val summaryBody = dueItems.joinToString("\n") { "• ${it.body}" }
            NotificationUtils.showNotification(
                applicationContext,
                CHANNEL_ID,
                NOTIFICATION_ID,
                summaryTitle,
                summaryBody,
                android.R.drawable.ic_menu_my_calendar,
                pendingIntentView,
                pendingIntentPostpone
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
        private const val CHANNEL_ID = "com.sierracode.norte.documents_channel"
        private const val NOTIFICATION_ID = 1001
        private val MILESTONES = setOf(0, 1, 3, 7, 14, 30, 60)
    }
}