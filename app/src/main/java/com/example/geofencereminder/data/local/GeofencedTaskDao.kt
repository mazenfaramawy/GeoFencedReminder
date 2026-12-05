package com.example.geofencereminder.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GeofencedTaskDao {
    @Query("SELECT * FROM geofenced_tasks ORDER BY createdAtMillis DESC, id ASC")
    fun observeAll(): Flow<List<GeofencedTaskEntity>>

    @Query("SELECT * FROM geofenced_tasks WHERE isEnabled = 1 ORDER BY createdAtMillis DESC, id ASC")
    suspend fun getEnabled(): List<GeofencedTaskEntity>

    @Query("SELECT * FROM geofenced_tasks WHERE id = :id")
    suspend fun getById(id: String): GeofencedTaskEntity?

    @Insert
    suspend fun insert(task: GeofencedTaskEntity)

    @Update
    suspend fun update(task: GeofencedTaskEntity): Int

    @Query("UPDATE geofenced_tasks SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean): Int

    @Query("DELETE FROM geofenced_tasks WHERE id = :id")
    suspend fun delete(id: String): Int
}
