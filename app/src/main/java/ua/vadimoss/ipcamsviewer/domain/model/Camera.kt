package ua.vadimoss.ipcamsviewer.domain.model

data class Camera(
    val id: Long,
    val name: String,
    val providerType: StreamProviderType,
    val streamUrl: String,
    val username: String?,
    val passwordRef: String?,
    val enabled: Boolean = true,
    val layoutMode: CameraLayoutMode = CameraLayoutMode.AUTO,
)

