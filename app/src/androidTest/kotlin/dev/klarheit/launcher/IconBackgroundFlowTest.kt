package dev.klarheit.launcher

import android.graphics.Color
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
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
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.SettingsRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.data.source.LauncherAppsSource
import dev.klarheit.launcher.icons.FullBleedIconRenderer
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.icons.LauncherAppsIconSource
import dev.klarheit.launcher.icons.WhiteBackgroundEditor
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.ui.components.systemDarkColor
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
 * 011 T027: the Icon Backgrounds flow through the production HomeScreen (the only place that
 * provides `LocalIconStyle`), a real HomeViewModel and real installed apps and icons; layout and
 * settings live in memory, so the device's own data is never touched.
 * SC-002 / contract IP2: each change shows on a white Google icon within 1 s.
 * Progress markers: `adb logcat -s IconBackgroundFlowTest` (ICONBG011 step=).
 */
@RunWith(AndroidJUnit4::class)
class IconBackgroundFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var viewModel: HomeViewModel
    private lateinit var target: InstalledApp
    private val darkArgb by lazy { systemDarkColor(context) }

    /** A Google app whose Original icon has a white background, by the editor's own rule. */
    private fun findWhiteGoogleApp(apps: List<InstalledApp>): InstalledApp {
        val icons = LauncherAppsIconSource(context)
        val size = 192
        val candidates = apps.filter { it.key.packageName.startsWith("com.google") } + apps
        return candidates.first { app ->
            val drawable = icons.drawable(app) ?: return@first false
            val bitmap = FullBleedIconRenderer.render(drawable, size)
            val pixels = IntArray(size * size).also { bitmap.getPixels(it, 0, size, 0, 0, size, size) }
            WhiteBackgroundEditor.hasWhiteBackground(pixels, size, size)
        }
    }

    @Before
    fun setUp() {
        val installedApps = runBlocking { LauncherAppsSource(context).installedApps() }
            .filter { it.key.packageName != context.packageName }
        target = findWhiteGoogleApp(installedApps)
        val others = installedApps.filter { it.key != target.key }.take(3)
        val apps = listOf(target) + others
        mark(0, "target=${target.key.packageName} dark=${Integer.toHexString(darkArgb)}")

        val repository = LayoutRepository(InMemoryPreferences())
        val layout = HomeLayout(
            pages = listOf(HomePage(0, apps.withIndex().associate { (cell, app) -> cell to ItemRef.App(app.key) })),
            dock = Dock(),
        ).validate()
        runBlocking { repository.save(layout, userInitiated = true) }
        val installed = InstalledAppsRepository(FixedSource(apps))
        installed.start()
        viewModel = HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = NoLaunch,
            savedStateHandle = SavedStateHandle(),
            settingsRepository = SettingsRepository(InMemoryPreferences()),
        ).also { it.onRoleChecked(true) }
        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            KlarheitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    viewModel = viewModel,
                    iconLoader = IconLoader(context),
                    reducedMotion = true,
                )
            }
        }
        composeRule.waitUntil(10_000) {
            viewModel.state.value.apps.size == apps.size && viewModel.state.value.iconBackground != null
        }
        composeRule.waitForIdle()
    }

    private fun mark(step: Int, message: String) = Log.i(TAG, "ICONBG011 step=$step $message")

    private fun luminance(pixel: Int) =
        (0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)) / 255f

    /** The white icon's tile at mid-height, ~8% in from its left edge (SC-002). */
    private fun sample(): Float {
        val image = composeRule.onNodeWithTag("icon_${target.key.stableId}", useUnmergedTree = true)
            .captureToImage().asAndroidBitmap()
        return luminance(image.getPixel((image.width * 0.08f).toInt(), image.height / 2))
    }

    private fun openPicker() {
        composeRule.onNodeWithTag("cell_0_19").performTouchInput {
            down(center)
            advanceEventTime(800)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_icon_backgrounds").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("icon_background_picker")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Taps [choice] and polls the white icon until its luminance is within 0.1 of [target], within 1 s. */
    private fun choose(step: Int, choice: IconBackground, target: Float) {
        val started = System.nanoTime()
        composeRule.onNodeWithTag("icon_background_${choice.name}").performClick()
        var last = Float.NaN
        while (true) {
            composeRule.waitForIdle()
            last = sample()
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            if (kotlin.math.abs(last - target) <= 0.1f) {
                mark(step, "choice=$choice luminance=$last target=$target elapsedMs=$elapsedMs")
                assertWithMessage("$choice shown within 1 s").that(elapsedMs).isAtMost(1_000)
                return
            }
            if (elapsedMs > 3_000) {
                mark(step, "FAIL choice=$choice luminance=$last target=$target")
                throw AssertionError("ICONBG011 step=$step $choice: luminance $last never reached $target ±0.1")
            }
            Thread.sleep(16)
        }
    }

    @Test
    fun darkThenTransparentEachShowWithinOneSecondAndOriginalRestores() {
        val original = sample()
        mark(1, "original luminance=$original")
        assertWithMessage("the target starts white").that(original).isAtLeast(0.85f)
        openPicker()
        // At mid-height the gloss dome has ended, so the tile shows the plate itself (measured
        // 2026-12-19: Dark = the dark color exactly, Transparent = the black home background).
        choose(2, IconBackground.DARK, luminance(darkArgb))
        choose(3, IconBackground.ORIGINAL, original)
        choose(4, IconBackground.TRANSPARENT, 0f)
        choose(5, IconBackground.ORIGINAL, original)
        mark(6, "done")
    }

    private class FixedSource(private val apps: List<InstalledApp>) : InstalledAppsSource {
        override suspend fun installedApps(): List<InstalledApp> = apps
        override fun changes(): Flow<Unit> = emptyFlow()
    }

    private object NoLaunch : AppLauncher {
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult = LaunchResult.Success
        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success
        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    /** A DataStore held in memory only, so the device's real files are never touched. */
    private class InMemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(state.value).also { state.value = it } }
    }

    private companion object {
        const val TAG = "IconBackgroundFlowTest"
    }
}
