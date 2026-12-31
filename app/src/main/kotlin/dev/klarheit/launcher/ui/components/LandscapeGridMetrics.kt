package dev.klarheit.launcher.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import dev.klarheit.launcher.layout.DOCK_SLOTS
import dev.klarheit.launcher.ui.components.IosGridMetrics.Companion.ICON_RATIO
import dev.klarheit.launcher.ui.components.IosGridMetrics.Companion.LABEL_FONT_RATIO
import dev.klarheit.launcher.ui.components.IosGridMetrics.Companion.LABEL_GAP_DP
import dev.klarheit.launcher.ui.components.IosGridMetrics.Companion.LINE_HEIGHT
import dev.klarheit.launcher.ui.components.IosGridMetrics.Companion.SIDE_INSET_RATIO
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 013 landscape home geometry (research R3/R10, data-model.md §2, contract L1–L8): a 4-slot dock column
 * at the start edge, the vertical glass divider, a vertical line of page dots, then a grid of 4 rows ×
 * [columns] (4–6) columns. Sizes come from the portrait metrics of the same device
 * ([windowShortSide] wide, [windowLongSide] tall, the full window), so icons, labels and dots keep their
 * portrait size. All x values are computed left-to-right; [mirrorX] gives the RTL position.
 */
@Immutable
data class LandscapeGridMetrics(
    /** Safe-area width (W) and height (H) in px. */
    override val gridWidth: Float,
    override val gridHeight: Float,
    /** The full window's short side (S) and long side in px, before safe-area padding. */
    val windowShortSide: Float,
    val windowLongSide: Float = gridWidth,
    override val density: Float = 1f,
    override val fontScale: Float = 1f,
    /** Test hook: force a column count instead of the L1 rule. */
    val forcedColumns: Int? = null,
) : HomeGeometry {
    override val vertical: Boolean get() = true

    /** The device's portrait metrics: the "standard icon size and spacing" of FR-004. */
    val reference: IosGridMetrics = IosGridMetrics(
        gridWidth = windowShortSide,
        gridHeight = max(windowLongSide, windowShortSide),
        density = density,
        fontScale = fontScale,
    )

    val sideInset: Float = SIDE_INSET_RATIO * gridHeight
    private val labelGap: Float = LABEL_GAP_DP * density
    private val minGap: Float = 4f * density
    private val labelLineRatio: Float = LINE_HEIGHT * LABEL_FONT_RATIO

    // ---- dock column, divider and dots (R3, R10) ----
    override val dockSlotWidth: Float = reference.columnPitch
    val dotsGap: Float = 0.03f * gridWidth
    val dockDividerX: Float = sideInset + dockSlotWidth + 0.5f * dotsGap
    override val dotDiameter: Float = 0.0225f * windowShortSide
    val dotSpacing: Float = 0.028f * windowShortSide
    val dotsCentreX: Float = dockDividerX + 0.5f * dotsGap + 0.5f * dotDiameter

    /** 012 counterpart of `dockInsetBottomY`: the inner shadow ends at the dock icons' horizontal middle. */
    val dockInsetX: Float = sideInset + 0.5f * dockSlotWidth

    // ---- grid area ----
    val gridAreaLeft: Float = dotsCentreX + 0.5f * dotDiameter + 0.5f * dotsGap
    val gridAreaRight: Float = gridWidth - sideInset
    private val areaWidth: Float = (gridAreaRight - gridAreaLeft).coerceAtLeast(1f)

    override val columns: Int = forcedColumns
        ?: floor(areaWidth / reference.columnPitch).toInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    override val rows: Int get() = ROWS
    override val cellCount: Int get() = ROWS * columns
    override val columnPitch: Float = areaWidth / columns

    private val minRowGap: Float = max(minGap, 0.03f * gridHeight)

    /** Largest icon for which 4 labelled rows and 5 minimum gaps fit the safe height. */
    private val heightCap: Float =
        (gridHeight - (ROWS + 1) * minRowGap - ROWS * labelGap) / (ROWS * (1f + labelLineRatio * fontScale))

    override val iconEdge: Float = minOf(reference.iconEdge, heightCap, ICON_RATIO * columnPitch).coerceAtLeast(1f)
    override val labelFontSize: Float = LABEL_FONT_RATIO * iconEdge
    private val labelBlock: Float = LINE_HEIGHT * labelFontSize * fontScale
    private val tile: Float = iconEdge + labelGap + labelBlock
    override val labelWidth: Float = 0.94f * min(columnPitch, dockSlotWidth)

    /** Five equal gaps: above, between and below the 4 rows, so the rows are vertically centred. */
    val rowGap: Float = ((gridHeight - ROWS * tile) / (ROWS + 1)).coerceAtLeast(0f)
    override val rowPitch: Float = tile + rowGap
    override val dockSlotHeight: Float = tile

    fun mirrorX(x: Float, rtl: Boolean): Float = if (rtl) gridWidth - x else x

    override fun cellLeft(index: Int, rtl: Boolean): Float {
        val left = gridAreaLeft + (index % columns) * columnPitch
        return if (rtl) gridWidth - left - columnPitch else left
    }

    override fun cellTop(index: Int): Float = rowGap + (index / columns) * rowPitch

    override fun cellAt(x: Float, y: Float, rtl: Boolean): Int? {
        val lx = mirrorX(x, rtl)
        // G9 counterpart: x up to the safe edge maps to the outer column.
        if (lx < gridAreaLeft || lx > gridWidth) return null
        if (y < 0f || y > gridHeight) return null
        val column = ((lx - gridAreaLeft) / columnPitch).toInt().coerceIn(0, columns - 1)
        val row = ((y - rowGap) / rowPitch).toInt().coerceIn(0, ROWS - 1)
        return row * columns + column
    }

    override fun dockOriginX(rtl: Boolean): Float =
        if (rtl) gridWidth - sideInset - dockSlotWidth else sideInset
    override val dockOriginY: Float get() = 0f
    override val dockContainerWidth: Float get() = dockSlotWidth
    override val dockContainerHeight: Float get() = gridHeight
    override fun dockSlotLeft(slot: Int, rtl: Boolean): Float = 0f
    override fun dockSlotTop(slot: Int): Float = cellTop(slot * columns)

    override fun dockSlotAt(x: Float, y: Float, rtl: Boolean): Int? {
        val lx = mirrorX(x, rtl)
        // The inset at the start edge maps to the column, like portrait's G9 edge rule.
        if (lx < 0f || lx > sideInset + dockSlotWidth) return null
        if (y < 0f || y > gridHeight) return null
        return ((y - rowGap) / rowPitch).toInt().coerceIn(0, DOCK_SLOTS - 1)
    }

    override fun dotSpacingFor(pageCount: Int): Float {
        if (pageCount <= 1) return dotSpacing
        val maxSpacing = (gridHeight - pageCount * dotDiameter) / (pageCount - 1)
        return min(dotSpacing, maxSpacing).coerceAtLeast(2f * density)
    }

    /** The strip between the dock column and the grid area (divider and dots), full height. */
    override fun emptyBands(rtl: Boolean): List<Rect> {
        val left = sideInset + dockSlotWidth
        val right = gridAreaLeft
        return listOf(
            if (rtl) Rect(gridWidth - right, 0f, gridWidth - left, gridHeight) else Rect(left, 0f, right, gridHeight),
        )
    }

    companion object {
        const val ROWS: Int = 4
        const val MIN_COLUMNS: Int = 4
        const val MAX_COLUMNS: Int = 6
    }
}
