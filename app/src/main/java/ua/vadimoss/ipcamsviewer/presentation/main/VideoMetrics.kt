package ua.vadimoss.ipcamsviewer.presentation.main

import android.util.Log
import ua.vadimoss.ipcamsviewer.domain.model.CameraLayoutMode

data class VideoMetrics(
    val width: Int,
    val height: Int,
    val sarNum: Int = 1,
    val sarDen: Int = 1,
) {
    val displayAspectRatio: Float
        get() {
            if (width <= 0 || height <= 0) return 0f
            val safeSarNum = sarNum.takeIf { it > 0 } ?: 1
            val safeSarDen = sarDen.takeIf { it > 0 } ?: 1
            // SAR changes real display width.
            return (width.toFloat() * safeSarNum.toFloat()) / (height.toFloat() * safeSarDen.toFloat())
        }
}

data class StreamTileSpan(
    val rowSpan: Int = 1,
    val columnSpan: Int = 1,
) {
    companion object {
        val Single = StreamTileSpan()
    }
}

object StreamLayoutAnalyzer {
    fun spanForOverride(layoutMode: CameraLayoutMode): StreamTileSpan? =
        when (layoutMode) {
            CameraLayoutMode.AUTO -> null
            CameraLayoutMode.SINGLE -> StreamTileSpan.Single
            CameraLayoutMode.TALL_TWO_CELLS -> StreamTileSpan(rowSpan = 2, columnSpan = 1)
            CameraLayoutMode.WIDE_TWO_CELLS -> StreamTileSpan(rowSpan = 1, columnSpan = 2)
        }

    fun analyze(metrics: VideoMetrics?): StreamTileSpan {
        val ratio = metrics?.displayAspectRatio ?: run {
            Log.d(TAG, "span single no metrics")
            return StreamTileSpan.Single
        }
        if (ratio <= 0f) {
            Log.d(TAG, "span single bad ratio metrics=$metrics")
            return StreamTileSpan.Single
        }

        val span = when {
            // Very wide composite, two cells in one row.
            ratio >= WIDE_TWO_CELL_RATIO -> StreamTileSpan(rowSpan = 1, columnSpan = 2)
            // Tall-ish composite, two cells in one column.
            ratio <= TALL_TWO_CELL_RATIO -> StreamTileSpan(rowSpan = 2, columnSpan = 1)
            else -> StreamTileSpan.Single
        }
        Log.d(TAG, "span metrics=$metrics ratio=$ratio span=${span.rowSpan}x${span.columnSpan}")
        return span
    }

    private const val WIDE_TWO_CELL_RATIO = 4.2f
    private const val TALL_TWO_CELL_RATIO = 1.05f
    private const val TAG = "ViewerVideosDimentions.Layout"
}

