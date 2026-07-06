package ua.vadimoss.ipcamsviewer.domain.model

enum class GridMode(val cells: Int) {
    ONE(1),
    TWO(2),
    FOUR(4),
    SIX(6),
    NINE(9);

    companion object {
        fun fromCells(cells: Int): GridMode = entries.firstOrNull { it.cells == cells } ?: FOUR
    }
}

