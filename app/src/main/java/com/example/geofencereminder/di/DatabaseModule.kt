package com.example.geofencereminder.di

import android.content.Context
import androidx.room.Room
import com.example.geofencereminder.data.local.GeofencedReminderDatabase
import com.example.geofencereminder.data.local.GeofencedTaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GeofencedReminderDatabase =
        Room.databaseBuilder(
            context,
            GeofencedReminderDatabase::class.java,
            "geofenced-reminder.db"
        ).build()

    @Provides
    fun provideGeofencedTaskDao(database: GeofencedReminderDatabase): GeofencedTaskDao =
        database.geofencedTaskDao()
}
