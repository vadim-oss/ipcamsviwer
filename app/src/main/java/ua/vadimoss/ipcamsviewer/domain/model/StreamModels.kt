package ua.vadimoss.ipcamsviewer.domain.model

enum class StreamProviderType {
    RTSP,
}

data class StreamSource(
    val uri: String,
    val username: String?,
    val password: String?,
)

sealed interface StreamConnectionResult {
    data object Idle : StreamConnectionResult
    data object Testing : StreamConnectionResult
    data object Success : StreamConnectionResult
    data class Failure(val message: String) : StreamConnectionResult
}

sealed interface StreamState {
    data object Connecting : StreamState
    data object Playing : StreamState
    data object Reconnecting : StreamState
    data object Stopped : StreamState
    data class Error(val message: String) : StreamState
}

