package ua.vadimoss.ipcamsviewer

import android.content.Context
import ua.vadimoss.ipcamsviewer.data.preferences.AppPreferencesStore
import ua.vadimoss.ipcamsviewer.data.security.EncryptedCredentialsStore
import ua.vadimoss.ipcamsviewer.data.stream.LibVlcFactory
import ua.vadimoss.ipcamsviewer.data.stream.RtspStreamProvider
import ua.vadimoss.ipcamsviewer.domain.repository.CameraRepository
import ua.vadimoss.ipcamsviewer.domain.repository.SettingsRepository
import ua.vadimoss.ipcamsviewer.domain.stream.StreamProviderRegistry

// Simple app graph before DI framework.
class AppContainer private constructor(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val preferencesStore = AppPreferencesStore(appContext)

    val credentialsStore = EncryptedCredentialsStore(appContext)
    val libVlcFactory = LibVlcFactory(appContext)
    val cameraRepository: CameraRepository = preferencesStore
    val settingsRepository: SettingsRepository = preferencesStore

    // Add future providers here, ONVIF later.
    val streamProviderRegistry = StreamProviderRegistry(
        setOf(
            RtspStreamProvider(
                libVlcFactory = libVlcFactory,
                credentialsStore = credentialsStore,
                settingsRepository = settingsRepository,
            ),
        ),
    )

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        // One shared container for app process.
        fun get(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context).also { instance = it }
            }
    }
}

