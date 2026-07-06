package ua.vadimoss.ipcamsviewer.presentation.main

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.vadimoss.ipcamsviewer.AppContainer
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.GridMode
import ua.vadimoss.ipcamsviewer.domain.model.StreamConnectionResult
import ua.vadimoss.ipcamsviewer.domain.model.StreamProviderType

data class MainUiState(
    val cameras: List<Camera> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val videoMetrics: Map<Long, VideoMetrics> = emptyMap(),
    val pageIndex: Int = 0,
    val controlsVisible: Boolean = false,
    val fullscreenCameraId: Long? = null,
    val editorCamera: Camera? = null,
    val connectionResult: StreamConnectionResult = StreamConnectionResult.Idle,
)

class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val localState = MutableStateFlow(MainUiState())

    // Merge stored data with screen-only state.
    val uiState: StateFlow<MainUiState> =
        combine(
            container.cameraRepository.cameras,
            container.settingsRepository.settings,
            localState,
        ) { cameras, settings, local ->
            local.copy(
                // Grid calculator decides visible slots.
                cameras = cameras.filter { it.enabled },
                settings = settings,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MainUiState(),
        )

    fun toggleControls() {
        localState.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun openSettings() {
        localState.update { it.copy(controlsVisible = true) }
    }

    fun closeOverlays() {
        localState.update {
            it.copy(
                editorCamera = null,
                connectionResult = StreamConnectionResult.Idle,
            )
        }
    }

    fun setGridMode(gridMode: GridMode) {
        viewModelScope.launch {
            container.settingsRepository.setGridMode(gridMode)
        }
        localState.update { it.copy(pageIndex = 0) }
    }

    fun setRtspOverTcp(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setRtspOverTcp(enabled)
        }
    }

    fun setAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAutoStartEnabled(enabled)
        }
    }

    fun openNewCameraEditor() {
        localState.update {
            it.copy(
                editorCamera = Camera(
                    id = 0L,
                    name = "",
                    providerType = StreamProviderType.RTSP,
                    streamUrl = "",
                    username = null,
                    passwordRef = null,
                ),
                connectionResult = StreamConnectionResult.Idle,
            )
        }
    }

    fun openCameraEditor(camera: Camera) {
        localState.update {
            it.copy(
                editorCamera = camera,
                connectionResult = StreamConnectionResult.Idle,
            )
        }
    }

    fun saveCamera(camera: Camera, password: String?) {
        viewModelScope.launch {
            // Password stored separate from camera data.
            val passwordRef = when {
                password.isNullOrBlank() -> camera.passwordRef
                else -> "camera_${if (camera.id == 0L) System.currentTimeMillis() else camera.id}"
            }
            if (!password.isNullOrBlank() && passwordRef != null) {
                container.credentialsStore.savePassword(passwordRef, password)
            }

            container.cameraRepository.upsert(camera.copy(passwordRef = passwordRef))
            closeOverlays()
        }
    }

    fun deleteCamera(camera: Camera) {
        viewModelScope.launch {
            container.cameraRepository.delete(camera.id)
            container.credentialsStore.deletePassword(camera.passwordRef)
            closeOverlays()
        }
    }

    fun testConnection(camera: Camera, password: String?) {
        viewModelScope.launch {
            localState.update { it.copy(connectionResult = StreamConnectionResult.Testing) }
            // Temp password ref for test only.
            val passwordRef = when {
                password.isNullOrBlank() -> camera.passwordRef
                else -> "test_${System.currentTimeMillis()}"
            }
            if (!password.isNullOrBlank() && passwordRef != null) {
                container.credentialsStore.savePassword(passwordRef, password)
            }

            val candidate = camera.copy(passwordRef = passwordRef)
            // Provider hides RTSP/ONVIF details from UI.
            val provider = container.streamProviderRegistry.get(candidate.providerType)
            val result = provider.testConnection(candidate)
            if (passwordRef?.startsWith("test_") == true) {
                container.credentialsStore.deletePassword(passwordRef)
            }
            localState.update { it.copy(connectionResult = result) }
        }
    }

    fun showCameraFullscreen(cameraId: Long) {
        localState.update { it.copy(fullscreenCameraId = cameraId, controlsVisible = false) }
    }

    fun closeCameraFullscreen() {
        localState.update { it.copy(fullscreenCameraId = null) }
    }

    fun onVideoMetricsChanged(cameraId: Long, metrics: VideoMetrics) {
        localState.update { state ->
            val currentMetrics = state.videoMetrics[cameraId]
            if (currentMetrics == metrics) {
                Log.d(TAG, "metrics same camera=$cameraId $metrics ratio=${metrics.displayAspectRatio}")
                return@update state
            }

            // Stream size can appear or change later.
            Log.d(TAG, "metrics state update camera=$cameraId $metrics ratio=${metrics.displayAspectRatio}")
            state.copy(
                videoMetrics = state.videoMetrics + (cameraId to metrics),
                pageIndex = 0,
            )
        }
    }

    fun previousPage() {
        localState.update { state ->
            state.copy(pageIndex = (state.pageIndex - 1).coerceAtLeast(0))
        }
    }

    fun nextPage(pageCount: Int) {
        localState.update { state ->
            state.copy(pageIndex = (state.pageIndex + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0)))
        }
    }

    class Factory(
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(container) as T
    }

    private companion object {
        const val TAG = "ViewerVideosDimentions.ViewModel"
    }
}

