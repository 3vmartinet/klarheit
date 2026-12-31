package dev.klarheit.launcher.layout

/**
 * 013 (research R4, data-model.md §3, contract M1–M5): how the portrait pages are shown in landscape.
 * Landscape shows the same pages: portrait page p, cell k is landscape page p, cell k. With 4 columns
 * (16 cells) portrait cells 16–19 go to a continuation page (p, offset 16) right after p, which exists
 * only when one of those cells is occupied. The saved layout stays in portrait terms.
 */
data class LandscapePage(val portraitPage: Int, val cellOffset: Int)

class LandscapePages(portraitPages: List<HomePage>, val columns: Int) {
    /** Landscape cells per page (4 rows). */
    val cellsPerPage: Int = 4 * columns

    val pages: List<LandscapePage> = buildList {
        val count = portraitPages.size.coerceAtLeast(1)
        for (p in 0 until count) {
            add(LandscapePage(p, 0))
            if (cellsPerPage < PAGE_CELLS) {
                val cells = portraitPages.getOrNull(p)?.cells.orEmpty()
                if ((cellsPerPage until PAGE_CELLS).any { it in cells }) add(LandscapePage(p, cellsPerPage))
            }
        }
    }

    val pageCount: Int get() = pages.size

    fun portraitPageOf(landscapePage: Int): Int = pages[landscapePage.coerceIn(0, pages.size - 1)].portraitPage

    /** The portrait cell shown at [landscapeCell] of [landscapePage], or null for unmapped cells (M9). */
    fun portraitCellOf(landscapePage: Int, landscapeCell: Int): Int? {
        val page = pages.getOrNull(landscapePage) ?: return null
        if (landscapeCell !in 0 until cellsPerPage) return null
        val cell = page.cellOffset + landscapeCell
        val limit = if (page.cellOffset == 0) minOf(cellsPerPage, PAGE_CELLS) else PAGE_CELLS
        return cell.takeIf { it < limit }
    }

    /** Landscape page index and cell of a portrait cell, or null when it has no landscape position. */
    fun landscapeOf(portraitPage: Int, portraitCell: Int): Pair<Int, Int>? {
        val offset = if (portraitCell < cellsPerPage) 0 else cellsPerPage
        val index = indexOf(LandscapePage(portraitPage, offset))
        if (index < 0) return null
        return index to (portraitCell - offset)
    }

    fun firstLandscapePageOf(portraitPage: Int): Int {
        val p = portraitPage.coerceIn(0, pages.last().portraitPage)
        return pages.indexOfFirst { it.portraitPage == p }
    }

    fun indexOf(page: LandscapePage): Int = pages.indexOf(page)
}
