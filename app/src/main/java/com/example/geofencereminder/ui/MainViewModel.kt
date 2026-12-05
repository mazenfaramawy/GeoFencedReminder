package com.example.geofencereminder.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geofencereminder.R
import com.example.geofencereminder.data.GeofencedTaskRepository
import com.example.geofencereminder.data.local.GeofenceTrigger
import com.example.geofencereminder.data.local.GeofencedTaskEntity
import com.example.geofencereminder.geofencing.GeofenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReminderPin(val latitude: Double, val longitude: Double)

data class ReminderDraft(
    val title: String = "",
    val note: String = "",
    val pin: ReminderPin? = null,
    val radiusMeters: Int = 150,
    val trigger: GeofenceTrigger = GeofenceTrigger.ENTER
) {
    val canSave: Boolean
        get() = title.isNotBlank() && pin != null
}

data class MainUiState(
    val tasks: List<GeofencedTaskEntity> = emptyList(),
    val draft: ReminderDraft = ReminderDraft(),
    val originalDraft: ReminderDraft = ReminderDraft(),
    val editingTaskId: String? = null,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val taskLoadFailed: Boolean = false,
    val savedTaskId: String? = null,
    @StringRes val message: Int? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: GeofencedTaskRepository,
    private val geofenceManager: GeofenceManager
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(MainUiState())
    val uiState = mutableUiState.asStateFlow()
    private var hasRestoredGeofences = false

    init {
        viewModelScope.launch {
            repository.observeTasks()
                .catch { exception ->
                    Log.e(TAG, "Could not load reminders.", exception)
                    mutableUiState.update { it.copy(isLoading = false, taskLoadFailed = true) }
                }
                .collect { tasks ->
                    mutableUiState.update { it.copy(tasks = tasks, isLoading = false) }
                }
        }
    }

    fun setTitle(title: String) = updateDraft { it.copy(title = title) }

    fun setNote(note: String) = updateDraft { it.copy(note = note) }

    fun selectPin(latitude: Double, longitude: Double) {
        if (latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            updateDraft { it.copy(pin = ReminderPin(latitude, longitude)) }
        }
    }

    fun setRadiusMeters(radiusMeters: Int) =
        updateDraft { it.copy(radiusMeters = radiusMeters.coerceIn(100, 500)) }

    fun setTrigger(trigger: GeofenceTrigger) = updateDraft { it.copy(trigger = trigger) }

    fun startEditing(task: GeofencedTaskEntity) {
        val draft = ReminderDraft(
            title = task.title,
            note = task.note,
            pin = ReminderPin(task.latitude, task.longitude),
            radiusMeters = task.radiusMeters,
            trigger = task.trigger
        )
        mutableUiState.update { state ->
            if (state.isBusy) state else state.copy(
                draft = draft,
                originalDraft = draft,
                editingTaskId = task.id
            )
        }
    }

    fun discardDraft() = mutableUiState.update { state ->
        if (state.isBusy) state else state.copy(
            draft = ReminderDraft(),
            originalDraft = ReminderDraft(),
            editingTaskId = null
        )
    }

    fun clearMessage() = mutableUiState.update { it.copy(message = null) }

    fun acknowledgeSave() = mutableUiState.update { it.copy(savedTaskId = null) }

    fun onLocationPermissionsChanged(canMonitor: Boolean) {
        if (!canMonitor) {
            hasRestoredGeofences = false
            return
        }
        if (hasRestoredGeofences) return
        hasRestoredGeofences = true
        viewModelScope.launch {
            if (!attemptGeofenceChange { geofenceManager.restoreEnabledGeofences() }) {
                hasRestoredGeofences = false
                showMessage(R.string.reminder_restore_failed)
            }
        }
    }

    fun saveDraft() {
        val state = uiState.value
        val draft = state.draft
        val pin = draft.pin ?: return
        if (!draft.canSave) return

        val editingTaskId = state.editingTaskId
        if (editingTaskId != null) {
            runTaskAction(R.string.reminder_edit_failed) {
                saveExistingTask(editingTaskId, draft, pin)
            }
            return
        }

        runTaskAction(R.string.reminder_save_failed) {
            val canMonitor = geofenceManager.hasGeofencingPermissions()
            val hasCapacity = canMonitor && hasGeofenceCapacity()
            val task = repository.createTask(
                title = draft.title,
                note = draft.note,
                latitude = pin.latitude,
                longitude = pin.longitude,
                radiusMeters = draft.radiusMeters,
                trigger = draft.trigger,
                isEnabled = hasCapacity
            )
            val message = when {
                !canMonitor -> R.string.reminder_saved_without_location
                !hasCapacity -> R.string.reminder_saved_at_capacity
                !registerOrDisable(task) -> R.string.reminder_saved_registration_failed
                else -> null
            }
            finishSaving(task.id, message)
        }
    }

    private suspend fun saveExistingTask(id: String, draft: ReminderDraft, pin: ReminderPin) {
        val current = repository.getTask(id)
        if (current == null) {
            showMessage(R.string.reminder_edit_missing)
            return
        }
        val updated = current.copy(
            title = draft.title,
            note = draft.note,
            latitude = pin.latitude,
            longitude = pin.longitude,
            radiusMeters = draft.radiusMeters,
            trigger = draft.trigger
        )
        val needsRegistration = current.isEnabled && (
            current.latitude != updated.latitude ||
                current.longitude != updated.longitude ||
                current.radiusMeters != updated.radiusMeters ||
                current.trigger != updated.trigger
            )
        if (needsRegistration && !geofenceManager.hasGeofencingPermissions()) {
            showMessage(R.string.reminder_edit_requires_location)
            return
        }

        val persisted = if (needsRegistration) {
            try {
                geofenceManager.updateEnabledTask(current, updated)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Could not save the updated geofence.", exception)
                showMessage(R.string.reminder_edit_registration_failed)
                return
            }
        } else {
            repository.updateTask(updated)
        }
        if (!persisted) {
            showMessage(R.string.reminder_edit_missing)
            return
        }
        finishSaving(id, R.string.reminder_edit_saved)
    }

    private fun finishSaving(id: String, @StringRes message: Int?) {
        mutableUiState.update {
            it.copy(
                draft = ReminderDraft(),
                originalDraft = ReminderDraft(),
                editingTaskId = null,
                savedTaskId = id,
                message = message
            )
        }
    }

    fun setTaskEnabled(id: String, enabled: Boolean) {
        runTaskAction(R.string.reminder_update_failed) {
            val task = repository.getTask(id) ?: return@runTaskAction
            if (task.isEnabled == enabled) return@runTaskAction

            if (enabled) {
                enableTask(task)
            } else if (repository.setTaskEnabled(id, false)) {
                unregisterTask(id)
            }
        }
    }

    fun deleteTask(id: String) {
        runTaskAction(R.string.reminder_delete_failed) {
            val task = repository.getTask(id) ?: return@runTaskAction
            if (repository.deleteTask(id) && task.isEnabled) unregisterTask(id)
        }
    }

    private suspend fun enableTask(task: GeofencedTaskEntity) {
        when {
            !geofenceManager.hasGeofencingPermissions() ->
                showMessage(R.string.reminder_enable_requires_location)
            !hasGeofenceCapacity() -> showMessage(R.string.reminder_enable_at_capacity)
            repository.setTaskEnabled(task.id, true) -> {
                if (!registerOrDisable(task.copy(isEnabled = true))) {
                    showMessage(R.string.reminder_registration_failed)
                }
            }
        }
    }

    private suspend fun registerOrDisable(task: GeofencedTaskEntity): Boolean {
        val registered = attemptGeofenceChange { geofenceManager.register(task) }
        if (!registered) repository.setTaskEnabled(task.id, false)
        return registered
    }

    private suspend fun unregisterTask(id: String) {
        if (!attemptGeofenceChange { geofenceManager.unregister(id) }) {
            showMessage(R.string.reminder_unregister_failed)
        }
    }

    private suspend fun hasGeofenceCapacity(): Boolean =
        repository.getEnabledTasks().size < MAX_ACTIVE_GEOFENCES

    private suspend fun attemptGeofenceChange(action: suspend () -> Unit): Boolean =
        try {
            action()
            true
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Geofence operation failed.", exception)
            false
        }

    private fun updateDraft(transform: (ReminderDraft) -> ReminderDraft) {
        mutableUiState.update { state ->
            if (state.isBusy) state else state.copy(draft = transform(state.draft))
        }
    }

    private fun runTaskAction(@StringRes failureMessage: Int, action: suspend () -> Unit) {
        if (uiState.value.isBusy) return
        mutableUiState.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Reminder operation failed.", exception)
                showMessage(failureMessage)
            } finally {
                mutableUiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun showMessage(@StringRes message: Int) {
        mutableUiState.update { it.copy(message = message) }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val MAX_ACTIVE_GEOFENCES = 100
    }
}
