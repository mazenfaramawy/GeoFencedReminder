package com.example.geofencereminder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.geofencereminder.ui.MainViewModel
import com.example.geofencereminder.ui.ReminderApp
import com.example.geofencereminder.ui.theme.GeoFenceReminderTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GeoFenceReminderTheme {
                val viewModel: MainViewModel = hiltViewModel()
                ReminderApp(viewModel)
            }
        }
    }
}
