package dev.klarheit.launcher.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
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
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.DragState
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 013 T010: the landscape home (contract L1–L8, M5–M9, P1–P3, D3; FR-001–FR-008, SC-001, SC-002).
 * Rotations are simulated by switching a `requiredSize` box inside a square window (tasks.md).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeHomeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val iconLoader: IconLoader
        get() = IconLoader(ApplicationProvider.getApplicationContext())

    private val keys = LayoutFixtures.apps(60)
    private val apps: Map<dev.klarheit.launcher.model.AppKey, InstalledApp> = keys.mapIndexed { i, k -> InstalledApp(key = k, label = "App ${i + 1}") }.associateBy { it.key }

    private fun app(i: Int) = ItemRef.App(keys[i])

    private fun state(
        pages: List<Map<Int, ItemRef>>,
        dock: List<ItemRef?> = listOf(app(50), app(51), app(52), app(53)),
        currentPage: Int = 0,
        background: HomeBackground = HomeBackground.BLACK,
        folders: Map<String, dev.klarheit.launcher.layout.Folder> = emptyMap(),
    ): HomeUiState {
        val layout = HomeLayout(
            pages = pages.mapIndexed { i, cells -> HomePage(i, cells) },
            dock = Dock(dock),
            folders = folders,
        ).validate()
        return HomeUiState(
            layout = layout, apps = apps, currentPage = currentPage, pageCount = layout.pages.size,
            isDefaultLauncher = true, background = background,
        )
    }

    private fun full(start: Int, count: Int = 20) = (0 until count).associateWith { app(start + it) }

    /** Holder state, so page changes and layout edits flow back like the ViewModel's. */
    private var holder by mutableStateOf<HomeUiState?>(null)
    private var size by mutableStateOf(DpSize(852.dp, 393.dp))
    private val pageChanges = mutableListOf<Int>()
    private val moves = mutableListOf<Int>()
    private var cancels = 0
    private var ends = 0
    private var dragStarts = mutableListOf<SlotLocation>()

    @Composable
    private fun Host(rtl: Boolean = false, insets: WindowInsets = WindowInsets(0, 0, 0, 0)) {
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.requiredSize(size).testTag("host"), contentAlignment = Alignment.TopStart) {
                    val s = holder ?: return@Box
                    HomeSurface(
                        state = s,
                        iconLoader = iconLoader,
                        actions = HomeActions(
                            onPageChanged = { p -> pageChanges += p; holder = holder!!.copy(currentPage = p) },
                            onDragStart = { item, loc, pointer -> dragStarts += loc; holder = holder!!.copy(drag = DragState(item, loc, pointer)) },
                            onDragMove = { pointer, page, cell, slot ->
                                moves += page
                                holder = holder!!.copy(
                                    drag = holder!!.drag?.copy(pointer = pointer, hoveredPage = page, hoveredCell = cell, hoveredDockSlot = slot, isOverDock = slot != null),
                                )
                            },
                            onDragEnd = { ends++; holder = holder!!.copy(drag = null) },
                            onDragCancel = { cancels++; holder = holder!!.copy(drag = null) },
                        ),
                        safeInsets = insets,
                    )
                }
            }
        }
    }

    /** Bounds in root px. */
    private fun bounds(tag: String): Rect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** The simulated window: a box centred in the square test window. */
    private fun host(): Rect = bounds("host")

    private fun displayed(tag: String): Boolean {
        val h = host()
        val nodes = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.any { n ->
            val r = n.boundsInRoot
            r.width > 0 && r.height > 0 && r.left >= h.left - 0.5f && r.top >= h.top - 0.5f &&
                r.right <= h.right + 0.5f && r.bottom <= h.bottom + 0.5f
        }
    }

    private fun tagCount(tag: String) = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun dotsDescription(): String =
        composeRule.onNodeWithTag("dots").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()

    private fun swipeBy(dx: Float, dy: Float) {
        composeRule.onRoot().performTouchInput {
            val start = Offset(width * 0.62f, height * 0.5f)
            swipe(start, start + Offset(dx, dy), durationMillis = 200)
        }
        composeRule.waitForIdle()
    }

    // ---- layout: dock column, dots, grid, divider (FR-001–FR-004, SC-001) ----

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun dockColumnDotsAndASixColumnGrid() {
        holder = state(listOf(full(0), full(20)))
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        val docks = (0 until 4).map { bounds("dock_$it") }
        val left = docks.minOf { it.left }
        val right = docks.maxOf { it.right }
        assertWithMessage("dock in one column at the left").that(right - left).isLessThan(docks[0].width + 1f)
        assertThat(left - host().left).isLessThan(30f * composeRule.density.density)
        docks.zipWithNext().forEach { (a, b) -> assertThat(b.top).isGreaterThan(a.top) }
        val dots = bounds("dots")
        assertWithMessage("dots vertical").that(dots.height).isGreaterThan(dots.width)
        val cells = (0 until 20).map { bounds("cell_0_$it") }
        assertWithMessage("dots right of the dock").that(dots.left).isAtLeast(right)
        assertWithMessage("grid right of the dots").that(cells.minOf { it.left }).isAtLeast(dots.right)
        assertWithMessage("columns").that(cells.map { it.left.toInt() }.distinct().size).isEqualTo(6)
        assertWithMessage("rows").that(cells.map { it.top.toInt() }.distinct().size).isEqualTo(4)
        (20 until 24).forEach { assertWithMessage("unmapped cell_0_$it").that(tagCount("cell_0_$it")).isEqualTo(0) }
        // Dock slot k aligns with row k.
        val rowTops = cells.map { it.top }.distinct().sorted()
        docks.forEachIndexed { k, b -> assertThat(b.top).isWithin(1.5f).of(rowTops[k]) }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun rtlMirrorsTheDockToTheRight() {
        holder = state(listOf(full(0)))
        composeRule.setContent { Host(rtl = true) }
        composeRule.waitForIdle()
        val h = host()
        (0 until 4).forEach { assertThat(bounds("dock_$it").right).isGreaterThan(h.right - 30f * composeRule.density.density) }
        assertThat(bounds("cell_0_0").left).isGreaterThan(bounds("cell_0_1").left)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun verticalDividerReachesThePhysicalTopAndBottomWithNothingOnTheGridSide() {
        holder = state(listOf(full(0), full(20)), background = HomeBackground.IOS6)
        val insets = WindowInsets(left = 0.dp, top = 24.dp, right = 0.dp, bottom = 16.dp)
        var showSurface by mutableStateOf(true)
        composeRule.setContent {
            Box(Modifier.requiredSize(size).testTag("ref_host")) {
                if (showSurface) {
                    Host(insets = insets)
                } else {
                    KlarheitTheme(darkTheme = true) { dev.klarheit.launcher.ui.home.HomeBackgroundLayer(HomeBackground.IOS6) }
                }
            }
        }
        val waitReady = {
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty() }
            composeRule.waitForIdle()
        }
        waitReady()
        val home = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val dots = bounds("dots") // the dots sit just right of the divider
        showSurface = false
        waitReady()
        val ref = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val d = composeRule.density.density
        // Find the divider's highlight column: the first column left of the dots that is lighter
        // than the reference at the very top row, and check the band at the top and bottom rows.
        val dividerX = checkNotNull(lighterColumn(home, ref, dots.left.toInt(), bounds("ref_host").top.toInt() + 1)) { "no highlight column at the top edge" }
        val box = bounds("ref_host")
        for (y in listOf(box.top.toInt() + 1, box.center.y.toInt(), box.bottom.toInt() - 2)) {
            assertWithMessage("highlight at y=$y").that(lum(home.getPixel(dividerX, y))).isGreaterThan(lum(ref.getPixel(dividerX, y)))
            val seam = (dividerX - 2f * d).toInt()
            assertWithMessage("seam/shadow darker at y=$y").that(lum(home.getPixel(seam, y))).isLessThan(lum(ref.getPixel(seam, y)))
            val gridSide = (dividerX + 3f * d).toInt()
            assertWithMessage("grid side untouched at y=$y").that(home.getPixel(gridSide, y)).isEqualTo(ref.getPixel(gridSide, y))
        }
    }

    /** 013 T048 (edge case "Right-to-left languages", FR-008): highlight and drag image are not mirrored twice. */
    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun rtlDropHighlightSitsOnTheHoveredTargetAndTheGhostFollowsThePointer() {
        var rtl by mutableStateOf(true)
        holder = state(listOf(full(0)))
        composeRule.setContent { Host(rtl = rtl) }
        composeRule.waitForIdle()
        fun centreX(tag: String) = bounds(tag).center.x
        val dragged = DragState(app(5), SlotLocation.Page(0, 5), Offset(400f, 300f))
        // Over dock slot 0 (the column on the right in RTL).
        holder = holder!!.copy(drag = dragged.copy(isOverDock = true, hoveredDockSlot = 0))
        composeRule.waitForIdle()
        assertThat(centreX("drop_highlight")).isWithin(4f).of(centreX("icon_${keys[50].stableId}"))
        // Over page cell 0 (the top-right cell in RTL).
        holder = holder!!.copy(drag = dragged.copy(hoveredPage = 0, hoveredCell = 0))
        composeRule.waitForIdle()
        assertThat(centreX("drop_highlight")).isWithin(4f).of(centreX("icon_${keys[0].stableId}"))
        // The same physical pointer puts the ghost at the same physical x in both directions.
        val rtlGhost = centreX("drag_ghost")
        rtl = false
        composeRule.waitForIdle()
        assertThat(centreX("drag_ghost")).isWithin(2f).of(rtlGhost)
        assertThat(centreX("drop_highlight")).isWithin(4f).of(centreX("icon_${keys[0].stableId}"))
    }

    /** 013 T049 (FR-003, contract L1/L5): the very first frame already sizes from the full window. */
    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun theFirstFrameUsesTheFullWindowShortSide() {
        holder = state(listOf(full(0), full(20)))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { Host(insets = WindowInsets(0, 96, 0, 48)) }
        val first = bounds("dots")
        val firstIcon = bounds("icon_${keys[0].stableId}")
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        val settled = bounds("dots")
        assertWithMessage("dot column width, first frame vs settled").that(first.width).isWithin(0.5f).of(settled.width)
        assertWithMessage("icon width, first frame vs settled").that(firstIcon.width).isWithin(0.5f).of(bounds("icon_${keys[0].stableId}").width)
    }

    private fun lighterColumn(home: Bitmap, ref: Bitmap, fromX: Int, y: Int): Int? =
        (fromX downTo 0).firstOrNull { x -> lum(home.getPixel(x, y)) > lum(ref.getPixel(x, y)) + 4 }

    private fun lum(c: Int): Int =
        (299 * android.graphics.Color.red(c) + 587 * android.graphics.Color.green(c) + 114 * android.graphics.Color.blue(c)) / 1000

    // ---- vertical paging (FR-005, SC-002) ----

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun verticalSwipesPageAndHorizontalSwipesDoNot() {
        holder = state(listOf(full(0), full(20)))
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        swipeBy(-500f, 0f)
        assertWithMessage("horizontal swipe").that(holder!!.currentPage).isEqualTo(0)
        swipeBy(0f, -400f)
        assertWithMessage("swipe up").that(holder!!.currentPage).isEqualTo(1)
        assertThat(displayed("cell_1_0")).isTrue()
        swipeBy(0f, 400f)
        assertWithMessage("swipe down").that(holder!!.currentPage).isEqualTo(0)
        assertThat(dotsDescription()).isEqualTo("Page 1 of 2")
    }

    // ---- rotation (FR-007, M5, D3) ----

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun rotationKeepsThePageAndShowsEachItemOnce() {
        holder = state(listOf(full(0), full(20), full(40, 5)), currentPage = 1)
        size = DpSize(393.dp, 852.dp)
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        assertThat(displayed("cell_1_0")).isTrue()
        size = DpSize(852.dp, 393.dp)
        composeRule.waitForIdle()
        assertWithMessage("landscape shows portrait page 1").that(displayed("cell_1_0")).isTrue()
        assertThat(displayed("cell_0_0")).isFalse()
        (0 until 20).forEach { assertWithMessage("cell_1_$it once").that(tagCount("cell_1_$it")).isEqualTo(1) }
        size = DpSize(393.dp, 852.dp)
        composeRule.waitForIdle()
        assertThat(displayed("cell_1_0")).isTrue()
        assertThat(holder!!.currentPage).isEqualTo(1)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun rotationDuringADragCancelsItForPageDockAndFolderSources() {
        val folder = LayoutFixtures.folder(id = "f1", name = "Social", apps = listOf(keys[58], keys[59]))
        for (source in listOf<SlotLocation>(SlotLocation.Page(0, 3), SlotLocation.DockSlot(1), SlotLocation.InsideFolder("f1", 0, 0))) {
            cancels = 0
            ends = 0
            size = DpSize(393.dp, 852.dp)
            holder = state(listOf(full(0, 10) + (10 to ItemRef.Folder("f1"))), folders = mapOf("f1" to folder))
            if (source == SlotLocation.Page(0, 3)) composeRule.setContent { Host() }
            composeRule.waitForIdle()
            // The drag starts after the first composition, then the window rotates.
            holder = holder!!.copy(drag = DragState(app(3), source, Offset(200f, 300f), leftFolder = true))
            composeRule.waitForIdle()
            size = DpSize(852.dp, 393.dp)
            composeRule.waitForIdle()
            assertWithMessage("$source cancelled").that(cancels).isEqualTo(1)
            assertWithMessage("$source not dropped").that(ends).isEqualTo(0)
            assertThat(holder!!.drag).isNull()
        }
    }

    // ---- 4-column continuation pages (M5, M6, M7, M8, M9) ----

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun continuationPageSurvivesTheResyncAndBackGoesToPageZero() {
        size = DpSize(560.dp, 360.dp)
        holder = state(listOf(full(0), full(20)), currentPage = 1)
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        assertThat(displayed("cell_1_0")).isTrue()
        // Page 0 has items in cells 16–19, page 1 too: 4 landscape pages.
        assertThat(dotsDescription()).isEqualTo("Page 3 of 4")
        swipeBy(0f, 300f)
        assertWithMessage("on the continuation of page 0").that(displayed("cell_0_16")).isTrue()
        assertThat(holder!!.currentPage).isEqualTo(0)
        assertThat(dotsDescription()).isEqualTo("Page 2 of 4")
        assertWithMessage("continuation cell 4 has no tag of its own").that(tagCount("cell_0_4")).isEqualTo(1)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertThat(displayed("cell_0_0")).isTrue()
        assertThat(dotsDescription()).isEqualTo("Page 1 of 4")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun dragsOnAndAfterAContinuationUsePortraitTerms() {
        size = DpSize(560.dp, 360.dp)
        holder = state(listOf(full(0), full(20)), currentPage = 0)
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        swipeBy(0f, -300f)
        assertThat(displayed("cell_0_17")).isTrue()
        composeRule.onNodeWithTag("cell_0_17", useUnmergedTree = true).performTouchInput {
            down(center); advanceEventTime(400); moveBy(Offset(1f, 0f)); moveBy(Offset(0f, 40f)); up()
        }
        composeRule.waitForIdle()
        assertThat(dragStarts.last()).isEqualTo(SlotLocation.Page(0, 17))
        swipeBy(0f, -300f)
        assertThat(displayed("cell_1_0")).isTrue()
        moves.clear()
        composeRule.onNodeWithTag("cell_1_5", useUnmergedTree = true).performTouchInput {
            down(center); advanceEventTime(400); moveBy(Offset(1f, 0f)); moveBy(Offset(40f, 0f)); up()
        }
        composeRule.waitForIdle()
        assertWithMessage("drag page args are portrait").that(moves.distinct()).containsExactly(1)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun aContinuationAppearingOrVanishingKeepsTheVisiblePage() {
        size = DpSize(560.dp, 360.dp)
        holder = state(listOf(full(0, 10), full(20)), currentPage = 1)
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        // Page 1 is full (continuation after it): (0), (1), (1,16).
        assertThat(dotsDescription()).isEqualTo("Page 2 of 3")
        // Page 0 gains an item in cell 17: a continuation appears before the visible page.
        holder = holder!!.let { s ->
            val layout = s.layout.copy(pages = listOf(HomePage(0, full(0, 10) + (17 to app(45))), s.layout.pages[1])).validate()
            s.copy(layout = layout)
        }
        composeRule.waitForIdle()
        assertThat(displayed("cell_1_0")).isTrue()
        assertThat(holder!!.currentPage).isEqualTo(1)
        assertThat(dotsDescription()).isEqualTo("Page 3 of 4")
        // ...and vanishes again.
        holder = holder!!.let { s -> s.copy(layout = s.layout.copy(pages = listOf(HomePage(0, full(0, 10)), s.layout.pages[1])).validate()) }
        composeRule.waitForIdle()
        assertThat(displayed("cell_1_0")).isTrue()
        assertThat(holder!!.currentPage).isEqualTo(1)
        // Emptying the last page keeps a consistent page.
        holder = holder!!.let { s ->
            val layout = s.layout.copy(pages = listOf(HomePage(0, full(0, 10)))).validate()
            s.copy(layout = layout, pageCount = 1, currentPage = 0)
        }
        composeRule.waitForIdle()
        assertThat(displayed("cell_0_0")).isTrue()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun holdingOverTheBottomDockSlotDoesNotPageButTheGridBottomDoes() {
        holder = state(listOf(full(0), full(20)))
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        val h = host()
        val dock3 = bounds("dock_3")
        // The bottom dock slot lies in the bottom 36 dp zone, but the dock column never pages (P2).
        holder = holder!!.copy(drag = DragState(app(0), SlotLocation.Page(0, 0), Offset(dock3.center.x, h.bottom - 4f)))
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertThat(holder!!.currentPage).isEqualTo(0)
        holder = holder!!.copy(drag = holder!!.drag!!.copy(pointer = Offset(bounds("cell_0_14").center.x, h.bottom - 4f)))
        composeRule.waitForIdle()
        repeat(3) {
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitForIdle()
        }
        assertThat(holder!!.currentPage).isEqualTo(1)
    }

    // ---- empty space, empty dock and dock folder ----

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun longPressInTheStripBetweenDockAndGridOpensTheMenu() {
        holder = state(listOf(full(0), full(20)))
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        val dots = bounds("dots")
        composeRule.onRoot().performTouchInput {
            val p = Offset(dots.center.x, host().top + host().height * 0.1f)
            down(p); advanceEventTime(800); up()
        }
        composeRule.waitForIdle()
        assertThat(tagCount("empty_area_menu")).isEqualTo(1)
    }

    /** 013 T054 (FR-008, edge case RTL): the mirrored strip takes the long-press and the menu opens at the finger. */
    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun rtlLongPressInTheStripBetweenDockAndGridOpensTheMenuAtTheFinger() {
        holder = state(listOf(full(0), full(20)))
        composeRule.setContent { Host(rtl = true) }
        composeRule.waitForIdle()
        val dots = bounds("dots")
        val p = Offset(dots.center.x, host().top + host().height * 0.1f)
        composeRule.onRoot().performTouchInput { down(p); advanceEventTime(800); up() }
        composeRule.waitForIdle()
        assertThat(tagCount("empty_area_menu")).isEqualTo(1)
        // The menu's anchor sits at the finger (the popup's own bounds are in its own window).
        val anchor = composeRule.onNodeWithTag("empty_area_menu_anchor", useUnmergedTree = true).fetchSemanticsNode().positionInRoot
        assertWithMessage("menu anchor x vs finger").that(anchor.x - host().left).isWithin(4f).of(p.x - host().left)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h852dp-xhdpi")
    fun emptyDockAndDockFolderRender() {
        val folder = LayoutFixtures.folder(id = "f1", name = "Social", apps = listOf(keys[58], keys[59]))
        holder = state(listOf(full(0)), dock = listOf(null, ItemRef.Folder("f1"), null, null), folders = mapOf("f1" to folder))
        composeRule.setContent { Host() }
        composeRule.waitForIdle()
        (0 until 4).forEach { assertThat(tagCount("dock_$it")).isEqualTo(1) }
        assertThat(bounds("dock_1").top).isGreaterThan(bounds("dock_0").top)
    }
}
