package com.example.geofencereminder.ui.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.geofencereminder.R

@Composable
fun ReminderPermissions(
    onLocationPermissionsChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalActivity.current ?: return
    var permissions by remember(activity) { mutableStateOf(readPermissions(activity)) }
    var requestedPrecise by rememberSaveable { mutableStateOf(false) }
    var requestedBackground by rememberSaveable { mutableStateOf(false) }
    var requestedNotifications by rememberSaveable { mutableStateOf(false) }

    fun refreshPermissions() {
        permissions = readPermissions(activity)
    }

    val preciseLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshPermissions() }
    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshPermissions() }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshPermissions() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshPermissions() }
    val canMonitor = permissions.precise && permissions.background
    LaunchedEffect(canMonitor) { onLocationPermissionsChanged(canMonitor) }
    if (canMonitor && permissions.notifications) return

    val appSettingsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", activity.packageName, null)
    )

    OutlinedCard(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                !permissions.precise -> {
                    val requiresSettings = requestedPrecise &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    PermissionAction(
                        title = stringResource(R.string.permission_precise_title),
                        explanation = stringResource(R.string.permission_precise_description),
                        button = stringResource(
                            if (requiresSettings) R.string.permission_open_settings
                            else R.string.permission_request_precise
                        )
                    ) {
                        if (requiresSettings) {
                            activity.startActivity(appSettingsIntent)
                        } else {
                            requestedPrecise = true
                            preciseLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                }
                !permissions.background -> {
                    val useSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ||
                        (requestedBackground && !ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.ACCESS_BACKGROUND_LOCATION
                        ))
                    val explanation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        stringResource(
                            R.string.permission_background_settings_description,
                            activity.packageManager.backgroundPermissionOptionLabel
                        )
                    } else {
                        stringResource(R.string.permission_background_description)
                    }
                    PermissionAction(
                        title = stringResource(R.string.permission_background_title),
                        explanation = explanation,
                        button = stringResource(
                            if (useSettings) R.string.permission_open_settings
                            else R.string.permission_request_background
                        )
                    ) {
                        if (useSettings) {
                            activity.startActivity(appSettingsIntent)
                        } else {
                            requestedBackground = true
                            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    }
                }
            }

            if (!permissions.notifications) {
                val useSettings = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    permissions.notificationRuntimeGranted ||
                    (requestedNotifications && !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ))
                PermissionAction(
                    title = stringResource(R.string.permission_notifications_title),
                    explanation = stringResource(R.string.permission_notifications_description),
                    button = stringResource(
                        if (useSettings) R.string.permission_open_settings
                        else R.string.permission_request_notifications
                    )
                ) {
                    if (useSettings) {
                        activity.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
                        )
                    } else {
                        requestedNotifications = true
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

        }
    }
}

@Composable
private fun PermissionAction(
    title: String,
    explanation: String,
    button: String,
    onClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(explanation, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onClick) { Text(button) }
    }
}

private data class PermissionSnapshot(
    val precise: Boolean,
    val background: Boolean,
    val notifications: Boolean,
    val notificationRuntimeGranted: Boolean
)

private fun readPermissions(context: Context): PermissionSnapshot {
    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val notificationRuntimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        hasPermission(Manifest.permission.POST_NOTIFICATIONS)
    return PermissionSnapshot(
        precise = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION),
        background = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
        notifications = notificationRuntimeGranted &&
            NotificationManagerCompat.from(context).areNotificationsEnabled(),
        notificationRuntimeGranted = notificationRuntimeGranted
    )
}
