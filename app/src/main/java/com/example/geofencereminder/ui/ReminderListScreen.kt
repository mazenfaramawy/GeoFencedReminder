package com.example.geofencereminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.geofencereminder.R
import com.example.geofencereminder.data.local.GeofencedTaskEntity
import com.example.geofencereminder.ui.permissions.ReminderPermissions

@Composable
fun ReminderListScreen(
    state: MainUiState,
    onNewReminder: () -> Unit,
    onEdit: (GeofencedTaskEntity) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onLocationPermissionsChanged: (Boolean) -> Unit
) {
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDelete = state.tasks.firstOrNull { it.id == pendingDeleteId }
    val activeCount = state.tasks.count { it.isEnabled }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.reminders_heading),
                            style = MaterialTheme.typography.headlineLarge
                        )
                        if (!state.isLoading && !state.taskLoadFailed) {
                            Text(
                                pluralStringResource(R.plurals.reminders_active_count, activeCount, activeCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    ReminderPermissions(onLocationPermissionsChanged = onLocationPermissionsChanged)
                }
                when {
                    state.isLoading -> item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    state.taskLoadFailed -> item {
                        Text(
                            stringResource(R.string.reminders_load_failed),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    state.tasks.isEmpty() -> item { EmptyReminders() }
                    else -> items(state.tasks, key = { it.id }) { task ->
                        ReminderCard(
                            task = task,
                            isBusy = state.isBusy,
                            onToggle = { onSetEnabled(task.id, it) },
                            onEdit = { onEdit(task) },
                            onDelete = { pendingDeleteId = task.id }
                        )
                    }
                }
            }
            Surface(tonalElevation = 2.dp) {
                Button(
                    onClick = onNewReminder,
                    enabled = !state.isBusy && !state.taskLoadFailed,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(stringResource(R.string.reminders_new))
                }
            }
        }
    }

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.reminder_delete_title)) },
            text = { Text(stringResource(R.string.reminder_delete_confirmation, pendingDelete.title)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteId = null
                    onDelete(pendingDelete.id)
                }) { Text(stringResource(R.string.reminder_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EmptyReminders() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_geofence_notification),
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Text(stringResource(R.string.reminders_empty_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.reminders_empty_description), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ReminderCard(
    task: GeofencedTaskEntity,
    isBusy: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val switchLabel = stringResource(R.string.reminder_toggle_description, task.title)
    val editLabel = stringResource(R.string.reminder_edit_description, task.title)
    val deleteLabel = stringResource(R.string.reminder_delete_description, task.title)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = task.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge
                )
                Switch(
                    checked = task.isEnabled,
                    onCheckedChange = onToggle,
                    enabled = !isBusy,
                    modifier = Modifier.semantics { contentDescription = switchLabel }
                )
            }
            if (task.note.isNotBlank()) {
                Text(task.note, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = stringResource(
                    R.string.reminder_trigger_and_radius,
                    stringResource(task.trigger.labelRes),
                    task.radiusMeters
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEdit,
                    enabled = !isBusy,
                    modifier = Modifier.semantics { contentDescription = editLabel }
                ) {
                    Text(stringResource(R.string.reminder_edit))
                }
                TextButton(
                    onClick = onDelete,
                    enabled = !isBusy,
                    modifier = Modifier.semantics { contentDescription = deleteLabel }
                ) {
                    Text(stringResource(R.string.reminder_delete), color = if (isBusy) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    } else MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
