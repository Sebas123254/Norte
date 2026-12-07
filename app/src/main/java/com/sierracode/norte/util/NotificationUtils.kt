package com.sierracode.norte.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.sierracode.norte.R

object NotificationUtils {
    fun sendNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String,
        smallIcon: Int,
        actionViewIntent: android.app.PendingIntent,
        actionPostponeIntent: android.app.PendingIntent
    ): Notification {
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(message)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(true)
            .setContentIntent(actionViewIntent)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .addAction(
                android.R.drawable.ic_menu_view,
                context.getString(R.string.notification_action_view),
                actionViewIntent
            )
            .addAction(
                android.R.drawable.ic_menu_my_calendar,
                context.getString(R.string.notification_action_postpone),
                actionPostponeIntent
            )
            .build()
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String,
        smallIcon: Int,
        actionViewIntent: android.app.PendingIntent,
        actionPostponeIntent: android.app.PendingIntent
    ) {
        val notification = sendNotification(
            context,
            channelId,
            notificationId,
            title,
            message,
            smallIcon,
            actionViewIntent,
            actionPostponeIntent
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }
}
