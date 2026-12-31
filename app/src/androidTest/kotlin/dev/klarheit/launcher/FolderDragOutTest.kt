package dev.klarheit.launcher

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutLoad
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.PAGE_CELLS
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.ui.home.HomeScreen
import dev.klarheit.launcher.ui.home.HomeViewModel
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 006 US1 contract F1–F6 and SC-002 through the production HomeScreen and a real
 * HomeViewModel. The layout lives in an in-memory DataStore and launches go to a
 * recording fake: the device's real layout store is never opened.
 * Progress markers: `adb logcat -s FolderDragOutTest`.
 */
@RunWith(AndroidJUnit4::class)
class FolderDragOutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val keys = (0 until 40).map { AppKey("com.example.fo$it", "com.example.fo$it.Main", 0) }
    /**
     * Only the apps the seeded layout places are installed: since 007 an unplaced app is inserted
     * at its sorted cell (FR-007), which would re-pack the cells these tests aim at.
     */
    private val installedKeys = keys.filterIndexed { index, _ -> index !in 23..29 && index < 38 }
    private val apps = installedKeys.map { key -> InstalledApp(key, "App ${keys.indexOf(key)}") }
    private val folderApps = keys.subList(30, 36)

    private lateinit var store: InMemoryPreferences
    private lateinit var viewModel: HomeViewModel

    /**
     * Page 0: folder "f" (6 apps) at cell 0, apps 0..9 at cells 1..10, folder "g" (2 apps) at
     * cell 11. Page 1: apps 10..19. Dock: apps 20..22 and an empty slot 3.
     */
    private fun initialLayout(): HomeLayout {
        val page0 = mapOf(0 to ItemRef.Folder("f")) +
            (1..10).associateWith { ItemRef.App(keys[it - 1]) } +
            (11 to ItemRef.Folder("g"))
        val page1 = (0 until 10).associateWith { ItemRef.App(keys[10 + it]) }
        return HomeLayout(
            pages = listOf(HomePage(0, page0), HomePage(1, page1)),
            dock = Dock(listOf(ItemRef.App(keys[20]), ItemRef.App(keys[21]), ItemRef.App(keys[22]), null)),
            folders = mapOf(
                "f" to Folder("f", "Work", listOf(folderApps.mapIndexed { i, k -> i to k }.toMap())),
                "g" to Folder("g", "Games", listOf(mapOf(0 to keys[36], 1 to keys[37]))),
            ),
        ).validate()
    }

    @Before
    fun setUp() {
        store = InMemoryPreferences()
        val repository = LayoutRepository(store)
        runBlocking { repository.save(initialLayout()) }
        viewModel = newViewModel(repository)
        // 013 T053: edge-to-edge like MainActivity, so the safe-area insets are real.
        composeRule.runOnUiThread { composeRule.activity.enableEdgeToEdge() }
        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            KlarheitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    viewModel = viewModel,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    reducedMotion = true,
                )
            }
        }
        composeRule.waitUntil(10_000) {
            viewModel.state.value.layout.folders.containsKey("f") &&
                viewModel.state.value.apps.size == apps.size
        }
        composeRule.waitForIdle()
    }

    private fun newViewModel(repository: LayoutRepository): HomeViewModel {
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        return HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = NoLaunch,
            savedStateHandle = SavedStateHandle(),
        ).also { it.onRoleChecked(true) }
    }

    private fun mark(message: String) = Log.i(TAG, message)

    private val layout get() = viewModel.state.value.layout

    private fun bounds(tag: String): Rect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun iconTag(key: AppKey) = "icon_${key.stableId}"

    private fun openFolder(id: String) {
        composeRule.onNodeWithTag("folder_$id").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_overlay").assertExists()
    }

    /**
     * Hold an icon 350 ms, then move it in small steps to [rootTarget]. With [viaExit] the path
     * first leaves the panel below it (the panel covers the middle rows), like a user would.
     */
    private fun dragIcon(key: AppKey, rootTarget: Offset, release: Boolean = true, viaExit: Boolean = true) {
        val start = bounds(iconTag(key)).center
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val exit = Offset(root.center.x, root.top + root.height * 0.88f)
        val path = if (viaExit) listOf(exit, rootTarget) else listOf(rootTarget)
        composeRule.onNodeWithTag(iconTag(key)).performTouchInput {
            down(center)
            advanceEventTime(350)
            var from = start
            for (point in path) {
                val delta = point - from
                repeat(STEPS) {
                    moveBy(Offset(delta.x / STEPS, delta.y / STEPS))
                    advanceEventTime(16)
                }
                from = point
            }
            if (release) up()
        }
        composeRule.waitForIdle()
    }

    /** Continue an active gesture to [rootTarget], from [fromRoot]. */
    private fun continueDrag(fromRoot: Offset, rootTarget: Offset, release: Boolean = true) {
        composeRule.onRoot().performTouchInput {
            val delta = rootTarget - fromRoot
            repeat(STEPS) {
                moveBy(Offset(delta.x / STEPS, delta.y / STEPS))
                advanceEventTime(16)
            }
            if (release) up()
        }
        composeRule.waitForIdle()
    }

    private fun assertEveryAppOnce(target: HomeLayout = layout) {
        target.validate()
        assertThat(LayoutEngine.allApps(target)).containsExactlyElementsIn(installedKeys)
    }

    @Test
    fun holdAndReleaseInsideAFolderOpensTheMenuWithRemoveFromFolder() {
        mark("F1/F6 start")
        openFolder("f")
        composeRule.onNodeWithTag(iconTag(folderApps[1])).performTouchInput {
            down(center)
            advanceEventTime(400)
            up()
        }
        composeRule.waitForIdle()
        assertThat(viewModel.state.value.editMode).isFalse()
        assertThat(viewModel.state.value.drag).isNull()
        composeRule.onNodeWithTag("menu_remove_from_folder").performClick()
        composeRule.waitForIdle()

        assertThat(layout.folders.getValue("f").apps).doesNotContain(folderApps[1])
        assertThat(layout.pages[0].cells[12]).isEqualTo(ItemRef.App(folderApps[1]))
        assertEveryAppOnce()
        mark("F1/F6 done")
    }

    @Test
    fun dragOutToAFreeCellHidesTheFolderAndPlacesTheApp() {
        mark("F2/F3 start")
        openFolder("f")
        val target = bounds("cell_0_14").center
        dragIcon(folderApps[0], target, release = false)

        // F1: a drag, not edit mode. F2: the panel is hidden once the finger left it.
        assertThat(viewModel.state.value.editMode).isFalse()
        assertThat(viewModel.state.value.drag?.leftFolder).isTrue()
        composeRule.onNodeWithTag("folder_overlay_hidden").assertExists()
        composeRule.onNodeWithTag("folder_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("drag_ghost").assertExists()

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()

        assertThat(layout.pages[0].cells[14]).isEqualTo(ItemRef.App(folderApps[0]))
        assertThat(viewModel.state.value.openFolderId).isNull()
        composeRule.onNodeWithTag("folder_overlay_hidden").assertDoesNotExist()
        assertEveryAppOnce()
        mark("F2/F3 done")
    }

    /** 013 T053 (FR-008, SC-005): the drag image of a drag out of a folder stays under the finger. */
    @Test
    fun theFolderDragImageStaysUnderTheFinger() {
        mark("T053 start")
        openFolder("f")
        val target = bounds("cell_0_14").center
        dragIcon(folderApps[0], target, release = false)
        val ghost = bounds("drag_ghost").center
        mark("T053 ghost=$ghost finger=$target")
        assertThat(ghost.x).isWithin(8f).of(target.x)
        assertThat(ghost.y).isWithin(8f).of(target.y)
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertEveryAppOnce()
        mark("T053 done")
    }

    @Test
    fun noHomePagingWhileTheFingerIsStillInsideThePanel() {
        mark("F3 edge start")
        openFolder("f")
        val icon = bounds(iconTag(folderApps[0])).center
        val nearEdge = Offset(composeRule.density.run { 10f * density }, icon.y)
        dragIcon(folderApps[0], nearEdge, release = false, viaExit = false)
        assertThat(viewModel.state.value.drag?.leftFolder).isFalse()
        composeRule.mainClock.advanceTimeBy(900)
        composeRule.waitForIdle()
        assertThat(viewModel.state.value.currentPage).isEqualTo(0)

        // Released inside the panel: no drop target, the app stays (F5).
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertThat(layout.folders.getValue("f").apps).contains(folderApps[0])
        composeRule.onNodeWithTag("folder_overlay").assertExists()
        assertEveryAppOnce()
        mark("F3 edge done")
    }

    @Test
    fun edgeDwellAfterLeavingPagesToTheNextPage() {
        mark("F3 dwell start")
        openFolder("f")
        val cell = bounds("cell_0_15").center
        dragIcon(folderApps[2], cell, release = false)
        val edge = Offset(composeRule.onRoot().fetchSemanticsNode().boundsInRoot.right - 4f, cell.y)
        continueDrag(cell, edge, release = false)
        mark("dwell at edge: root=${composeRule.onRoot().fetchSemanticsNode().boundsInRoot} drag=${viewModel.state.value.drag}")
        // Each 450 ms dwell turns one page and the pager stops at the last one. Reconciliation
        // appends the unplaced apps, so the page count follows PAGE_CELLS (006: 20).
        val lastPage = layout.pages.lastIndex
        assertThat(lastPage).isAtLeast(1)
        composeRule.mainClock.advanceTimeBy(1_200)
        composeRule.waitForIdle()
        mark("dwell after wait: page=${viewModel.state.value.currentPage} drag=${viewModel.state.value.drag}")
        composeRule.waitUntil(5_000) { viewModel.state.value.currentPage == lastPage }

        val freeCell = (0 until PAGE_CELLS).first { it !in layout.pages[lastPage].cells }
        val lastPageCell = bounds("cell_${lastPage}_$freeCell").center
        continueDrag(edge, lastPageCell)

        assertThat(layout.pages[lastPage].cells[freeCell]).isEqualTo(ItemRef.App(folderApps[2]))
        assertEveryAppOnce()
        mark("F3 dwell done")
    }

    @Test
    fun dropsOnTheDockAndOnAnAppFollowTheHomeRules() {
        mark("F4 start")
        openFolder("f")
        dragIcon(folderApps[3], bounds("dock_3").center)
        assertThat(layout.dock.slots[3]).isEqualTo(ItemRef.App(folderApps[3]))

        openFolder("f")
        dragIcon(folderApps[4], bounds(iconTag(keys[5])).center)
        val newFolder = layout.pages[0].cells[6]
        assertThat(newFolder).isInstanceOf(ItemRef.Folder::class.java)
        assertThat(layout.folders.getValue((newFolder as ItemRef.Folder).folderId).apps)
            .containsExactly(keys[5], folderApps[4]).inOrder()
        assertEveryAppOnce()
        mark("F4 done")
    }

    @Test
    fun cancelAndRefusalReturnTheAppToTheVisibleFolder() {
        mark("F5 start")
        openFolder("f")
        // Refusal: dropped back onto its own folder tile.
        dragIcon(folderApps[0], bounds("cell_0_0").center)
        assertThat(layout.folders.getValue("f").apps).contains(folderApps[0])
        composeRule.onNodeWithTag("folder_overlay").assertExists()

        // Back during a drag cancels it and shows the folder again.
        dragIcon(folderApps[1], bounds("cell_0_13").center, release = false)
        composeRule.onNodeWithTag("folder_overlay_hidden").assertExists()
        // Back as the system delivers it, while the finger is still down.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertThat(viewModel.state.value.drag).isNull()
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertThat(layout.folders.getValue("f").apps).contains(folderApps[1])
        composeRule.onNodeWithTag("folder_overlay").assertExists()
        assertEveryAppOnce()
        mark("F5 done")
    }

    /** SC-002: 50 drag-outs over every target kind; every app appears exactly once, also after reload. */
    @Test
    fun fiftyDragOutsNeverLoseOrDuplicateAnApp() {
        val started = SystemClock.elapsedRealtime()
        repeat(50) { iteration ->
            mark("SC-002 iteration $iteration")
            val app = layout.folders.getValue("f").apps.first()
            openFolder("f")
            when (iteration % 4) {
                0 -> dragIcon(app, bounds("cell_0_13").center)
                1 -> dragIcon(app, bounds("dock_3").center)
                2 -> dragIcon(app, bounds(iconTag(keys[8])).center)
                else -> dragIcon(app, bounds("folder_g").center)
            }
            assertEveryAppOnce()
            assertThat(layout.folders.getValue("f").apps).doesNotContain(app)

            // Put the layout back so the next iteration starts from the same targets.
            composeRule.runOnIdle {
                if (iteration % 4 == 2) {
                    // Undo the merge: keys[8] out to a free cell, the app home, keys[8] back.
                    val merged = layout.pages[0].cells[9] as ItemRef.Folder
                    viewModel.onMove(SlotLocation.InsideFolder(merged.folderId, 0, 0), SlotLocation.Page(0, 13))
                    viewModel.onMove(viewModel.locationOf(app)!!, SlotLocation.Page(0, 0))
                    viewModel.onMove(SlotLocation.Page(0, 13), SlotLocation.Page(0, 9))
                } else {
                    viewModel.onMove(viewModel.locationOf(app)!!, SlotLocation.Page(0, 0))
                }
            }
            composeRule.waitForIdle()
            assertEveryAppOnce()
        }
        assertEveryAppOnce()

        // Reload from the same store with a fresh repository once the last save landed.
        fun reload() = runBlocking {
            LayoutRepository(store).load.filterIsInstance<LayoutLoad.Ready>().first().stored.layout
        }
        // The revision is runtime-only; compare what is stored.
        fun HomeLayout.stored() = Triple(pages, dock, folders)
        composeRule.waitUntil(5_000) { reload().stored() == layout.stored() }
        assertEveryAppOnce(reload())
        mark("SC-002 done in ${SystemClock.elapsedRealtime() - started} ms")
    }

    private class FakeSource(private val apps: List<InstalledApp>) : InstalledAppsSource {
        override suspend fun installedApps(): List<InstalledApp> = apps

        override fun changes(): Flow<Unit> = emptyFlow()
    }

    private object NoLaunch : AppLauncher {
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult = LaunchResult.Success

        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success

        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    /** A DataStore held in memory only, so the device's real layout file is never touched. */
    private class InMemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(state.value).also { state.value = it } }
    }

    private companion object {
        const val TAG = "FolderDragOutTest"
        const val STEPS = 10
    }
}
