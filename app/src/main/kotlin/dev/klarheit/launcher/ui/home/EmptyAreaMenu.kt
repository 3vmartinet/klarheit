package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * Transient state of the empty-area long-press menu (005 data-model.md §2),
 * held in HomeSurface with [Saver] so it survives configuration changes.
 * [anchor] is the press position relative to the home surface; null = closed.
 */
@Immutable
data class EmptyAreaMenuState(
    val anchor: Offset? = null,
    val pickerOpen: Boolean = false,
    /** 007 FR-004: the Reset confirmation dialog is showing. */
    val confirmReset: Boolean = false,
    /** 011 contract IB2/IB5: the Icon Backgrounds picker is showing. */
    val iconPickerOpen: Boolean = false,
) {
    val menuOpen: Boolean get() = anchor != null

    companion object {
        /** `Offset` cannot go in a Bundle, so the anchor is stored as two floats. */
        val Saver: Saver<EmptyAreaMenuState, List<Float>> = Saver(
            save = { state ->
                listOf(
                    state.anchor?.x ?: Float.NaN,
                    state.anchor?.y ?: Float.NaN,
                    if (state.pickerOpen) 1f else 0f,
                    if (state.confirmReset) 1f else 0f,
                    if (state.iconPickerOpen) 1f else 0f,
                )
            },
            restore = { saved ->
                val x = saved[0]
                val y = saved[1]
                EmptyAreaMenuState(
                    anchor = if (x.isNaN() || y.isNaN()) null else Offset(x, y),
                    pickerOpen = saved[2] == 1f,
                    // 007: older saved state has only three entries.
                    confirmReset = saved.getOrNull(3) == 1f,
                    // 011: older saved state has three or four entries.
                    iconPickerOpen = saved.getOrNull(4) == 1f,
                )
            },
        )
    }
}

/**
 * 011 contract IB1: "Icon Backgrounds" right after Background.
 * Contract E2/E4/E6: Background, anchored at the press point. "Edit Home Screen" (E1) was removed
 * 2026-12-19 at the owner's request: it only froze the home screen, and long-press-and-drag already
 * rearranges icons.
 * 007 contract M1/M2/M5: Reset (unless the store is read-only) and Undo Reset (when offered).
 */
@Composable
fun EmptyAreaMenu(
    state: EmptyAreaMenuState,
    onBackground: () -> Unit,
    onDismiss: () -> Unit,
    onIconBackgrounds: () -> Unit = {},
    canReset: Boolean = false,
    canUndoReset: Boolean = false,
    onReset: () -> Unit = {},
    onUndoReset: () -> Unit = {},
) {
    val anchor = state.anchor ?: return
    // 013 T054: the anchor is a physical pointer position: absolute placement, not mirrored in RTL.
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
    Box(Modifier.absoluteOffset { IntOffset(anchor.x.roundToInt(), anchor.y.roundToInt()) }.testTag("empty_area_menu_anchor")) {
        DropdownMenu(
            expanded = true,
            onDismissRequest = onDismiss,
            modifier = Modifier.testTag("empty_area_menu"),
        ) {
            DropdownMenuItem(
                text = { Text("Background") },
                onClick = onBackground,
                modifier = Modifier
                    .testTag("menu_background")
                    .semantics { contentDescription = "Background" },
            )
            DropdownMenuItem(
                text = { Text("Icon Backgrounds") },
                onClick = onIconBackgrounds,
                modifier = Modifier
                    .testTag("menu_icon_backgrounds")
                    .semantics { contentDescription = "Icon Backgrounds" },
            )
            if (canReset) {
                DropdownMenuItem(
                    text = { Text("Reset") },
                    onClick = onReset,
                    modifier = Modifier
                        .testTag("menu_reset")
                        .semantics { contentDescription = "Reset" },
                )
            }
            if (canUndoReset) {
                DropdownMenuItem(
                    text = { Text("Undo Reset") },
                    onClick = onUndoReset,
                    modifier = Modifier
                        .testTag("menu_undo_reset")
                        .semantics { contentDescription = "Undo Reset" },
                )
            }
        }
    }
    }
}

/** 007 FR-004 / contract M3–M4: confirm before Reset; Cancel or dismiss changes nothing. */
@Composable
fun ResetConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reset_dialog"),
        title = { Text("Reset Home Screen?") },
        text = {
            Text(
                "All folders are deleted, the dock returns to its default apps, and apps are " +
                    "sorted with Google and Android apps first.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("reset_confirm")) { Text("Reset") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("reset_cancel")) { Text("Cancel") }
        },
    )
}
