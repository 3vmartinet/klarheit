package dev.klarheit.launcher

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** FR-006/FR-007: swipe pages, dot tracking, fixed and tappable dock. */
@RunWith(AndroidJUnit4::class)
class HomePagingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val apps = (0 until 30).map { index ->
        val key = AppKey(
            packageName = "com.example.app$index",
            className = "com.example.app$index.MainActivity",
            userSerial = 0,
        )
        InstalledApp(key = key, label = "App $index")
    }

    private val layout by lazy { LayoutEngine.initialise(apps.map { it.key }) }

    @Composable
    private fun TestHome(actions: HomeActions) {
        var state by remember {
            mutableStateOf(
                HomeUiState(
                    layout = layout,
                    apps = apps.associateBy { it.key },
                    pageCount = layout.pages.size,
                    isDefaultLauncher = true,
                ),
            )
        }
        KlarheitTheme(darkTheme = false) {
            HomeSurface(
                state = state,
                iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                actions = actions.copy(
                    onPageChanged = {
                        actions.onPageChanged(it)
                        state = state.copy(currentPage = it)
                    },
                ),
            )
        }
    }

    @Test
    fun twentyFourAppsFitOnOnePageWithoutDotsWhileTwentyFiveAppsStartPageTwo() {
        // 006: 4 apps docked, 20 grid cells per page.
        val twentyApps = apps.take(24)
        val twentyLayout = LayoutEngine.initialise(twentyApps.map { it.key })
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = HomeUiState(
                        layout = twentyLayout,
                        apps = twentyApps.associateBy { it.key },
                        pageCount = twentyLayout.pages.size,
                        isDefaultLauncher = true,
                    ),
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(),
                )
            }
        }
        composeRule.waitForIdle()
        assertThat(twentyLayout.pages).hasSize(1)
        composeRule.onNodeWithTag("dots").assertDoesNotExist()

        val twentyOneApps = apps.take(25)
        val twentyOneLayout = LayoutEngine.initialise(twentyOneApps.map { it.key })
        assertThat(twentyOneLayout.pages).hasSize(2)
        assertThat(twentyOneLayout.pages[0].cells).hasSize(20)
        assertThat(twentyOneLayout.pages[1].cells).hasSize(1)
    }

    @Test
    fun swipeLeftReachesPageTwoAndKeepsTheDock() {
        var page = 0
        var launched: InstalledApp? = null
        composeRule.setContent {
            TestHome(
                HomeActions(
                    onTapApp = { app, _, _ -> launched = app },
                    onPageChanged = { page = it },
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[0].key.stableId}").assertIsDisplayed()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertThat(page).isEqualTo(1)
        composeRule.onNodeWithTag("dots").assertIsDisplayed()
        composeRule.onNodeWithTag("icon_${apps[0].key.stableId}").assertIsDisplayed()

        composeRule.onNodeWithTag("icon_${apps[0].key.stableId}").performClick()
        assertThat(launched?.key).isEqualTo(apps[0].key)
    }

    @Test
    fun overdragAtTheFirstPageCreatesNoPage() {
        var page = 0
        composeRule.setContent {
            TestHome(HomeActions(onPageChanged = { page = it }))
        }
        composeRule.waitForIdle()

        composeRule.onRoot().performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertThat(page).isEqualTo(0)
    }

    @Test
    fun fastHorizontalSwipePagesInsteadOfDraggingAnIcon() {
        var dragStarted = false
        val staticState = HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
        )
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = staticState,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(onDragStart = { _, _, _ -> dragStarted = true }),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertThat(dragStarted).isFalse()
    }

    @Test
    fun horizontalSwipeStartingOnGridAppOrFolderIconPagesWithoutLaunching() {
        val folderAppKeys = listOf(
            AppKey("com.example.folder0", "com.example.folder0.MainActivity", 0),
            AppKey("com.example.folder1", "com.example.folder1.MainActivity", 0),
        )
        val folderApps = folderAppKeys.mapIndexed { idx, key -> InstalledApp(key, "Folder App $idx") }
        val allApps = (apps + folderApps).associateBy { it.key }
        val folder = Folder(id = "f_paging", name = "Work", pages = listOf(mapOf(0 to folderAppKeys[0], 1 to folderAppKeys[1])))
        val page0Cells = layout.pages[0].cells.toMutableMap().apply {
            this[0] = ItemRef.Folder("f_paging")
        }
        val folderLayout = HomeLayout(
            pages = listOf(layout.pages[0].copy(cells = page0Cells)) + layout.pages.drop(1),
            dock = layout.dock,
            folders = mapOf("f_paging" to folder),
        ).validate()

        var page = 0
        var launched: InstalledApp? = null
        var openedFolder: String? = null
        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    HomeUiState(
                        layout = folderLayout,
                        apps = allApps,
                        pageCount = folderLayout.pages.size,
                        isDefaultLauncher = true,
                    ),
                )
            }
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = state,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onTapApp = { app, _, _ -> launched = app },
                        onTapFolder = { openedFolder = it },
                        onPageChanged = {
                            page = it
                            state = state.copy(currentPage = it)
                        },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        val page0App = (folderLayout.pages[0].cells[1] as ItemRef.App).key
        composeRule.onNodeWithTag("icon_${page0App.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(-500f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(1)
        assertThat(launched).isNull()

        val page1App = (folderLayout.pages[1].cells[0] as ItemRef.App).key
        composeRule.onNodeWithTag("icon_${page1App.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(500f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(0)
        assertThat(launched).isNull()

        composeRule.onNodeWithTag("folder_f_paging").performTouchInput {
            swipe(start = center, end = center + Offset(-500f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(1)
        assertThat(openedFolder).isNull()
    }

    @Test
    fun dockSwipeBoundaryOverscrollAndSnapBackNeverLaunchApps() {
        var page = 0
        var launched: InstalledApp? = null
        composeRule.setContent {
            TestHome(
                HomeActions(
                    onTapApp = { app, _, _ -> launched = app },
                    onPageChanged = { page = it },
                ),
            )
        }
        composeRule.waitForIdle()

        // Boundary overscroll on page 0 starting on grid icon
        val firstGridIcon = (layout.pages[0].cells[0] as ItemRef.App).key
        composeRule.onNodeWithTag("icon_${firstGridIcon.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(500f, 0f), durationMillis = 150)
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(0)
        assertThat(launched).isNull()

        // Partial snap-back swipe starting on grid icon
        composeRule.onNodeWithTag("icon_${firstGridIcon.stableId}").performTouchInput {
            down(center)
            moveBy(Offset(-80f, 0f), delayMillis = 40)
            moveBy(Offset(80f, 0f), delayMillis = 40)
            up()
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(0)
        assertThat(launched).isNull()

        // Dock horizontal swipe turns pages without launching docked app
        val dockIcon = (layout.dock.slots[1] as ItemRef.App).key
        composeRule.onNodeWithTag("icon_${dockIcon.stableId}").performTouchInput {
            swipe(start = center, end = center + Offset(-500f, 0f), durationMillis = 160)
        }
        composeRule.waitForIdle()
        assertThat(page).isEqualTo(1)
        assertThat(launched).isNull()
    }
}
