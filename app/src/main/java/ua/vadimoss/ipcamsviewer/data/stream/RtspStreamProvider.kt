package ua.vadimoss.ipcamsviewer.data.stream

import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import ua.vadimoss.ipcamsviewer.data.security.CredentialsStore
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.StreamConnectionResult
import ua.vadimoss.ipcamsviewer.domain.model.StreamProviderType
import ua.vadimoss.ipcamsviewer.domain.model.StreamSource
import ua.vadimoss.ipcamsviewer.domain.repository.SettingsRepository
import ua.vadimoss.ipcamsviewer.domain.stream.StreamProvider

class RtspStreamProvider(
    private val libVlcFactory: LibVlcFactory,
    private val credentialsStore: CredentialsStore,
    private val settingsRepository: SettingsRepository,
) : StreamProvider {
    override val type: StreamProviderType = StreamProviderType.RTSP

    override suspend fun resolveStream(camera: Camera): StreamSource =
        StreamSource(
            uri = camera.streamUrl,
            username = camera.username,
            // Password loaded only when stream starts.
            password = credentialsStore.getPassword(camera.passwordRef),
        )

    override suspend fun testConnection(camera: Camera): StreamConnectionResult {
        val uri = Uri.parse(camera.streamUrl)
        if (uri.scheme?.lowercase() != "rtsp") {
            return StreamConnectionResult.Failure("URL должен начинаться с rtsp://")
        }

        return withContext(Dispatchers.IO) {
            // Short LibVLC playback as connection probe.
            val settings = settingsRepository.settings.first()
            val libVlc = libVlcFactory.create(settings)
            val mediaPlayer = MediaPlayer(libVlc)
            val result = CompletableDeferred<StreamConnectionResult>()

            mediaPlayer.setEventListener { event ->
                when (event.type) {
                    MediaPlayer.Event.Playing -> result.complete(StreamConnectionResult.Success)
                    MediaPlayer.Event.EncounteredError -> {
                        result.complete(StreamConnectionResult.Failure("Ошибка подключения к потоку"))
                    }
                    MediaPlayer.Event.EndReached -> {
                        result.complete(StreamConnectionResult.Failure("Поток завершился"))
                    }
                }
            }

            val media = Media(libVlc, Uri.parse(camera.streamUrl)).apply {
                setHWDecoderEnabled(true, false)
            }
            mediaPlayer.media = media
            media.release()
            mediaPlayer.play()

            // No answer means timeout failure.
            val testResult = withTimeoutOrNull(TEST_TIMEOUT_MS) { result.await() }
                ?: StreamConnectionResult.Failure("Таймаут подключения")

            mediaPlayer.stop()
            mediaPlayer.release()
            libVlc.release()
            testResult
        }
    }

    private companion object {
        const val TEST_TIMEOUT_MS = 10_000L
    }
}

