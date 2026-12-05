package com.example.geofencereminder.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [GeofencedTaskEntity::class],
    version = 1,
    exportSchema = true
)
abstract class GeofencedReminderDatabase : RoomDatabase() {
    abstract fun geofencedTaskDao(): GeofencedTaskDao
}
