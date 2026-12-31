package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.platform.LaunchAnimator
import dev.klarheit.launcher.platform.LaunchStrategy
import dev.klarheit.launcher.platform.MotionSettings
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 005 contract T1–T5, T7, T8 through the production HomeScreen and a real
 * HomeViewModel, with an isolated temp-file layout store (T051) and a recording
 * launcher. Never touches the app's real DataStores.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class TapLaunchTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var launcher: RecordingLauncher
    private lateinit var viewModel: HomeViewModel
    private lateinit var keys: List<AppKey>

    private val folderId = "f-tap"

    @Before
    fun setUp() {
        keys = (0 until 26).map { index ->
            AppKey("com.example.tap$index", "com.example.tap$index.Main", 0)
        }
        val apps = keys.mapIndexed { index, key -> InstalledApp(key, "App $index") }
        val folder = Folder(
            id = folderId,
            name = "Folder",
            pages = listOf(mapOf(0 to keys[12], 1 to keys[13])),
        )
        val page0 = (0 until 12).associateWith { ItemRef.App(keys[it]) } +
            (12 to ItemRef.Folder(folderId))
        val page1 = (0 until 8).associateWith { ItemRef.App(keys[18 + it]) }
        val layout = HomeLayout(
            pages = listOf(HomePage(0, page0), HomePage(1, page1)),
            dock = Dock((14 until 18).map { ItemRef.App(keys[it]) }),
            folders = mapOf(folderId to folder),
        ).validate()

        val store = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("layout.preferences_pb")
        }
        val repository = LayoutRepository(store)
        runBlocking { repository.save(layout) }

        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        launcher = RecordingLauncher()
        viewModel = HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = launcher,
            savedStateHandle = SavedStateHandle(),
        )
        viewModel.onRoleChecked(true)

        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            KlarheitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    viewModel = viewModel,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    // Normal motion: the 220 ms page settle must exist for T8.
                    reducedMotion = false,
                )
            }
        }
        composeRule.waitUntil(10_000) {
            viewModel.state.value.layout.folders.containsKey(folderId) &&
                viewModel.state.value.apps.size == keys.size
        }
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private fun icon(index: Int) = composeRule.onNodeWithTag("icon_${keys[index].stableId}")

    /** 006 T012: "Move icon" from inside a folder moves the app out to the chosen cell. */
    @Test
    fun moveIconFromAFolderMovesTheAppOut() {
        val source = viewModel.locationOf(keys[12])
        assertThat(source).isEqualTo(SlotLocation.InsideFolder(folderId, 0, 0))

        viewModel.onMove(source!!, SlotLocation.Page(1, 10))
        composeRule.waitForIdle()

        val layout = viewModel.state.value.layout
        assertThat(layout.pages[1].cells[10]).isEqualTo(ItemRef.App(keys[12]))
        // 006 Folder rule: the folder keeps its one remaining app.
        assertThat(layout.folders.getValue(folderId).apps).containsExactly(keys[13])
    }

    /** 006 F6: Remove from Folder puts the app on the first free cell. */
    @Test
    fun removeFromFolderUsesTheFirstFreeCell() {
        viewModel.onRemoveFromFolder(folderId, keys[13])
        composeRule.waitForIdle()

        val layout = viewModel.state.value.layout
        assertThat(layout.pages[0].cells[13]).isEqualTo(ItemRef.App(keys[13]))
        assertThat(layout.folders.getValue(folderId).apps).containsExactly(keys[12])
    }

    @Test
    fun gridDockAndFolderTapsLaunchOnceWithIconBounds() {
        icon(2).performClick()
        icon(15).performClick()
        composeRule.onNodeWithTag("folder_$folderId").performClick()
        composeRule.waitForIdle()
        icon(13).performClick()
        composeRule.waitForIdle()

        assertThat(launcher.calls.map { it.first.key })
            .containsExactly(keys[2], keys[15], keys[13]).inOrder()
        for ((_, source) in launcher.calls) {
            assertThat(source).isNotNull()
            assertThat(source!!.boundsInView.isEmpty).isFalse()
        }
    }

    /** 006 T015 (contract L4): with animations off no launch options are built, for every strategy. */
    @Test
    fun launchOptionsAreNullWhenAnimationsAreOff() {
        icon(2).performClick()
        composeRule.waitForIdle()
        val source = launcher.calls.single().second!!
        for (strategy in LaunchStrategy.entries) {
            assertThat(LaunchAnimator.options(source, strategy, MotionSettings { true })).isNull()
        }
        assertThat(LaunchAnimator.options(source, LaunchStrategy.S1, MotionSettings { false })).isNotNull()
    }

    /** 006 T020/T015 (L5, FR-011c): every tap records its origin; a folder launch keeps the folder open. */
    @Test
    fun tapsRecordTheirLaunchOriginAndTheFolderStaysOpen() {
        icon(2).performClick()
        composeRule.waitForIdle()
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.Page(0, 2))
        assertThat(viewModel.pendingLaunch?.iconBoundsInWindow?.width).isGreaterThan(0)

        icon(15).performClick()
        composeRule.waitForIdle()
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.Dock(1))

        composeRule.onNodeWithTag("folder_$folderId").performClick()
        composeRule.waitForIdle()
        icon(13).performClick()
        composeRule.waitForIdle()
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.InFolder(folderId, 0, 1))
        assertThat(viewModel.state.value.openFolderId).isEqualTo(folderId)
        composeRule.onNodeWithTag("folder_overlay").assertExists()
    }

    @Test
    fun doubleTapOnTheSameAppLaunchesOnce() {
        icon(3).performTouchInput {
            click()
            advanceEventTime(120)
            click()
        }
        composeRule.waitForIdle()
        assertThat(launcher.calls.map { it.first.key }).containsExactly(keys[3])
    }

    @Test
    fun swipeDragAndLongPressNeverLaunch() {
        icon(5).performTouchInput {
            swipe(start = center, end = center + Offset(-300f, 0f), durationMillis = 150)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { viewModel.onPageChanged(0) }
        composeRule.waitForIdle()

        icon(6).performTouchInput {
            down(center)
            advanceEventTime(400)
            repeat(6) {
                moveBy(Offset(6f, 4f))
                advanceEventTime(30)
            }
            up()
        }
        composeRule.waitForIdle()

        icon(7).performTouchInput {
            down(center)
            advanceEventTime(700)
            up()
        }
        composeRule.waitForIdle()

        assertThat(launcher.calls).isEmpty()
    }

    @Test
    fun editModeTapDoesNotLaunch() {
        composeRule.runOnIdle { viewModel.onEditModeChanged(true) }
        composeRule.waitForIdle()
        icon(1).performClick()
        composeRule.waitForIdle()
        assertThat(launcher.calls).isEmpty()
    }

    @Test
    fun tapWhilePageIsSettlingDoesNotLaunch() {
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.85f, height * 0.6f),
                end = Offset(width * 0.15f, height * 0.6f),
                durationMillis = 60,
            )
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        // Row 1, column 2 icon centre (contract N3/N10 at 393 × 852: y = 28.25 + 35 dp).
        val iconCentre = { w: Float, h: Float -> Offset(w * 0.375f, h * (63.25f / 852f)) }
        // Tap the icon while the pager is still flinging: the pager consumes the down (T8).
        composeRule.onRoot().performTouchInput { click(iconCentre(width.toFloat(), height.toFloat())) }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertThat(launcher.calls).isEmpty()

        // Control: the same tap once the page has settled launches exactly one app.
        composeRule.onRoot().performTouchInput { click(iconCentre(width.toFloat(), height.toFloat())) }
        composeRule.waitForIdle()
        assertThat(launcher.calls).hasSize(1)
    }

    @Test
    fun pressedScrimShowsWhileDownAndClearsOnCancel() {
        val pressedTag = "pressed_${keys[4].stableId}"
        icon(4).performTouchInput { down(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(pressedTag, useUnmergedTree = true).assertExists()

        icon(4).performTouchInput {
            moveBy(Offset(0f, 80f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(pressedTag, useUnmergedTree = true).assertDoesNotExist()
        assertThat(launcher.calls).isEmpty()
    }

    private class FakeSource(private val apps: List<InstalledApp>) : InstalledAppsSource {
        override suspend fun installedApps(): List<InstalledApp> = apps

        override fun changes(): Flow<Unit> = emptyFlow()
    }

    private class RecordingLauncher : AppLauncher {
        val calls = mutableListOf<Pair<InstalledApp, LaunchSource?>>()

        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult {
            calls += app to source
            return LaunchResult.Success
        }

        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success

        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }
}
