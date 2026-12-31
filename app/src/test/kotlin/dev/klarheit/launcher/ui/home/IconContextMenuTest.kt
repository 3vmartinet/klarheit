package dev.klarheit.launcher.ui.home

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 008 contract rows M1, M2, M4 (with EmptyAreaMenuTest) and S10: the app menu. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class IconContextMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(
        canUninstall: Boolean = true,
        folderName: String? = null,
        inSafe: Boolean = false,
    ) {
        val app = InstalledApp(LayoutFixtures.app(1), "Notes", canUninstall = canUninstall)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                IconContextMenu(
                    app = app,
                    onDismiss = { calls += "dismiss" },
                    onAppInfo = { calls += "info" },
                    onMove = { calls += "move" },
                    onUninstall = { calls += "uninstall" },
                    onPutToSafe = { calls += "safe" },
                    folderName = folderName,
                    onRemoveFromFolder = { calls += "removeFolder" },
                    inSafe = inSafe,
                    onRemoveFromSafe = { calls += "removeSafe" },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun top(tag: String): Float = node(tag).fetchSemanticsNode().boundsInRoot.top

    private fun node(tag: String): SemanticsNodeInteraction = composeRule.onNodeWithTag(tag, useUnmergedTree = true)

    private fun absent(tag: String) =
        assertThat(composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()

    @Test
    fun `a grid app shows App info, Move icon, Uninstall, Put to Safe in order and no Edit Home Screen (M1)`() {
        show()
        val order = listOf("menu_app_info", "menu_move", "menu_uninstall", "menu_put_to_safe").map(::top)
        assertThat(order).isInOrder()
        absent("menu_remove_from_folder")
        absent("menu_remove_from_safe")
        assertThat(composeRule.onAllNodesWithTag("icon_menu").fetchSemanticsNodes()).isNotEmpty()
        assertThat(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Edit Home Screen")).fetchSemanticsNodes(),
        ).isEmpty()
    }

    @Test
    fun `an app in a folder adds Remove from Folder after App info (M2)`() {
        show(folderName = "Tools")
        val order = listOf("menu_app_info", "menu_remove_from_folder", "menu_move", "menu_uninstall", "menu_put_to_safe")
            .map(::top)
        assertThat(order).isInOrder()
    }

    @Test
    fun `Uninstall is absent when the app cannot be uninstalled`() {
        show(canUninstall = false)
        absent("menu_uninstall")
        node("menu_put_to_safe").fetchSemanticsNode()
    }

    @Test
    fun `an app in the Safe shows only Remove from Safe and Uninstall (S10)`() {
        show(inSafe = true)
        assertThat(listOf("menu_remove_from_safe", "menu_uninstall").map(::top)).isInOrder()
        absent("menu_app_info")
        absent("menu_move")
        absent("menu_put_to_safe")
        absent("menu_remove_from_folder")
    }

    @Test
    fun `each item calls its callback`() {
        show(folderName = "Tools")
        for (tag in listOf("menu_app_info", "menu_remove_from_folder", "menu_move", "menu_uninstall", "menu_put_to_safe")) {
            node(tag).performClick()
        }
        composeRule.onNodeWithText("Cancel").performClick()
        assertThat(calls).containsExactly("info", "removeFolder", "move", "uninstall", "safe", "dismiss").inOrder()
    }

    @Test
    fun `the Safe variant calls Remove from Safe`() {
        show(inSafe = true)
        node("menu_remove_from_safe").performClick()
        assertThat(calls).containsExactly("removeSafe")
    }
}
