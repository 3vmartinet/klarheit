package dev.klarheit.launcher.ui.folder

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.DragState
import dev.klarheit.launcher.ui.home.LaunchOrigin
import dev.klarheit.launcher.ui.home.ReturnAnimation
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp

/**
 * Full-screen folder view: scrim, 3 × 3 pages, folder dots. Since 006 (research §R3)
 * the folder stays open across a launch, so the app can shrink back into its icon.
 */
@Composable
fun FolderOverlay(
    folder: Folder,
    apps: Map<AppKey, InstalledApp>,
    iconLoader: IconLoader,
    reducedMotion: Boolean,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** 005 B6: a stronger scrim keeps the folder readable over wallpapers. */
    imageBackground: Boolean = false,
    /** 006 US1: the active drag, if any; a drag from this folder hides the panel once it leaves. */
    drag: DragState? = null,
    onLongPressApp: (InstalledApp) -> Unit = {},
    onDragStart: (ItemRef, SlotLocation, Offset) -> Unit = { _, _, _ -> },
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    /** 006 F2: the pointer left the panel inflated by [EXIT_MARGIN]. */
    onFolderDragExit: () -> Unit = {},
    /**
     * The newest drag, read at event time. Composition state can lag behind several
     * pointer events, so the host passes its live source (the ViewModel's state).
     */
    currentDrag: () -> DragState? = { drag },
    /** 006 T020: taps with their launch origin and icon colour; defaults to [onTapApp]. */
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, _, _ -> onTapApp(app, bounds, uptime) },
    /** 006 T019: the folder page to show first, and where page changes are reported. */
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    /** 008 T026: a return into this open folder bounces the app's icon here. */
    returnAnimation: ReturnAnimation = ReturnAnimation.None,
    onReturnAnimationFinished: () -> Unit = {},
) {
    val folderDrag = drag?.takeIf {
        (it.source as? SlotLocation.InsideFolder)?.folderId == folder.id
    }
    // 006 F2/F5: hidden (α 0, no hit-testing) while a drag from it is outside the panel.
    val hidden = folderDrag?.leftFolder == true
    val latestCurrentDrag by rememberUpdatedState(currentDrag)
    val exitMarginPx = with(LocalDensity.current) { EXIT_MARGIN.toPx() }
    var panelBounds by remember { mutableStateOf(Rect.Zero) }
    val trackedDrag: (Offset) -> Unit = { delta ->
        val current = latestCurrentDrag()?.takeIf { it.source is SlotLocation.InsideFolder }
        if (current != null && !current.leftFolder) {
            val pointer = current.pointer + delta
            if (!panelBounds.inflate(exitMarginPx).contains(pointer)) onFolderDragExit()
        }
        onDrag(delta)
    }
    val overlayAlpha by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else 150),
        label = "folder_drag_alpha",
    )
    BackHandler(enabled = !hidden && folderDrag == null, onBack = onClose)
    val scale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(if (reducedMotion) 0 else 220),
        label = "folder_scale",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(Color.Black.copy(alpha = if (imageBackground) 0.60f else 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !hidden,
                onClick = onClose,
            )
            .testTag(if (hidden) "folder_overlay_hidden" else "folder_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onGloballyPositioned { panelBounds = it.boundsInRoot() }
                .clip(RoundedCornerShape(36.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.97f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !hidden,
                    onClick = {},
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                // 010 T003: pages, dots and the empty message live in the shared FolderPager.
                FolderPager(
                    pages = folder.pages,
                    apps = apps,
                    iconLoader = iconLoader,
                    reducedMotion = reducedMotion,
                    // 006 research §R3: no onClose() after a launch; the folder stays open.
                    onTapApp = onTapApp,
                    onTapAppFrom = onTapAppFrom,
                    launchOrigin = { page, cell -> LaunchOrigin.InFolder(folder.id, page, cell) },
                    folderId = folder.id,
                    initialPage = initialPage,
                    onPageChanged = onPageChanged,
                    userScrollEnabled = folderDrag == null,
                    draggingCell = { page ->
                        (folderDrag?.source as? SlotLocation.InsideFolder)
                            ?.takeIf { it.folderPage == page }
                            ?.cell
                    },
                    onLongPressApp = onLongPressApp,
                    onDragStart = onDragStart,
                    onDrag = trackedDrag,
                    onDragEnd = onDragEnd,
                    returnAnimation = returnAnimation,
                    onReturnAnimationFinished = onReturnAnimationFinished,
                )
            }
        }
    }
}

/** 006 F2: how far past the panel edge a folder drag must go to leave the folder. */
private val EXIT_MARGIN: Dp = 24.dp

/** 008 T021: the Safe's display-only folder, 9 apps a page; it is never in `layout.folders`. */
fun safeFolder(safe: List<AppKey>): Folder = Folder(
    id = SAFE_FOLDER_ID,
    name = "Safe",
    pages = safe.chunked(9)
        .map { chunk -> chunk.mapIndexed { index, app -> index to app }.toMap() }
        .ifEmpty { listOf(emptyMap()) },
)

/** 008: the id of [safeFolder]; never a real folder id (those are UUIDs). */
const val SAFE_FOLDER_ID = "__safe__"
