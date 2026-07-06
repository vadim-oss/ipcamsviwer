package ua.vadimoss.ipcamsviewer.presentation.main

import android.util.Log
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.GridMode

data class CameraGridLayout(
    val rows: Int,
    val columns: Int,
    val pageIndex: Int,
    val pageCount: Int,
    val items: List<CameraGridLayoutItem>,
)

data class CameraGridLayoutItem(
    val camera: Camera?,
    val startRow: Int,
    val startColumn: Int,
    val rowSpan: Int,
    val columnSpan: Int,
)

object CameraGridLayoutCalculator {
    fun calculate(
        gridMode: GridMode,
        cameras: List<Camera>,
        spans: Map<Long, StreamTileSpan>,
        pageIndex: Int,
    ): CameraGridLayout {
        // One place for grid shape logic.
        val columns = when (gridMode) {
            GridMode.ONE -> 1
            GridMode.TWO -> 2
            GridMode.FOUR -> 2
            GridMode.SIX -> 3
            GridMode.NINE -> 3
        }
        val rows = when (gridMode) {
            GridMode.ONE -> 1
            GridMode.TWO -> 1
            GridMode.FOUR -> 2
            GridMode.SIX -> 2
            GridMode.NINE -> 3
        }

        val pages = buildPages(
            cameras = cameras,
            spans = spans,
            rows = rows,
            columns = columns,
        )
        val safePageIndex = pageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        Log.d(
            TAG,
            "layout grid=$gridMode rows=$rows columns=$columns cameras=${cameras.size} pages=${pages.size} page=$safePageIndex",
        )

        return CameraGridLayout(
            rows = rows,
            columns = columns,
            pageIndex = safePageIndex,
            pageCount = pages.size.coerceAtLeast(1),
            items = pages.getOrElse(safePageIndex) { emptyList() }.withEmptySlots(rows, columns),
        )
    }

    private fun buildPages(
        cameras: List<Camera>,
        spans: Map<Long, StreamTileSpan>,
        rows: Int,
        columns: Int,
    ): List<List<CameraGridLayoutItem>> {
        if (cameras.isEmpty()) return listOf(emptyList())

        val pages = mutableListOf<List<CameraGridLayoutItem>>()
        var occupied = createOccupancy(rows, columns)
        val currentItems = mutableListOf<CameraGridLayoutItem>()

        cameras.forEach { camera ->
            val span = spans[camera.id].orSingle().fitInto(rows, columns)
            var slot = findSlot(occupied, rows, columns, span)

            if (slot == null && currentItems.isNotEmpty()) {
                Log.d(TAG, "new page before camera=${camera.id}")
                pages += currentItems.toList()
                currentItems.clear()
                occupied = createOccupancy(rows, columns)
                slot = findSlot(occupied, rows, columns, span)
            }

            val safeSlot = slot ?: GridSlot(row = 0, column = 0)
            Log.d(
                TAG,
                "place camera=${camera.id} row=${safeSlot.row} col=${safeSlot.column} span=${span.rowSpan}x${span.columnSpan}",
            )
            markOccupied(occupied, safeSlot, span)
            currentItems += CameraGridLayoutItem(
                camera = camera,
                startRow = safeSlot.row,
                startColumn = safeSlot.column,
                rowSpan = span.rowSpan,
                columnSpan = span.columnSpan,
            )
        }

        pages += currentItems.toList()
        return pages
    }

    private fun List<CameraGridLayoutItem>.withEmptySlots(
        rows: Int,
        columns: Int,
    ): List<CameraGridLayoutItem> {
        val occupied = createOccupancy(rows, columns)
        forEach { item ->
            markOccupied(
                occupied = occupied,
                slot = GridSlot(item.startRow, item.startColumn),
                span = StreamTileSpan(item.rowSpan, item.columnSpan),
            )
        }

        val emptyItems = buildList {
            for (row in 0 until rows) {
                for (column in 0 until columns) {
                    if (!occupied[row][column]) {
                        add(
                            CameraGridLayoutItem(
                                camera = null,
                                startRow = row,
                                startColumn = column,
                                rowSpan = 1,
                                columnSpan = 1,
                            ),
                        )
                    }
                }
            }
        }

        return this + emptyItems
    }

    private fun findSlot(
        occupied: Array<BooleanArray>,
        rows: Int,
        columns: Int,
        span: StreamTileSpan,
    ): GridSlot? {
        for (row in 0..(rows - span.rowSpan)) {
            for (column in 0..(columns - span.columnSpan)) {
                if (canPlace(occupied, row, column, span)) {
                    return GridSlot(row, column)
                }
            }
        }
        return null
    }

    private fun canPlace(
        occupied: Array<BooleanArray>,
        startRow: Int,
        startColumn: Int,
        span: StreamTileSpan,
    ): Boolean {
        for (row in startRow until startRow + span.rowSpan) {
            for (column in startColumn until startColumn + span.columnSpan) {
                if (occupied[row][column]) return false
            }
        }
        return true
    }

    private fun markOccupied(
        occupied: Array<BooleanArray>,
        slot: GridSlot,
        span: StreamTileSpan,
    ) {
        for (row in slot.row until slot.row + span.rowSpan) {
            for (column in slot.column until slot.column + span.columnSpan) {
                occupied[row][column] = true
            }
        }
    }

    private fun createOccupancy(rows: Int, columns: Int): Array<BooleanArray> =
        Array(rows) { BooleanArray(columns) }

    private fun StreamTileSpan?.orSingle(): StreamTileSpan = this ?: StreamTileSpan.Single

    private fun StreamTileSpan.fitInto(rows: Int, columns: Int): StreamTileSpan =
        StreamTileSpan(
            rowSpan = rowSpan.coerceIn(1, rows),
            columnSpan = columnSpan.coerceIn(1, columns),
        )

    private data class GridSlot(
        val row: Int,
        val column: Int,
    )

    private const val TAG = "ViewerVideosDimentions.Layout"
}

