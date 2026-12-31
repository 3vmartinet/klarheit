package dev.klarheit.launcher.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import dev.klarheit.launcher.ui.home.DockDivider
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.LandscapeGridMetrics
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeBackgroundLayer
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import kotlin.math.abs
import kotlin.math.ceil
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 012 pixel contract of the transparent dock with its glass divider
 * (specs/012-dock-divider/contracts/dock-divider-contract.md V1–V6, G4, I5; SC-001–SC-003).
 *
 * Reference captures: a "background-only capture" is [HomeBackgroundLayer] rendered alone at
 * the same size (HomeSurface draws that same layer full size outside its inset padding). One
 * `setContent` per test, so references are switched in with a test-local state.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockDividerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconLoader: IconLoader
        get() = IconLoader(ApplicationProvider.getApplicationContext())

    private val keys = LayoutFixtures.apps(12)

    private fun dockState(slots: List<ItemRef?>, background: HomeBackground = HomeBackground.BLACK): HomeUiState {
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(key = key, label = listOf("Phone", "Mail", "Safari", "iPod").getOrElse(index - 8) { "App ${index + 1}" })
        }.associateBy { it.key }
        val layout = HomeLayout(
            pages = listOf(HomePage(index = 0, cells = (0 until 8).associate { it to ItemRef.App(keys[it]) })),
            dock = Dock(slots),
        ).validate()
        return HomeUiState(layout = layout, apps = apps, pageCount = 1, isDefaultLauncher = true, background = background)
    }

    private val emptyDock = listOf<ItemRef?>(null, null, null, null)
    private val fullDock get() = (8 until 12).map { ItemRef.App(keys[it]) }

    private fun capture(): Bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()

    private fun waitForWallpaper() {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    /** Grid metrics of a HomeSurface filling [bitmap], minus the given insets in dp. */
    private fun metricsFor(bitmap: Bitmap, left: Float = 0f, right: Float = 0f, bottom: Float = 0f): IosGridMetrics {
        val d = composeRule.density.density
        return IosGridMetrics(
            gridWidth = bitmap.width - (left + right) * d,
            gridHeight = bitmap.height - bottom * d,
            density = d,
            fontScale = composeRule.density.fontScale,
        )
    }

    private fun assertDockBounds(m: IosGridMetrics, leftInsetDp: Float = 0f, rtl: Boolean = false) {
        val d = m.density
        (0 until 4).forEach { slot ->
            val b = composeRule.onNodeWithTag("dock_$slot").getBoundsInRoot()
            assertWithMessage("dock_$slot left").that(b.left.value)
                .isWithin(0.75f).of(leftInsetDp + m.dockCellLeft(slot, rtl) / d)
            assertWithMessage("dock_$slot top").that(b.top.value).isWithin(0.75f).of(m.dockIconTop / d)
            assertWithMessage("dock_$slot width").that(b.right.value - b.left.value)
                .isWithin(0.75f).of(m.dockCellWidth / d)
        }
    }

    private fun assertBlackFrom(bitmap: Bitmap, firstRow: Int, label: String) {
        for (y in firstRow until bitmap.height) {
            for (x in 0 until bitmap.width step 3) {
                assertWithMessage("$label pixel ($x, $y)").that(bitmap.getPixel(x, y)).isEqualTo(android.graphics.Color.BLACK)
            }
        }
    }

    // ---- T006 (US1): transparent dock, no glass panel (V1, V2, I5; SC-001) ----

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun emptyDockOverBlackIsUntouchedBelowTheShadow() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = dockState(emptyDock), iconLoader = iconLoader, actions = HomeActions())
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_shelf").assertDoesNotExist()
        val bitmap = capture()
        val m = metricsFor(bitmap)
        assertBlackFrom(bitmap, ceil(m.dockInsetBottomY).toInt(), "empty dock")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun emptyDockHasNoBottomEdgeOverABottomNavigationBar() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = dockState(emptyDock),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                    safeInsets = WindowInsets(bottom = 48.dp),
                )
            }
        }
        composeRule.waitForIdle()
        val bitmap = capture()
        val m = metricsFor(bitmap, bottom = 48f)
        assertDockBounds(m)
        assertBlackFrom(bitmap, ceil(m.dockInsetBottomY).toInt(), "nav bar")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun fullDockOverBlackHasNoFillAndNoReflection() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = dockState(fullDock), iconLoader = iconLoader, actions = HomeActions())
            }
        }
        composeRule.waitForIdle()
        val bitmap = capture()
        val m = metricsFor(bitmap)
        val black = android.graphics.Color.BLACK
        val iconBottom = m.dockIconTop + m.iconEdge
        // Slot gaps between icons, from the shadow's end to the icon bottoms.
        for (slot in 0 until 3) {
            val gapX = ((m.dockIconLeft(slot) + m.iconEdge + m.dockIconLeft(slot + 1)) / 2f).toInt()
            for (y in ceil(m.dockInsetBottomY).toInt() until iconBottom.toInt()) {
                assertWithMessage("gap $slot y=$y").that(bitmap.getPixel(gapX, y)).isEqualTo(black)
            }
        }
        // Where the shelf drew mirror reflections: under each icon's lower-left corner, clear of labels.
        for (slot in 0 until 4) {
            val x = (m.dockIconLeft(slot) + 0.08f * m.iconEdge).toInt()
            for (y in (iconBottom + 0.20f * m.iconEdge).toInt() until (iconBottom + 0.40f * m.iconEdge).toInt()) {
                assertWithMessage("reflection $slot y=$y").that(bitmap.getPixel(x, y)).isEqualTo(black)
            }
        }
        // Below the labels to the bottom edge.
        assertBlackFrom(bitmap, ceil(m.dockIconTop + m.dockSlotHeight + 2f * m.density).toInt(), "below labels")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun emptyDockOverIos6EqualsTheBackgroundBelowTheShadow() {
        var showHome by mutableStateOf(true)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                if (showHome) {
                    HomeSurface(
                        state = dockState(emptyDock, HomeBackground.IOS6),
                        iconLoader = iconLoader,
                        actions = HomeActions(),
                    )
                } else {
                    HomeBackgroundLayer(HomeBackground.IOS6)
                }
            }
        }
        waitForWallpaper()
        val home = capture()
        showHome = false
        composeRule.waitForIdle()
        waitForWallpaper()
        val reference = capture()
        val m = metricsFor(home)
        for (y in ceil(m.dockInsetBottomY).toInt() until home.height) {
            for (x in 0 until home.width step 3) {
                assertWithMessage("IOS6 ($x, $y)").that(home.getPixel(x, y)).isEqualTo(reference.getPixel(x, y))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun fullDockOverIos6LeavesTheWallpaperBetweenAndBelowTheIcons() {
        // T037, US1 acceptance scenario 2: docked apps over a bundled wallpaper.
        var showHome by mutableStateOf(true)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                if (showHome) {
                    HomeSurface(
                        state = dockState(fullDock, HomeBackground.IOS6),
                        iconLoader = iconLoader,
                        actions = HomeActions(),
                    )
                } else {
                    HomeBackgroundLayer(HomeBackground.IOS6)
                }
            }
        }
        waitForWallpaper()
        val home = capture()
        showHome = false
        composeRule.waitForIdle()
        waitForWallpaper()
        val reference = capture()
        val m = metricsFor(home)
        val iconBottom = m.dockIconTop + m.iconEdge
        // Between the dock icons, from the shadow's end down to the icon bottoms, the only darkening
        // left is each icon's own drop shadow (IconChrome), which page icons cast too. So the dock gap's
        // darkening ratio (1 − home/reference) must match the gap between page row-0 icons at the
        // same offset from the icon top, within quantisation: no fill, no tint, no leftover shadow.
        fun darkening(x: Int, y: Int): Double =
            1.0 - lum(home.getPixel(x, y)).toDouble() / lum(reference.getPixel(x, y)).toDouble()
        for (slot in 0 until 3) {
            val dockGap = m.dockIconLeft(slot + 1) - (m.dockIconLeft(slot) + m.iconEdge)
            val pageGap = m.iconLeft(slot + 1) - (m.iconLeft(slot) + m.iconEdge)
            assertWithMessage("gap widths slot $slot").that(abs(dockGap - pageGap)).isAtMost(1f)
            val dockX = ((m.dockIconLeft(slot) + m.iconEdge + m.dockIconLeft(slot + 1)) / 2f).toInt()
            val pageX = ((m.iconLeft(slot) + m.iconEdge + m.iconLeft(slot + 1)) / 2f).toInt()
            for (y in ceil(m.dockInsetBottomY).toInt() until iconBottom.toInt()) {
                val pageY = (m.iconTop(0) + (y - m.dockIconTop)).roundToInt()
                val tolerance = 4.0 / lum(reference.getPixel(dockX, y)) + 4.0 / lum(reference.getPixel(pageX, pageY))
                assertWithMessage("gap $slot y=$y").that(darkening(dockX, y))
                    .isWithin(tolerance).of(darkening(pageX, pageY))
            }
        }
        // Below the labels, clear of their text-shadow tail (offset + blur, IconLabel), to the bottom edge.
        for (y in ceil(m.dockIconTop + m.dockSlotHeight + 6f * m.density).toInt() until home.height) {
            for (x in 0 until home.width step 3) {
                assertWithMessage("below labels ($x, $y)").that(home.getPixel(x, y)).isEqualTo(reference.getPixel(x, y))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun highlightAndSeamAreVisibleOverTheBrightIos4Wallpaper() {
        // T041, US2 acceptance scenario 2: over the bright wallpaper both the highlight and the seam show.
        var showHome by mutableStateOf(true)
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                if (showHome) {
                    HomeSurface(state = dockState(fullDock, HomeBackground.IOS4), iconLoader = iconLoader, actions = HomeActions())
                } else {
                    HomeBackgroundLayer(HomeBackground.IOS4)
                }
            }
        }
        waitForWallpaper()
        val home = capture()
        showHome = false
        composeRule.waitForIdle()
        waitForWallpaper()
        val reference = capture()
        val m = metricsFor(home)
        val top = m.dockDividerY.roundToInt()
        val highlightRows = (1.5f * m.density).roundToInt()
        val borderRows = (2.5f * m.density).roundToInt()
        for (x in 0 until home.width) {
            for (r in 0 until highlightRows) {
                assertWithMessage("IOS4 highlight x=$x row=$r").that(lum(home.getPixel(x, top + r)))
                    .isGreaterThan(lum(reference.getPixel(x, top + r)))
            }
            for (r in highlightRows until borderRows) {
                assertWithMessage("IOS4 seam x=$x row=$r").that(lum(home.getPixel(x, top + r)))
                    .isLessThan(lum(reference.getPixel(x, top + r)) - 30)
            }
        }
    }

    // ---- T012 (US2): full-width glass border, fixed rows (V3, V6, I6; SC-002) ----

    private val gray = Color(0xFF808080)
    private val grayArgb = android.graphics.Color.rgb(128, 128, 128)

    private fun lum(argb: Int): Int =
        android.graphics.Color.red(argb) + android.graphics.Color.green(argb) + android.graphics.Color.blue(argb)

    /** Direct [DockDivider] over a uniform mid-gray box, placed as HomeSurface places it. */
    private fun renderDirectDivider(rtl: Boolean = false): IosGridMetrics {
        var captured: IosGridMetrics? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                BoxWithConstraints(Modifier.fillMaxSize().background(gray)) {
                    val density = LocalDensity.current
                    val m = with(density) {
                        IosGridMetrics(maxWidth.toPx(), maxHeight.toPx(), density.density, density.fontScale)
                    }
                    captured = m
                    DockDivider(m, Modifier.offset { IntOffset(0, m.dockDividerY.roundToInt()) })
                }
            }
        }
        composeRule.waitForIdle()
        return captured!!
    }

    private fun assertGlassBorderRows(bitmap: Bitmap, m: IosGridMetrics, label: String) {
        val top = m.dockDividerY.roundToInt()
        val highlightRows = (1.5f * m.density).roundToInt()
        val borderRows = (2.5f * m.density).roundToInt()
        val seam = android.graphics.Color.rgb(87, 87, 87) // Black α 0.32 over 128
        for (x in 0 until bitmap.width) {
            assertWithMessage("$label above divider x=$x").that(bitmap.getPixel(x, top - 1)).isEqualTo(grayArgb)
            for (r in 0 until highlightRows) {
                assertWithMessage("$label highlight x=$x row=$r").that(lum(bitmap.getPixel(x, top + r)))
                    .isGreaterThan(lum(grayArgb))
            }
        }
        for (x in 0 until bitmap.width step 7) {
            for (r in highlightRows until borderRows) {
                val p = bitmap.getPixel(x, top + r)
                assertWithMessage("$label seam x=$x row=$r").that(android.graphics.Color.red(p))
                    .isIn(com.google.common.collect.Range.closed(android.graphics.Color.red(seam) - 2, android.graphics.Color.red(seam) + 2))
            }
            for (y in top + borderRows until (m.dockInsetBottomY + 2f).toInt()) {
                assertWithMessage("$label below band x=$x y=$y").that(lum(bitmap.getPixel(x, y))).isAtMost(lum(grayArgb))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dividerIsAFullWidthGlassBorder() {
        val m = renderDirectDivider()
        assertGlassBorderRows(capture(), m, "LTR")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dividerIsIdenticalInRtl() {
        val m = renderDirectDivider(rtl = true)
        assertGlassBorderRows(capture(), m, "RTL")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun homeSurfaceCarriesTheDividerWithAnEmptyOrAFullDock() {
        var slots by mutableStateOf(emptyDock)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = dockState(slots), iconLoader = iconLoader, actions = HomeActions())
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_divider").assertExists()
        composeRule.onNodeWithTag("dock_shelf").assertDoesNotExist()
        slots = fullDock
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_divider").assertExists()
    }

    // ---- T013 (US2): the divider reaches the physical window edges (FR-003, V3, G4; SC-002) ----

    private fun renderLandscapeWithSideInsets(rtl: Boolean, showHome: () -> Boolean) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                KlarheitTheme(darkTheme = true) {
                    if (showHome()) {
                        HomeSurface(
                            state = dockState(emptyDock, HomeBackground.IOS6),
                            iconLoader = iconLoader,
                            actions = HomeActions(),
                            safeInsets = WindowInsets(left = 48.dp, top = 24.dp, right = 32.dp, bottom = 16.dp),
                        )
                    } else {
                        HomeBackgroundLayer(HomeBackground.IOS6)
                    }
                }
            }
        }
        waitForWallpaper()
    }

    /** 013: the landscape metrics of a capture taken under the 48/24/32/16 dp safe insets. */
    private fun landscapeMetricsFor(bitmap: Bitmap): LandscapeGridMetrics {
        val d = composeRule.density.density
        return LandscapeGridMetrics(
            gridWidth = bitmap.width - (48f + 32f) * d,
            gridHeight = bitmap.height - (24f + 16f) * d,
            windowShortSide = bitmap.height.toFloat(),
            windowLongSide = bitmap.width.toFloat(),
            density = d,
            fontScale = composeRule.density.fontScale,
        )
    }

    /** 013 (contract L2): the dock is one column of 4 slots, inset by the safe area. */
    private fun assertDockColumnBounds(m: LandscapeGridMetrics, leftInsetDp: Float, topInsetDp: Float, rtl: Boolean) {
        val d = m.density
        (0 until 4).forEach { slot ->
            val b = composeRule.onNodeWithTag("dock_$slot").getBoundsInRoot()
            assertWithMessage("dock_$slot left").that(b.left.value)
                .isWithin(0.75f).of(leftInsetDp + (m.dockOriginX(rtl) + m.dockSlotLeft(slot, rtl)) / d)
            assertWithMessage("dock_$slot top").that(b.top.value).isWithin(0.75f).of(topInsetDp + m.dockSlotTop(slot) / d)
            assertWithMessage("dock_$slot width").that(b.right.value - b.left.value)
                .isWithin(0.75f).of(m.dockSlotWidth / d)
        }
    }

    /** Captures HomeSurface and its background-only reference; returns (home, reference, metrics). */
    private fun captureLandscapePair(rtl: Boolean): Triple<Bitmap, Bitmap, LandscapeGridMetrics> {
        var showHome by mutableStateOf(true)
        renderLandscapeWithSideInsets(rtl) { showHome }
        val home = capture()
        val m = landscapeMetricsFor(home)
        assertDockColumnBounds(m, leftInsetDp = 48f, topInsetDp = 24f, rtl = rtl)
        showHome = false
        composeRule.waitForIdle()
        waitForWallpaper()
        return Triple(home, capture(), m)
    }

    /**
     * 013 (contract L6): the physical x of the band's grid-side edge, placed exactly as HomeSurface
     * places it, and the direction from it into the band (-1: leftwards in LTR, +1 in RTL).
     */
    private fun gridSideEdge(m: LandscapeGridMetrics, rtl: Boolean): Pair<Int, Int> {
        val leftPx = (48f * m.density).roundToInt()
        return if (rtl) {
            (leftPx + (m.gridWidth - m.dockDividerX).roundToInt()) to 1
        } else {
            (leftPx + m.dockInsetX.roundToInt() + (m.dockDividerX - m.dockInsetX).roundToInt()) to -1
        }
    }

    private fun assertDividerSpansTheWindow(rtl: Boolean) {
        val (home, reference, m) = captureLandscapePair(rtl)
        val (edge, into) = gridSideEdge(m, rtl)
        val highlight = (1.5f * m.density).roundToInt()
        val border = (2.5f * m.density).roundToInt()
        // Column index i (0 = the band's grid-side column) to physical x.
        fun col(i: Int) = if (into < 0) edge - 1 - i else edge + i
        val outside = if (into < 0) edge else edge - 1
        // Every physical row, the safe-inset rows included: the grid side untouched, the highlight
        // lighter, the seam darker, and nothing in the shadow lighter.
        for (y in 0 until home.height) {
            assertWithMessage("grid side y=$y rtl=$rtl").that(home.getPixel(outside, y)).isEqualTo(reference.getPixel(outside, y))
            for (i in 0 until highlight) {
                assertWithMessage("highlight y=$y col=$i rtl=$rtl").that(lum(home.getPixel(col(i), y)))
                    .isGreaterThan(lum(reference.getPixel(col(i), y)))
            }
            for (i in highlight until border) {
                assertWithMessage("seam y=$y col=$i rtl=$rtl").that(lum(home.getPixel(col(i), y)))
                    .isLessThan(lum(reference.getPixel(col(i), y)))
            }
            for (i in border until border + 20) {
                assertWithMessage("shadow y=$y col=$i rtl=$rtl").that(lum(home.getPixel(col(i), y)))
                    .isAtMost(lum(reference.getPixel(col(i), y)))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h393dp-xhdpi")
    fun dividerReachesThePhysicalEdgesUnderSideInsets() = assertDividerSpansTheWindow(rtl = false)

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h393dp-xhdpi")
    fun dividerReachesThePhysicalEdgesUnderSideInsetsInRtl() = assertDividerSpansTheWindow(rtl = true)

    // ---- T017 (US3): negative elevation, the inner shadow (V4, V5; FR-005; SC-003) ----

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun innerShadowFadesMonotonicallyToTheIconsMiddle() {
        val m = renderDirectDivider()
        val bitmap = capture()
        val top = m.dockDividerY.roundToInt()
        val firstShadowRow = top + (2.5f * m.density).roundToInt()
        val end = ceil(m.dockInsetBottomY).toInt()
        val grayLum = lum(grayArgb)
        val columns = (0 until bitmap.width step 5).toList()
        fun meanLum(y: Int) = columns.map { lum(bitmap.getPixel(it, y)) }.average()
        // Nothing above the divider.
        for (y in top - 40 until top) {
            assertWithMessage("above y=$y").that(meanLum(y)).isEqualTo(grayLum.toDouble())
        }
        // Darkest right under the seam, then non-decreasing (≤ 1/255 per channel of dithering).
        assertWithMessage("first shadow row").that(meanLum(firstShadowRow)).isLessThan(grayLum.toDouble())
        for (y in firstShadowRow + 1 until end) {
            assertWithMessage("monotonic y=$y").that(meanLum(y)).isAtLeast(meanLum(y - 1) - 3.0)
        }
        // Untouched backdrop (±1/255) from the icons' vertical middle down.
        for (y in end until end + 60) {
            for (x in columns) {
                val p = bitmap.getPixel(x, y)
                assertWithMessage("after shadow ($x, $y)").that(android.graphics.Color.red(p)).isIn(com.google.common.collect.Range.closed(127, 129))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h393dp-xhdpi")
    fun innerShadowDarkensTheInsetColumns() {
        // 013: the band is vertical; its inner shadow also darkens the top and bottom safe-inset rows.
        run {
            val rtl = false // one setContent per test; the RTL band is covered by the RTL divider test
            val (home, reference, m) = captureLandscapePair(rtl)
            val (edge, into) = gridSideEdge(m, rtl)
            val border = (2.5f * m.density).roundToInt()
            val x = if (into < 0) edge - 1 - border else edge + border
            for (y in listOf(0, home.height - 1)) {
                assertWithMessage("shadow y=$y rtl=$rtl").that(lum(home.getPixel(x, y))).isLessThan(lum(reference.getPixel(x, y)))
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun innerShadowNeverDarkensOpaqueIconOrLabelPixels() {
        var withDivider by mutableStateOf(true)
        var metrics: IosGridMetrics? = null
        val state = dockState(fullDock)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                BoxWithConstraints(Modifier.fillMaxSize().background(gray)) {
                    val density = LocalDensity.current
                    val m = with(density) {
                        IosGridMetrics(maxWidth.toPx(), maxHeight.toPx(), density.density, density.fontScale)
                    }
                    metrics = m
                    if (withDivider) DockDivider(m, Modifier.offset { IntOffset(0, m.dockDividerY.roundToInt()) })
                    Box(Modifier.offset { IntOffset(0, m.dockIconTop.roundToInt()) }) {
                        dev.klarheit.launcher.ui.home.DockRow(
                            dock = state.layout.dock, apps = state.apps, folders = state.layout.folders,
                            metrics = m, iconLoader = iconLoader, editMode = false, reducedMotion = true,
                            onTapApp = { _, _, _ -> }, onTapFolder = {}, onLongPressItem = { _, _ -> },
                            onLongPressFolder = {}, onLongPressEmpty = {}, onHoldStart = {}, onHoldEnd = {},
                            onDragStart = { _, _, _ -> }, onDrag = {}, onDragEnd = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val with = capture()
        withDivider = false
        composeRule.waitForIdle()
        val without = capture()
        val m = metrics!!
        // Opaque icon interiors (inside the squircle, away from its corners), in the shadowed band.
        for (slot in 0 until 4) {
            val cx = (m.dockIconLeft(slot) + 0.5f * m.iconEdge).toInt()
            for (dy in listOf(0.15f, 0.30f, 0.45f)) {
                val y = (m.dockIconTop + dy * m.iconEdge).toInt()
                for (dx in listOf(-0.2f, 0f, 0.2f)) {
                    val x = cx + (dx * m.iconEdge).toInt()
                    assertWithMessage("icon $slot ($x, $y)").that(with.getPixel(x, y)).isEqualTo(without.getPixel(x, y))
                }
            }
        }
        // Labels sit below the shadow's end, so the whole label band is identical.
        val labelTop = ceil(m.dockIconTop + m.iconEdge).toInt()
        for (y in labelTop until (m.dockIconTop + m.dockSlotHeight).toInt()) {
            for (x in 0 until with.width step 2) {
                assertWithMessage("label band ($x, $y)").that(with.getPixel(x, y)).isEqualTo(without.getPixel(x, y))
            }
        }
    }
}
