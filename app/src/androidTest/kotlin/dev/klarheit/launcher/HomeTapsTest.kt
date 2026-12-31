package dev.klarheit.launcher

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
 * 008 T027: contract T6–T9 (a double tap on empty space goes to the first page) through the
 * production HomeScreen. Pages 0 and 2 leave cells 12–19 empty; only placed apps are installed,
 * so no reconcile insertion fills them. Progress markers: `adb logcat -s HomeTapsTest` (TAPS).
 */
@RunWith(AndroidJUnit4::class)
class HomeTapsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun key(i: Int) = AppKey("com.example.tap$i", "com.example.tap$i.Main", 0)

    private val folderApps = listOf(key(100), key(101))
    private val dockKeys = (200 until 204).map(::key)
    private val page0 = (1 until 12).map(::key)
    private val page1 = (20 until 40).map(::key)
    private val page2 = (40 until 52).map(::key)
    private val apps = (folderApps + dockKeys + page0 + page1 + page2).map { InstalledApp(it, it.packageName.takeLast(5)) }

    private lateinit var viewModel: HomeViewModel
    private val launcher = RecordingLauncher()

    private fun seed(): HomeLayout = HomeLayout(
        pages = listOf(
            HomePage(0, mapOf(0 to ItemRef.Folder("f")) + page0.withIndex().associate { (i, k) -> i + 1 to ItemRef.App(k) }),
            HomePage(1, page1.withIndex().associate { (i, k) -> i to ItemRef.App(k) }),
            HomePage(2, page2.withIndex().associate { (i, k) -> i to ItemRef.App(k) }),
        ),
        dock = Dock(dockKeys.map { ItemRef.App(it) }),
        folders = mapOf("f" to Folder("f", "Tools", listOf(mapOf(0 to folderApps[0], 1 to folderApps[1])))),
    ).validate()

    private inner class FixedDockResolver : DockAppResolver(ApplicationProvider.getApplicationContext()) {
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
            appLauncher = launcher,
            savedStateHandle = SavedStateHandle(),
            dockAppResolver = FixedDockResolver(),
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
            viewModel.state.value.pageCount == 3 && viewModel.state.value.apps.size == apps.size
        }
        composeRule.waitForIdle()
    }

    private fun mark(step: Int, message: String) = Log.i(TAG, "TAPS step=$step $message")

    private val page get() = viewModel.state.value.currentPage

    private fun goTo(target: Int) {
        composeRule.runOnUiThread { viewModel.onPageChanged(target) }
        composeRule.waitUntil(5_000) { page == target }
        composeRule.waitForIdle()
    }

    private fun doubleTap(tag: String) {
        composeRule.onNode(hasTestTag(tag), useUnmergedTree = true).performTouchInput {
            click(center)
            advanceEventTime(120)
            click(center)
        }
    }

    /** Lets the tap window (300 ms) and any scroll run out. */
    private fun settle() {
        composeRule.mainClock.advanceTimeBy(800)
        composeRule.waitForIdle()
    }

    @Test
    fun doubleTapOnEmptySpaceGoesToTheFirstPage() {
        mark(1, "double tap from page 2")
        goTo(2)
        doubleTap("cell_2_15")
        composeRule.waitUntil(3_000) { page == 0 }
        settle()
        assertThat(page).isEqualTo(0)

        mark(2, "double tap on page 0")
        doubleTap("cell_0_15")
        settle()
        assertThat(page).isEqualTo(0)

        mark(3, "double tap on an app icon")
        goTo(2)
        doubleTap("icon_${page2[3].stableId}")
        settle()
        assertThat(page).isEqualTo(2)
        assertThat(launcher.launched).contains(page2[3])

        mark(4, "folder open")
        composeRule.runOnUiThread { viewModel.onOpenFolder("f") }
        composeRule.waitUntil(3_000) { viewModel.state.value.openFolderId == "f" }
        composeRule.waitForIdle()
        doubleTap("cell_2_15")
        settle()
        assertThat(page).isEqualTo(2)
        mark(4, "done")
    }

    private class RecordingLauncher : AppLauncher {
        val launched = mutableListOf<AppKey>()
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult {
            launched += app.key
            return LaunchResult.Success
        }
        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success
        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    private class FakeSource(private val apps: List<InstalledApp>) : InstalledAppsSource {
        override suspend fun installedApps(): List<InstalledApp> = apps
        override fun changes(): Flow<Unit> = emptyFlow()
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
        const val TAG = "HomeTapsTest"
    }
}
