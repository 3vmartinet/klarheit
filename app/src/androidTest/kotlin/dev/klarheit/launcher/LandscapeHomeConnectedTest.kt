package dev.klarheit.launcher

import android.app.UiAutomation
import android.util.Log
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutLoad
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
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
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 013 T011/T026: the landscape home on a real device rotation, through the production HomeScreen and a
 * real HomeViewModel (in-memory DataStore, recording launcher). Hosted in the debug-only
 * [RotationHostActivity], whose composition survives rotation like MainActivity's (T043).
 * Contract M1–M8, P1–P3, D3; FR-005–FR-008, SC-003. Progress markers: `adb logcat -s LandscapeHome`.
 */
@RunWith(AndroidJUnit4::class)
class LandscapeHomeConnectedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<RotationHostActivity>()

    private val uiAutomation: UiAutomation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    private val keys = (0 until 40).map { AppKey("com.example.ls$it", "com.example.ls$it.Main", 0) }
    /**
     * Only the apps the seeded layout places are installed: an unplaced app is inserted at its sorted
     * cell (007 FR-007), which would re-pack the cells these tests aim at.
     */
    private val apps = keys.take(33).map { InstalledApp(it, "App ${keys.indexOf(it)}") }

    private lateinit var viewModel: HomeViewModel
    private lateinit var repository: LayoutRepository

    /** Page 0: apps 0..17; page 1: apps 18..29; dock: apps 30..32 and an empty slot 3. */
    private fun initialLayout(): HomeLayout = HomeLayout(
        pages = listOf(
            HomePage(0, (0 until 18).associateWith { ItemRef.App(keys[it]) }),
            HomePage(1, (0 until 12).associateWith { ItemRef.App(keys[18 + it]) }),
        ),
        dock = Dock(listOf(ItemRef.App(keys[30]), ItemRef.App(keys[31]), ItemRef.App(keys[32]), null)),
    ).validate()

    @Before
    fun setUp() {
        rotate(landscape = false)
        repository = LayoutRepository(InMemoryPreferences())
        runBlocking { repository.save(initialLayout()) }
        val installed = InstalledAppsRepository(FakeSource(apps)).also { it.start() }
        viewModel = HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = NoLaunch,
            savedStateHandle = SavedStateHandle(),
        ).also { it.onRoleChecked(true) }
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
        composeRule.waitUntil(10_000) { viewModel.state.value.apps.size == apps.size }
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        uiAutomation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    private fun mark(message: String) = Log.i(TAG, message)

    private fun rotate(landscape: Boolean) {
        uiAutomation.setRotation(if (landscape) UiAutomation.ROTATION_FREEZE_90 else UiAutomation.ROTATION_FREEZE_0)
        if (this::viewModel.isInitialized) {
            composeRule.waitUntil(10_000) {
                val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
                (root.width > root.height) == landscape
            }
            composeRule.waitForIdle()
        }
    }

    private val layout get() = viewModel.state.value.layout

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun iconTag(key: AppKey) = "icon_${key.stableId}"

    /** Long-press [tag]'s icon, drag it to [target] (root px) in steps, optionally hold, then release. */
    private fun drag(tag: String, target: Offset, holdMs: Long = 0, release: Boolean = true) {
        val start = bounds(tag).center
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput {
            down(center)
            advanceEventTime(500)
            moveBy(Offset(1f, 1f))
            // A small move past the drag slop starts the drag; its delta is not part of the drag.
            val toward = (target - start).let { it / maxOf(1f, it.getDistance()) } * 40f
            moveBy(toward)
            advanceEventTime(30)
            val steps = 12
            val delta = (target - start - toward) / steps.toFloat()
            repeat(steps) { moveBy(delta); advanceEventTime(30) }
        }
        if (holdMs > 0) {
            composeRule.onRoot().performTouchInput { moveBy(Offset(0.5f, 0f)) }
            composeRule.mainClock.advanceTimeBy(holdMs)
            composeRule.onRoot().performTouchInput { moveBy(Offset(-0.5f, 0f)) }
            composeRule.waitForIdle()
        }
        mark("TEST step=before-release target=$target start=$start drag=${viewModel.state.value.drag}")
        if (release) composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
    }

    @Test
    fun tenRotationsKeepTheSavedLayoutIdentical() {
        mark("TEST step=rotations start")
        val before = layout
        repeat(10) { i ->
            rotate(landscape = i % 2 == 0)
            mark("TEST step=rotation $i")
        }
        rotate(landscape = false)
        assertThat(layout).isEqualTo(before)
        val saved = runBlocking { repository.load.filterIsInstance<LayoutLoad.Ready>().first().stored.layout }
        // The stored snapshot carries no in-memory revision counter.
        assertThat(saved).isEqualTo(before.copy(revision = saved.revision))
        mark("TEST step=rotations done")
    }

    @Test
    fun verticalSwipePagesInLandscape() {
        rotate(landscape = true)
        composeRule.onRoot().performTouchInput {
            val s = Offset(width * 0.62f, height * 0.75f)
            swipe(s, s + Offset(0f, -height * 0.5f), 250)
        }
        composeRule.waitForIdle()
        assertThat(viewModel.state.value.currentPage).isEqualTo(1)
        composeRule.onRoot().performTouchInput {
            val s = Offset(width * 0.62f, height * 0.5f)
            swipe(s, s + Offset(-width * 0.4f, 0f), 250)
        }
        composeRule.waitForIdle()
        assertWithMessage("a horizontal swipe does not page").that(viewModel.state.value.currentPage).isEqualTo(1)
    }

    @Test
    fun dragIntoAnEmptyDockSlotAndBackInLandscape() {
        rotate(landscape = true)
        mark("TEST step=dock3 bounds=${bounds("dock_3")} root=${composeRule.onRoot().fetchSemanticsNode().boundsInRoot}")
        drag(iconTag(keys[5]), bounds("dock_3").center)
        mark("TEST step=after-dock3 dock=${layout.dock.slots} page0=${layout.pages[0].cells.keys.sorted()}")
        assertThat(layout.dock.slots[3]).isEqualTo(ItemRef.App(keys[5]))
        drag(iconTag(keys[5]), bounds("cell_0_18").center)
        mark("TEST step=dock-back target=${bounds("cell_0_18")} dock=${layout.dock.slots} pages=${layout.pages.map { it.cells.keys.sorted() }} drag=${viewModel.state.value.drag} page=${viewModel.state.value.currentPage}")
        // Trailing empty space packs the app into the page's flow (existing rule), so check the page.
        assertThat(layout.pages[0].cells.values).contains(ItemRef.App(keys[5]))
        assertThat(layout.dock.slots[3]).isNull()
    }

    @Test
    fun dropOntoAnAppCreatesAFolderInLandscape() {
        rotate(landscape = true)
        drag(iconTag(keys[2]), bounds(iconTag(keys[7])).center, holdMs = 700)
        assertThat(layout.folders.values.any { it.apps.containsAll(listOf(keys[2], keys[7])) }).isTrue()
    }

    @Test
    fun edgeDwellAtTheBottomPagesDown() {
        rotate(landscape = true)
        // The bottom row's lower edge, inside the 36 dp edge zone (6 columns: cells 18–23).
        val bottom = bounds("cell_0_14").let { Offset(it.center.x, composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom - 6f) }
        drag(iconTag(keys[3]), bottom, holdMs = 900, release = false)
        assertThat(viewModel.state.value.currentPage).isEqualTo(1)
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
    }

    @Test
    fun rotationDuringADragCancelsItAndKeepsTheLayout() {
        val before = layout
        drag(iconTag(keys[4]), bounds("cell_0_19").center, release = false)
        rotate(landscape = true)
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertThat(viewModel.state.value.drag).isNull()
        assertThat(layout).isEqualTo(before)
        assertThat(layout.pages[0].cells[4]).isEqualTo(ItemRef.App(keys[4]))
        // T026 (D3/D5): the item is visible at its source again, once.
        assertThat(composeRule.onAllNodesWithContentDescription("App 4").fetchSemanticsNodes()).hasSize(1)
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

    private class InMemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(state.value).also { state.value = it } }
    }

    private companion object {
        const val TAG = "LandscapeHome"
    }
}
