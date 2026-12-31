package dev.klarheit.launcher.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 008 T033: contract F1–F3 — the folder tile shows 2 × 2 for 1–4 apps, 3 × 3 otherwise. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class FolderIconPreviewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun key(i: Int) = AppKey("com.example.p$i", "com.example.p$i.Main", 0)

    private fun show(count: Int) {
        val keys = (0 until count).map(::key)
        val folder = Folder("f", "F", keys.chunked(9).map { c -> c.withIndex().associate { it.index to it.value } })
        val apps = keys.associateWith { InstalledApp(it, "P${it.packageName.takeLast(2)}") }
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                FolderIcon(
                    folder = folder, apps = apps, iconEdge = 60.dp, cellWidth = 90.dp, fontSizePx = 30f,
                    editMode = false, reducedMotion = true,
                    onClick = {}, onLongPress = {}, onHoldStart = {}, onHoldEnd = {},
                    onDragStart = {}, onDrag = {}, onDragEnd = {},
                )
            }
        }
    }

    private fun count(tag: String) = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    /** The preview slots that show an app, in slot order. */
    private fun filled(): List<String> = composeRule.onAllNodesWithTag("folder_preview_slot", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .mapNotNull { node -> node.config.getOrElseNullable(PreviewAppKey) { null } }

    @Test
    fun `1 to 4 apps show a 2 x 2 preview with 4 slots (F1)`() {
        show(3)
        assertThat(count("folder_preview_2x2")).isEqualTo(1)
        assertThat(count("folder_preview_slot")).isEqualTo(4)
        assertThat(filled()).containsExactly("com.example.p0", "com.example.p1", "com.example.p2").inOrder()
    }

    @Test
    fun `4 apps still show 2 x 2 (F1)`() {
        show(4)
        assertThat(count("folder_preview_2x2")).isEqualTo(1)
        assertThat(count("folder_preview_slot")).isEqualTo(4)
    }

    @Test
    fun `5 to 9 apps show a 3 x 3 preview (F2)`() {
        show(5)
        assertThat(count("folder_preview_2x2")).isEqualTo(0)
        assertThat(count("folder_preview_slot")).isEqualTo(9)
    }

    @Test
    fun `12 apps show the 9 added first (F3)`() {
        show(12)
        assertThat(count("folder_preview_slot")).isEqualTo(9)
        assertThat(filled()).isEqualTo((0 until 9).map { "com.example.p$it" })
    }
}
