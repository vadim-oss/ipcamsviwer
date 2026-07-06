package ua.vadimoss.ipcamsviewer.presentation.main

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.Gravity
import android.view.SurfaceView
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IVLCVout
import org.videolan.libvlc.interfaces.IMedia
import ua.vadimoss.ipcamsviewer.AppContainer
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.StreamSource
import ua.vadimoss.ipcamsviewer.domain.model.StreamState

@Composable
fun VlcPlayerView(
    camera: Camera,
    settings: AppSettings,
    onStateChanged: (StreamState) -> Unit,
    onVideoMetricsChanged: (VideoMetrics) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = remember(context) { AppContainer.get(context) }
    val scope = rememberCoroutineScope()
    var videoContainer by remember { mutableStateOf<AspectFitVideoContainer?>(null) }
    val source by produceState<StreamSource?>(initialValue = null, camera) {
        value = container.streamProviderRegistry.get(camera.providerType).resolveStream(camera)
    }

    Log.d(TAG, "debug marker=vout-layout-metrics-v2")
    Log.d(TAG, "compose camera=${camera.id} name=${camera.name}")

    // Native surface wrapper with fit-center logic.
    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            AspectFitVideoContainer(viewContext, camera.id).also { videoContainer = it }
        },
    )

    DisposableEffect(videoContainer, source, settings) {
        val view = videoContainer
        val currentSource = source
        if (view == null || currentSource == null) {
            Log.d(TAG, "wait surface/source camera=${camera.id} hasView=${view != null} hasSource=${currentSource != null}")
            return@DisposableEffect onDispose {}
        }

        Log.d(TAG, "create player camera=${camera.id} url=${currentSource.uri}")
        val libVlc = container.libVlcFactory.create(settings)
        val mediaPlayer = MediaPlayer(libVlc)
        var reconnectJob: Job? = null
        var activeMedia: Media? = null
        var lastMetrics: VideoMetrics? = null

        fun emitMetricsIfChanged(metrics: VideoMetrics, source: String) {
            if (metrics.width <= 0 || metrics.height <= 0) {
                Log.d(TAG, "metrics skip zero camera=${camera.id} source=$source $metrics")
                return
            }
            if (metrics == lastMetrics) {
                Log.d(TAG, "metrics same camera=${camera.id} source=$source $metrics ratio=${metrics.displayAspectRatio}")
                return
            }

            // Re-fit video and let grid recalc spans.
            Log.d(TAG, "metrics changed camera=${camera.id} source=$source $metrics ratio=${metrics.displayAspectRatio}")
            lastMetrics = metrics
            view.setVideoMetrics(metrics)
            onVideoMetricsChanged(metrics)
        }

        fun emitTrackMetricsIfChanged() {
            val track = mediaPlayer.currentVideoTrack
            if (track == null) {
                Log.d(TAG, "metrics missing camera=${camera.id}")
                return
            }
            emitMetricsIfChanged(
                metrics = VideoMetrics(
                    width = track.width,
                    height = track.height,
                    sarNum = track.sarNum,
                    sarDen = track.sarDen,
                ),
                source = "track",
            )
        }

        fun emitMediaTrackMetricsIfChanged(media: Media, source: String) {
            val trackCount = media.trackCount
            Log.d(TAG, "media tracks camera=${camera.id} source=$source count=$trackCount parsed=${media.isParsed}")
            for (index in 0 until trackCount) {
                val track = media.getTrack(index)
                if (track is IMedia.VideoTrack) {
                    emitMetricsIfChanged(
                        metrics = VideoMetrics(
                            width = track.width,
                            height = track.height,
                            sarNum = track.sarNum,
                            sarDen = track.sarDen,
                        ),
                        source = "$source/mediaTrack",
                    )
                }
            }
        }

        fun play() {
            // New media for each reconnect attempt.
            Log.d(TAG, "play camera=${camera.id}")
            onStateChanged(StreamState.Connecting)
            activeMedia?.setEventListener(null)
            activeMedia?.release()
            val media = Media(libVlc, Uri.parse(currentSource.uri)).apply {
                setHWDecoderEnabled(true, false)
                currentSource.username?.takeIf { it.isNotBlank() }?.let { addOption(":rtsp-user=$it") }
                currentSource.password?.takeIf { it.isNotBlank() }?.let { addOption(":rtsp-pwd=$it") }
            }
            activeMedia = media
            media.setEventListener { event ->
                if (event.type == IMedia.Event.ParsedChanged) {
                    Log.d(TAG, "media parsed camera=${camera.id} status=${event.parsedStatus}")
                    emitMediaTrackMetricsIfChanged(media, "parsed")
                }
            }
            mediaPlayer.media = media
            // Parse network metadata if LibVLC player track stays 0x0.
            media.parseAsync(IMedia.Parse.ParseNetwork, MEDIA_PARSE_TIMEOUT_MS)
            mediaPlayer.play()
        }

        fun reconnect() {
            if (reconnectJob?.isActive == true) return
            Log.d(TAG, "reconnect start camera=${camera.id}")
            reconnectJob = scope.launch {
                onStateChanged(StreamState.Reconnecting)
                // Simple backoff, max 30 sec.
                val delays = listOf(1_000L, 2_000L, 5_000L, 10_000L, 30_000L)
                var attempt = 0
                while (true) {
                    delay(delays.getOrElse(attempt) { delays.last() })
                    Log.d(TAG, "reconnect attempt camera=${camera.id} attempt=$attempt")
                    mediaPlayer.stop()
                    play()
                    attempt += 1
                }
            }
        }

        // Attach player to current Android surface.
        view.onContainerSizeChanged = { width, height ->
            Log.d(TAG, "vout window camera=${camera.id} ${width}x$height")
            mediaPlayer.vlcVout.setWindowSize(width, height)
        }
        mediaPlayer.vlcVout.setVideoView(view.surfaceView)
        mediaPlayer.vlcVout.setWindowSize(view.width, view.height)
        mediaPlayer.vlcVout.attachViews(
            IVLCVout.OnNewVideoLayoutListener { _, width, height, visibleWidth, visibleHeight, sarNum, sarDen ->
                Log.d(
                    TAG,
                    "layout callback camera=${camera.id} video=${width}x$height visible=${visibleWidth}x$visibleHeight sar=${sarNum}/$sarDen",
                )
                // Visible size is better for aspect if LibVLC provides it.
                emitMetricsIfChanged(
                    metrics = VideoMetrics(
                        width = visibleWidth.takeIf { it > 0 } ?: width,
                        height = visibleHeight.takeIf { it > 0 } ?: height,
                        sarNum = sarNum,
                        sarDen = sarDen,
                    ),
                    source = "vout",
                )
            },
        )
        mediaPlayer.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    Log.d(TAG, "event Playing camera=${camera.id}")
                    reconnectJob?.cancel()
                    emitTrackMetricsIfChanged()
                    onStateChanged(StreamState.Playing)
                }
                MediaPlayer.Event.Vout -> {
                    Log.d(TAG, "event Vout camera=${camera.id} vout=${event.voutCount}")
                    emitTrackMetricsIfChanged()
                }
                MediaPlayer.Event.EncounteredError -> {
                    Log.d(TAG, "event Error camera=${camera.id}")
                    onStateChanged(StreamState.Error("Поток недоступен"))
                    reconnect()
                }
                MediaPlayer.Event.EndReached -> {
                    Log.d(TAG, "event End camera=${camera.id}")
                    reconnect()
                }
            }
        }
        play()

        val metricsPollJob = scope.launch {
            // Some streams expose size only after playback starts.
            while (true) {
                delay(METRICS_POLL_MS)
                Log.d(TAG, "metrics poll camera=${camera.id}")
                emitTrackMetricsIfChanged()
            }
        }

        onDispose {
            // Release native VLC resources with tile.
            Log.d(TAG, "dispose player camera=${camera.id}")
            view.onContainerSizeChanged = null
            metricsPollJob.cancel()
            reconnectJob?.cancel()
            mediaPlayer.setEventListener(null)
            mediaPlayer.stop()
            mediaPlayer.vlcVout.detachViews()
            mediaPlayer.release()
            activeMedia?.setEventListener(null)
            activeMedia?.release()
            libVlc.release()
            onStateChanged(StreamState.Stopped)
        }
    }
}

private class AspectFitVideoContainer(
    context: Context,
    private val cameraId: Long,
) : FrameLayout(context) {
    val surfaceView = SurfaceView(context)
    var onContainerSizeChanged: ((Int, Int) -> Unit)? = null
    private var metrics: VideoMetrics? = null

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        addView(
            surfaceView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER),
        )
    }

    fun setVideoMetrics(metrics: VideoMetrics) {
        Log.d(TAG, "surface metrics camera=$cameraId $metrics ratio=${metrics.displayAspectRatio}")
        this.metrics = metrics
        updateSurfaceSize()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        Log.d(TAG, "container size camera=$cameraId ${width}x$height old=${oldWidth}x$oldHeight")
        if (width > 0 && height > 0) {
            onContainerSizeChanged?.invoke(width, height)
        }
        updateSurfaceSize()
    }

    private fun updateSurfaceSize() {
        val containerWidth = width
        val containerHeight = height
        if (containerWidth <= 0 || containerHeight <= 0) {
            Log.d(TAG, "surface skip size camera=$cameraId container=${containerWidth}x$containerHeight")
            return
        }

        val ratio = metrics?.displayAspectRatio?.takeIf { it > 0f }
        val params = surfaceView.layoutParams as LayoutParams
        if (ratio == null) {
            params.width = LayoutParams.MATCH_PARENT
            params.height = LayoutParams.MATCH_PARENT
            params.gravity = Gravity.CENTER
            surfaceView.layoutParams = params
            Log.d(TAG, "surface match parent camera=$cameraId container=${containerWidth}x$containerHeight no metrics")
            return
        }

        val containerRatio = containerWidth.toFloat() / containerHeight.toFloat()
        if (ratio > containerRatio) {
            params.width = containerWidth
            params.height = (containerWidth / ratio).toInt()
        } else {
            params.height = containerHeight
            params.width = (containerHeight * ratio).toInt()
        }
        // Center black bars if needed.
        params.gravity = Gravity.CENTER
        surfaceView.layoutParams = params
        Log.d(
            TAG,
            "surface fit camera=$cameraId container=${containerWidth}x$containerHeight surface=${params.width}x${params.height} ratio=$ratio",
        )
    }
}

private const val METRICS_POLL_MS = 1_000L
private const val MEDIA_PARSE_TIMEOUT_MS = 5_000
private const val TAG = "ViewerVideosDimentions.Player"

