package dev.klarheit.launcher.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.PreviewAppKey
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 013 T025 (contract D1–D5, F2; FR-010–FR-012): while an item is dragged, only the drag image shows it;
 * its source is invisible, has no semantics, and keeps its gesture.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class DragSourceHiddenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconLoader get() = IconLoader(ApplicationProvider.getApplicationContext())
    private val keys = LayoutFixtures.apps(30)
    private val apps: Map<dev.klarheit.launcher.model.AppKey, InstalledApp> = keys.mapIndexed { i, k -> InstalledApp(k, "Name ${i + 1}") }.associateBy { it.key }
    private fun app(i: Int) = ItemRef.App(keys[i])

    private fun layout(withSource: Boolean, dockSource: Boolean = false): HomeLayout = HomeLayout(
        pages = listOf(HomePage(0, (0 until 10).filter { withSource || dockSource || it != 3 }.associateWith { app(it) } + (11 to ItemRef.Folder("f")))),
        dock = Dock(listOf(app(20), if (withSource || !dockSource) app(21) else null, app(22), null)),
        folders = mapOf("f" to Folder("f", "Folder", listOf((0 until 5).associate { it to keys[24 + it] }))),
    ).validate()

    private var state by mutableStateOf<HomeUiState?>(null)

    private fun show(initial: HomeUiState, onDragMove: () -> Unit = {}) {
        state = initial
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = state!!,
                    iconLoader = iconLoader,
                    reducedMotion = true,
                    actions = HomeActions(
                        onDragStart = { item, loc, p -> state = state!!.copy(drag = DragState(item, loc, p)) },
                        onDragMove = { p, page, cell, slot ->
                            onDragMove()
                            state = state!!.copy(drag = state!!.drag?.copy(pointer = p, hoveredPage = page, hoveredCell = cell, hoveredDockSlot = slot))
                        },
                        onDragEnd = { state = state!!.copy(drag = null) },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun home(layout: HomeLayout, drag: DragState?) =
        HomeUiState(layout = layout, apps = apps, pageCount = 1, isDefaultLauncher = true, drag = drag)

    private fun capture(): Bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun assertSameRegion(a: Bitmap, b: Bitmap, r: Rect, label: String) {
        for (y in r.top.toInt() until r.bottom.toInt() step 2) {
            for (x in r.left.toInt() until r.right.toInt() step 2) {
                assertWithMessage("$label ($x, $y)").that(a.getPixel(x, y)).isEqualTo(b.getPixel(x, y))
            }
        }
    }

    /** Nodes accessibility services see (the merged tree) with app [i]'s name. */
    private fun descriptions(i: Int) =
        composeRule.onAllNodesWithContentDescription(apps.getValue(keys[i]).label).fetchSemanticsNodes().size

    /** The ghost sits far from the source, over the empty lower grid. */
    private val ghostAt = Offset(600f, 1150f)

    @Test
    fun pageSourceIsInvisibleWithoutSemanticsWhileTheGhostShows() {
        val drag = DragState(app(3), SlotLocation.Page(0, 3), ghostAt)
        show(home(layout(withSource = true), drag))
        val cell = bounds("cell_0_3")
        val dragging = capture()
        assertWithMessage("one node with the name: the ghost").that(descriptions(3)).isEqualTo(1)
        state = home(layout(withSource = false), drag)
        composeRule.waitForIdle()
        assertSameRegion(dragging, capture(), cell, "page source")
        // Drag over: the item is back.
        state = home(layout(withSource = true), null)
        composeRule.waitForIdle()
        assertThat(descriptions(3)).isEqualTo(1)
        assertThat(composeRule.onAllNodesWithTag("icon_${keys[3].stableId}").fetchSemanticsNodes()).hasSize(1)
    }

    @Test
    fun dockSourceIsInvisibleWithoutSemanticsWhileTheGhostShows() {
        val drag = DragState(app(21), SlotLocation.DockSlot(1), ghostAt)
        show(home(layout(withSource = true), drag))
        val slot = bounds("dock_1")
        val dragging = capture()
        assertThat(descriptions(21)).isEqualTo(1)
        state = home(layout(withSource = false, dockSource = true), drag)
        composeRule.waitForIdle()
        assertSameRegion(dragging, capture(), slot, "dock source")
    }

    @Test
    fun aRealPointerDragKeepsReceivingMovesAfterTheSourceTurnsInvisible() {
        var moves = 0
        show(home(layout(withSource = true), null)) { moves++ }
        composeRule.onNodeWithTag("icon_${keys[3].stableId}").performTouchInput {
            down(center)
            advanceEventTime(400)
            moveBy(Offset(1f, 0f))
            moveBy(Offset(30f, 0f))
        }
        composeRule.waitForIdle()
        assertThat(state!!.drag?.source).isEqualTo(SlotLocation.Page(0, 3))
        val before = moves
        composeRule.onRoot().performTouchInput {
            repeat(5) { moveBy(Offset(20f, 20f)); advanceEventTime(16) }
        }
        composeRule.waitForIdle()
        assertWithMessage("moves after the source hid").that(moves).isAtLeast(before + 5)
        assertThat(descriptions(3)).isEqualTo(1)
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertThat(state!!.drag).isNull()
    }

    @Test
    fun folderSourceIsHiddenInTheOverlayAndLeftOutOfTheFolderPreview() {
        val folderApp = keys[25]
        val drag = DragState(ItemRef.App(folderApp), SlotLocation.InsideFolder("f", 0, 1), ghostAt)
        val s = home(layout(withSource = true), drag).copy(openFolderId = "f")
        val metrics = IosGridMetrics(gridWidth = 786f, gridHeight = 1704f, density = 2f)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    HomeSurface(state = s, iconLoader = iconLoader, reducedMotion = true, actions = HomeActions())
                    FolderOverlay(
                        folder = s.layout.folders.getValue("f"), apps = apps, iconLoader = iconLoader,
                        reducedMotion = true, onTapApp = { _, _, _ -> }, onClose = {}, drag = drag,
                    )
                    DragGhost(
                        item = drag.item, apps = apps, folders = s.layout.folders, metrics = metrics,
                        iconLoader = iconLoader, pointer = drag.pointer, origin = Offset.Zero, reducedMotion = true,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertWithMessage("folder app: only the ghost has the name").that(descriptions(25)).isEqualTo(1)
        // The home folder icon's preview: 4 remaining apps, a 2 × 2 grid without the dragged one (F2).
        val previews = composeRule.onAllNodesWithTag("folder_preview_slot", useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrElseNullable(PreviewAppKey) { null } }
        assertThat(previews).containsExactly(*listOf(24, 26, 27, 28).map { keys[it].packageName }.toTypedArray()).inOrder()
    }
}
