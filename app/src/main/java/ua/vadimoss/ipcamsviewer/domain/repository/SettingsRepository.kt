package ua.vadimoss.ipcamsviewer.domain.repository

import kotlinx.coroutines.flow.Flow
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings
import ua.vadimoss.ipcamsviewer.domain.model.GridMode

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setGridMode(gridMode: GridMode)

    suspend fun setRtspOverTcp(enabled: Boolean)

    suspend fun setAutoStartEnabled(enabled: Boolean)
}

