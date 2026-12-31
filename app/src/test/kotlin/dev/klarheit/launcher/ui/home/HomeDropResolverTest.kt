package dev.klarheit.launcher.ui.home

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.LandscapePages
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.LandscapeGridMetrics
import org.junit.Test

/**
 * 013 T009: hover and drop in portrait page/cell terms (research R6, contract M3, M7; FR-006a,
 * FR-008). Pure JVM.
 */
class HomeDropResolverTest {

    private val origin = Offset(10f, 40f)
    private val portrait = IosGridMetrics(gridWidth = 786f, gridHeight = 1600f, density = 2f)
    private fun landscape(w: Float, h: Float) =
        LandscapeGridMetrics(gridWidth = w * 2, gridHeight = h * 2, windowShortSide = h * 2, windowLongSide = w * 2, density = 2f)

    private fun page(index: Int, vararg cells: Int) =
        HomePage(index, cells.associateWith { ItemRef.App(LayoutFixtures.app(index * 100 + it)) })

    private fun cellCentre(m: dev.klarheit.launcher.ui.components.HomeGeometry, cell: Int, rtl: Boolean = false) =
        origin + Offset(m.cellLeft(cell, rtl) + m.columnPitch / 2f, m.cellTop(cell) + m.rowPitch / 2f)

    private fun slotCentre(m: dev.klarheit.launcher.ui.components.HomeGeometry, slot: Int, rtl: Boolean = false) =
        origin + Offset(m.dockSlotIconLeft(slot, rtl) + m.iconEdge / 2f, m.dockSlotIconTop(slot) + m.iconEdge / 2f)

    @Test
    fun `portrait hover and drop are unchanged`() {
        val r = HomeDropResolver(portrait, origin, rtl = false)
        val h = r.hover(cellCentre(portrait, 7), page = 2)
        assertThat(h.cell).isEqualTo(7)
        assertThat(h.dockSlot).isNull()
        assertThat(h.page).isEqualTo(2)
        assertThat(r.hover(slotCentre(portrait, 1), page = 2).dockSlot).isEqualTo(1)
        // The no-page overload keeps working for existing callers.
        assertThat(r.hover(cellCentre(portrait, 7)).cell).isEqualTo(7)
        val drag = DragState(ItemRef.App(LayoutFixtures.app(1)), SlotLocation.Page(0, 0), Offset.Zero, hoveredPage = 2, hoveredCell = 7)
        assertThat(r.dropTarget(drag, 2)).isEqualTo(SlotLocation.Page(2, 7))
    }

    @Test
    fun `6-column landscape hover returns the portrait page and cell, cells 20 to 23 are no target`() {
        val m = landscape(852f, 393f)
        val pages = LandscapePages(listOf(page(0, 1), page(1, 2)), m.columns)
        val r = HomeDropResolver(m, origin, rtl = false, landscapePages = pages)
        val h = r.hover(cellCentre(m, 9), page = 1)
        assertThat(h.page).isEqualTo(1)
        assertThat(h.cell).isEqualTo(9)
        (20 until 24).forEach { k ->
            val miss = r.hover(cellCentre(m, k), page = 0)
            assertWithMessage("landscape cell $k").that(miss.cell).isNull()
            assertThat(miss.dockSlot).isNull()
        }
        (0 until 4).forEach { k -> assertThat(r.hover(slotCentre(m, k), page = 0).dockSlot).isEqualTo(k) }
    }

    @Test
    fun `4-column continuation page cells resolve to portrait cells 16 to 19, pages after it keep their portrait index`() {
        val m = landscape(560f, 360f)
        assertThat(m.columns).isEqualTo(4)
        val pages = LandscapePages(listOf(page(0, 17), page(1, 3)), m.columns)
        val r = HomeDropResolver(m, origin, rtl = false, landscapePages = pages)
        val cont = r.hover(cellCentre(m, 2), page = 1)
        assertThat(cont.page).isEqualTo(0)
        assertThat(cont.cell).isEqualTo(18)
        assertThat(r.hover(cellCentre(m, 6), page = 1).cell).isNull()
        val after = r.hover(cellCentre(m, 5), page = 2)
        assertThat(after.page).isEqualTo(1)
        assertThat(after.cell).isEqualTo(5)
        // A drop uses the hovered portrait page and cell (folder creation targets the portrait cell).
        val drag = DragState(ItemRef.App(LayoutFixtures.app(1)), SlotLocation.Page(1, 3), Offset.Zero, hoveredPage = after.page, hoveredCell = after.cell)
        assertThat(r.dropTarget(drag, 1)).isEqualTo(SlotLocation.Page(1, 5))
    }

    @Test
    fun `folder-out drags without a page argument use the visible landscape page (I4)`() {
        val m = landscape(560f, 360f)
        val pages = LandscapePages(listOf(page(0, 16)), m.columns)
        var visible = 1
        val r = HomeDropResolver(m, origin, rtl = false, landscapePages = pages, visiblePage = { visible })
        val h = r.hover(cellCentre(m, 1))
        assertThat(h.page).isEqualTo(0)
        assertThat(h.cell).isEqualTo(17)
        visible = 0
        assertThat(r.hover(cellCentre(m, 1)).cell).isEqualTo(1)
    }

    @Test
    fun `RTL landscape mirrors hit testing`() {
        val m = landscape(852f, 393f)
        val pages = LandscapePages(listOf(page(0, 1)), m.columns)
        val r = HomeDropResolver(m, origin, rtl = true, landscapePages = pages)
        assertThat(r.hover(cellCentre(m, 4, rtl = true), page = 0).cell).isEqualTo(4)
        assertThat(r.hover(slotCentre(m, 3, rtl = true), page = 0).dockSlot).isEqualTo(3)
    }
}
