package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.AppIcon
import dev.klarheit.launcher.ui.components.FolderIcon
import dev.klarheit.launcher.ui.components.HomeGeometry
import kotlin.math.roundToInt

/** Floating copy of the dragged icon with an iOS-style lift. */
@Composable
fun DragGhost(
    item: ItemRef,
    apps: Map<AppKey, InstalledApp>,
    folders: Map<String, Folder>,
    metrics: HomeGeometry,
    iconLoader: IconLoader,
    pointer: Offset,
    origin: Offset,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val iconEdge = with(density) { metrics.iconEdge.toDp() }
    val iconPx = metrics.iconEdge.roundToInt()
    val lift = if (reducedMotion) 1f else 1.12f
    // 013 T048: the pointer is physical (not mirrored), so the ghost is placed from the physical top-left
    // with an absolute offset; a start-aligned, direction-aware offset would mirror it twice in RTL.
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
    Box(
        modifier = modifier
            .absoluteOffset {
                IntOffset(
                    x = (pointer.x - origin.x - metrics.iconEdge / 2f).roundToInt(),
                    y = (pointer.y - origin.y - metrics.iconEdge / 2f).roundToInt(),
                )
            }
            .graphicsLayer {
                scaleX = lift
                scaleY = lift
                // 006 T026: no elevation; AppIcon and FolderIcon draw the raised chrome.
            }
            .testTag("drag_ghost"),
    ) {
        when (item) {
            is ItemRef.App -> {
                val app = apps[item.key]
                if (app != null) {
                    AppIcon(
                        app = app,
                        iconEdge = iconEdge,
                        iconSizePx = iconPx,
                        cellWidth = iconEdge,
                        fontSizePx = metrics.labelFontSize,
                        iconLoader = iconLoader,
                        showLabel = false,
                        reducedMotion = true,
                        onClick = { _, _ -> },
                        onLongPress = {},
                        onHoldStart = {},
                        onHoldEnd = {},
                        onDragStart = {},
                        onDrag = {},
                        onDragEnd = {},
                    )
                }
            }

            is ItemRef.Folder -> {
                val folder = folders[item.folderId]
                if (folder != null) {
                    FolderIcon(
                        folder = folder,
                        iconLoader = iconLoader,
                        apps = apps,
                        iconEdge = iconEdge,
                        cellWidth = iconEdge,
                        fontSizePx = metrics.labelFontSize,
                        editMode = false,
                        reducedMotion = true,
                        showLabel = false,
                        onClick = {},
                        onLongPress = {},
                        onHoldStart = {},
                        onHoldEnd = {},
                        onDragStart = {},
                        onDrag = {},
                        onDragEnd = {},
                    )
                }
            }
        }
    }
    }
}
