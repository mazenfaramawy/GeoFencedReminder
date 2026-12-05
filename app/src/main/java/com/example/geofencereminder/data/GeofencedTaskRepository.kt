package com.example.geofencereminder.data

import com.example.geofencereminder.data.local.GeofenceTrigger
import com.example.geofencereminder.data.local.GeofencedTaskDao
import com.example.geofencereminder.data.local.GeofencedTaskEntity
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class GeofencedTaskRepository @Inject constructor(
    private val dao: GeofencedTaskDao
) {
    fun observeTasks(): Flow<List<GeofencedTaskEntity>> = dao.observeAll()

    suspend fun getEnabledTasks(): List<GeofencedTaskEntity> = dao.getEnabled()

    suspend fun getTask(id: String): GeofencedTaskEntity? = dao.getById(id)

    suspend fun createTask(
        title: String,
        note: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        trigger: GeofenceTrigger,
        isEnabled: Boolean = true
    ): GeofencedTaskEntity {
        val task = GeofencedTaskEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            note = note,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            trigger = trigger,
            isEnabled = isEnabled,
            createdAtMillis = System.currentTimeMillis()
        ).validated()
        dao.insert(task)
        return task
    }

    suspend fun updateTask(task: GeofencedTaskEntity): Boolean =
        dao.update(task.validated()) > 0

    suspend fun setTaskEnabled(id: String, enabled: Boolean): Boolean =
        dao.setEnabled(id, enabled) > 0

    suspend fun deleteTask(id: String): Boolean = dao.delete(id) > 0

    private fun GeofencedTaskEntity.validated(): GeofencedTaskEntity {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Task title is required." }
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
        require(radiusMeters in 100..500) { "Radius must be between 100 and 500 meters." }
        return copy(title = trimmedTitle, note = note.trim())
    }
}
