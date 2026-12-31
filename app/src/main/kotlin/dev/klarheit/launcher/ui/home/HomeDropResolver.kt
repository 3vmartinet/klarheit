package dev.klarheit.launcher.ui.home

import androidx.compose.ui.geometry.Offset
import dev.klarheit.launcher.layout.LandscapePages
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.ui.components.HomeGeometry

/**
 * 006 T008: maps a pointer in root coordinates to the home grid cell or dock slot
 * under it, and a finished drag to its drop target. Shared by home-grid and
 * folder-source drags so both follow the same rules (research §R4).
 */
class HomeDropResolver(
    val metrics: HomeGeometry,
    /** Root position of the grid surface's top-left corner. */
    val gridOrigin: Offset,
    val rtl: Boolean,
    /** 013: the landscape page mapping; null in portrait. */
    val landscapePages: LandscapePages? = null,
    /** 013: the pager page currently shown (a landscape index in landscape), for [hover] without a page. */
    val visiblePage: () -> Int = { 0 },
) {
    /**
     * 013 (research R6, contract M3/M7): the portrait page, cell or dock slot under [pointer] while the
     * pager shows [page] (a landscape page index in landscape). Unmapped landscape cells are no target.
     */
    fun hover(pointer: Offset, page: Int): Hover {
        val local = pointer - gridOrigin
        val dockSlot = metrics.dockSlotAt(local.x, local.y, rtl)
        val pages = landscapePages
        val portraitPage = pages?.portraitPageOf(page) ?: page
        val shown = if (dockSlot == null) metrics.cellAt(local.x, local.y, rtl) else null
        val cell = if (pages == null || shown == null) shown else pages.portraitCellOf(page, shown)
        return Hover(cell = cell, dockSlot = dockSlot, page = portraitPage)
    }

    /** The cell or dock slot under [pointer] on the visible page; at most one of the two is set. */
    fun hover(pointer: Offset): Hover = hover(pointer, visiblePage())

    /** The drop target of [drag] when the visible home page is [page]; null when none. */
    fun dropTarget(drag: DragState?, page: Int): SlotLocation? = when {
        drag == null -> null
        drag.isOverDock -> drag.hoveredDockSlot?.let(SlotLocation::DockSlot)
        drag.hoveredCell != null -> SlotLocation.Page(
            pageIndex = drag.hoveredPage ?: page,
            cell = drag.hoveredCell,
        )

        else -> null
    }

    data class Hover(val cell: Int?, val dockSlot: Int?, val page: Int? = null)
}
