package dev.klarheit.launcher

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertWithMessage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.DragState
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The 300 ms / 8 dp arbitration from contracts/home-ui-contract.md §2. */
@RunWith(AndroidJUnit4::class)
class DragInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val apps = (0 until 20).map { index ->
        val key = AppKey(
            packageName = "com.example.app$index",
            className = "com.example.app$index.MainActivity",
            userSerial = 0,
        )
        InstalledApp(key = key, label = "App $index")
    }

    private val layout by lazy { LayoutEngine.initialise(apps.map { it.key }) }
    private val state by lazy {
        HomeUiState(
            layout = layout,
            apps = apps.associateBy { it.key },
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
        )
    }

    @Composable
    private fun TestHome(actions: HomeActions) {
        KlarheitTheme(darkTheme = false) {
            HomeSurface(
                state = remember { state },
                iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                actions = actions,
            )
        }
    }

    @Test
    fun holdAndReleaseOpensTheContextMenuWithoutMoving() {
        var longPressed: ItemRef? = null
        var dragStarted = false
        composeRule.setContent {
            TestHome(
                HomeActions(
                    onLongPressItem = { longPressed = it },
                    onDragStart = { _, _, _ -> dragStarted = true },
                ),
            )
        }
        composeRule.waitForIdle()

        val target = apps[5].key
        composeRule.onNodeWithTag("icon_${target.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            up()
        }
        composeRule.waitForIdle()

        assertThat(longPressed).isEqualTo(ItemRef.App(target))
        assertThat(dragStarted).isFalse()
    }

    @Test
    fun holdThenDragPicksUpTheIconAndSuppressesTheMenu() {
        var longPressed: ItemRef? = null
        var dragStarted = false
        composeRule.setContent {
            TestHome(
                HomeActions(
                    onLongPressItem = { longPressed = it },
                    onDragStart = { _, _, _ -> dragStarted = true },
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[5].key.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(0f, 150f))
            up()
        }
        composeRule.waitForIdle()

        assertThat(dragStarted).isTrue()
        assertThat(longPressed).isNull()
    }

    /** 013 T026 (contract D5): while dragging, exactly one node carries the app's name: the drag image. */
    @Test
    fun midDragTheAppShowsOnlyAsTheDragImage() {
        var live by mutableStateOf(state)
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = live,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onDragStart = { item, loc, p -> live = live.copy(drag = DragState(item, loc, p)) },
                        onDragMove = { p, page, cell, slot ->
                            live = live.copy(drag = live.drag?.copy(pointer = p, hoveredPage = page, hoveredCell = cell, hoveredDockSlot = slot))
                        },
                        onDragEnd = { live = live.copy(drag = null) },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        fun named() = composeRule.onAllNodesWithContentDescription("App 5").fetchSemanticsNodes().size
        assertThat(named()).isEqualTo(1)
        composeRule.onNodeWithTag("icon_${apps[5].key.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(1f, 0f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 40f))
        }
        composeRule.waitForIdle()
        assertThat(live.drag).isNotNull()
        assertWithMessage("mid-drag nodes named App 5").that(named()).isEqualTo(1)
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        assertThat(named()).isEqualTo(1)
    }

    @Test
    fun movementBeforeTheHoldThresholdDoesNotStartADrag() {
        var dragStarted = false
        composeRule.setContent {
            TestHome(HomeActions(onDragStart = { _, _, _ -> dragStarted = true }))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[5].key.stableId}").performTouchInput {
            down(center)
            advanceEventTime(100)
            moveBy(Offset(0f, 40f))
            up()
        }
        composeRule.waitForIdle()

        assertThat(dragStarted).isFalse()
    }

    @Test
    fun longPressingTheEmptyBandOpensMenuWithoutEditHomeScreen() {
        var editMode = false
        composeRule.setContent {
            TestHome(HomeActions(onEditModeChanged = { editMode = it }))
        }
        composeRule.waitForIdle()

        composeRule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.75f))
            advanceEventTime(600)
            up()
        }
        composeRule.waitForIdle()

        // 005 E2: the long-press opens the menu; "Edit Home Screen" was removed 2026-12-19.
        composeRule.onNodeWithTag("empty_area_menu").assertExists()
        composeRule.onNodeWithTag("menu_edit_home").assertDoesNotExist()
        assertThat(editMode).isFalse()
    }

    @Test
    fun configurationChangeCancelsAnInFlightDrag() {
        var cancelled = false
        val target = apps[5]
        var configuration by mutableStateOf(
            Configuration().apply { orientation = Configuration.ORIENTATION_PORTRAIT },
        )
        var drag: DragState? by mutableStateOf<DragState?>(
            DragState(
                item = ItemRef.App(target.key),
                source = SlotLocation.Page(0, 5),
                pointer = Offset(100f, 100f),
            ),
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                KlarheitTheme(darkTheme = false) {
                    HomeSurface(
                        state = state.copy(drag = drag),
                        iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                        actions = HomeActions(
                            onDragCancel = {
                                cancelled = true
                                drag = null
                            },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drag_ghost").assertExists()

        configuration = Configuration().apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        }
        composeRule.waitForIdle()

        assertThat(cancelled).isTrue()
        composeRule.onNodeWithTag("drag_ghost").assertDoesNotExist()
    }

    @Test
    fun earlyMovementBeforeHoldThresholdSuppressesTapLongPressAndDrag() {
        var tapped = false
        var longPressed = false
        var dragStarted = false
        composeRule.setContent {
            TestHome(
                HomeActions(
                    onTapApp = { _, _, _ -> tapped = true },
                    onLongPressItem = { longPressed = true },
                    onDragStart = { _, _, _ -> dragStarted = true },
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("icon_${apps[5].key.stableId}").performTouchInput {
            down(center)
            advanceEventTime(100)
            moveBy(Offset(0f, 40f))
            advanceEventTime(300)
            up()
        }
        composeRule.waitForIdle()

        assertThat(tapped).isFalse()
        assertThat(longPressed).isFalse()
        assertThat(dragStarted).isFalse()
    }

    @Test
    fun holdAndDragWorksOnDockAndFolderIcons() {
        val folderKey = AppKey("com.example.folder", "com.example.folder.MainActivity", 0)
        val folderApp = InstalledApp(folderKey, "Folder App")
        val folder = Folder(id = "f_drag", name = "Tools", pages = listOf(mapOf(0 to folderKey)))
        val page0Cells = layout.pages[0].cells.toMutableMap().apply {
            this[0] = ItemRef.Folder("f_drag")
        }
        val folderLayout = HomeLayout(
            pages = listOf(layout.pages[0].copy(cells = page0Cells)) + layout.pages.drop(1),
            dock = layout.dock,
            folders = mapOf("f_drag" to folder),
        ).validate()
        val allApps = (apps + folderApp).associateBy { it.key }

        var longPressedItems = 0
        var longPressedFolders = 0
        var dragStarts = 0
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                HomeSurface(
                    state = HomeUiState(
                        layout = folderLayout,
                        apps = allApps,
                        pageCount = folderLayout.pages.size,
                        isDefaultLauncher = true,
                    ),
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onLongPressItem = { longPressedItems += 1 },
                        onLongPressFolder = { longPressedFolders += 1 },
                        onDragStart = { _, _, _ -> dragStarts += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        val dockKey = (folderLayout.dock.slots[0] as ItemRef.App).key
        composeRule.onNodeWithTag("icon_${dockKey.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            up()
        }
        composeRule.waitForIdle()
        assertThat(longPressedItems).isEqualTo(1)

        composeRule.onNodeWithTag("icon_${dockKey.stableId}").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(0f, -150f))
            up()
        }
        composeRule.waitForIdle()
        assertThat(dragStarts).isEqualTo(1)

        composeRule.onNodeWithTag("folder_f_drag").performTouchInput {
            down(center)
            advanceEventTime(350)
            up()
        }
        composeRule.waitForIdle()
        assertThat(longPressedFolders).isEqualTo(1)

        composeRule.onNodeWithTag("folder_f_drag").performTouchInput {
            down(center)
            advanceEventTime(350)
            moveBy(Offset(150f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertThat(dragStarts).isEqualTo(2)
    }
}
