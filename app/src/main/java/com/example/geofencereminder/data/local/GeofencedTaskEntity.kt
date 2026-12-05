package com.example.geofencereminder.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "geofenced_tasks")
data class GeofencedTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val note: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val trigger: GeofenceTrigger,
    val isEnabled: Boolean,
    val createdAtMillis: Long
)
