package dev.klarheit.launcher

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * FR-016 at the UI seam: the grid reports the exact app that was tapped, so the
 * production launcher receives its AppKey. ViewModel failure paths live in the
 * JVM suite, where the repository seams are fakeable.
 */
@RunWith(AndroidJUnit4::class)
class TapLaunchTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun app(index: Int): InstalledApp {
        val key = AppKey(
            packageName = "com.example.app$index",
            className = "com.example.app$index.MainActivity",
            userSerial = 0,
        )
        return InstalledApp(key = key, label = "App $index")
    }

    @Test
    fun tappingAnIconEmitsItsOwnAppKey() {
        val apps = (0 until 5).map(::app)
        val layout = LayoutEngine.initialise(apps.map { it.key })
        val tapped = mutableListOf<InstalledApp>()
        val state = HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            pageCount = 1,
            isDefaultLauncher = true,
        )

        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(onTapApp = { app, _, _ -> tapped += app }),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[2].key.stableId}")
            .assertIsDisplayed()
            .performClick()

        assertThat(tapped.map { it.key }).containsExactly(apps[2].key)
    }

    @Test
    fun tappingWithSubSlopJitterStillLaunchesApp() {
        val apps = (0 until 5).map(::app)
        val layout = LayoutEngine.initialise(apps.map { it.key })
        val tapped = mutableListOf<InstalledApp>()
        val state = HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            pageCount = 1,
            isDefaultLauncher = true,
        )

        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(onTapApp = { app, _, _ -> tapped += app }),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[4].key.stableId}")
            .assertIsDisplayed()
            .performTouchInput {
                down(center)
                advanceEventTime(35)
                moveBy(Offset(3f, 2f))
                advanceEventTime(25)
                up()
            }
        composeRule.waitForIdle()

        assertThat(tapped.map { it.key }).containsExactly(apps[4].key)
    }

    /**
     * 005 T011 (SC-001 proxy): 100 real taps injected through UiAutomation, so event
     * times are real SystemClock uptimes. Measures up event → tap callback, after
     * which HomeViewModel.onAppTap → launch runs synchronously (T016). Uses only
     * HomeSurface + HomeActions: never a HomeViewModel or the real DataStores (T6a).
     */
    @Test
    fun hundredInjectedTapsReachTheTapCallbackWithinOneFrame() {
        val apps = (0 until 8).map(::app)
        val layout = LayoutEngine.initialise(apps.map { it.key })
        val latencies = mutableListOf<Long>()
        val boundsSeen = mutableListOf<android.graphics.Rect>()
        val state = HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            pageCount = 1,
            isDefaultLauncher = true,
        )
        lateinit var rootView: View
        composeRule.setContent {
            rootView = LocalView.current
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = state,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onTapApp = { _, bounds, upUptime ->
                            latencies += SystemClock.uptimeMillis() - upUptime
                            boundsSeen += bounds
                        },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        val targets = (0 until 4).map { index ->
            val bounds = composeRule.onNodeWithTag("icon_${apps[index].key.stableId}")
                .fetchSemanticsNode().boundsInWindow
            val location = IntArray(2)
            composeRule.runOnIdle { rootView.getLocationOnScreen(location) }
            Offset(location[0] + bounds.center.x, location[1] + bounds.center.y)
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        repeat(100) { tap ->
            val point = targets[tap % targets.size]
            val downTime = SystemClock.uptimeMillis()
            automation.injectInputEvent(motion(downTime, downTime, MotionEvent.ACTION_DOWN, point), true)
            val upTime = SystemClock.uptimeMillis() + 40
            SystemClock.sleep(40)
            automation.injectInputEvent(motion(downTime, upTime, MotionEvent.ACTION_UP, point), true)
            composeRule.waitForIdle()
            SystemClock.sleep(600)
        }

        assertThat(latencies).hasSize(100)
        assertThat(boundsSeen.none { it.isEmpty }).isTrue()
        val underOneFrame = latencies.count { it < 16 }
        assertThat(underOneFrame).isAtLeast(95)
        assertThat(latencies.max()).isLessThan(33)
    }

    private fun motion(downTime: Long, eventTime: Long, action: Int, point: Offset): MotionEvent =
        MotionEvent.obtain(downTime, eventTime, action, point.x, point.y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
}
