package com.example.geofencereminder.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun ReminderApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.message?.let { stringResource(it) }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(state.savedTaskId) {
        if (state.savedTaskId != null) {
            if (navController.currentDestination?.route in listOf(PICK_LOCATION, EDIT_REMINDER)) {
                navController.popBackStack()
            }
            viewModel.acknowledgeSave()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = REMINDERS,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .fillMaxSize()
        ) {
            composable(REMINDERS) {
                ReminderListScreen(
                    state = state,
                    onNewReminder = {
                        viewModel.discardDraft()
                        navController.navigate(PICK_LOCATION) { launchSingleTop = true }
                    },
                    onEdit = { task ->
                        viewModel.startEditing(task)
                        navController.navigate("edit/${Uri.encode(task.id)}") { launchSingleTop = true }
                    },
                    onSetEnabled = viewModel::setTaskEnabled,
                    onDelete = viewModel::deleteTask,
                    onLocationPermissionsChanged = viewModel::onLocationPermissionsChanged
                )
            }
            composable(PICK_LOCATION) {
                ReminderEditor(state, isEditing = false, viewModel = viewModel) {
                    navController.popBackStack()
                }
            }
            composable(
                route = EDIT_REMINDER,
                arguments = listOf(navArgument(TASK_ID) { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString(TASK_ID)
                val task = state.tasks.firstOrNull { it.id == id }
                LaunchedEffect(task, state.isLoading, state.editingTaskId, state.savedTaskId) {
                    if (navController.currentDestination?.route == EDIT_REMINDER &&
                        state.savedTaskId == null && state.editingTaskId != id
                    ) {
                        if (task != null) {
                            viewModel.startEditing(task)
                        } else if (!state.isLoading) {
                            navController.popBackStack()
                        }
                    }
                }
                if (id != null && state.editingTaskId == id) {
                    ReminderEditor(state, isEditing = true, viewModel = viewModel) {
                        navController.popBackStack()
                    }
                } else if (state.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderEditor(
    state: MainUiState,
    isEditing: Boolean,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    MapPickerScreen(
        draft = state.draft,
        originalDraft = state.originalDraft,
        isEditing = isEditing,
        isBusy = state.isBusy,
        onPinSelected = viewModel::selectPin,
        onTitleChange = viewModel::setTitle,
        onNoteChange = viewModel::setNote,
        onRadiusChange = viewModel::setRadiusMeters,
        onTriggerChange = viewModel::setTrigger,
        onSave = viewModel::saveDraft,
        onBack = {
            viewModel.discardDraft()
            onBack()
        }
    )
}

private const val REMINDERS = "reminders"
private const val PICK_LOCATION = "pick-location"
private const val TASK_ID = "taskId"
private const val EDIT_REMINDER = "edit/{$TASK_ID}"
