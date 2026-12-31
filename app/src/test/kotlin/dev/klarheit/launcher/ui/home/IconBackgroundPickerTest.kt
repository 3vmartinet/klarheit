package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 011 T024: contract IB3/IB4 for the Icon Backgrounds sheet. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class IconBackgroundPickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val current = mutableStateOf(IconBackground.ORIGINAL)
    private val open = mutableStateOf(true)
    private val chosen = mutableListOf<IconBackground>()

    private fun show() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                if (open.value) {
                    IconBackgroundPicker(
                        current = current.value,
                        onChoose = {
                            chosen += it
                            current.value = it
                        },
                        onDismiss = { open.value = false },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun tag(option: IconBackground) = "icon_background_${option.name}"

    @Test
    fun threeChoicesInOrderWithDescriptionsAndRadioSemantics() {
        show()
        composeRule.onNodeWithText("Icon Backgrounds").assertExists()
        val lefts = IconBackground.entries.map {
            composeRule.onAllNodesWithTag(tag(it)).fetchSemanticsNodes().single().boundsInRoot.left
        }
        assertThat(lefts).isInStrictOrder()
        val descriptions = mapOf(
            IconBackground.ORIGINAL to "Original icon backgrounds",
            IconBackground.TRANSPARENT to "Transparent icon backgrounds",
            IconBackground.DARK to "Dark icon backgrounds",
        )
        for ((option, description) in descriptions) {
            composeRule.onNodeWithTag(tag(option))
                .assertContentDescriptionEquals(description)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        }
        composeRule.onNodeWithTag(tag(IconBackground.ORIGINAL)).assertIsSelected()
        composeRule.onNodeWithTag(tag(IconBackground.DARK)).assertIsNotSelected()
        composeRule.onNode(hasText("✓ Original")).assertExists()
    }

    @Test
    fun tappingAppliesAtOnceMovesTheCheckAndKeepsTheSheetOpen() {
        show()
        composeRule.onNodeWithTag(tag(IconBackground.TRANSPARENT)).performClick()
        composeRule.waitForIdle()
        assertThat(chosen).containsExactly(IconBackground.TRANSPARENT)
        composeRule.onNodeWithTag("icon_background_picker").assertExists()
        composeRule.onNodeWithTag(tag(IconBackground.TRANSPARENT)).assertIsSelected()
        composeRule.onNodeWithTag(tag(IconBackground.ORIGINAL)).assertIsNotSelected()
        composeRule.onNode(hasText("✓ Transparent")).assertExists()
        composeRule.onNode(hasText("✓ Original")).assertDoesNotExist()
        composeRule.onNodeWithTag(tag(IconBackground.DARK)).performClick()
        composeRule.waitForIdle()
        assertThat(chosen).containsExactly(IconBackground.TRANSPARENT, IconBackground.DARK).inOrder()
    }

    @Test
    fun backClosesTheSheet() {
        show()
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertThat(open.value).isFalse()
        composeRule.onNodeWithTag("icon_background_picker").assertDoesNotExist()
        assertThat(chosen).isEmpty()
    }
}
