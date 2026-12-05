package com.example.geofencereminder.geofencing

import android.content.BroadcastReceiver
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal fun BroadcastReceiver.runReceiverWork(work: suspend () -> Unit) {
    val pendingResult = goAsync()
    val receiverTag = javaClass.simpleName
    CoroutineScope(Dispatchers.IO).launch {
        try {
            withTimeout(8_000L) { work() }
        } catch (exception: TimeoutCancellationException) {
            Log.w(receiverTag, "Geofence broadcast work timed out.")
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e(receiverTag, "Geofence broadcast work failed.", exception)
        } finally {
            pendingResult.finish()
        }
    }
}
