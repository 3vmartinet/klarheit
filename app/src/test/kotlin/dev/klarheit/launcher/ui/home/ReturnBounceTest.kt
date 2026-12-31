package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 008 contract R1 and R4: no full-screen card; the icon bounces (≤ 1.15×, ≤ 400 ms) once. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class ReturnBounceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val keys = LayoutFixtures.apps(6)
    private var finished = 0

    private fun state(animation: ReturnAnimation) = HomeUiState(
        layout = HomeLayout(
            pages = listOf(HomePage(0, (0 until 4).associateWith { ItemRef.App(keys[it]) })),
            dock = Dock(listOf(ItemRef.App(keys[4]), null, ItemRef.App(keys[5]), null)),
        ).validate(),
        apps = keys.mapIndexed { i, k -> InstalledApp(k, "App $i") }.associateBy { it.key },
        pageCount = 1,
        isDefaultLauncher = true,
        returnAnimation = animation,
    )

    private val holder = mutableStateOf(HomeUiState())

    private fun show(animation: ReturnAnimation) {
        composeRule.mainClock.autoAdvance = false
        holder.value = state(ReturnAnimation.None)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = holder.value,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onReturnAnimationFinished = {
                            finished++
                            holder.value = holder.value.copy(returnAnimation = ReturnAnimation.None)
                        },
                    ),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        holder.value = state(animation)
    }

    private fun width(tag: String) =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.width

    /** When [finished] first counted, in ms after the bounce was set; null while not yet. */
    private var finishedAtMs: Long? = null

    /** Samples the icon's width every frame for [ms] and returns the largest scale seen. */
    private fun peakScale(tag: String, rest: Float, ms: Long): Float {
        var peak = 1f
        val start = composeRule.mainClock.currentTime
        while (composeRule.mainClock.currentTime - start < ms) {
            composeRule.mainClock.advanceTimeByFrame()
            peak = maxOf(peak, width(tag) / rest)
            if (finished > 0 && finishedAtMs == null) finishedAtMs = composeRule.mainClock.currentTime - start
        }
        return peak
    }

    @Test
    fun `a page origin bounces its icon once, with no full-screen card (R1 R4)`() {
        val tag = "icon_${keys[1].stableId}"
        show(ReturnAnimation.None)
        val rest = width(tag)
        holder.value = state(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 1), keys[1]))

        val peak = peakScale(tag, rest, 800)

        assertThat(composeRule.onAllNodesWithTag("return_zoom").fetchSemanticsNodes()).isEmpty()
        assertThat(peak).isGreaterThan(1.05f)
        assertThat(peak).isAtMost(1.15f)
        assertThat(finished).isEqualTo(1)
        // R4: the bounce ends, and reports it, within 400 ms of the return.
        assertThat(finishedAtMs).isAtMost(400L)
        composeRule.mainClock.advanceTimeBy(1_000)
        assertThat(width(tag) / rest).isWithin(0.01f).of(1f)
        assertThat(finished).isEqualTo(1)
    }

    @Test
    fun `a dock origin bounces the dock icon (R2)`() {
        val tag = "icon_${keys[4].stableId}"
        show(ReturnAnimation.None)
        val rest = width(tag)
        holder.value = state(ReturnAnimation.Bounce(LaunchOrigin.Dock(0), keys[4]))

        val peak = peakScale(tag, rest, 800)

        assertThat(peak).isGreaterThan(1.05f)
        assertThat(finished).isEqualTo(1)
    }

    @Test
    fun `other icons do not bounce`() {
        val other = "icon_${keys[2].stableId}"
        show(ReturnAnimation.None)
        val rest = width(other)
        holder.value = state(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 1), keys[1]))

        assertThat(peakScale(other, rest, 400)).isWithin(0.001f).of(1f)
    }
}
