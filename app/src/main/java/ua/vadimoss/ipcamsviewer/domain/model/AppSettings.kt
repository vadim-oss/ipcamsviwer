package ua.vadimoss.ipcamsviewer.domain.model

data class AppSettings(
    val gridMode: GridMode = GridMode.FOUR,
    val rtspOverTcp: Boolean = true,
    val autoStartEnabled: Boolean = false,
    val networkCachingMs: Int = 1_000,
)

