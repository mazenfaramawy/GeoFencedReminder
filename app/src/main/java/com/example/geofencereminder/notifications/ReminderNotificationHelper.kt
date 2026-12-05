package com.example.geofencereminder.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.geofencereminder.MainActivity
import com.example.geofencereminder.R
import com.example.geofencereminder.data.local.GeofenceTrigger
import com.example.geofencereminder.data.local.GeofencedTaskEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class ReminderNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun show(task: GeofencedTaskEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.reminder_channel_description)
            }
        )

        val body = task.note.ifBlank {
            context.getString(
                when (task.trigger) {
                    GeofenceTrigger.ENTER -> R.string.reminder_enter_message
                    GeofenceTrigger.EXIT -> R.string.reminder_exit_message
                    GeofenceTrigger.DWELL -> R.string.reminder_dwell_message
                }
            )
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_geofence_notification)
            .setContentTitle(task.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()

        manager.notify(task.id, NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "geofence_reminders"
        const val NOTIFICATION_ID = 1
    }
}
