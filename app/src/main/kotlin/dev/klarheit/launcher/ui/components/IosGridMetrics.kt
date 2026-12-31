package dev.klarheit.launcher.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import dev.klarheit.launcher.layout.COLUMNS
import dev.klarheit.launcher.layout.DOCK_SLOTS
import dev.klarheit.launcher.layout.PAGE_CELLS
import dev.klarheit.launcher.layout.ROWS
import kotlin.math.min

/**
 * Every pixel metric of the 5 × 4 home grid and the dock, derived from the safe
 * drawing area. No composable may hold a literal grid value.
 *
 * Normative sources: specs/006-home-grid-polish/contracts/home-polish-contract.md (G1–G9 grid,
 * D1–D4 dots), on top of specs/005-classic-ios-home-refresh/contracts/home-refresh-contract.md
 * (N1–N16, S8 dock slot) and specs/012-dock-divider/contracts/dock-divider-contract.md (G1–G4 dock
 * divider geometry; supersedes the 005 S1–S7 glass shelf). Row gap = top gap = column gap wherever it fits.
 */
@Immutable
data class IosGridMetrics(
    override val gridWidth: Float,
    override val gridHeight: Float,
    override val density: Float = 1f,
    override val fontScale: Float = 1f,
) : HomeGeometry {
    override val vertical: Boolean get() = false
    override val columns: Int get() = COLUMNS
    override val rows: Int get() = ROWS

    /** 006 G2: inset added on both sides, so the edge-to-icon margin is 1.5 × the 005 one. */
    val sideInset: Float = SIDE_INSET_RATIO * gridWidth

    /** N2 / G2: column pitch equals the dock cell width (feature 003 alignment). */
    val dockCellWidth: Float = (gridWidth - 2f * sideInset) / DOCK_SLOTS
    override val columnPitch: Float = dockCellWidth
    val gridLeft: Float = sideInset

    /** Label wrap width: slightly narrower than the column so labels keep clear of the screen edges. */
    override val labelWidth: Float = 0.94f * columnPitch

    /** 006 D1 (+25% over 005's 0.018) and D2 (−20% from 0.035). */
    override val dotDiameter: Float = 0.0225f * gridWidth
    val dotSpacing: Float = 0.028f * gridWidth

    /** N7 / N16. */
    val labelGap: Float = LABEL_GAP_DP * density
    val minGap: Float = 4f * density

    private val dockBottomPad: Float = 0.02f * gridHeight
    private val dotsGap: Float = 0.03f * gridHeight
    private val labelLineRatio: Float = LINE_HEIGHT * LABEL_FONT_RATIO

    /** N4 / G3: keeps every row, the dots and the labelled dock on screen. */
    val iconCap: Float = (
        (gridHeight - dockBottomPad - dotsGap - dotDiameter - TILES * minGap - TILES * labelGap) /
            (TILES * (1f + labelLineRatio * fontScale))
        ).coerceAtLeast(1f)

    /** N4 / G3: largest icon for which row gap = column gap still fits. */
    val equalCap: Float =
        (0.95f * gridHeight - dotDiameter - TILES * labelGap - minGap - ROWS * columnPitch) /
            (1f + TILES * labelLineRatio * fontScale)

    private val naturalIcon: Float = ICON_RATIO * columnPitch

    /** N3. equalCap only applies when keeping the gaps equal is realistic (portrait). */
    override val iconEdge: Float = run {
        val capped = min(naturalIcon, iconCap)
        val edge = if (equalCap >= 0.5f * naturalIcon) min(capped, equalCap) else capped
        edge.coerceAtLeast(1f)
    }

    /** N5 / N6. */
    override val labelFontSize: Float = LABEL_FONT_RATIO * iconEdge
    val labelLineHeight: Float = LINE_HEIGHT * labelFontSize
    private val labelBlock: Float = labelLineHeight * fontScale
    private val tile: Float = iconEdge + labelGap + labelBlock

    /** N13 / N15. */
    val dockIconTop: Float = gridHeight - dockBottomPad - labelBlock - labelGap - iconEdge
    val dotsBottom: Float = dockIconTop - dotsGap
    private val dotsTop: Float = dotsBottom - dotDiameter

    /**
     * 012 G1: top of the dock's glass divider, midway between [dotsBottom] and [dockIconTop]
     * (absolute, grid coordinates).
     */
    val dockDividerY: Float = dockIconTop - 0.5f * dotsGap

    /** 012 G1: where the dock's inner shadow reaches alpha 0: the dock icons' vertical middle. */
    val dockInsetBottomY: Float = dockIconTop + 0.5f * iconEdge

    /** N8 / N9 / N10 / N11. */
    val columnGap: Float = columnPitch - iconEdge
    val rowGap: Float = min(columnGap, (dotsTop - minGap - ROWS * tile) / ROWS)
    val firstRowTop: Float = rowGap
    override val rowPitch: Float = tile + rowGap

    /** Single-line clearance between a row's label and the next row's icon (= rowGap). */
    val labelClearance: Float = rowPitch - iconEdge - labelGap - labelBlock

    /** N12: bottom of the last row's label; the band below it stays empty. */
    val lastLabelBottom: Float = firstRowTop + ROWS * tile + (ROWS - 1) * rowGap

    /** Height of a dock slot: icon, gap and one label line (S8). */
    override val dockSlotHeight: Float = tile

    /** Compacts inter-dot spacing when needed so all page dots stay inside [gridWidth]. */
    override fun dotSpacingFor(pageCount: Int): Float {
        if (pageCount <= 1) return dotSpacing
        val maxSpacing = (gridWidth - pageCount * dotDiameter) / (pageCount - 1)
        return min(dotSpacing, maxSpacing).coerceAtLeast(2f * density)
    }

    /** Physical column for a logical cell; the fill order mirrors under RTL. */
    fun physicalColumn(index: Int, rtl: Boolean = false): Int {
        val column = index % COLUMNS
        return if (rtl) COLUMNS - 1 - column else column
    }

    override fun cellLeft(index: Int, rtl: Boolean): Float =
        gridLeft + physicalColumn(index, rtl) * columnPitch

    override fun cellTop(index: Int): Float = firstRowTop + (index / COLUMNS) * rowPitch

    override fun iconLeft(index: Int, rtl: Boolean): Float =
        cellLeft(index, rtl) + (columnPitch - iconEdge) / 2f

    fun iconTop(index: Int): Float = cellTop(index)

    fun cellRect(index: Int, rtl: Boolean = false): Rect = Rect(
        left = cellLeft(index, rtl),
        top = cellTop(index),
        right = cellLeft(index, rtl) + columnPitch,
        bottom = cellTop(index) + rowPitch,
    )

    fun dockCellLeft(slot: Int, rtl: Boolean = false): Float {
        val physical = if (rtl) DOCK_SLOTS - 1 - slot else slot
        return sideInset + physical * dockCellWidth
    }

    fun dockIconLeft(slot: Int, rtl: Boolean = false): Float =
        dockCellLeft(slot, rtl) + (dockCellWidth - iconEdge) / 2f

    override fun cellAt(x: Float, y: Float, rtl: Boolean): Int? {
        // G9: x within sideInset of either edge maps to the outer column.
        if (x < 0f || x > gridWidth) return null
        if (y < firstRowTop || y > firstRowTop + ROWS * rowPitch) return null
        // G9: x is measured from the inset.
        val physical = ((x - gridLeft) / columnPitch).toInt().coerceIn(0, COLUMNS - 1)
        val column = if (rtl) COLUMNS - 1 - physical else physical
        val row = ((y - firstRowTop) / rowPitch).toInt().coerceIn(0, ROWS - 1)
        return row * COLUMNS + column
    }

    /** S8: the dock hit area covers the icon and its label. */
    override fun dockSlotAt(x: Float, y: Float, rtl: Boolean): Int? {
        if (x < 0f || x > gridWidth) return null
        if (y < dockIconTop || y > dockIconTop + dockSlotHeight) return null
        // G9: subtract the inset; x within it of either edge maps to the outer slot.
        val physical = ((x - sideInset) / dockCellWidth).toInt().coerceIn(0, DOCK_SLOTS - 1)
        return if (rtl) DOCK_SLOTS - 1 - physical else physical
    }

    fun isInDock(y: Float): Boolean = y >= dockIconTop

    val gridBottom: Float get() = firstRowTop + ROWS * rowPitch
    override val cellCount: Int get() = PAGE_CELLS

    // 013 HomeGeometry: the dock is a row whose container starts at the dock icons' top.
    override val dockSlotWidth: Float get() = dockCellWidth
    override fun dockOriginX(rtl: Boolean): Float = 0f
    override val dockOriginY: Float get() = dockIconTop
    override val dockContainerWidth: Float get() = gridWidth
    override val dockContainerHeight: Float get() = dockSlotHeight
    override fun dockSlotLeft(slot: Int, rtl: Boolean): Float = dockCellLeft(slot, rtl)
    override fun dockSlotTop(slot: Int): Float = 0f

    /** The band between the last grid row and the dock (contract §2 "long-press empty area"). */
    override fun emptyBands(rtl: Boolean): List<Rect> =
        listOf(Rect(0f, gridBottom, gridWidth, gridBottom + (dockIconTop - gridBottom).coerceAtLeast(0f)))

    companion object {
        /** iPhone OS 1: a 57 pt icon in an 80 pt column. */
        const val ICON_RATIO: Float = 0.7125f
        /** N7, raised from 4 dp to 6 dp by the 006 elevation follow-up (2026-12-11). */
        const val LABEL_GAP_DP: Float = 6f

        /** 006 G6 (was 0.178 in 005). */
        const val LABEL_FONT_RATIO: Float = 0.164f

        /** 006 G2: `0.018 / 0.928`, so `sideInset + 0.14375 × pitch = 1.5 × 0.14375 × W/4`. */
        const val SIDE_INSET_RATIO: Float = 0.0194f

        /** G3: the grid rows plus the dock row. */
        private const val TILES: Float = (ROWS + 1).toFloat()
        const val LINE_HEIGHT: Float = 1.18f

        /** T2: iOS-style pressed darkening on the icon tile. */
        const val PRESSED_SCRIM_ALPHA: Float = 0.35f
    }
}
