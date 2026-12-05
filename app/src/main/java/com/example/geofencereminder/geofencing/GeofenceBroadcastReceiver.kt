package com.example.geofencereminder.geofencing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.geofencereminder.data.GeofencedTaskRepository
import com.example.geofencereminder.notifications.ReminderNotificationHelper
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class GeofenceBroadcastReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: GeofencedTaskRepository
    @Inject lateinit var notifications: ReminderNotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_GEOFENCE_TRANSITION) return
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Log.w(TAG, GeofenceStatusCodes.getStatusCodeString(event.errorCode))
            return
        }

        val requestIds = event.triggeringGeofences.orEmpty().map { it.requestId }.distinct()
        if (requestIds.isEmpty()) return
        runReceiverWork {
            for (id in requestIds) {
                val task = repository.getTask(id) ?: continue
                if (task.isEnabled && task.trigger.transitionType == event.geofenceTransition) {
                    notifications.show(task)
                }
            }
        }
    }

    private companion object {
        const val TAG = "GeofenceReceiver"
    }
}
