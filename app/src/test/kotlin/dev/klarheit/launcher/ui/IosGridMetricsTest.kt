package dev.klarheit.launcher.ui

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.layout.COLUMNS
import dev.klarheit.launcher.layout.DOCK_SLOTS
import dev.klarheit.launcher.layout.PAGE_CELLS
import dev.klarheit.launcher.layout.ROWS
import dev.klarheit.launcher.ui.components.IosGridMetrics
import org.junit.Test
import kotlin.math.abs

/**
 * 006 contract G1–G9 and D1–D2 (specs/006-home-grid-polish/contracts/home-polish-contract.md),
 * on top of the 005 invariants I1–I5 (specs/005-classic-ios-home-refresh/contracts/
 * home-refresh-contract.md), at the 393 × 852 reference size unless stated otherwise.
 */
class IosGridMetricsTest {

    private val metrics = IosGridMetrics(gridWidth = 393f, gridHeight = 852f)

    private fun assertNear(expected: Float, actual: Float, label: String, tolerance: Float = 0.05f) {
        assertThat(label).isNotEmpty()
        assertThat(abs(expected - actual)).isLessThan(tolerance)
    }

    /** Pixel tolerance in dp on the 2.625 × reference phone. */
    private val onePx = 1f / 2.625f

    @Test
    fun `g1 g2 five by four grid and an inset pitch equal to the dock`() {
        assertThat(COLUMNS).isEqualTo(4)
        assertThat(ROWS).isEqualTo(5)
        assertThat(PAGE_CELLS).isEqualTo(20)
        assertThat(DOCK_SLOTS).isEqualTo(4)
        assertNear(0.0194f * 393f, metrics.sideInset, "G2 inset")
        assertNear((393f - 2f * metrics.sideInset) / 4f, metrics.columnPitch, "G2 pitch")
        assertNear(metrics.dockCellWidth, metrics.columnPitch, "G2 = dock cell")
        assertNear(metrics.sideInset, metrics.gridLeft, "grid starts at the inset")
    }

    @Test
    fun `g4 g6 reference phone 411 x 870 margins icon and label`() {
        val m = IosGridMetrics(gridWidth = 411f, gridHeight = 870f)
        val oldMargin = 0.14375f * 411f / 4f
        // G4: screen edge to the nearest grid and dock icon is 1.5 × the 005 margin.
        assertNear(1.5f * oldMargin, m.iconLeft(0), "G4 grid margin", tolerance = onePx)
        assertNear(1.5f * oldMargin, m.dockIconLeft(0), "G4 dock margin", tolerance = onePx)
        assertNear(1.5f * oldMargin, 411f - (m.iconLeft(3) + m.iconEdge), "G4 right margin", tolerance = onePx)
        // G3: icon 0.7125 × pitch, −3.9 ± 0.5% against 005's 0.7125 × W/4.
        val oldIcon = 0.7125f * 411f / 4f
        assertNear(0.7125f * m.columnPitch, m.iconEdge, "G3 icon")
        assertThat((m.iconEdge / oldIcon - 1f) * 100f).isWithin(0.5f).of(-3.9f)
        // G6.
        assertNear(0.164f * m.iconEdge, m.labelFontSize, "G6 label")
        // G5 and the fit: five rows, dots and dock.
        assertThat(abs(m.columnGap - m.rowGap)).isLessThan(1f)
        assertThat(m.firstRowTop).isEqualTo(m.rowGap)
        assertThat(m.lastLabelBottom).isAtMost(m.dotsBottom - m.dotDiameter - m.minGap + 0.5f)
        assertThat(m.dockIconTop + m.dockSlotHeight).isAtMost(m.gridHeight)
    }

    @Test
    fun `i1 portrait keeps row gap, top gap and column gap equal`() {
        val sizes = listOf(360f to 740f, 393f to 852f, 411f to 870f, 411f to 923f, 800f to 1280f)
        for ((w, h) in sizes) {
            for (fontScale in listOf(1f, 1.3f)) {
                val m = IosGridMetrics(gridWidth = w, gridHeight = h, fontScale = fontScale)
                assertThat(abs(m.columnGap - m.rowGap)).isLessThan(1f)
                assertThat(m.firstRowTop).isEqualTo(m.rowGap)
                assertThat(m.lastLabelBottom).isAtMost(m.dotsBottom - m.dotDiameter - m.minGap + 0.5f)
            }
        }
    }

    /** T029: at font scale 2.0 nothing overlaps (equal gaps are kept only where they fit). */
    @Test
    fun `font scale two never overlaps`() {
        for ((w, h) in listOf(360f to 740f, 393f to 852f, 411f to 870f, 800f to 1280f, 915f to 393f)) {
            val m = IosGridMetrics(gridWidth = w, gridHeight = h, fontScale = 2f)
            assertThat(m.firstRowTop).isEqualTo(m.rowGap)
            assertThat(m.rowGap).isAtLeast(m.minGap - 0.5f)
            assertThat(m.rowGap).isAtMost(m.columnGap + 0.5f)
            assertThat(m.lastLabelBottom).isAtMost(m.dotsBottom - m.dotDiameter - m.minGap + 0.5f)
            assertThat(m.labelClearance).isAtLeast(m.minGap - 0.5f)
            assertThat(m.dockIconTop + m.dockSlotHeight).isAtMost(m.gridHeight)
        }
    }

    @Test
    fun `i2 short landscape keeps row gap equal to top gap and nothing overlaps`() {
        for ((w, h) in listOf(852f to 393f, 915f to 393f)) {
            for (fontScale in listOf(1f, 2f)) {
                val m = IosGridMetrics(gridWidth = w, gridHeight = h, fontScale = fontScale)
                assertThat(m.firstRowTop).isEqualTo(m.rowGap)
                assertThat(m.rowGap).isAtLeast(m.minGap - 0.5f)
                assertThat(m.rowGap).isAtMost(m.columnGap)
                assertThat(m.lastLabelBottom).isAtMost(m.dotsBottom - m.dotDiameter - m.minGap + 0.5f)
                assertThat(m.gridBottom - m.rowGap).isAtMost(m.dotsBottom - m.dotDiameter + 0.5f)
                assertThat(m.labelClearance).isAtLeast(m.minGap - 0.5f)
                assertThat(m.dockIconTop + m.dockSlotHeight).isAtMost(m.gridHeight)
            }
        }
    }

    /** FR-019: in landscape only the inset carries over: margin = 005-style centring + inset. */
    @Test
    fun `landscape margin is the centred margin plus the side inset`() {
        val m = IosGridMetrics(gridWidth = 915f, gridHeight = 393f)
        assertThat(m.iconEdge).isLessThan(0.7125f * m.columnPitch)
        assertNear(m.sideInset + (m.columnPitch - m.iconEdge) / 2f, m.iconLeft(0), "grid")
        assertNear(m.sideInset + (m.columnPitch - m.iconEdge) / 2f, m.dockIconLeft(0), "dock")
    }

    /** G9: boundaries and the inset strips map to the outer slots. */
    @Test
    fun `g9 dock and cell hit testing subtract the inset`() {
        val dockY = metrics.dockIconTop + 1f
        val rowY = metrics.firstRowTop + 1f
        for (rtl in listOf(false, true)) {
            val first = if (rtl) DOCK_SLOTS - 1 else 0
            val last = if (rtl) 0 else DOCK_SLOTS - 1
            assertThat(metrics.dockSlotAt(0f, dockY, rtl)).isEqualTo(first)
            assertThat(metrics.dockSlotAt(metrics.sideInset - 0.5f, dockY, rtl)).isEqualTo(first)
            assertThat(metrics.dockSlotAt(metrics.gridWidth, dockY, rtl)).isEqualTo(last)
            assertThat(metrics.dockSlotAt(metrics.gridWidth - metrics.sideInset + 0.5f, dockY, rtl)).isEqualTo(last)
            assertThat(metrics.cellAt(0.5f, rowY, rtl)).isEqualTo(first)
            assertThat(metrics.cellAt(metrics.gridWidth - 0.5f, rowY, rtl)).isEqualTo(last)
            for (slot in 1 until DOCK_SLOTS) {
                val boundary = metrics.sideInset + slot * metrics.dockCellWidth
                val physicalLeft = if (rtl) DOCK_SLOTS - slot else slot - 1
                val physicalRight = if (rtl) DOCK_SLOTS - 1 - slot else slot
                assertThat(metrics.dockSlotAt(boundary - 0.5f, dockY, rtl)).isEqualTo(physicalLeft)
                assertThat(metrics.dockSlotAt(boundary + 0.5f, dockY, rtl)).isEqualTo(physicalRight)
                assertThat(metrics.cellAt(boundary - 0.5f, rowY, rtl)).isEqualTo(physicalLeft)
                assertThat(metrics.cellAt(boundary + 0.5f, rowY, rtl)).isEqualTo(physicalRight)
            }
        }
    }

    @Test
    fun `i3 grid column centres align with dock slot centres within 1px`() {
        val sizes = listOf(393f to 852f, 852f to 393f, 360f to 800f, 800f to 1280f)
        for ((w, h) in sizes) {
            val m = IosGridMetrics(gridWidth = w, gridHeight = h)
            for (rtl in listOf(false, true)) {
                for (column in 0 until COLUMNS) {
                    val gridCentre = m.iconLeft(column, rtl) + m.iconEdge / 2f
                    val dockCentre = m.dockIconLeft(column, rtl) + m.iconEdge / 2f
                    assertThat(abs(gridCentre - dockCentre)).isLessThan(1f)
                    assertThat(m.dockSlotAt(gridCentre, m.dockIconTop + 1f, rtl)).isEqualTo(column)
                }
            }
        }
    }

    @Test
    fun `i4 dock labels are never clipped by the bottom edge`() {
        for ((w, h) in listOf(393f to 852f, 852f to 393f, 360f to 640f, 800f to 1280f)) {
            for (fontScale in listOf(1f, 2f)) {
                val m = IosGridMetrics(gridWidth = w, gridHeight = h, fontScale = fontScale)
                assertThat(m.dockIconTop + m.dockSlotHeight).isAtMost(m.gridHeight)
            }
        }
    }

    @Test
    fun `i5 icons grow and labels shrink against the 002 values`() {
        val icon002 = 0.71f * (393f * (1f - 2f * 0.068f)) / 4f
        val font002 = 0.2324f * icon002
        assertNear(60.27f, icon002, "002 icon")
        assertNear(14.007f, font002, "002 font", tolerance = 0.01f)
        assertThat(metrics.iconEdge).isAtLeast(1.10f * icon002)
        assertThat(metrics.labelFontSize).isAtMost(0.90f * font002)
    }

    /** 012 T004 (contract G1, data-model §1): divider midway between dots and dock icons. */
    @Test
    fun `012 g1 divider and shadow end follow the dots and the dock icons`() {
        assertNear((metrics.dotsBottom + metrics.dockIconTop) / 2f, metrics.dockDividerY, "G1 divider")
        assertNear(metrics.dockIconTop + 0.5f * metrics.iconEdge, metrics.dockInsetBottomY, "G1 shadow end")
        assertNear(735.87f, metrics.dockDividerY, "reference divider")
        assertNear(782.30f, metrics.dockInsetBottomY, "reference shadow end")
        val landscape = IosGridMetrics(gridWidth = 852f, gridHeight = 393f)
        assertNear(324.21f, landscape.dockDividerY, "landscape divider")
        assertNear(350.65f, landscape.dockInsetBottomY, "landscape shadow end")
    }

    /** 012 T004 (contract G2, SC-002): the band fits between dots and icons everywhere. */
    @Test
    fun `012 g2 divider band fits strictly between dots and dock icons`() {
        val sizes = listOf(
            360f to 740f, 393f to 852f, 411f to 870f, 411f to 923f, 800f to 1280f, 852f to 393f, 915f to 393f,
        )
        for ((w, h) in sizes) {
            for (fontScale in listOf(1f, 1.3f, 2f)) {
                val m = IosGridMetrics(gridWidth = w, gridHeight = h, fontScale = fontScale)
                val at = "${w}x$h font $fontScale"
                assertWithMessage("dots < divider $at").that(m.dotsBottom).isLessThan(m.dockDividerY)
                assertWithMessage("band < icons $at").that(m.dockDividerY + 2.5f * m.density).isLessThan(m.dockIconTop)
                assertWithMessage("icons < shadow end $at").that(m.dockIconTop).isLessThan(m.dockInsetBottomY)
                assertWithMessage("shadow end in icon $at").that(m.dockInsetBottomY).isLessThan(m.dockIconTop + m.iconEdge)
                assertWithMessage("inside window $at").that(m.dockInsetBottomY).isAtMost(m.gridHeight)
            }
        }
    }

    /** 006 T035 (D1, D2, FR-025). */
    @Test
    fun `d1 d2 dots are larger and closer and still compact when crowded`() {
        assertNear(0.0225f * 393f, metrics.dotDiameter, "D1 diameter")
        assertNear(0.028f * 393f, metrics.dotSpacing, "D2 gap")
        assertNear(metrics.dotSpacing, metrics.dotSpacingFor(4), "uncompacted dots")

        val narrow = IosGridMetrics(gridWidth = 360f, gridHeight = 740f)
        val twenty = narrow.dotSpacingFor(20)
        assertThat(20 * narrow.dotDiameter + 19 * twenty).isAtMost(narrow.gridWidth + 0.01f)
        val compacted = metrics.dotSpacingFor(31)
        assertThat(31 * metrics.dotDiameter + 30 * compacted).isAtMost(metrics.gridWidth + 0.01f)
        assertThat(compacted).isAtLeast(2f)
    }

    @Test
    fun `hit testing follows row-major 0 to 19 cell order and rejects outside`() {
        for (cell in 0 until PAGE_CELLS) {
            val rect = metrics.cellRect(cell)
            val x = (rect.left + rect.right) / 2f
            val y = (rect.top + rect.bottom) / 2f
            assertThat(metrics.cellAt(x, y)).isEqualTo(cell)
        }
        val belowGridY = metrics.firstRowTop + ROWS * metrics.rowPitch + 1f
        assertThat(metrics.cellAt(metrics.gridLeft + 10f, belowGridY)).isNull()
        assertThat(metrics.cellAt(-1f, -1f)).isNull()
        assertThat(metrics.cellAt(metrics.gridWidth + 1f, metrics.firstRowTop + 1f)).isNull()
    }

    @Test
    fun `s8 a point in a dock slot label area resolves to that slot`() {
        val labelY = metrics.dockIconTop + metrics.iconEdge + metrics.labelGap + metrics.labelLineHeight / 2f
        for (rtl in listOf(false, true)) {
            for (slot in 0 until DOCK_SLOTS) {
                val x = metrics.dockCellLeft(slot, rtl) + metrics.dockCellWidth / 2f
                assertThat(metrics.dockSlotAt(x, labelY, rtl)).isEqualTo(slot)
            }
        }
        assertThat(metrics.dockSlotAt(10f, metrics.dockIconTop + metrics.dockSlotHeight + 1f)).isNull()
    }

    @Test
    fun `rtl mirrors fill order, hit testing and dock slots`() {
        assertNear(metrics.cellLeft(0), metrics.cellLeft(3, rtl = true), "cell mirror")
        assertThat(metrics.cellLeft(0, rtl = true)).isGreaterThan(metrics.cellLeft(0))

        val mirrored = metrics.cellRect(7, rtl = true)
        val x = (mirrored.left + mirrored.right) / 2f
        val y = (mirrored.top + mirrored.bottom) / 2f
        assertThat(metrics.cellAt(x, y, rtl = true)).isEqualTo(7)

        val firstDockX = metrics.dockCellLeft(0, rtl = true) + 1f
        val dockY = metrics.dockIconTop + metrics.iconEdge / 2f
        assertThat(metrics.dockSlotAt(firstDockX, dockY, rtl = true)).isEqualTo(0)
    }
}
