package dev.klarheit.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.ui.components.IconChromeState
import dev.klarheit.launcher.ui.components.IosSquircle
import dev.klarheit.launcher.ui.components.iconChrome
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.home.DockDivider
import dev.klarheit.launcher.ui.home.DockRow
import kotlin.math.roundToInt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * M2–M15 golden coverage at the four reference sizes. The fake packages have no
 * launchable activity, so the deterministic letter placeholder is what the
 * goldens pin down; the geometry is the subject under test.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeGridScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconLoader: IconLoader
        get() = IconLoader(ApplicationProvider.getApplicationContext())

    private fun state(appCount: Int): HomeUiState {
        val keys = LayoutFixtures.apps(appCount)
        val layout = LayoutEngine.initialise(keys)
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(key = key, label = "App ${index + 1}")
        }.associateBy { it.key }
        return HomeUiState(
            layout = layout,
            apps = apps,
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
        )
    }

    private fun capture(name: String, appCount: Int) {
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state(appCount),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun phone393Empty() = capture("home_empty_393x852", 0)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun phone393TwentyApps() = capture("home_20apps_393x852", 20)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun phone393TwentyEightApps() = capture("home_28apps_393x852", 28)

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
    fun phone412Empty() = capture("home_empty_412x915", 0)

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
    fun phone412TwentyApps() = capture("home_20apps_412x915", 20)

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
    fun phone412TwentyEightApps() = capture("home_28apps_412x915", 28)

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
    fun phone360Empty() = capture("home_empty_360x800", 0)

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
    fun phone360TwentyApps() = capture("home_20apps_360x800", 20)

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
    fun phone360TwentyEightApps() = capture("home_28apps_360x800", 28)

    @Test
    @Config(sdk = [36], qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletEmpty() = capture("home_empty_800x1280", 0)

    @Test
    @Config(sdk = [36], qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletTwentyApps() = capture("home_20apps_800x1280", 20)

    @Test
    @Config(sdk = [36], qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletTwentyEightApps() = capture("home_28apps_800x1280", 28)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun phone393LongNamesStayOnOneLineWithClearance() {
        val labels = listOf(
            "Mail",
            "Calendar Notes",
            "Very Long Application Name That Exceeds Two Lines",
            "SupercalifragilisticexpialidociousApp",
            "日本語の長いアプリ名前テスト文字列",
            "تطبيق الملاحظات اليومية الطويل جدا",
            "Weather",
            "Camera",
        )
        val keys = LayoutFixtures.apps(10)
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(
                key = key,
                label = labels.getOrElse(index) { "App ${index + 1}" },
            )
        }.associateBy { it.key }
        val folder = Folder(
            id = "folder-long",
            name = "Productivity & Utilities",
            pages = listOf(mapOf(0 to keys[8], 1 to keys[9])),
        )
        val layout = HomeLayout(
            pages = listOf(
                HomePage(
                    index = 0,
                    cells = mapOf(
                        0 to ItemRef.App(keys[0]),
                        1 to ItemRef.App(keys[1]),
                        2 to ItemRef.App(keys[2]),
                        3 to ItemRef.App(keys[3]),
                        4 to ItemRef.App(keys[4]),
                        5 to ItemRef.App(keys[5]),
                        6 to ItemRef.Folder(folder.id),
                        7 to ItemRef.App(keys[6]),
                    ),
                ),
            ),
            dock = Dock(listOf(ItemRef.App(keys[7]), null, null, null)),
            folders = mapOf(folder.id to folder),
        ).validate()
        val uiState = HomeUiState(
            layout = layout,
            apps = apps,
            pageCount = 1,
            isDefaultLauncher = true,
        )
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = uiState,
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()

        // 005 N6: every label is one line, ellipsised when too long.
        assertThat(lineCountFor("Mail")).isEqualTo(1)
        assertThat(lineCountFor("Calendar Notes")).isEqualTo(1)
        val ellipsised = layoutResultFor("Very Long Application Name That Exceeds Two Lines")
        assertThat(ellipsised.lineCount).isEqualTo(1)
        assertThat(ellipsised.isLineEllipsized(0) || ellipsised.hasVisualOverflow).isTrue()
        assertThat(lineCountFor("SupercalifragilisticexpialidociousApp")).isEqualTo(1)
        assertThat(lineCountFor("日本語の長いアプリ名前テスト文字列")).isEqualTo(1)
        assertThat(lineCountFor("تطبيق الملاحظات اليومية الطويل جدا")).isEqualTo(1)
        assertThat(lineCountFor("Productivity & Utilities")).isEqualTo(1)

        val longLabelBounds = composeRule
            .onNodeWithText("Very Long Application Name That Exceeds Two Lines")
            .getBoundsInRoot()
        // 005 N6: a label occupies exactly one line of 1.18 × font (no taller font box).
        // The label's layout slot (the Text's parent) is one line; the unbounded Text inside may
        // report the font's taller natural box, but only the slot affects spacing.
        val slotHeightPx = composeRule.onNodeWithText("Mail").fetchSemanticsNode()
            .layoutInfo.parentInfo!!.height
        // 006 G6: 0.164 × the icon of the inset pitch.
        val expectedLine = 0.164f * 0.7125f * ((393f - 2f * 0.0194f * 393f) / 4f) * 1.18f
        assertThat(slotHeightPx / composeRule.density.density).isWithin(0.6f).of(expectedLine)
        val nextRowBounds = composeRule.onNodeWithTag("cell_0_6").getBoundsInRoot()
        assertThat(nextRowBounds.top.value - longLabelBounds.bottom.value).isAtLeast(6f)

        composeRule.onRoot().captureRoboImage("src/test/screenshots/home_longnames_393x852.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun homeSurfaceIsPureBlackWithPureWhiteLabelsInLightAndDarkThemes() {
        var darkTheme by mutableStateOf(false)
        composeRule.setContent {
            KlarheitTheme(darkTheme = darkTheme) {
                HomeSurface(
                    state = state(22),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        val densityScale = composeRule.density.density
        for (mode in listOf(false, true)) {
            darkTheme = mode
            composeRule.waitForIdle()

            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            assertThat(bitmap.getPixel(0, 0)).isEqualTo(android.graphics.Color.BLACK)

            val labelBounds = composeRule.onNodeWithText("App 5").getBoundsInRoot()
            var hasPureWhiteLabelPixel = false
            val left = (labelBounds.left.value * densityScale).toInt().coerceIn(0, bitmap.width - 1)
            val right = (labelBounds.right.value * densityScale).toInt().coerceIn(left, bitmap.width - 1)
            val top = (labelBounds.top.value * densityScale).toInt().coerceIn(0, bitmap.height - 1)
            val bottom = (labelBounds.bottom.value * densityScale).toInt().coerceIn(top, bitmap.height - 1)
            for (y in top..bottom) {
                for (x in left..right) {
                    if (bitmap.getPixel(x, y) == android.graphics.Color.WHITE) {
                        hasPureWhiteLabelPixel = true
                        break
                    }
                }
                if (hasPureWhiteLabelPixel) break
            }
            assertThat(hasPureWhiteLabelPixel).isTrue()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun folderOverlayPreservesMaterialThemeAndOneLineChildLabels() {
        val keys = LayoutFixtures.apps(3)
        val folder = Folder(
            id = "folder-popup",
            name = "Utilities",
            pages = listOf(mapOf(0 to keys[0], 1 to keys[1])),
        )
        val apps = mapOf(
            keys[0] to InstalledApp(keys[0], "Very Long Folder Child Application Name"),
            keys[1] to InstalledApp(keys[1], "Short"),
        )
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                FolderOverlay(
                    folder = folder,
                    apps = apps,
                    iconLoader = iconLoader,
                    reducedMotion = true,
                    onTapApp = { _, _, _ -> },
                    onClose = {},
                )
            }
        }
        composeRule.waitForIdle()

        val childLayout = layoutResultFor("Very Long Folder Child Application Name")
        assertThat(childLayout.lineCount).isEqualTo(1)
        assertThat(childLayout.hasVisualOverflow).isTrue()

        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        // Center of the FolderOverlay card uses MaterialTheme light surfaceVariant (not pure black).
        assertThat(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
            .isNotEqualTo(android.graphics.Color.BLACK)
    }

    private fun dockState(slots: List<ItemRef?>, folders: Map<String, Folder> = emptyMap()): HomeUiState {
        val keys = LayoutFixtures.apps(12)
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(key = key, label = listOf("Phone", "Mail", "Safari", "iPod").getOrElse(index - 8) { "App ${index + 1}" })
        }.associateBy { it.key }
        val layout = HomeLayout(
            pages = listOf(HomePage(index = 0, cells = (0 until 8).associate { it to ItemRef.App(keys[it]) })),
            dock = Dock(slots),
            folders = folders,
        ).validate()
        return HomeUiState(layout = layout, apps = apps, pageCount = 1, isDefaultLauncher = true)
    }

    private fun captureDock(name: String, state: HomeUiState, rtl: Boolean = false) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides
                    if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
                KlarheitTheme(darkTheme = true) {
                    HomeSurface(state = state, iconLoader = iconLoader, actions = HomeActions())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_shelf").assertDoesNotExist()
        composeRule.onNodeWithTag("dock_divider").assertExists()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val dockKeys = LayoutFixtures.apps(12)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dockFull() = captureDock(
        "dock_full_393x852",
        dockState((8 until 12).map { ItemRef.App(dockKeys[it]) }),
    )

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dockWithEmptySlot() = captureDock(
        "dock_empty_slot_393x852",
        dockState(listOf(ItemRef.App(dockKeys[8]), null, ItemRef.App(dockKeys[10]), ItemRef.App(dockKeys[11]))),
    )

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dockWithFolder() {
        val folder = Folder(id = "dock-folder", name = "Utilities", pages = listOf(mapOf(0 to dockKeys[10], 1 to dockKeys[11])))
        captureDock(
            "dock_folder_393x852",
            dockState(
                listOf(ItemRef.App(dockKeys[8]), ItemRef.App(dockKeys[9]), ItemRef.Folder(folder.id), null),
                folders = mapOf(folder.id to folder),
            ),
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dockRtl() = captureDock(
        "dock_rtl_393x852",
        dockState(listOf(ItemRef.App(dockKeys[8]), ItemRef.App(dockKeys[9]), null, ItemRef.App(dockKeys[11]))),
        rtl = true,
    )

    /**
     * 012 T031 (contract I5, I6; supersedes 008 D1–D2): the dock row stacked as HomeSurface does,
     * inside a surface padded by a fake 48 dp navigation bar, with an empty dock on BLACK.
     * T016: the stack includes the divider layer, as HomeSurface does. The
     * dock has no bottom edge, lip or line: the bottom rows stay pure black, and the `dock_N`
     * bounds are those of the 393 × 804 dp grid above the bar.
     */
    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dockHasNoBottomEdgeUnderTheNavigationBar() {
        val state = dockState(listOf(null, null, null, null))
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color.Black).padding(bottom = 48.dp)) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val metrics = with(density) {
                            IosGridMetrics(
                                gridWidth = maxWidth.toPx(),
                                gridHeight = maxHeight.toPx(),
                                density = density.density,
                                fontScale = density.fontScale,
                            )
                        }
                        val top = IntOffset(0, metrics.dockIconTop.roundToInt())
                        DockStack(state, metrics, top)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/dock_under_navbar_393x852.png")
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        for (y in bitmap.height - 1 downTo bitmap.height - 120) {
            for (x in listOf(0, bitmap.width / 4, bitmap.width / 2, bitmap.width - 1)) {
                assertThat(bitmap.getPixel(x, y)).isEqualTo(android.graphics.Color.BLACK)
            }
        }
        val expected = IosGridMetrics(gridWidth = 393f * 2f, gridHeight = 804f * 2f, density = 2f)
        (0 until 4).forEach { slot ->
            val b = composeRule.onNodeWithTag("dock_$slot").getBoundsInRoot()
            assertThat(b.left.value).isWithin(0.75f).of(expected.dockCellLeft(slot) / 2f)
            assertThat(b.top.value).isWithin(0.75f).of(expected.dockIconTop / 2f)
            assertThat(b.right.value - b.left.value).isWithin(0.75f).of(expected.dockCellWidth / 2f)
        }
    }

    /** The dock visual stack of HomeSurface (012: divider layer + dock row), for direct tests. */
    @androidx.compose.runtime.Composable
    private fun DockStack(state: HomeUiState, metrics: IosGridMetrics, top: IntOffset) {
        DockDivider(metrics, Modifier.offset { IntOffset(0, metrics.dockDividerY.roundToInt()) })
        Box(Modifier.offset { top }) {
            DockRow(
                dock = state.layout.dock, apps = state.apps, folders = state.layout.folders,
                metrics = metrics, iconLoader = iconLoader, editMode = false, reducedMotion = true,
                onTapApp = { _, _, _ -> }, onTapFolder = {}, onLongPressItem = { _, _ -> },
                onLongPressFolder = {}, onLongPressEmpty = {}, onHoldStart = {}, onHoldEnd = {},
                onDragStart = { _, _, _ -> }, onDrag = {}, onDragEnd = {},
            )
        }
    }

    // 006 T023 (contract IC1–IC6): raised and pressed chrome on each background.
    private fun capturePressed(name: String, background: HomeBackground) {
        val uiState = state(8).copy(background = background)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = uiState, iconLoader = iconLoader, actions = HomeActions(), reducedMotion = true)
            }
        }
        composeRule.waitForIdle()
        if (background.isImage) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
            }
        }
        val pressed = uiState.layout.pages[0].cells[1] as ItemRef.App
        val tag = "icon_${pressed.key.stableId}"
        composeRule.onNodeWithTag(tag).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pressed_${pressed.key.stableId}", useUnmergedTree = true).assertExists()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        composeRule.onNodeWithTag(tag).performTouchInput { cancel() }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromePressedOnBlack() = capturePressed("chrome_press_black_393x852", HomeBackground.BLACK)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromePressedOnIos6() = capturePressed("chrome_press_ios6_393x852", HomeBackground.IOS6)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromePressedOnIos4() = capturePressed("chrome_press_ios4_393x852", HomeBackground.IOS4)

    /** 006 IC6: the outer columns keep their whole shadow at the narrowest width. */
    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
    fun chromeOuterColumnShadowIsNotClipped() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = state(8).copy(background = HomeBackground.IOS4),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/chrome_outer_column_360x800.png")
    }

    /** 006 T025: a suspended app and a placeholder keep the chrome and are not darkened. */
    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromeOnSuspendedAndMissingTiles() {
        val base = state(6)
        val keys = base.layout.pages[0].cells.values.filterIsInstance<ItemRef.App>().map { it.key }
        val apps = base.apps
            .mapValues { (key, app) -> if (key == keys[0]) app.copy(isSuspended = true) else app }
            .filterKeys { it != keys[1] }
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = base.copy(apps = apps, background = HomeBackground.IOS6),
                    iconLoader = iconLoader,
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/chrome_suspended_missing_393x852.png")
    }

    /** 006 IC6: the chrome is draw-only, so the hit bounds are the same with and without it. */
    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromeDoesNotChangeHitBounds() {
        composeRule.setContent {
            androidx.compose.foundation.layout.Row {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.size(60.dp).testTag("plain"),
                )
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.size(60.dp)
                        .iconChrome(120f, IconChromeState.Raised)
                        .testTag("chrome"),
                )
            }
        }
        val plain = composeRule.onNodeWithTag("plain").getBoundsInRoot()
        val chrome = composeRule.onNodeWithTag("chrome").getBoundsInRoot()
        assertThat(chrome.right - chrome.left).isEqualTo(plain.right - plain.left)
        assertThat(chrome.bottom - chrome.top).isEqualTo(plain.bottom - plain.top)
        assertThat(chrome.top).isEqualTo(plain.top)
    }

    /** 006 research §R7: the shadow never paints inside the tile, so translucent tiles stay clean. */
    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun chromeShadowNeverDarkensTheTileInterior() {
        composeRule.setContent {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.size(200.dp).background(Color.White),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.size(60.dp)
                        .iconChrome(120f, IconChromeState.Raised)
                        .clip(IosSquircle)
                        .testTag("tile"),
                )
            }
        }
        composeRule.waitForIdle()
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertThat(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)).isEqualTo(android.graphics.Color.WHITE)
        // Below the tile the shadow is visible (darker than the white page).
        val below = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2 + (31 * composeRule.density.density).toInt())
        assertThat(android.graphics.Color.red(below)).isLessThan(250)
    }

    // 006 T035 (D1–D4): raised-bead dots for 2 and 9 pages on Black and iOS 6.
    private fun captureDots(name: String, pages: Int, background: HomeBackground) {
        val grid = 20 * (pages - 1) + 1
        val uiState = state(grid + 4).copy(background = background, currentPage = 1)
        assertThat(uiState.pageCount).isEqualTo(pages)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = uiState, iconLoader = iconLoader, actions = HomeActions(), reducedMotion = true)
            }
        }
        composeRule.waitForIdle()
        if (background.isImage) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty()
            }
        }
        composeRule.onNodeWithTag("dots").assertExists()
        composeRule.onNodeWithTag("dots").captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dotsTwoPagesOnBlack() = captureDots("dots_2_black_393x852", 2, HomeBackground.BLACK)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dotsNinePagesOnBlack() = captureDots("dots_9_black_393x852", 9, HomeBackground.BLACK)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dotsTwoPagesOnIos6() = captureDots("dots_2_ios6_393x852", 2, HomeBackground.IOS6)

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun dotsNinePagesOnIos6() = captureDots("dots_9_ios6_393x852", 9, HomeBackground.IOS6)

    private fun lineCountFor(text: String): Int = layoutResultFor(text).lineCount

    private fun layoutResultFor(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(results)
        }
        return results.single()
    }
}
