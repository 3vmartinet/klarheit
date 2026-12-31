package dev.klarheit.launcher.ui

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.LandscapeGridMetrics
import org.junit.Test

/**
 * 013 T007: contract L1–L8 (FR-001, FR-003, FR-004, SC-001, SC-001a). Pure JVM; sizes in px at
 * density 2 (xhdpi), so 1 dp = 2 px.
 */
class LandscapeGridMetricsTest {

    private val d = 2f

    /** A landscape window of [w] × [h] dp, safe area reduced by [top]/[bottom]/[side] dp insets. */
    private fun metrics(w: Float, h: Float, top: Float = 0f, bottom: Float = 0f, side: Float = 0f, fontScale: Float = 1f) =
        LandscapeGridMetrics(
            gridWidth = (w - 2 * side) * d,
            gridHeight = (h - top - bottom) * d,
            windowShortSide = h * d,
            windowLongSide = w * d,
            density = d,
            fontScale = fontScale,
        )

    private fun portrait(w: Float, h: Float, fontScale: Float = 1f) =
        IosGridMetrics(gridWidth = h * d, gridHeight = w * d, density = d, fontScale = fontScale)

    @Test
    fun `column counts follow the L1 formula`() {
        val expected = mapOf(
            (852f to 393f) to 6, (915f to 412f) to 6, (740f to 360f) to 6, (1600f to 800f) to 6,
            (1280f to 800f) to 5, (560f to 360f) to 4,
        )
        expected.forEach { (size, c) ->
            val m = metrics(size.first, size.second)
            assertWithMessage("${size.first} × ${size.second} columns").that(m.columns).isEqualTo(c)
            assertWithMessage("${size.first} × ${size.second} cells").that(m.cellCount).isEqualTo(4 * c)
            assertThat(m.rows).isEqualTo(4)
            assertThat(m.columns).isIn(4..6)
        }
    }

    @Test
    fun `four labelled rows fit and the icon never exceeds the portrait icon (L4)`() {
        for ((w, h) in listOf(852f to 393f, 915f to 412f, 1280f to 800f, 740f to 360f, 560f to 360f)) {
            for (fs in listOf(1f, 2f)) {
                val m = metrics(w, h, fontScale = fs)
                val p = portrait(w, h, fs)
                assertWithMessage("$w×$h fs=$fs icon ≤ portrait").that(m.iconEdge).isAtMost(p.iconEdge + 0.01f)
                assertWithMessage("$w×$h fs=$fs row gap").that(m.rowGap).isAtLeast(0f)
                val lastBottom = m.cellTop(3 * m.columns) + m.dockSlotHeight
                assertWithMessage("$w×$h fs=$fs last row inside").that(lastBottom).isAtMost(m.gridHeight + 0.5f)
            }
        }
    }

    @Test
    fun `dock slot k aligns with grid row k (L2)`() {
        for ((w, h) in listOf(852f to 393f, 1280f to 800f, 560f to 360f)) {
            val m = metrics(w, h)
            (0 until 4).forEach { k ->
                assertWithMessage("$w×$h slot $k top").that(m.dockSlotIconTop(k)).isWithin(1f).of(m.cellTop(k * m.columns))
            }
        }
    }

    @Test
    fun `order dock, divider line, dots, grid with no overlaps (L3), also with insets`() {
        for (m in listOf(metrics(852f, 393f), metrics(852f, 393f, top = 24f, bottom = 24f), metrics(1280f, 800f), metrics(560f, 360f))) {
            val dockRight = m.dockOriginX() + m.dockSlotWidth
            val dividerLineLeft = m.dockDividerX - 2.5f * d
            val dotsLeft = m.dotsCentreX - m.dotDiameter / 2f
            val dotsRight = m.dotsCentreX + m.dotDiameter / 2f
            assertThat(m.dockOriginX()).isAtLeast(0f)
            assertWithMessage("dock < divider line").that(dockRight).isAtMost(dividerLineLeft)
            assertWithMessage("divider < dots").that(m.dockDividerX).isAtMost(dotsLeft)
            assertWithMessage("dots < grid").that(dotsRight).isAtMost(m.gridAreaLeft)
            assertWithMessage("grid inside").that(m.cellLeft(m.columns - 1) + m.columnPitch).isAtMost(m.gridWidth + 0.5f)
            assertWithMessage("shadow ends mid dock").that(m.dockInsetX).isWithin(0.5f).of(m.dockOriginX() + m.dockSlotWidth / 2f)
        }
    }

    @Test
    fun `dots keep the portrait size, also with landscape insets (L5, SC-001a)`() {
        for ((w, h) in listOf(852f to 393f, 915f to 412f, 1280f to 800f)) {
            val p = portrait(w, h)
            for (m in listOf(metrics(w, h), metrics(w, h, top = 24f, bottom = 24f))) {
                assertWithMessage("$w×$h diameter").that(m.dotDiameter).isWithin(1f * d).of(p.dotDiameter)
                assertWithMessage("$w×$h spacing").that(m.dotSpacing).isWithin(1f * d).of(p.dotSpacing)
            }
        }
    }

    @Test
    fun `RTL mirrors x (FR-001)`() {
        val m = metrics(852f, 393f)
        (0 until m.cellCount).forEach { i ->
            assertThat(m.cellLeft(i, rtl = true)).isWithin(0.01f).of(m.gridWidth - m.cellLeft(i) - m.columnPitch)
        }
        assertThat(m.dockOriginX(rtl = true)).isWithin(0.01f).of(m.gridWidth - m.dockOriginX() - m.dockSlotWidth)
        assertThat(m.mirrorX(m.dockDividerX, rtl = true)).isWithin(0.01f).of(m.gridWidth - m.dockDividerX)
    }

    @Test
    fun `hit testing returns the cell or slot whose rect holds the point (L8)`() {
        val m = metrics(852f, 393f)
        for (rtl in listOf(false, true)) {
            (0 until m.cellCount).forEach { i ->
                val x = m.cellLeft(i, rtl) + m.columnPitch / 2f
                val y = m.cellTop(i) + m.rowPitch / 2f
                assertWithMessage("cell $i rtl=$rtl").that(m.cellAt(x, y, rtl)).isEqualTo(i)
                assertThat(m.dockSlotAt(x, y, rtl)).isNull()
            }
            (0 until 4).forEach { k ->
                val x = m.dockOriginX(rtl) + m.dockSlotWidth / 2f
                val y = m.dockSlotIconTop(k) + m.iconEdge / 2f
                assertWithMessage("slot $k rtl=$rtl").that(m.dockSlotAt(x, y, rtl)).isEqualTo(k)
                assertThat(m.cellAt(x, y, rtl)).isNull()
            }
            // The strip between dock and grid (divider, dots) is neither: it is an empty band.
            val strip = m.mirrorX(m.dotsCentreX, rtl)
            assertThat(m.cellAt(strip, m.gridHeight / 2f, rtl)).isNull()
            assertThat(m.dockSlotAt(strip, m.gridHeight / 2f, rtl)).isNull()
            val bands = m.emptyBands(rtl)
            assertThat(bands).isNotEmpty()
            assertThat(bands.any { it.contains(androidx.compose.ui.geometry.Offset(strip, m.gridHeight / 2f)) }).isTrue()
        }
    }

    @Test
    fun `a wider window keeps 6 columns and widens the pitch, a narrow one keeps 4 and caps icons (L7)`() {
        val wide = metrics(1400f, 393f)
        assertThat(wide.columns).isEqualTo(6)
        assertThat(wide.columnPitch).isGreaterThan(metrics(852f, 393f).columnPitch)
        val narrow = metrics(480f, 360f)
        assertThat(narrow.columns).isEqualTo(4)
        assertThat(narrow.iconEdge).isAtMost(IosGridMetrics.ICON_RATIO * narrow.columnPitch + 0.01f)
    }
}
