package dev.klarheit.launcher.ui.folder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.LaunchOrigin
import dev.klarheit.launcher.ui.home.ReturnAnimation
import dev.klarheit.launcher.ui.home.bounces
import androidx.compose.ui.unit.Dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.FOLDER_COLUMNS
import dev.klarheit.launcher.layout.FOLDER_ROWS
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.components.AppIcon

/** The 3 × 3 mini-grid used inside a folder page (T061). */
@Composable
fun FolderGrid(
    cells: Map<Int, AppKey>,
    apps: Map<AppKey, InstalledApp>,
    cellWidth: Dp,
    cellHeight: Dp,
    iconEdge: Dp,
    iconSizePx: Int,
    fontSizePx: Float,
    iconLoader: IconLoader,
    reducedMotion: Boolean,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    modifier: Modifier = Modifier,
    /** 006 US1: identifies the drag source (`SlotLocation.InsideFolder`). */
    folderId: String = "",
    folderPage: Int = 0,
    /** 006 F1: the cell being dragged out; drawn at α 0 but kept composed so its gesture lives. */
    draggingCell: Int? = null,
    onLongPressApp: (InstalledApp) -> Unit = {},
    onDragStart: (ItemRef, SlotLocation, Offset) -> Unit = { _, _, _ -> },
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    /** 006 T020: taps with their launch origin and icon colour; defaults to [onTapApp]. */
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, _, _ -> onTapApp(app, bounds, uptime) },
    /** 008 T021: where a tap launches from; the Safe passes `LaunchOrigin.InSafe`. */
    launchOrigin: (cell: Int) -> LaunchOrigin = { LaunchOrigin.InFolder(folderId, folderPage, it) },
    /** 008 T026 (contract R2): the app's icon in the still-open folder bounces on return. */
    returnAnimation: ReturnAnimation = ReturnAnimation.None,
    onReturnAnimationFinished: () -> Unit = {},
    /** 010 T003: test-only; hides labels and their shadows at 0. */
    textAlpha: Float = 1f,
) {
    Column(modifier) {
        repeat(FOLDER_ROWS) { row ->
            Row {
                repeat(FOLDER_COLUMNS) { column ->
                    val index = row * FOLDER_COLUMNS + column
                    val app = cells[index]?.let { apps[it] }
                    Box(
                        modifier = Modifier
                            .width(cellWidth)
                            .height(cellHeight)
                            .alpha(if (draggingCell == index) 0f else 1f)
                            // 013 (contract D5): the dragged tile exposes no semantics; only the ghost does.
                            .then(if (draggingCell == index) Modifier.clearAndSetSemantics {} else Modifier),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (app != null) {
                            AppIcon(
                                app = app,
                                iconEdge = iconEdge,
                                iconSizePx = iconSizePx,
                                cellWidth = cellWidth,
                                fontSizePx = fontSizePx,
                                iconLoader = iconLoader,
                                reducedMotion = reducedMotion,
                                onClick = { bounds, uptime -> onTapApp(app, bounds, uptime) },
                                onClickWithColor = { bounds, uptime, color ->
                                    onTapAppFrom(
                                        app,
                                        bounds,
                                        uptime,
                                        launchOrigin(index),
                                        color,
                                    )
                                },
                                bounce = returnAnimation.bounces(launchOrigin(index), app.key),
                                onBounceFinished = onReturnAnimationFinished,
                                onLongPress = { onLongPressApp(app) },
                                onHoldStart = {},
                                onHoldEnd = {},
                                // 006 F1: hold-and-move drags directly; edit mode is never entered.
                                onDragStart = { pointer ->
                                    onDragStart(
                                        ItemRef.App(app.key),
                                        SlotLocation.InsideFolder(folderId, folderPage, index),
                                        pointer,
                                    )
                                },
                                onDrag = onDrag,
                                onDragEnd = onDragEnd,
                                textAlpha = textAlpha,
                            )
                        }
                    }
                }
            }
        }
    }
}
