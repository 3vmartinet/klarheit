package dev.klarheit.launcher.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.ContentScale
import dev.klarheit.launcher.icons.IconLoader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp

/** 008 T034: the package shown in a folder preview slot (tests read it). */
internal val PreviewAppKey = SemanticsPropertyKey<String>("FolderPreviewApp")

/** Folder shown as one home-screen slot with a 2 × 2 (1–4 apps) or 3 × 3 mini-grid preview. */
@Composable
fun FolderIcon(
    folder: Folder,
    apps: Map<AppKey, InstalledApp>,
    iconEdge: Dp,
    cellWidth: Dp,
    fontSizePx: Float,
    editMode: Boolean,
    reducedMotion: Boolean,
    showLabel: Boolean = true,
    labelColor: Color = MaterialTheme.colorScheme.onBackground,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    /** 013 (research R8, contract F1): loads the preview tiles' icons; null draws placeholders only. */
    iconLoader: IconLoader? = null,
    /** 013 (contract F2): an app being dragged out of this folder, left out of the preview. */
    draggedOut: AppKey? = null,
) {
    val jiggle = if (editMode && !reducedMotion) rememberJiggle(true) else 0f
    var pressState by remember { mutableStateOf(IconPressState.Raised) }
    // 006 US3: folder tiles have no gloss, so pressing dims only the shadow and rim (IC4).
    val chrome = rememberIconChrome(pressState, reducedMotion)
    val iconEdgePx = with(LocalDensity.current) { iconEdge.toPx() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(cellWidth),
    ) {
        Box(
            modifier = Modifier
                .size(iconEdge)
                .graphicsLayer { rotationZ = jiggle }
                // 006 T025: before the clip, or the shadow is clipped away.
                .iconChrome(iconEdgePx, chrome)
                .clip(IosSquircle)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                .testTag("folder_${folder.id}")
                .semantics(mergeDescendants = true) {
                    contentDescription = folder.name
                    role = Role.Button
                    onClick(label = folder.name) {
                        onClick()
                        true
                    }
                }
                .slotGestures(
                    key = "folder_${folder.id}",
                    onTap = { onClick() },
                    onPress = { pressState = IconPressState.Pressed },
                    onPressEnd = { pressState = IconPressState.Raised },
                    onLongPress = onLongPress,
                    onHoldStart = onHoldStart,
                    onHoldEnd = onHoldEnd,
                    onDragStart = onDragStart,
                    onDrag = onDrag,
                    onDragEnd = onDragEnd,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (pressState == IconPressState.Pressed) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = IosGridMetrics.PRESSED_SCRIM_ALPHA)),
                )
            }
            // 008 FR-006 (data-model `Folder` preview grid): 2 × 2 for 1–4 apps, else 3 × 3,
            // filled row-major in the order the apps were added. The 2 × 2 tiles fill the same inset.
            // 013 (contract F2): while an app is dragged out, the preview is the remaining apps, compacted.
            val previewKeys = if (draggedOut != null && draggedOut in folder.apps) {
                folder.apps.filter { it != draggedOut }
            } else {
                folder.previewApps
            }
            val twoByTwo = (if (draggedOut != null && draggedOut in folder.apps) folder.size - 1 else folder.size) <= 4
            val side = if (twoByTwo) 2 else 3
            val gap = 2.dp
            val inset = iconEdge * 0.12f
            val tile = (iconEdge - inset * 2 - gap * (side - 1)) / side
            Column(
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier
                    .padding(inset)
                    .then(if (twoByTwo) Modifier.testTag("folder_preview_2x2") else Modifier),
            ) {
                repeat(side) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(side) { column ->
                            val index = row * side + column
                            val app = previewKeys.getOrNull(index)?.let { apps[it] }
                            FolderPreviewTile(app = app, tile = tile, iconLoader = iconLoader)
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(IosGridMetrics.LABEL_GAP_DP.dp))
            IconLabel(
                text = folder.name,
                fontSizePx = fontSizePx,
                width = cellWidth,
                color = labelColor,
            )
        }
    }
}

/**
 * 013 (research R8, data-model.md §6, contract F1/F3): one preview tile, the app's icon in the tile
 * squircle over its placeholder colour (transparent behind edited icons, the 011 rule); empty tiles
 * white α 0.08. No letter is drawn.
 */
@Composable
private fun FolderPreviewTile(app: InstalledApp?, tile: Dp, iconLoader: IconLoader?) {
    val tilePx = with(LocalDensity.current) { tile.roundToPx() }
    val style = app?.let { LocalIconStyle.current?.effectiveFor(it) }
    // 013 T047: tiles are positional, so when a drag-out compacts the preview the same tile gets another
    // app (or none). The state is keyed on the tile's inputs and starts from the cache (or null) at once,
    // so no tile ever draws the previous app's icon, not even for one frame (FR-010, FR-011, SC-005).
    val keys = arrayOf<Any?>(app?.key, app?.lastUpdateTime, tilePx, style?.cacheKeyPart, iconLoader)
    val state = remember(*keys) {
        mutableStateOf(if (app != null && style != null && iconLoader != null) iconLoader.cached(app, tilePx, style) else null)
    }
    LaunchedEffect(*keys) {
        if (app != null && style != null && iconLoader != null && state.value == null) {
            state.value = iconLoader.load(app, tilePx, style)
        }
    }
    val loaded = state.value
                            Box(
                                modifier = Modifier
                                    .size(tile)
                                    .testTag("folder_preview_slot")
                                    .then(
                                        if (app != null) {
                                            Modifier.semantics { this[PreviewAppKey] = app.key.packageName }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clip(SquircleShape(cornerRatio = 0.28f, cornerSmoothing = 0.65f))
                                    .background(
                                        when {
                                            app == null -> Color.White.copy(alpha = 0.08f)
                                            loaded?.edited == true -> Color.Transparent
                                            else -> placeholderColor(app.key.packageName)
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                loaded?.bitmap?.let { bitmap ->
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                }
                            }
}
