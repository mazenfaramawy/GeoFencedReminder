package com.example.geofencereminder.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.geofencereminder.R
import com.example.geofencereminder.data.local.GeofenceTrigger
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MapPickerScreen(
    draft: ReminderDraft,
    originalDraft: ReminderDraft,
    isEditing: Boolean,
    isBusy: Boolean,
    onPinSelected: (Double, Double) -> Unit,
    onTitleChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onTriggerChange: (GeofenceTrigger) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val requestBack: () -> Unit = {
        if (!isBusy) {
            if (draft == originalDraft) onBack() else showDiscardDialog = true
        }
    }
    BackHandler(onBack = requestBack)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = requestBack, enabled = !isBusy) {
                Text(stringResource(R.string.action_back))
            }
            Text(
                stringResource(if (isEditing) R.string.reminder_edit_title else R.string.reminders_new),
                style = MaterialTheme.typography.headlineSmall
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 720.dp) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    ReminderMap(draft, isBusy, onPinSelected, Modifier.weight(1f).fillMaxSize())
                    ReminderFields(
                        draft, isBusy, onTitleChange, onNoteChange, onRadiusChange, onTriggerChange,
                        Modifier.weight(1f).fillMaxSize()
                    )
                }
            } else {
                val mapHeight = (maxHeight * 0.44f).coerceIn(64.dp, 390.dp)
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderMap(draft, isBusy, onPinSelected, Modifier.fillMaxWidth().height(mapHeight))
                    ReminderFields(
                        draft, isBusy, onTitleChange, onNoteChange, onRadiusChange, onTriggerChange,
                        Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }

        Surface(tonalElevation = 2.dp) {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSave()
                },
                enabled = !isBusy && draft.canSave,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    stringResource(
                        when {
                            isBusy -> R.string.reminder_saving
                            isEditing -> R.string.reminder_edit_save
                            else -> R.string.reminder_save
                        }
                    )
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.reminder_discard_title)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onBack()
                }) { Text(stringResource(R.string.reminder_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ReminderMap(
    draft: ReminderDraft,
    isBusy: Boolean,
    onPinSelected: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasMapsKey = remember(context) { context.hasMapsApiKey() }
    val mapShape = RoundedCornerShape(20.dp)
    if (!hasMapsKey) {
        Surface(modifier = modifier, shape = mapShape, color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.reminder_map_key_missing), modifier = Modifier.padding(16.dp))
            }
        }
        return
    }

    val pin = draft.pin?.let { LatLng(it.latitude, it.longitude) }
    val camera = rememberCameraPositionState {
        position = if (pin == null) {
            CameraPosition.fromLatLngZoom(LatLng(20.0, 0.0), 2f)
        } else {
            CameraPosition.fromLatLngZoom(pin, PIN_ZOOM)
        }
    }
    val scope = rememberCoroutineScope()
    val mapSettings = remember {
        MapUiSettings(mapToolbarEnabled = false, tiltGesturesEnabled = false, zoomControlsEnabled = true)
    }
    var mapLoaded by remember { mutableStateOf(false) }
    var hasLocation by remember(context) { mutableStateOf(context.hasMapLocationPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasLocation = context.hasMapLocationPermission() }
    val mapProperties = remember(hasLocation) { MapProperties(isMyLocationEnabled = hasLocation) }
    val radiusStroke = Color(0xFF185846)
    val radiusFill = radiusStroke.copy(alpha = 0.20f)
    val pinTitle = stringResource(R.string.reminder_map_pin)
    fun selectPoint(point: LatLng) {
        if (isBusy) return
        onPinSelected(point.latitude, point.longitude)
        if (camera.position.zoom < PIN_ZOOM) {
            scope.launch { camera.animate(CameraUpdateFactory.newLatLngZoom(point, PIN_ZOOM)) }
        }
    }

    Box(modifier.clip(mapShape)) {
        GoogleMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = camera,
            properties = mapProperties,
            uiSettings = mapSettings,
            onMapLoaded = { mapLoaded = true },
            onMapClick = ::selectPoint
        ) {
            if (pin != null) {
                Circle(
                    center = pin,
                    radius = draft.radiusMeters.toDouble(),
                    strokeColor = radiusStroke,
                    strokeWidth = 4f,
                    fillColor = radiusFill
                )
                val markerState = remember { MarkerState(position = pin) }
                SideEffect { markerState.position = pin }
                Marker(state = markerState, title = pinTitle)
            }
        }
        if (mapLoaded) {
            FilledTonalButton(
                onClick = { selectPoint(camera.position.target) },
                enabled = !isBusy,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Text(stringResource(R.string.reminder_map_center))
            }
        }
    }
}

@Composable
private fun ReminderFields(
    draft: ReminderDraft,
    isBusy: Boolean,
    onTitleChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onTriggerChange: (GeofenceTrigger) -> Unit,
    modifier: Modifier = Modifier
) {
    val radiusLabel = stringResource(R.string.reminder_radius_value, draft.radiusMeters)
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val pin = draft.pin
        Text(
            text = if (pin == null) stringResource(R.string.reminder_map_instruction)
            else stringResource(R.string.reminder_map_coordinates, pin.latitude, pin.longitude),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = draft.title,
            onValueChange = onTitleChange,
            label = { Text(stringResource(R.string.reminder_title_field)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !isBusy
        )
        OutlinedTextField(
            value = draft.note,
            onValueChange = onNoteChange,
            label = { Text(stringResource(R.string.reminder_note_field)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
            enabled = !isBusy
        )
        Column {
            Text(radiusLabel, style = MaterialTheme.typography.titleMedium)
            Slider(
                value = draft.radiusMeters.toFloat(),
                onValueChange = { onRadiusChange(it.roundToInt()) },
                valueRange = 100f..500f,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = radiusLabel }
            )
        }
        Column {
            Text(stringResource(R.string.reminder_trigger_field), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                GeofenceTrigger.entries.forEachIndexed { index, trigger ->
                    SegmentedButton(
                        selected = draft.trigger == trigger,
                        onClick = { onTriggerChange(trigger) },
                        shape = SegmentedButtonDefaults.itemShape(index, GeofenceTrigger.entries.size),
                        enabled = !isBusy,
                        label = { Text(stringResource(trigger.labelRes)) }
                    )
                }
            }
        }
    }
}

@get:StringRes
internal val GeofenceTrigger.labelRes: Int
    get() = when (this) {
        GeofenceTrigger.ENTER -> R.string.reminder_trigger_enter
        GeofenceTrigger.EXIT -> R.string.reminder_trigger_exit
        GeofenceTrigger.DWELL -> R.string.reminder_trigger_dwell
    }

@Suppress("DEPRECATION")
private fun Context.hasMapsApiKey(): Boolean =
    !packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("com.google.android.geo.API_KEY").isNullOrBlank()

private fun Context.hasMapLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private const val PIN_ZOOM = 15f
