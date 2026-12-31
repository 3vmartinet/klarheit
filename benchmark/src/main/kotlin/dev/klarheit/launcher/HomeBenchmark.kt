package dev.klarheit.launcher.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SC-006 instrumentation: startup, paging, folder open and app launch.
 *
 * The launcher has no `LAUNCHER` activity (it is home), so every iteration
 * enters through `pressHome()` rather than `startActivityAndWait()`.
 */
@RunWith(AndroidJUnit4::class)
class HomeBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Before
    fun ensureLauncherIsHome() {
        ensureHomeRole()
    }

    @Test
    fun coldStartup() = benchmarkRule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = 5,
        // StartupMode.COLD relies on `am kill`, which is advisory and cannot
        // kill a foreground home app, so the framework's own cold-start check
        // fails for a launcher. The iteration force-stops the process itself,
        // which also clears the resumed home task, and then measures the real
        // cold start through `pressHome()`.
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.None(),
    ) {
        device.executeShellCommand("am force-stop $PACKAGE")
        pressHome()
        device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
        device.waitForIdle()
    }

    @Test
    fun warmStartup() = benchmarkRule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = 5,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.None(),
    ) {
        // A launcher is already top when the measured block starts, so pressing
        // home produces no activity start to measure. Background it behind
        // Settings first: the process stays alive, so returning home is a warm
        // start of the activity.
        device.executeShellCommand("am start -a android.settings.SETTINGS")
        device.wait(Until.hasObject(By.pkg("com.android.settings")), 5_000)
        pressHome()
        device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
        device.waitForIdle()
    }

    @Test
    fun pageSwipe() = benchmarkRule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.None(),
    ) {
        pressHome()
        device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
        device.waitForIdle()
        val y = device.displayHeight / 2
        val left = (device.displayWidth * 0.2f).toInt()
        val right = (device.displayWidth * 0.8f).toInt()
        repeat(3) {
            device.swipe(right, y, left, y, 120)
            device.waitForIdle()
        }
    }

    @Test
    fun appLaunch() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        // The layout is persisted, so the first icon always opens the same app.
        // Discover which one it is so StartupTimingMetric can attribute the first
        // frame to it: that is the "tap to foreground" duration of SC-006.
        ensureHomeRole(device)
        val firstIcon = device.findObjects(By.pkg(PACKAGE))
            .filter { !it.contentDescription.isNullOrBlank() }
            .minByOrNull { it.visibleBounds.top * 10_000 + it.visibleBounds.left }
            ?: error("no launcher icon found on the home screen")
        val x = firstIcon.visibleBounds.centerX()
        val y = firstIcon.visibleBounds.centerY()

        firstIcon.click()
        device.wait(Until.gone(By.pkg(PACKAGE)), 5_000)
        device.waitForIdle()
        val resumed = device.executeShellCommand("dumpsys activity activities")
            .lineSequence()
            .firstOrNull { "topResumedActivity=" in it }
            .orEmpty()
        val launched = resumed.substringAfter(" u0 ", "").substringBefore("/").trim()
        check(launched.isNotEmpty() && launched != PACKAGE) {
            "first grid cell did not launch an app: $resumed"
        }
        device.pressHome()

        benchmarkRule.measureRepeated(
            packageName = launched,
            metrics = listOf(StartupTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.COLD,
            compilationMode = CompilationMode.None(),
        ) {
            pressHome()
            device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
            device.click(x, y)
            device.wait(Until.hasObject(By.pkg(launched)), 5_000)
            device.waitForIdle()
        }
    }

    @OptIn(ExperimentalMetricApi::class)
    @Test
    fun folderOpen() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // The first four apps are the dock; drop one onto its neighbour and open
        // the resulting folder once, outside the measured loop.
        device.executeShellCommand("pm clear $PACKAGE")
        device.executeShellCommand("am force-stop $PACKAGE")
        device.executeShellCommand(
            "am start -a android.intent.action.MAIN -c android.intent.category.HOME",
        )
        device.wait(Until.hasObject(By.pkg(PACKAGE)), 8_000)
        val dockY = (device.displayHeight * 0.88f).toInt()
        device.swipe(device.displayWidth / 8, dockY, device.displayWidth * 3 / 8, dockY, 700)
        device.waitForIdle()

        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            // Macrobenchmark 1.5.0 cannot read frame slices from this API 37
            // image (FrameTimingMetric finds no render-thread data), so the
            // folder interaction is guarded for memory and latency here and
            // measured frame-by-frame out-of-band with `dumpsys gfxinfo`.
            metrics = listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.None(),
        ) {
            pressHome()
            device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
            device.waitForIdle()
            device.click(device.displayWidth / 8, dockY)
            device.waitForIdle()
            device.pressBack()
        }
    }
}
