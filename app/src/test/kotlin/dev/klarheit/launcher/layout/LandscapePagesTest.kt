package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/** 013 T008: contract M1–M5, data-model.md §3 (FR-006, FR-006a, FR-007). Pure JVM. */
class LandscapePagesTest {

    private fun page(index: Int, vararg cells: Int) =
        HomePage(index, cells.associateWith { ItemRef.App(LayoutFixtures.app(index * 100 + it)) })

    @Test
    fun `6 columns - one landscape page per portrait page, cell k is cell k, cells 20 to 23 unmapped (M1)`() {
        val m = LandscapePages(listOf(page(0, 0, 19), page(1, 5)), columns = 6)
        assertThat(m.pageCount).isEqualTo(2)
        assertThat(m.cellsPerPage).isEqualTo(24)
        assertThat(m.pages).containsExactly(LandscapePage(0, 0), LandscapePage(1, 0)).inOrder()
        (0 until 20).forEach { k -> assertThat(m.portraitCellOf(1, k)).isEqualTo(k) }
        (20 until 24).forEach { k -> assertWithMessage("cell $k").that(m.portraitCellOf(0, k)).isNull() }
        assertThat(m.portraitPageOf(1)).isEqualTo(1)
    }

    @Test
    fun `5 columns - same pages, 20 cells, every cell mapped`() {
        val m = LandscapePages(listOf(page(0, 3)), columns = 5)
        assertThat(m.cellsPerPage).isEqualTo(20)
        (0 until 20).forEach { k -> assertThat(m.portraitCellOf(0, k)).isEqualTo(k) }
        assertThat(m.portraitCellOf(0, 20)).isNull()
    }

    @Test
    fun `4 columns - continuation page only when a cell 16 to 19 is occupied (M2)`() {
        val m = LandscapePages(listOf(page(0, 0, 17), page(1, 2), page(2, 16)), columns = 4)
        assertThat(m.pages).containsExactly(
            LandscapePage(0, 0), LandscapePage(0, 16), LandscapePage(1, 0), LandscapePage(2, 0), LandscapePage(2, 16),
        ).inOrder()
        assertThat(m.cellsPerPage).isEqualTo(16)
        (0 until 16).forEach { k -> assertThat(m.portraitCellOf(0, k)).isEqualTo(k) }
        (0 until 4).forEach { k -> assertThat(m.portraitCellOf(1, k)).isEqualTo(16 + k) }
        (4 until 16).forEach { k -> assertWithMessage("continuation cell $k").that(m.portraitCellOf(1, k)).isNull() }
        assertThat(m.portraitPageOf(1)).isEqualTo(0)
        assertThat(m.portraitPageOf(3)).isEqualTo(2)
        // Page 1 has no continuation: its cells 16–19 have no landscape position.
        assertThat(m.landscapeOf(1, 17)).isNull()
        assertThat(m.landscapeOf(2, 16)).isEqualTo(4 to 0)
    }

    @Test
    fun `round trip of every occupied cell of a 3-page layout with a folder (M3, M4)`() {
        val pages = listOf(
            page(0, *(0 until 20).toList().toIntArray()),
            HomePage(1, mapOf(4 to ItemRef.Folder("f"), 18 to ItemRef.App(LayoutFixtures.app(7)))),
            page(2, 0, 1),
        )
        for (columns in 4..6) {
            val m = LandscapePages(pages, columns)
            pages.forEachIndexed { p, hp ->
                hp.cells.keys.forEach { cell ->
                    val (lp, lc) = checkNotNull(m.landscapeOf(p, cell)) { "C=$columns p=$p cell=$cell has no position" }
                    assertWithMessage("C=$columns p=$p cell=$cell page").that(m.portraitPageOf(lp)).isEqualTo(p)
                    assertWithMessage("C=$columns p=$p cell=$cell cell").that(m.portraitCellOf(lp, lc)).isEqualTo(cell)
                }
            }
        }
    }

    @Test
    fun `rotation targets - first landscape page of p and the portrait page of a landscape page (M5)`() {
        val m = LandscapePages(listOf(page(0, 16), page(1, 1), page(2, 19)), columns = 4)
        assertThat(m.firstLandscapePageOf(0)).isEqualTo(0)
        assertThat(m.firstLandscapePageOf(1)).isEqualTo(2)
        assertThat(m.firstLandscapePageOf(2)).isEqualTo(3)
        assertThat(m.portraitPageOf(4)).isEqualTo(2)
        assertThat(m.indexOf(LandscapePage(2, 16))).isEqualTo(4)
        assertThat(m.indexOf(LandscapePage(1, 16))).isEqualTo(-1)
        // Out-of-range portrait pages clamp to the last landscape page of the last portrait page.
        assertThat(m.firstLandscapePageOf(9)).isEqualTo(3)
    }

    @Test
    fun `a single empty page still has one landscape page`() {
        val m = LandscapePages(listOf(HomePage(0)), columns = 4)
        assertThat(m.pageCount).isEqualTo(1)
    }
}
