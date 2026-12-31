package dev.klarheit.launcher

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.swipeLeft
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.platform.SafeAuth
import dev.klarheit.launcher.platform.SafeAuthenticator
import dev.klarheit.launcher.ui.home.HomeScreen
import dev.klarheit.launcher.ui.home.HomeViewModel
import dev.klarheit.launcher.ui.home.LaunchOrigin
import dev.klarheit.launcher.ui.home.SafeUnlockDriver
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import kotlinx.coroutines.CompletableDeferred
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
 * 008 T012, updated by 010 T006: the pre-opened Safe (010 contract S1–S5, S8, S10) and the 008
 * flow through the production HomeScreen, a real
 * HomeViewModel and the real [SafeUnlockDriver] with a fake authenticator. The layout lives in
 * an in-memory DataStore. The fake authenticator is gated: each call suspends until the test
 * releases a result, so the locked panel can be checked while the prompt is pending.
 * Progress markers: `adb logcat -s SafeFlowTest` (SAFEFLOW).
 */
@RunWith(AndroidJUnit4::class)
class SafeFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    // 010 T018: 12 apps so 10 can fill a two-page Safe; cell 19 stays empty for the triple tap.
    private val gridKeys = (0 until 12).map { key("com.example.app$it") }
    private val dockKeys = (0 until 4).map { key("com.example.dock$it") }
    private val apps = (gridKeys + dockKeys).mapIndexed { i, k -> InstalledApp(k, "App $i") }

    private lateinit var viewModel: HomeViewModel
    private val authenticator = GatedSafeAuthenticator()
    private val launcher = RecordingLauncher()

    private fun seed(): HomeLayout = HomeLayout(
        pages = listOf(HomePage(0, gridKeys.withIndex().associate { (cell, key) -> cell to ItemRef.App(key) })),
        dock = Dock(dockKeys.map { ItemRef.App(it) }),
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
        composeRule.runOnUiThread { SafeUnlockDriver(composeRule.activity, viewModel, authenticator) }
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

    private fun mark(step: Int, message: String) = Log.i(TAG, "SAFEFLOW step=$step $message")

    private val state get() = viewModel.state.value

    private fun iconTag(key: AppKey) = "icon_${key.stableId}"

    private fun exists(tag: String) =
        composeRule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun longPress(tag: String) {
        composeRule.onNode(hasTestTag(tag)).performTouchInput {
            down(center)
            advanceEventTime(800)
            up()
        }
        composeRule.waitForIdle()
    }

    private fun tripleTapEmpty() {
        composeRule.onNodeWithTag("cell_0_19").performTouchInput {
            click(center)
            advanceEventTime(120)
            click(center)
            advanceEventTime(120)
            click(center)
        }
        composeRule.waitForIdle()
    }

    private val iconUnderSafe = androidx.compose.ui.test.SemanticsMatcher("icon under the Safe") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("icon_") == true
    } and hasAnyAncestor(hasTestTag("safe_panel"))

    /** Waits for unlock call number [call], then answers it with [result]. */
    private fun release(call: Int, result: SafeAuth) {
        composeRule.waitUntil(5_000) { authenticator.calls == call && authenticator.pending }
        mark(0, "release call=$call result=$result")
        authenticator.release(result)
        composeRule.waitUntil(5_000) { !state.safeUnlocking }
        composeRule.waitForIdle()
    }

    private fun panelId() =
        composeRule.onNodeWithTag("safe_panel", useUnmergedTree = true).fetchSemanticsNode().id

    private fun hide(app: AppKey) {
        composeRule.runOnUiThread { viewModel.onPutToSafe(apps.first { it.key == app }) }
        composeRule.waitUntil(5_000) { app in state.layout.safe }
        composeRule.waitForIdle()
    }

    @Test
    fun lockedPanelShowsBeforeTheResultAndGrantedRevealsInPlace() {
        val hidden = gridKeys[1]
        hide(hidden)

        mark(10, "triple tap, prompt pending")
        tripleTapEmpty()
        composeRule.waitUntil(5_000) { authenticator.calls == 1 && authenticator.pending }
        composeRule.waitForIdle()
        for (tag in listOf("safe_panel", "safe_title", "safe_locked")) assertThat(exists(tag)).isTrue()
        for (tag in listOf("safe_content", "safe_empty", iconTag(hidden))) assertThat(exists(tag)).isFalse()
        composeRule.onAllNodes(iconUnderSafe, useUnmergedTree = true).assertCountEquals(0)
        val panel = panelId()

        mark(11, "second request while pending")
        composeRule.runOnUiThread { viewModel.onSafeRequested() }
        tripleTapEmpty()
        assertThat(authenticator.calls).isEqualTo(1)
        assertThat(exists("safe_locked")).isTrue()

        mark(12, "granted reveals in the same panel")
        release(1, SafeAuth.Granted)
        assertThat(panelId()).isEqualTo(panel)
        assertThat(exists("safe_locked")).isFalse()
        assertThat(exists("safe_content")).isTrue()
        composeRule.onNode(hasTestTag(iconTag(hidden)) and hasAnyAncestor(hasTestTag("safe_panel")), useUnmergedTree = true)
            .assertExists()
        mark(12, "done")
    }

    @Test
    fun deniedClosesThePreOpenedPanelAndNoLockRevealsLikeGranted() {
        hide(gridKeys[3])
        val before = state.layout

        mark(20, "denied")
        tripleTapEmpty()
        composeRule.waitUntil(5_000) { exists("safe_locked") }
        release(1, SafeAuth.Denied)
        assertThat(exists("safe_panel")).isFalse()
        assertThat(state.layout).isEqualTo(before)

        mark(21, "no lock")
        tripleTapEmpty()
        release(2, SafeAuth.NoLock)
        assertThat(state.safeRevealed).isTrue()
        assertThat(exists("safe_content")).isTrue()
        assertThat(exists("safe_locked")).isFalse()
        mark(21, "done")
    }

    private fun shown(tag: String) = runCatching {
        composeRule.onNode(inSafe(tag), useUnmergedTree = true).assertIsDisplayed()
    }.isSuccess

    private fun inSafe(tag: String) = hasTestTag(tag) and hasAnyAncestor(hasTestTag("safe_panel"))

    private fun stopAndResume() {
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    @Test
    fun aFullSafePagesWithItsOwnDotsAndLaunchesFromALaterPage() {
        val hidden = gridKeys.take(10)
        hidden.forEach(::hide)

        mark(30, "reveal a two-page safe")
        tripleTapEmpty()
        release(1, SafeAuth.Granted)
        composeRule.onNodeWithTag("safe_dots", useUnmergedTree = true).assertExists()
        composeRule.onAllNodes(inSafe("dots"), useUnmergedTree = true).assertCountEquals(0)
        // The pager keeps its neighbour page composed, so page 2's icon exists off-screen.
        assertThat(shown(iconTag(hidden[9]))).isFalse()

        mark(31, "swipe to page 2")
        composeRule.onNodeWithTag("safe_content", useUnmergedTree = true).performTouchInput { swipeLeft() }
        composeRule.waitUntil(5_000) { shown(iconTag(hidden[9])) }
        composeRule.waitForIdle()

        mark(32, "long-press and launch on page 2")
        longPress(iconTag(hidden[9]))
        composeRule.onNodeWithTag("menu_remove_from_safe").assertExists()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(inSafe(iconTag(hidden[9]))).performClick()
        composeRule.waitUntil(5_000) { !state.safeOpen }
        assertThat(launcher.launched).containsExactly(hidden[9])
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.InSafe)
        mark(32, "done")
    }

    @Test
    fun backAndScrimOnlyCloseARevealedSafe() {
        hide(gridKeys[4])

        mark(40, "locked ignores back and scrim")
        tripleTapEmpty()
        composeRule.waitUntil(5_000) { authenticator.pending }
        composeRule.waitForIdle()
        Espresso.pressBack()
        composeRule.onNodeWithTag("safe_panel").performTouchInput { click(Offset(8f, 8f)) }
        composeRule.waitForIdle()
        assertThat(exists("safe_locked")).isTrue()
        assertThat(state.safeOpen).isTrue()

        mark(41, "revealed closes on back")
        release(1, SafeAuth.Granted)
        Espresso.pressBack()
        composeRule.waitUntil(5_000) { !state.safeOpen }

        mark(42, "revealed closes on scrim")
        tripleTapEmpty()
        release(2, SafeAuth.Granted)
        closeSafeByScrim()
        assertThat(exists("safe_panel")).isFalse()
        mark(42, "done")
    }

    @Test
    fun onStopKeepsALockedSafeAndClosesARevealedOneWithItsMenu() {
        val hidden = gridKeys[5]
        hide(hidden)

        mark(50, "on_stop while locked")
        tripleTapEmpty()
        composeRule.waitUntil(5_000) { authenticator.pending }
        val panel = panelId()
        stopAndResume()
        assertThat(exists("safe_locked")).isTrue()
        assertThat(panelId()).isEqualTo(panel)
        release(1, SafeAuth.Granted)
        assertThat(panelId()).isEqualTo(panel)
        assertThat(exists("safe_content")).isTrue()

        mark(51, "on_stop with a safe menu open")
        longPress(iconTag(hidden))
        composeRule.onNodeWithTag("icon_menu").assertExists()
        stopAndResume()
        composeRule.waitUntil(5_000) { !state.safeOpen }
        composeRule.waitForIdle()
        assertThat(exists("safe_panel")).isFalse()
        assertThat(exists("icon_menu")).isFalse()
        composeRule.onAllNodesWithText("App 5", useUnmergedTree = true).assertCountEquals(0)

        mark(52, "next triple tap asks again")
        tripleTapEmpty()
        composeRule.waitUntil(5_000) { authenticator.calls == 2 && authenticator.pending }
        release(2, SafeAuth.Denied)
        mark(52, "done")
    }

    private fun closeSafeByScrim() {
        composeRule.onNodeWithTag("safe_panel").performTouchInput { click(Offset(8f, 8f)) }
        composeRule.waitUntil(5_000) { !state.safeOpen }
        composeRule.waitForIdle()
    }

    @Test
    fun putToSafeUnlockLaunchResetAndUndo() {
        val hidden = gridKeys[2]

        mark(1, "empty safe")
        tripleTapEmpty()
        release(1, SafeAuth.Granted)
        composeRule.onNodeWithTag("safe_empty", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Safe", useUnmergedTree = true).assertExists()
        closeSafeByScrim()

        mark(2, "put to safe")
        longPress(iconTag(hidden))
        composeRule.onNodeWithTag("menu_put_to_safe").performClick()
        composeRule.waitUntil(5_000) { state.layout.safe == listOf(hidden) }
        composeRule.waitForIdle()
        assertThat(exists(iconTag(hidden))).isFalse()
        assertThat(state.layout.pages.flatMap { it.cells.values }).doesNotContain(ItemRef.App(hidden))

        mark(3, "denied")
        tripleTapEmpty()
        release(2, SafeAuth.Denied)
        assertThat(exists("safe_panel")).isFalse()

        mark(4, "granted")
        tripleTapEmpty()
        release(3, SafeAuth.Granted)
        composeRule.onNode(hasTestTag(iconTag(hidden)) and hasAnyAncestor(hasTestTag("safe_panel"))).assertExists()

        mark(5, "safe menu")
        longPress(iconTag(hidden))
        composeRule.onNodeWithTag("menu_remove_from_safe").assertExists()
        composeRule.onNodeWithTag("menu_uninstall").assertExists()
        assertThat(exists("menu_put_to_safe")).isFalse()
        assertThat(exists("menu_app_info")).isFalse()
        assertThat(exists("menu_move")).isFalse()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        mark(6, "no drag in the safe")
        var dragSeen = false
        composeRule.onNode(hasTestTag(iconTag(hidden))).performTouchInput {
            down(center)
            advanceEventTime(400)
            repeat(10) {
                moveBy(Offset(0f, 30f))
                advanceEventTime(16)
            }
            dragSeen = viewModel.state.value.drag != null
            up()
        }
        composeRule.waitForIdle()
        assertThat(dragSeen).isFalse()
        assertThat(state.drag).isNull()
        // A release after the hold may open the menu; dismiss it if so.
        if (exists("icon_menu")) {
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()
        }

        mark(7, "launch closes the safe")
        composeRule.onNode(hasTestTag(iconTag(hidden)) and hasAnyAncestor(hasTestTag("safe_panel"))).performClick()
        composeRule.waitUntil(5_000) { !state.safeOpen }
        composeRule.waitForIdle()
        assertThat(launcher.launched).containsExactly(hidden)
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.InSafe)
        assertThat(exists("safe_panel")).isFalse()

        mark(8, "reset restores the app")
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_confirm").performClick()
        composeRule.waitUntil(5_000) { state.layout.safe.isEmpty() }
        composeRule.waitForIdle()
        composeRule.onNode(hasTestTag(iconTag(hidden))).assertExists()

        mark(9, "undo hides it again")
        composeRule.waitUntil(5_000) { state.canUndoReset }
        longPress("cell_0_19")
        composeRule.onNodeWithTag("menu_undo_reset").performClick()
        composeRule.waitUntil(5_000) { state.layout.safe == listOf(hidden) }
        composeRule.waitForIdle()
        assertThat(exists(iconTag(hidden))).isFalse()
        mark(9, "done")
    }

    /** 010 T006: each unlock suspends on its own deferred until [release]. */
    class GatedSafeAuthenticator : SafeAuthenticator {
        @Volatile
        private var gate: CompletableDeferred<SafeAuth>? = null

        @Volatile
        var calls = 0

        val pending: Boolean get() = gate?.isActive == true

        override suspend fun authenticate(): SafeAuth {
            val deferred = CompletableDeferred<SafeAuth>()
            gate = deferred
            calls++
            Log.i(TAG, "SAFEFLOW auth call=$calls suspended")
            return deferred.await()
        }

        fun release(result: SafeAuth) {
            checkNotNull(gate) { "no unlock is pending" }.complete(result)
        }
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
        const val TAG = "SafeFlowTest"
    }
}
