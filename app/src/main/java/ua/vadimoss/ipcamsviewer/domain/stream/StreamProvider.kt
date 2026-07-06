package ua.vadimoss.ipcamsviewer.domain.stream

import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.StreamConnectionResult
import ua.vadimoss.ipcamsviewer.domain.model.StreamProviderType
import ua.vadimoss.ipcamsviewer.domain.model.StreamSource

interface StreamProvider {
    val type: StreamProviderType

    suspend fun resolveStream(camera: Camera): StreamSource

    suspend fun testConnection(camera: Camera): StreamConnectionResult
}

