package dev.klarheit.launcher

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.AppOrder
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.ui.home.HomeScreen
import dev.klarheit.launcher.ui.home.HomeViewModel
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 007 T014: Reset, Cancel, Undo Reset and the end of the undo window through the production
 * HomeScreen and a real HomeViewModel. The layout lives in an in-memory DataStore: the device's
 * real layout store is never opened. Progress markers: `adb logcat -s ResetFlowTest` (RESETFLOW).
 */
@RunWith(AndroidJUnit4::class)
class ResetFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    private val vendor = listOf("com.google.android.GoogleCamera", "com.android.settings", "com.google.android.calendar").map(::key)
    private val dockKeys = (0 until 4).map { key("com.example.dock$it") }
    private val others = listOf("org.example.notes", "com.brave.browser", "com.tpcstld.twozerogame").map(::key)
    private val folderKeys = listOf("com.example.fa", "com.example.fb").map(::key)
    private val allKeys = vendor + dockKeys + others + folderKeys
    private val apps = allKeys.mapIndexed { i, k -> InstalledApp(k, "App $i") }

    private lateinit var viewModel: HomeViewModel

    /** Hand-arranged: unsorted grid with a folder and a gap, a custom dock, cell 19 empty. */
    private fun seed(): HomeLayout = HomeLayout(
        pages = listOf(
            HomePage(
                0,
                mapOf(
                    0 to ItemRef.App(others[2]),
                    1 to ItemRef.App(vendor[0]),
                    3 to ItemRef.Folder("f"),
                    4 to ItemRef.App(others[0]),
                    5 to ItemRef.App(vendor[1]),
                    6 to ItemRef.App(dockKeys[3]),
                    7 to ItemRef.App(dockKeys[2]),
                ),
            ),
        ),
        dock = Dock(listOf(ItemRef.App(others[1]), ItemRef.App(vendor[2]), ItemRef.App(dockKeys[0]), ItemRef.App(dockKeys[1]))),
        folders = mapOf("f" to Folder("f", "Tools", listOf(mapOf(0 to folderKeys[0], 1 to folderKeys[1])))),
    ).validate()

    /** Exactly four non-vendor dock apps, so no slot falls back to a vendor app. */
    private inner class ExampleDockResolver : DockAppResolver(ApplicationProvider.getApplicationContext()) {
        override fun resolvePreferredDock(installed: List<AppKey>): List<AppKey?> = dockKeys
    }

    @Before
    fun setUp() {
        val repository = LayoutRepository(InMemoryPreferences())
        runBlocking { repository.save(seed(), userInitiated = true) }
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        viewModel = HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = NoLaunch,
            savedStateHandle = SavedStateHandle(),
            dockAppResolver = ExampleDockResolver(),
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
        composeRule.waitUntil(10_000) {
            viewModel.state.value.layout.folders.containsKey("f") &&
                viewModel.state.value.apps.size == apps.size
        }
        composeRule.waitForIdle()
    }

    private fun mark(step: Int, message: String) = Log.i(TAG, "RESETFLOW step=$step $message")

    private val layout get() = viewModel.state.value.layout

    private fun HomeLayout.content() = Triple(pages, dock, folders)

    private fun longPress(tag: String) {
        composeRule.onNodeWithTag(tag).performTouchInput {
            down(center)
            advanceEventTime(800)
            up()
        }
        composeRule.waitForIdle()
    }

    private fun confirmReset() {
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_confirm").performClick()
        composeRule.waitForIdle()
    }

    private fun iconTag(key: AppKey) = "icon_${key.stableId}"

    @Test
    fun resetCancelUndoAndTheUndoWindow() {
        // 1. Cancel changes nothing.
        mark(1, "cancel")
        val seeded = layout
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_reset").assertExists()
        composeRule.onNodeWithTag("menu_undo_reset").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_cancel").performClick()
        composeRule.waitForIdle()
        assertThat(layout).isEqualTo(seeded)

        // 2. Reset: vendor block first, then the others, no folders, the default dock.
        mark(2, "reset")
        val captured = layout
        confirmReset()
        composeRule.waitUntil(5_000) { layout.folders.isEmpty() }
        // 008 FR-004: vendor apps by package, the others by label.
        val labels = apps.associate { it.key to it.label }
        val expectedGrid = allKeys.sortedWith(AppOrder.comparator({ labels[it] }, java.util.Locale.getDefault()))
            .filterNot { it in dockKeys }
        assertThat(AppOrder.isVendor(expectedGrid.first().packageName)).isTrue()
        expectedGrid.forEachIndexed { cell, key ->
            composeRule.onNode(hasTestTag(iconTag(key)) and hasAnyAncestor(hasTestTag("cell_0_$cell")))
                .assertExists()
        }
        assertThat(layout.dock.slots).isEqualTo(dockKeys.map { ItemRef.App(it) })

        // 3. Undo Reset restores the captured layout and ends the window itself.
        mark(3, "undo")
        composeRule.waitUntil(5_000) { viewModel.state.value.canUndoReset }
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_undo_reset").performClick()
        composeRule.waitUntil(5_000) {
            layout.content() == captured.content() && !viewModel.state.value.canUndoReset
        }
        composeRule.waitForIdle()
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_reset").assertExists()
        composeRule.onNodeWithTag("menu_undo_reset").assertDoesNotExist()

        // 4. After another Reset (from the menu still open), a move (app onto app makes a
        // folder) ends the window.
        mark(4, "move ends window")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { viewModel.state.value.canUndoReset }
        val first = (layout.pages[0].cells[0] as ItemRef.App).key
        val targetCenter = composeRule.onNodeWithTag("cell_0_1").fetchSemanticsNode().boundsInRoot.center
        val start = composeRule.onNodeWithTag(iconTag(first)).fetchSemanticsNode().boundsInRoot.center
        composeRule.onNodeWithTag(iconTag(first)).performTouchInput {
            down(center)
            advanceEventTime(350)
            val delta = targetCenter - start
            repeat(STEPS) {
                moveBy(Offset(delta.x / STEPS, delta.y / STEPS))
                advanceEventTime(16)
            }
            advanceEventTime(600)
            up()
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { !viewModel.state.value.canUndoReset }
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_reset").assertExists()
        composeRule.onNodeWithTag("menu_undo_reset").assertDoesNotExist()
        mark(4, "done")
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
        const val TAG = "ResetFlowTest"
        const val STEPS = 10
    }
}
