package ua.vadimoss.ipcamsviewer.data.stream

import android.content.Context
import org.videolan.libvlc.LibVLC
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings

class LibVlcFactory(
    private val context: Context,
) {
    fun create(settings: AppSettings): LibVLC {
        // One place for VLC runtime options.
        val options = buildList {
            add("--network-caching=${settings.networkCachingMs}")
            add("--live-caching=${settings.networkCachingMs}")
            add("--clock-jitter=0")
            add("--drop-late-frames")
            add("--skip-frames")
            if (settings.rtspOverTcp) {
                add("--rtsp-tcp")
            }
        }
        return LibVLC(context.applicationContext, ArrayList(options))
    }
}

