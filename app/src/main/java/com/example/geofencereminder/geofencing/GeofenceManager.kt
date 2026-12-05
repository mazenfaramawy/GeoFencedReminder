package com.example.geofencereminder.geofencing

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.geofencereminder.data.GeofencedTaskRepository
import com.example.geofencereminder.data.local.GeofenceTrigger
import com.example.geofencereminder.data.local.GeofencedTaskEntity
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Singleton
class GeofenceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: GeofencedTaskRepository
) {
    private val client by lazy { LocationServices.getGeofencingClient(context) }
    private val registrationMutex = Mutex()
    private val transitionIntent by lazy {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
            .setAction(ACTION_GEOFENCE_TRANSITION)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    fun hasGeofencingPermissions(): Boolean =
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION))

    suspend fun register(task: GeofencedTaskEntity) {
        require(task.isEnabled) { "Only enabled reminders can be registered." }
        val initialTrigger = when (task.trigger) {
            GeofenceTrigger.ENTER -> GeofencingRequest.INITIAL_TRIGGER_ENTER
            GeofenceTrigger.EXIT -> 0
            GeofenceTrigger.DWELL -> GeofencingRequest.INITIAL_TRIGGER_DWELL
        }
        registrationMutex.withLock {
            addGeofences(listOf(task), initialTrigger)
        }
    }

    suspend fun updateEnabledTask(
        original: GeofencedTaskEntity,
        updated: GeofencedTaskEntity
    ): Boolean = registrationMutex.withLock {
        require(original.id == updated.id && original.isEnabled && updated.isEnabled)
        var registered = false
        val saved = try {
            addGeofences(listOf(updated), initialTrigger = 0)
            registered = true
            repository.updateTask(updated)
        } catch (exception: Exception) {
            if (registered || exception is CancellationException) {
                withContext(NonCancellable) {
                    try {
                        addGeofences(listOf(original), initialTrigger = 0)
                    } catch (rollbackError: Exception) {
                        Log.w("GeofenceManager", "Could not restore the previous geofence.", rollbackError)
                    }
                }
            }
            throw exception
        }
        if (!saved) client.removeGeofences(listOf(updated.id)).await()
        saved
    }

    suspend fun unregister(taskId: String) {
        registrationMutex.withLock {
            client.removeGeofences(listOf(taskId)).await()
        }
    }

    suspend fun restoreEnabledGeofences() {
        registrationMutex.withLock {
            if (!hasGeofencingPermissions()) return
            val enabledTasks = repository.getEnabledTasks()
            if (enabledTasks.isNotEmpty()) {
                addGeofences(enabledTasks, initialTrigger = 0)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun addGeofences(tasks: List<GeofencedTaskEntity>, initialTrigger: Int) {
        if (!hasGeofencingPermissions()) {
            throw SecurityException("Precise and background location are required for geofencing.")
        }
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(initialTrigger)
            .addGeofences(tasks.map { task -> task.toGeofence() })
            .build()
        client.addGeofences(request, transitionIntent).await()
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun GeofencedTaskEntity.toGeofence(): Geofence {
        val builder = Geofence.Builder()
            .setRequestId(id)
            .setCircularRegion(latitude, longitude, radiusMeters.toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(trigger.transitionType)
        if (trigger == GeofenceTrigger.DWELL) {
            builder.setLoiteringDelay(DWELL_DELAY_MILLIS)
        }
        return builder.build()
    }

    private companion object {
        const val DWELL_DELAY_MILLIS = 60_000
    }
}

internal const val ACTION_GEOFENCE_TRANSITION =
    "com.example.geofencedreminder.action.GEOFENCE_TRANSITION"

internal val GeofenceTrigger.transitionType: Int
    get() = when (this) {
        GeofenceTrigger.ENTER -> Geofence.GEOFENCE_TRANSITION_ENTER
        GeofenceTrigger.EXIT -> Geofence.GEOFENCE_TRANSITION_EXIT
        GeofenceTrigger.DWELL -> Geofence.GEOFENCE_TRANSITION_DWELL
    }
