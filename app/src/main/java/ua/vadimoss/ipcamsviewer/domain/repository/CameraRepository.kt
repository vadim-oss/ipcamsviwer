package ua.vadimoss.ipcamsviewer.domain.repository

import kotlinx.coroutines.flow.Flow
import ua.vadimoss.ipcamsviewer.domain.model.Camera

interface CameraRepository {
    val cameras: Flow<List<Camera>>

    suspend fun upsert(camera: Camera): Camera

    suspend fun delete(cameraId: Long)
}

