package dev.klarheit.launcher.layout

const val COLUMNS = 4
/** 006 G1: five rows (cells 16–19 are row 5). */
const val ROWS = 5
const val PAGE_CELLS = COLUMNS * ROWS
const val DOCK_SLOTS = 4
const val FOLDER_COLUMNS = 3
const val FOLDER_ROWS = 3
const val FOLDER_CELLS = FOLDER_COLUMNS * FOLDER_ROWS

/** Single row-major ordering shared by the engine, the renderer and hit-testing. */
object CellIndex {
    fun row(index: Int): Int = index / COLUMNS

    fun column(index: Int): Int = index % COLUMNS

    fun index(row: Int, column: Int): Int = row * COLUMNS + column

    fun isGridCell(index: Int): Boolean = index in 0 until PAGE_CELLS

    fun isFolderCell(index: Int): Boolean = index in 0 until FOLDER_CELLS

    /** Mirrors a cell horizontally for RTL layouts. */
    fun mirror(index: Int): Int = index(row(index), COLUMNS - 1 - column(index))
}
