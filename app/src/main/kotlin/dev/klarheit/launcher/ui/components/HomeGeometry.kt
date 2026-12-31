package dev.klarheit.launcher.ui.components

import androidx.compose.ui.geometry.Rect

/**
 * 013 (research R2, data-model.md §2): one geometry API for placing and hit-testing the home grid,
 * the dock, the divider and the dots, implemented by the portrait [IosGridMetrics] (values unchanged)
 * and the landscape [LandscapeGridMetrics]. All values are pixels in safe-area coordinates; `rtl`
 * mirrors x.
 *
 * The dock is laid out in a container whose top-left corner is at ([dockOriginX], [dockOriginY]);
 * [dockSlotLeft] and [dockSlotTop] are relative to that container. Portrait: origin (0, dockIconTop),
 * slot y 0; landscape: a column at the start edge whose slot k top equals grid row k's top.
 */
sealed interface HomeGeometry {
    val gridWidth: Float
    val gridHeight: Float
    val density: Float
    val fontScale: Float

    /** True for the landscape arrangement: dock column, vertical divider, dots and paging. */
    val vertical: Boolean

    val columns: Int
    val rows: Int
    val cellCount: Int

    val iconEdge: Float
    val labelWidth: Float
    val labelFontSize: Float
    val columnPitch: Float
    val rowPitch: Float

    fun cellLeft(index: Int, rtl: Boolean = false): Float
    fun cellTop(index: Int): Float
    fun iconLeft(index: Int, rtl: Boolean = false): Float = cellLeft(index, rtl) + (columnPitch - iconEdge) / 2f

    /** The cell under (x, y), or null when the point is outside the grid area. */
    fun cellAt(x: Float, y: Float, rtl: Boolean = false): Int?

    /** Size of one dock slot (icon, gap and label line). */
    val dockSlotWidth: Float
    val dockSlotHeight: Float

    /** Dock container origin (absolute) and size. */
    fun dockOriginX(rtl: Boolean = false): Float
    val dockOriginY: Float
    val dockContainerWidth: Float
    val dockContainerHeight: Float

    /** Slot position relative to the dock container. */
    fun dockSlotLeft(slot: Int, rtl: Boolean = false): Float
    fun dockSlotTop(slot: Int): Float

    /** Absolute top-left of a dock slot's icon. */
    fun dockSlotIconLeft(slot: Int, rtl: Boolean = false): Float =
        dockOriginX(rtl) + dockSlotLeft(slot, rtl) + (dockSlotWidth - iconEdge) / 2f
    fun dockSlotIconTop(slot: Int): Float = dockOriginY + dockSlotTop(slot)

    /** The dock slot under (x, y) (absolute), or null. */
    fun dockSlotAt(x: Float, y: Float, rtl: Boolean = false): Int?

    val dotDiameter: Float
    fun dotSpacingFor(pageCount: Int): Float

    /** Empty-space areas (absolute) that take taps and long-presses besides empty cells. */
    fun emptyBands(rtl: Boolean = false): List<Rect>
}
