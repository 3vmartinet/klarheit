package dev.klarheit.launcher.ui.home

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 005 contract E1–E6 on the stateless HomeSurface (menu state is local to it). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class EmptyAreaMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val keys = LayoutFixtures.apps(6)

    private companion object {
        const val BAND = "band"
    }

    private fun state(
        editMode: Boolean = false,
        canReset: Boolean = true,
        canUndoReset: Boolean = false,
    ) = HomeUiState(
        layout = HomeLayout(
            pages = listOf(HomePage(0, (0 until 4).associateWith { ItemRef.App(keys[it]) })),
            dock = Dock(listOf(ItemRef.App(keys[4]), null, ItemRef.App(keys[5]), null)),
        ).validate(),
        apps = keys.mapIndexed { i, k -> InstalledApp(k, "App $i") }.associateBy { it.key },
        pageCount = 1,
        isDefaultLauncher = true,
        editMode = editMode,
        canReset = canReset,
        canUndoReset = canUndoReset,
    )

    private var editModeRequests = mutableListOf<Boolean>()
    private var chosen = mutableListOf<HomeBackground>()
    private var resets = 0
    private var undos = 0
    private var iconChoices = mutableListOf<dev.klarheit.launcher.model.IconBackground>()
    private var safeRequests = 0
    private val holder = androidx.compose.runtime.mutableStateOf(HomeUiState())

    private fun show(editMode: Boolean = false) = show(state(editMode))

    private fun show(initial: HomeUiState) {
        holder.value = initial
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = holder.value,
                    iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                    actions = HomeActions(
                        onEditModeChanged = { editModeRequests += it },
                        onBackgroundChosen = { chosen += it },
                        onReset = { resets++ },
                        onUndoReset = { undos++ },
                        onIconBackgroundChosen = { iconChoices += it },
                        onSafeRequested = { safeRequests++ },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun longPress(tag: String) {
        composeRule.onNodeWithTag(tag).performTouchInput {
            down(center)
            advanceEventTime(800)
            up()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun emptyCellBandAndDockSlotEachOpenTheMenu() {
        show()
        for (source in listOf("cell_0_9", "dock_1", BAND)) {
            if (source == BAND) {
                // The empty band between the last row (ends ~495 dp) and the dock (746 dp).
                composeRule.onRoot().performTouchInput {
                    down(androidx.compose.ui.geometry.Offset(centerX, height * 0.75f))
                    advanceEventTime(800)
                    up()
                }
                composeRule.waitForIdle()
            } else {
                longPress(source)
            }
            composeRule.onNodeWithTag("empty_area_menu").assertExists()
            Espresso.pressBack()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
        }
        assertThat(editModeRequests).isEmpty()
        assertThat(chosen).isEmpty()
    }

    @Test
    fun menuNoLongerOffersEditHomeScreen() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("empty_area_menu").assertExists()
        composeRule.onNodeWithTag("menu_background").assertExists()
        composeRule.onNodeWithTag("menu_edit_home").assertDoesNotExist()
        assertThat(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Edit Home Screen")).fetchSemanticsNodes(),
        ).isEmpty()
        assertThat(editModeRequests).isEmpty()
    }

    @Test
    fun backgroundOpensPickerAndThumbnailTapAppliesImmediately() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_background").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("background_picker").assertExists()
        composeRule.onNodeWithTag("background_IOS6")
            .assertContentDescriptionEquals("iOS 6 background")
            .performClick()
        composeRule.waitForIdle()
        assertThat(chosen).containsExactly(HomeBackground.IOS6)
        // The sheet stays open to compare (research R6).
        composeRule.onNodeWithTag("background_picker").assertExists()
        composeRule.onNodeWithTag("background_BLACK").assertContentDescriptionEquals("Black background")
        composeRule.onNodeWithTag("background_IOS4").assertContentDescriptionEquals("iOS 4 background")
    }

    @Test
    fun editModeLongPressDoesNotOpenTheMenu() {
        show(editMode = true)
        longPress("cell_0_9")
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- 007 T008

    @Test
    fun resetEntryIsShownAndAnnounced() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_reset").assertContentDescriptionEquals("Reset")
        composeRule.onNodeWithTag("menu_undo_reset").assertDoesNotExist()
    }

    @Test
    fun undoResetIsShownOnlyWhenAvailable() {
        show(state(canUndoReset = true))
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_undo_reset").assertContentDescriptionEquals("Undo Reset")
        composeRule.onNodeWithTag("menu_undo_reset").performClick()
        composeRule.waitForIdle()
        assertThat(undos).isEqualTo(1)
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
    }

    @Test
    fun resetIsHiddenWhenTheStoreIsReadOnly() {
        show(state(canReset = false))
        longPress("cell_0_9")
        composeRule.onNodeWithTag("empty_area_menu").assertExists()
        composeRule.onNodeWithTag("menu_reset").assertDoesNotExist()
    }

    @Test
    fun resetAsksForConfirmationAndConfirmCallsReset() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_dialog").assertExists()
        composeRule.onNodeWithText("Reset Home Screen?").assertExists()
        assertThat(resets).isEqualTo(0)
        composeRule.onNodeWithTag("reset_confirm").performClick()
        composeRule.waitForIdle()
        assertThat(resets).isEqualTo(1)
        composeRule.onNodeWithTag("reset_dialog").assertDoesNotExist()
    }

    @Test
    fun cancelAndDismissDoNotReset() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_dialog").assertDoesNotExist()

        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_reset").performClick()
        composeRule.waitForIdle()
        Espresso.pressBack()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_dialog").assertDoesNotExist()
        assertThat(resets).isEqualTo(0)
    }

    @Test
    fun menuDoesNotOpenWhenADragStartsAfterComposition() {
        show()
        holder.value = holder.value.copy(
            drag = DragState(
                item = ItemRef.App(keys[0]),
                source = dev.klarheit.launcher.layout.SlotLocation.Page(0, 0),
                pointer = androidx.compose.ui.geometry.Offset(1f, 1f),
            ),
        )
        composeRule.waitForIdle()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
    }

    @Test
    fun menuDoesNotOpenWhenAFolderOpensAfterComposition() {
        show()
        holder.value = holder.value.copy(openFolderId = "f1")
        composeRule.waitForIdle()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
    }

    // ------------------------------------------------------------------ 011 (T023, T034)

    private fun menuItemTops(): List<Pair<String, Float>> =
        listOf("menu_background", "menu_icon_backgrounds", "menu_reset", "menu_undo_reset").mapNotNull { tag ->
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()?.let { tag to it.boundsInRoot.top }
        }

    @Test
    fun iconBackgroundsFollowsBackgroundThenResetAndUndo() {
        show(state(canReset = true, canUndoReset = true))
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_icon_backgrounds").assertContentDescriptionEquals("Icon Backgrounds")
        val order = menuItemTops().sortedBy { it.second }.map { it.first }
        assertThat(order).containsExactly("menu_background", "menu_icon_backgrounds", "menu_reset", "menu_undo_reset").inOrder()
        composeRule.onNodeWithTag("menu_edit_home").assertDoesNotExist()
    }

    @Test
    fun iconBackgroundsClosesTheMenuAndOpensThePicker() {
        show()
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_icon_backgrounds").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_area_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("icon_background_picker").assertExists()
        composeRule.onNodeWithText("Icon Backgrounds").assertExists()
        composeRule.onNodeWithTag("icon_background_DARK").performClick()
        composeRule.waitForIdle()
        assertThat(iconChoices).containsExactly(dev.klarheit.launcher.model.IconBackground.DARK)
        composeRule.onNodeWithTag("icon_background_picker").assertExists()
        assertThat(chosen).isEmpty()
    }

    private fun tripleTapEmptyCell() {
        composeRule.onNodeWithTag("cell_0_9").performTouchInput {
            click(center); advanceEventTime(80); click(center); advanceEventTime(80); click(center)
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
    }

    @Test
    fun tapsBehindTheIconPickerNeverReachTheSafe() {
        show()
        // Control: with nothing open, a triple tap on empty space requests the Safe.
        tripleTapEmptyCell()
        assertThat(safeRequests).isEqualTo(1)
        longPress("cell_0_9")
        composeRule.onNodeWithTag("menu_icon_backgrounds").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("icon_background_picker").assertExists()
        tripleTapEmptyCell()
        assertThat(safeRequests).isEqualTo(1)
    }

    @Test
    fun saverRoundTripsFiveEntriesAndRestoresOlderLists() {
        val saver = EmptyAreaMenuState.Saver
        val scope = androidx.compose.runtime.saveable.SaverScope { true }
        fun roundTrip(state: EmptyAreaMenuState) = saver.restore(with(saver) { scope.save(state) }!!)
        val open = EmptyAreaMenuState(iconPickerOpen = true)
        assertThat(with(saver) { scope.save(open) }).hasSize(5)
        assertThat(roundTrip(open)).isEqualTo(open)
        val anchored = EmptyAreaMenuState(anchor = androidx.compose.ui.geometry.Offset(3f, 4f))
        assertThat(roundTrip(anchored)).isEqualTo(anchored)
        assertThat(saver.restore(listOf(Float.NaN, Float.NaN, 1f))).isEqualTo(EmptyAreaMenuState(pickerOpen = true))
        assertThat(saver.restore(listOf(Float.NaN, Float.NaN, 0f, 1f))).isEqualTo(EmptyAreaMenuState(confirmReset = true))
    }
}
