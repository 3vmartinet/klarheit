package dev.klarheit.launcher

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.ui.home.MoveIconDialog
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** T066: drag has a non-gesture alternative that picks page and position. */
@RunWith(AndroidJUnit4::class)
class AccessibleMoveTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun choosingAPageAndPositionEmitsTheDestination() {
        var moved: Pair<Int, Int>? = null
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                MoveIconDialog(
                    appLabel = "Mail",
                    pageCount = 3,
                    initialPage = 0,
                    onDismiss = {},
                    onMove = { page, cell -> moved = page to cell },
                )
            }
        }

        composeRule.onNodeWithText("Move Mail").assertIsDisplayed()
        composeRule.onNodeWithTag("move_page_1").performClick()
        composeRule.onNodeWithTag("move_to_1_5")
            .assertContentDescriptionContains("Page 2, row 2, column 2", substring = true)
            .performClick()

        assertThat(moved).isEqualTo(1 to 5)
    }

    @Test
    fun theDialogListsEveryGridPositionOnEveryPage() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                MoveIconDialog(
                    appLabel = "Maps",
                    pageCount = 2,
                    initialPage = 1,
                    onDismiss = {},
                    onMove = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("move_to_1_15").assertIsDisplayed()
        composeRule.onNodeWithTag("move_page_0").performClick()
        composeRule.onNodeWithTag("move_to_0_0").assertIsDisplayed()
    }
}
