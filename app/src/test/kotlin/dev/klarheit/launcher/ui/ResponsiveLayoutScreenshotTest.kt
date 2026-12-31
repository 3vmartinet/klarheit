package dev.klarheit.launcher.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FR-002/FR-016: work profiles are marked. 013 (contract L1–L6): landscape shows the dock as a column at
 * the start edge, the vertical divider and dots, and a 4-row grid of 4–6 columns.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ResponsiveLayoutScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconLoader: IconLoader
        get() = IconLoader(ApplicationProvider.getApplicationContext())

    private fun state(
        appCount: Int,
        workProfileIndex: Int? = null,
        labelPrefix: String = "App",
    ): HomeUiState {
        val keys = LayoutFixtures.apps(appCount)
        val layout = LayoutEngine.initialise(keys)
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(
                key = key,
                label = "$labelPrefix ${index + 1}",
                isWorkProfile = index == workProfileIndex,
            )
        }.associateBy { it.key }
        return HomeUiState(
            layout = layout,
            apps = apps,
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
        )
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeKeepsTheGridCentred() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state(20),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/home_landscape_852x393.png")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun workProfileEntriesExposeTheProfileMarker() {
        val state = state(20, workProfileIndex = 7)
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()

        val key = state.apps.values.first { it.isWorkProfile }.key
        composeRule.onNodeWithTag("icon_${key.stableId}")
            .assertContentDescriptionContains("work profile", substring = true)
        composeRule.onRoot().captureRoboImage("src/test/screenshots/home_tablet_workprofile_800x1280.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-xhdpi")
    fun rtlMirrorsTheFillOrder() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                KlarheitTheme(darkTheme = false) {
                    HomeSurface(
                        state = state(20),
                        iconLoader = iconLoader,
                        actions = HomeActions(),
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val rootWidth = rootBounds.right - rootBounds.left
        val first = composeRule.onNodeWithTag("cell_0_0").getBoundsInRoot()
        val second = composeRule.onNodeWithTag("cell_0_1").getBoundsInRoot()
        assertThat(first.left).isGreaterThan(second.left)
        assertThat(first.left.value).isGreaterThan(rootWidth.value / 2f)
        composeRule.onRoot().captureRoboImage("src/test/screenshots/home_rtl_393x852.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-xhdpi", fontScale = 2f)
    fun twoHundredPercentFontKeepsCellsFromOverlapping() {
        val state = state(20, labelPrefix = "Long Application")
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()

        val first = composeRule.onNodeWithTag("cell_0_0").getBoundsInRoot()
        val below = composeRule.onNodeWithTag("cell_0_4").getBoundsInRoot()
        val firstLabel = composeRule.onNodeWithText("Long Application 5").getBoundsInRoot()
        assertThat(below.top.value).isAtLeast(first.bottom.value - 1f)
        assertThat(below.top.value - firstLabel.bottom.value).isAtLeast(4f)
        composeRule.onRoot().captureRoboImage("src/test/screenshots/home_font_scale_200_393x852.png")
    }

    // 005 T033: each background in portrait and landscape (contract B1–B4, SC-006).
    private fun captureBackground(name: String, background: HomeBackground) {
        val dockKeys = LayoutFixtures.apps(20)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = state(20).copy(background = background),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()
        if (background.isImage) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("dock_shelf").assertDoesNotExist()
        composeRule.onNodeWithTag("dock_divider").assertExists()
        composeRule.onNodeWithText("App 5").assertExists()
        assertThat(dockKeys).isNotEmpty()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-xhdpi")
    fun backgroundBlackPortrait() = captureBackground("bg_black_393x852", HomeBackground.BLACK)

    @Test
    @Config(qualifiers = "w393dp-h852dp-xhdpi")
    fun backgroundIos6Portrait() = captureBackground("bg_ios6_393x852", HomeBackground.IOS6)

    @Test
    @Config(qualifiers = "w393dp-h852dp-xhdpi")
    fun backgroundIos4Portrait() = captureBackground("bg_ios4_393x852", HomeBackground.IOS4)

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun backgroundBlackLandscape() = captureBackground("bg_black_852x393", HomeBackground.BLACK)

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun backgroundIos6Landscape() = captureBackground("bg_ios6_852x393", HomeBackground.IOS6)

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun backgroundIos4Landscape() = captureBackground("bg_ios4_852x393", HomeBackground.IOS4)

    // ---- 013 T019: landscape arrangement goldens ----

    private fun captureLandscape(name: String, state: HomeUiState, rtl: Boolean = false) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                KlarheitTheme(darkTheme = false) {
                    HomeSurface(state = state, iconLoader = iconLoader, actions = HomeActions())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun withDock(state: HomeUiState, slots: List<dev.klarheit.launcher.model.ItemRef?>, folders: Map<String, dev.klarheit.launcher.layout.Folder> = emptyMap()): HomeUiState {
        val layout = state.layout.copy(dock = dev.klarheit.launcher.layout.Dock(slots), folders = state.layout.folders + folders).validate()
        return state.copy(layout = layout)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun landscapeTablet() = captureLandscape("landscape_tablet_1280x800", state(40))

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeRtl() = captureLandscape("landscape_rtl_852x393", state(40), rtl = true)

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi", fontScale = 2f)
    fun landscapeFontScale200() =
        captureLandscape("landscape_font_scale_200_852x393", state(28, labelPrefix = "Long Application"))

    @Test
    @Config(qualifiers = "w560dp-h360dp-xhdpi")
    fun landscapeFourColumns() = captureLandscape("landscape_4col_560x360", state(40))

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeEmptyDock() = captureLandscape("landscape_empty_dock_852x393", withDock(state(20), listOf(null, null, null, null)))

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeDockFolder() {
        val keys = LayoutFixtures.apps(48).drop(44)
        val base = state(20)
        val folder = LayoutFixtures.folder(id = "df", name = "Tools", apps = keys)
        val apps = base.apps + keys.mapIndexed { i, k -> k to InstalledApp(k, "Tool ${i + 1}") }
        val s = withDock(base.copy(apps = apps), listOf(base.layout.dock.slots[0], dev.klarheit.launcher.model.ItemRef.Folder("df"), null, base.layout.dock.slots[3]), mapOf("df" to folder))
        captureLandscape("landscape_dock_folder_852x393", s)
    }
}
