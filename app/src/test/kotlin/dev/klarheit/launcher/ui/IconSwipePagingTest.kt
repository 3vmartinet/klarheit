package dev.klarheit.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * JVM Compose gesture-arbitration and dock-paging coverage for 004-prevent-swipe-app-launch.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class IconSwipePagingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconLoader: IconLoader
        get() = IconLoader(ApplicationProvider.getApplicationContext())

    private fun buildMultiPageState(
        includeFolder: Boolean = false,
        initialPage: Int = 0,
    ): Pair<HomeUiState, List<InstalledApp>> {
        val keys = LayoutFixtures.apps(28)
        val apps = keys.mapIndexed { index, key ->
            InstalledApp(key = key, label = "App ${index + 1}")
        }
        val gridKeys = keys.take(26)
        val baseLayout = LayoutEngine.initialise(gridKeys)
        val layout = if (includeFolder) {
            val folderApps = keys.drop(26)
            val folder = LayoutFixtures.folder(id = "f1", name = "Social", apps = folderApps)
            val page0Cells = baseLayout.pages[0].cells.toMutableMap().apply {
                this[0] = ItemRef.Folder("f1")
            }
            HomeLayout(
                pages = listOf(baseLayout.pages[0].copy(cells = page0Cells)) + baseLayout.pages.drop(1),
                dock = baseLayout.dock,
                folders = mapOf("f1" to folder),
            ).validate()
        } else {
            baseLayout
        }
        return HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            currentPage = initialPage,
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
        ) to apps
    }

    @Composable
    private fun TestHome(
        initialState: HomeUiState,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        actions: HomeActions,
    ) {
        var state by remember { mutableStateOf(initialState) }
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = iconLoader,
                    actions = actions.copy(
                        onPageChanged = { page ->
                            actions.onPageChanged(page)
                            state = state.copy(currentPage = page)
                        },
                    ),
                )
            }
        }
    }

    private fun gridAppOnPage(state: HomeUiState, page: Int, cell: Int = 0): AppKey =
        (state.layout.pages[page].cells[cell] as ItemRef.App).key

    private fun dockApp(state: HomeUiState, slot: Int = 0): AppKey =
        (state.layout.dock.slots[slot] as ItemRef.App).key

    @Test
    fun slowNormalAndFastSwipesOnGridAppIconAdvancePagesWithoutLaunching() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage by mutableIntStateOf(0)
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        // Normal swipe starting on a page-0 app icon -> page 1
        val page0Icon = gridAppOnPage(state, page = 0, cell = 1)
        composeRule.onNodeWithTag("icon_${page0Icon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()

        // Slow drag back starting on a page-1 app icon -> page 0
        val page1Icon = gridAppOnPage(state, page = 1, cell = 0)
        composeRule.onNodeWithTag("icon_${page1Icon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(240f, 0f),
                durationMillis = 260,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(0)
        assertThat(launched).isEmpty()

        // Fast flick starting on a page-0 app icon -> page 1
        composeRule.onNodeWithTag("icon_${page0Icon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-220f, 0f),
                durationMillis = 45,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    fun horizontalSwipeOnFolderIconAdvancesPageWithoutOpeningFolder() {
        val (state, _) = buildMultiPageState(includeFolder = true)
        var openedFolder: String? = null
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapFolder = { openedFolder = it },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_f1").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(1)
        assertThat(openedFolder).isNull()
    }

    @Test
    fun rtlSwipeOnGridAppIconAdvancesPageWithoutLaunching() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                layoutDirection = LayoutDirection.Rtl,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val page0Icon = gridAppOnPage(state, page = 0, cell = 0)
        composeRule.onNodeWithTag("icon_${page0Icon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeSwipeOnGridAppIconAdvancesPageWithoutLaunching() {
        // 013 (contract P1): landscape pages vertically; a horizontal swipe neither pages nor launches.
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val page0Icon = gridAppOnPage(state, page = 0, cell = 1)
        composeRule.onNodeWithTag("icon_${page0Icon.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(-950f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(0)
        assertThat(launched).isEmpty()

        composeRule.onNodeWithTag("icon_${page0Icon.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(0f, -500f), durationMillis = 160)
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    fun stationaryAndSubSlopTapsLaunchGridDockAndFolderIcons() {
        val (state, _) = buildMultiPageState(includeFolder = true)
        val launched = mutableListOf<AppKey>()
        var openedFolder: String? = null
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onTapFolder = { openedFolder = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val gridKey = gridAppOnPage(state, page = 0, cell = 1)
        val dockKey = dockApp(state, slot = 0)

        // Sub-slop micro-jitter tap on grid icon
        composeRule.onNodeWithTag("icon_${gridKey.stableId}").performTouchInput {
            down(center)
            advanceEventTime(40)
            moveBy(Offset(3f, 2f))
            advanceEventTime(20)
            up()
        }
        composeRule.waitForIdle()

        // Stationary tap on dock icon
        composeRule.onNodeWithTag("icon_${dockKey.stableId}").performClick()
        composeRule.waitForIdle()

        // Sub-slop jitter tap on folder icon
        composeRule.onNodeWithTag("folder_f1").performTouchInput {
            down(center)
            advanceEventTime(30)
            moveBy(Offset(-2f, 2f))
            up()
        }
        composeRule.waitForIdle()

        assertThat(launched).containsExactly(gridKey, dockKey).inOrder()
        assertThat(openedFolder).isEqualTo("f1")
    }

    @Test
    fun stationaryTapInsideOpenFolderLaunchesApp() {
        val keys = LayoutFixtures.apps(12)
        val folder = LayoutFixtures.folder(id = "f1", name = "Apps", apps = keys)
        val apps = keys.mapIndexed { i, k -> InstalledApp(k, "App $i") }.associateBy { it.key }
        val launched = mutableListOf<AppKey>()

        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                FolderOverlay(
                    folder = folder,
                    apps = apps,
                    iconLoader = iconLoader,
                    reducedMotion = false,
                    onTapApp = { app, _, _ -> launched += app.key },
                    onClose = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${keys[1].stableId}").performClick()
        composeRule.waitForIdle()

        assertThat(launched).containsExactly(keys[1])
    }

    @Test
    fun boundaryOverscrollOnFirstAndLastPageDoesNotLaunchIcon() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val firstIcon = gridAppOnPage(state, page = 0, cell = 0)
        composeRule.onNodeWithTag("icon_${firstIcon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(0)
        assertThat(launched).isEmpty()

        // Move to last page (page 1), then overscroll past last page starting on an icon
        composeRule.onNodeWithTag("icon_${firstIcon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(1)

        val lastPageIcon = gridAppOnPage(state, page = 1, cell = 0)
        composeRule.onNodeWithTag("icon_${lastPageIcon.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    fun partialSnapBackSwipeReturningToStartDoesNotLaunchIcon() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val icon = gridAppOnPage(state, page = 0, cell = 2)
        composeRule.onNodeWithTag("icon_${icon.stableId}").performTouchInput {
            down(center)
            // Exceed touch slop, then reverse all the way back to the icon center before lifting
            moveBy(Offset(-60f, 0f), delayMillis = 40)
            moveBy(Offset(60f, 0f), delayMillis = 40)
            up()
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(0)
        assertThat(launched).isEmpty()
    }

    @Test
    fun dockHorizontalSwipeAdvancesPagesWithoutLaunchingDockedApp() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        val docked = dockApp(state, slot = 1)
        composeRule.onNodeWithTag("icon_${docked.stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun landscapeDockHorizontalSwipeAdvancesPagesWithoutLaunchingDockedApp() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var currentPage = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onPageChanged = { currentPage = it },
                ),
            )
        }
        composeRule.waitForIdle()

        // 013 (contract P1): the dock column pages vertically; a horizontal swipe neither pages nor launches.
        val docked = dockApp(state, slot = 2)
        composeRule.onNodeWithTag("icon_${docked.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(-950f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(currentPage).isEqualTo(0)
        assertThat(launched).isEmpty()

        composeRule.onNodeWithTag("icon_${docked.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(0f, -500f), durationMillis = 160)
        }
        composeRule.waitForIdle()

        assertThat(currentPage).isEqualTo(1)
        assertThat(launched).isEmpty()
    }

    @Test
    fun multiPageOpenFolderSwipeTurnsFolderPageWithoutLaunchingApp() {
        val keys = LayoutFixtures.apps(12)
        val folder = LayoutFixtures.folder(id = "f1", name = "Many", apps = keys)
        val apps = keys.mapIndexed { i, k -> InstalledApp(k, "App $i") }.associateBy { it.key }
        val launched = mutableListOf<AppKey>()

        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                FolderOverlay(
                    folder = folder,
                    apps = apps,
                    iconLoader = iconLoader,
                    reducedMotion = false,
                    onTapApp = { app, _, _ -> launched += app.key },
                    onClose = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${keys[4].stableId}").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-240f, 0f),
                durationMillis = 150,
            )
        }
        composeRule.waitForIdle()

        assertThat(launched).isEmpty()
        composeRule.onNodeWithTag("icon_${keys[9].stableId}").assertIsDisplayed()
    }

    @Test
    fun earlyMovementBeforeHoldThresholdCancelsTapLongPressAndDrag() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var longPressed = false
        var dragStarted = false
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onLongPressItem = { longPressed = true },
                    onDragStart = { _, _, _ -> dragStarted = true },
                ),
            )
        }
        composeRule.waitForIdle()

        val icon = gridAppOnPage(state, page = 0, cell = 3)
        composeRule.onNodeWithTag("icon_${icon.stableId}").performTouchInput {
            down(center)
            advanceEventTime(100)
            moveBy(Offset(0f, 50f))
            advanceEventTime(300)
            up()
        }
        composeRule.waitForIdle()

        assertThat(launched).isEmpty()
        assertThat(longPressed).isFalse()
        assertThat(dragStarted).isFalse()
    }

    @Test
    fun multiTouchDuringIconPressCancelsTapAndLongPress() {
        val (state, _) = buildMultiPageState()
        val launched = mutableListOf<AppKey>()
        var longPressed = false
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onTapApp = { app, _, _ -> launched += app.key },
                    onLongPressItem = { longPressed = true },
                ),
            )
        }
        composeRule.waitForIdle()

        val icon = gridAppOnPage(state, page = 0, cell = 1)
        composeRule.onNodeWithTag("icon_${icon.stableId}").performTouchInput {
            down(pointerId = 0, center)
            advanceEventTime(40)
            down(pointerId = 1, center + Offset(5f, 0f))
            advanceEventTime(40)
            up(pointerId = 1)
            up(pointerId = 0)
        }
        composeRule.waitForIdle()

        assertThat(launched).isEmpty()
        assertThat(longPressed).isFalse()
    }

    @Test
    fun holdAndDragRegressionStillWorksOnDockAndFolderIcons() {
        val (state, _) = buildMultiPageState(includeFolder = true)
        var longPressedItems = 0
        var longPressedFolders = 0
        var dragStartedCount = 0
        composeRule.setContent {
            TestHome(
                initialState = state,
                actions = HomeActions(
                    onLongPressItem = { longPressedItems += 1 },
                    onLongPressFolder = { longPressedFolders += 1 },
                    onDragStart = { _, _, _ -> dragStartedCount += 1 },
                ),
            )
        }
        composeRule.waitForIdle()

        val docked = dockApp(state, slot = 0)
        // Stationary hold + release on dock icon -> context menu
        composeRule.onNodeWithTag("icon_${docked.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            up()
        }
        composeRule.waitForIdle()
        assertThat(longPressedItems).isEqualTo(1)

        // Stationary hold + drag on dock icon -> drag
        composeRule.onNodeWithTag("icon_${docked.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(0f, -150f))
            up()
        }
        composeRule.waitForIdle()
        assertThat(dragStartedCount).isEqualTo(1)

        // Stationary hold + release on folder icon -> context menu
        composeRule.onNodeWithTag("folder_f1").performTouchInput {
            down(center)
            advanceEventTime(350)
            up()
        }
        composeRule.waitForIdle()
        assertThat(longPressedFolders).isEqualTo(1)

        // Stationary hold + drag on folder icon -> drag
        composeRule.onNodeWithTag("folder_f1").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(150f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertThat(dragStartedCount).isEqualTo(2)
    }
}
