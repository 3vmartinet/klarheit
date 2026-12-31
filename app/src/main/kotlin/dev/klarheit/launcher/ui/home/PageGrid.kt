package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.AppIcon
import dev.klarheit.launcher.ui.components.FolderIcon
import dev.klarheit.launcher.ui.components.HomeGeometry
import dev.klarheit.launcher.ui.components.MissingAppIcon
import dev.klarheit.launcher.ui.components.SquircleShape
import dev.klarheit.launcher.ui.theme.HomeLabel
import dev.klarheit.launcher.layout.HomePage
import kotlin.math.roundToInt

/** The fixed 5 × 4 page (006 G1): 20 cells placed row-major, top-left anchored; 013: 4 × C in landscape. */
@Composable
fun PageGrid(
    page: HomePage,
    apps: Map<AppKey, InstalledApp>,
    folders: Map<String, Folder>,
    metrics: HomeGeometry,
    iconLoader: IconLoader,
    editMode: Boolean,
    reducedMotion: Boolean,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    onTapFolder: (String) -> Unit,
    onLongPressItem: (ItemRef, SlotLocation) -> Unit,
    onLongPressFolder: (Folder) -> Unit,
    onLongPressEmpty: (rootPosition: Offset) -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onDragStart: (ItemRef, SlotLocation, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    /** 006 T020: taps with their launch origin and icon colour; defaults to [onTapApp]. */
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, _, _ -> onTapApp(app, bounds, uptime) },
    /** 008 T006: a tap on empty space (empty cell or the band), with its root position and uptime. */
    onTapEmpty: (rootPosition: Offset, uptimeMillis: Long) -> Unit = { _, _ -> },
    /** 008 T026: the return bounce; only the icon at its origin plays it. */
    returnAnimation: ReturnAnimation = ReturnAnimation.None,
    onReturnAnimationFinished: () -> Unit = {},
    /**
     * 013 (data-model.md §3, contract M6): the portrait cell shown at each of the geometry's cells;
     * null for unmapped landscape cells, which get no `cell_` tag and are never drag sources.
     */
    portraitCellOf: (Int) -> Int? = { it },
    /** 013 (research R7, contract D5): the running drag; its source item is drawn invisible. */
    drag: DragState? = null,
) {
    val tapEmpty by rememberUpdatedState(onTapEmpty)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val iconEdge = with(density) { metrics.iconEdge.toDp() }
    val cellWidth = with(density) { metrics.columnPitch.toDp() }
    val labelWidth = with(density) { metrics.labelWidth.toDp() }
    val cellHeight = with(density) { metrics.rowPitch.toDp() }
    val fontSize = metrics.labelFontSize
    val iconPx = metrics.iconEdge.roundToInt()

    // 013 T054: the bands are physical (already mirrored for RTL): place them from the physical top-left.
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        // The empty band between the last grid row and the dock also enters edit
        // mode (contract §2 "long-press empty area"), even when every cell is full.
        // 013: the bands come from the geometry (landscape: between the dock column and the grid).
        metrics.emptyBands(rtl).forEach { band ->
            var bandOrigin by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .absoluteOffset(x = with(density) { band.left.toDp() }, y = with(density) { band.top.toDp() })
                    .width(with(density) { band.width.toDp() })
                    .height(with(density) { band.height.toDp() })
                    .onGloballyPositioned { bandOrigin = it.positionInRoot() }
                    .pointerInput(editMode) {
                        if (!editMode) {
                            detectTapGestures(
                                onTap = { tapEmpty(bandOrigin + it, android.os.SystemClock.uptimeMillis()) },
                                onLongPress = { onLongPressEmpty(bandOrigin + it) },
                            )
                        }
                    },
            )
        }
        Layout(
            content = {
                repeat(metrics.cellCount) { shown ->
                val mapped = portraitCellOf(shown)
                if (mapped == null) {
                    var emptyOrigin by remember { mutableStateOf(Offset.Zero) }
                    Box(
                        Modifier
                            .width(cellWidth)
                            .height(cellHeight)
                            .onGloballyPositioned { emptyOrigin = it.positionInRoot() }
                            .pointerInput(editMode) {
                                if (!editMode) {
                                    detectTapGestures(
                                        onTap = { tapEmpty(emptyOrigin + it, android.os.SystemClock.uptimeMillis()) },
                                        onLongPress = { onLongPressEmpty(emptyOrigin + it) },
                                    )
                                }
                            },
                    )
                    return@repeat
                }
                val cell: Int = mapped
                val slot = page.cells[cell]
                var cellOrigin by remember { mutableStateOf(Offset.Zero) }
                Box(
                    modifier = Modifier
                        .width(cellWidth)
                        .height(cellHeight)
                        .testTag("cell_${page.index}_$cell")
                        .onGloballyPositioned { cellOrigin = it.positionInRoot() }
                        .pointerInput(page.index, cell, editMode, slot) {
                            if (slot == null && !editMode) {
                                detectTapGestures(
                                    onTap = { tapEmpty(cellOrigin + it, android.os.SystemClock.uptimeMillis()) },
                                    onLongPress = { onLongPressEmpty(cellOrigin + it) },
                                )
                            }
                        },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    DragSourceContainer(hidden = drag?.source == SlotLocation.Page(page.index, cell)) {
                    when (slot) {
                        is ItemRef.App -> {
                            val app = apps[slot.key]
                            if (app != null) {
                                AppIcon(
                                    app = app,
                                    iconEdge = iconEdge,
                                    iconSizePx = iconPx,
                                    cellWidth = labelWidth,
                                    fontSizePx = fontSize,
                                    iconLoader = iconLoader,
                                    labelColor = HomeLabel,
                                    editMode = editMode,
                                    reducedMotion = reducedMotion,
                                    onClick = { bounds, uptime -> onTapApp(app, bounds, uptime) },
                                    onClickWithColor = { bounds, uptime, color ->
                                        onTapAppFrom(app, bounds, uptime, LaunchOrigin.Page(page.index, cell), color)
                                    },
                                    bounce = returnAnimation.bounces(LaunchOrigin.Page(page.index, cell), app.key),
                                    onBounceFinished = onReturnAnimationFinished,
                                    onLongPress = {
                                        onLongPressItem(slot, SlotLocation.Page(page.index, cell))
                                    },
                                    onHoldStart = onHoldStart,
                                    onHoldEnd = onHoldEnd,
                                    onDragStart = {
                                        onDragStart(slot, SlotLocation.Page(page.index, cell), it)
                                    },
                                    onDrag = onDrag,
                                    onDragEnd = onDragEnd,
                                )
                            } else {
                                MissingAppIcon(
                                    iconEdge = iconEdge,
                                    cellWidth = labelWidth,
                                    fontSizePx = fontSize,
                                    labelColor = HomeLabel,
                                )
                            }
                        }

                        is ItemRef.Folder -> {
                            val folder = folders[slot.folderId]
                            if (folder != null) {
                                FolderIcon(
                                    folder = folder,
                                    iconLoader = iconLoader,
                                    draggedOut = drag.draggedOutOf(folder.id),
                                    apps = apps,
                                    iconEdge = iconEdge,
                                    cellWidth = labelWidth,
                                    fontSizePx = fontSize,
                                    editMode = editMode,
                                    reducedMotion = reducedMotion,
                                    labelColor = HomeLabel,
                                    onClick = { onTapFolder(folder.id) },
                                    onLongPress = { onLongPressFolder(folder) },
                                    onHoldStart = onHoldStart,
                                    onHoldEnd = onHoldEnd,
                                    onDragStart = {
                                        onDragStart(slot, SlotLocation.Page(page.index, cell), it)
                                    },
                                    onDrag = onDrag,
                                    onDragEnd = onDragEnd,
                                )
                            }
                        }

                        null -> Unit
                    }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeables = measurables.map { measurable ->
            measurable.measure(
                androidx.compose.ui.unit.Constraints.fixed(
                    cellWidth.roundToPx(),
                    cellHeight.roundToPx(),
                ),
            )
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                placeable.place(
                    x = metrics.cellLeft(index, rtl).roundToInt(),
                    y = metrics.cellTop(index).roundToInt(),
                )
            }
        }
    }
    }
}

/** The four-slot dock; fixed while pages move, with single-line labels in the dock (005 N14). */
@Composable
fun DockRow(
    dock: Dock,
    apps: Map<AppKey, InstalledApp>,
    folders: Map<String, Folder>,
    metrics: HomeGeometry,
    iconLoader: IconLoader,
    editMode: Boolean,
    reducedMotion: Boolean,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    onTapFolder: (String) -> Unit,
    onLongPressItem: (ItemRef, SlotLocation) -> Unit,
    onLongPressFolder: (Folder) -> Unit,
    onLongPressEmpty: (rootPosition: Offset) -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onDragStart: (ItemRef, SlotLocation, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    /** 006 T020: taps with their launch origin and icon colour; defaults to [onTapApp]. */
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, _, _ -> onTapApp(app, bounds, uptime) },
    /** 008 T006: a tap on an empty dock slot counts as empty space. */
    onTapEmpty: (rootPosition: Offset, uptimeMillis: Long) -> Unit = { _, _ -> },
    /** 008 T026: the return bounce; only the icon at its origin plays it. */
    returnAnimation: ReturnAnimation = ReturnAnimation.None,
    onReturnAnimationFinished: () -> Unit = {},
    /** 013 (research R7, contract D5): the running drag; its source item is drawn invisible. */
    drag: DragState? = null,
) {
    val tapEmpty by rememberUpdatedState(onTapEmpty)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val iconEdge = with(density) { metrics.iconEdge.toDp() }
    val cellWidth = with(density) { metrics.dockSlotWidth.toDp() }
    val labelWidth = with(density) { metrics.labelWidth.toDp() }
    val slotHeight = with(density) { metrics.dockSlotHeight.toDp() }
    val iconPx = metrics.iconEdge.roundToInt()
    Layout(
        content = {
            repeat(dock.slots.size) { slotIndex ->
                Box(
                    modifier = Modifier
                        .width(cellWidth)
                        .height(slotHeight)
                        .testTag("dock_$slotIndex"),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    DragSourceContainer(hidden = drag?.source == SlotLocation.DockSlot(slotIndex)) {
                    when (val slot = dock.slots[slotIndex]) {
                        is ItemRef.App -> {
                            val app = apps[slot.key]
                            if (app != null) {
                                AppIcon(
                                    app = app,
                                    iconEdge = iconEdge,
                                    iconSizePx = iconPx,
                                    cellWidth = labelWidth,
                                    fontSizePx = metrics.labelFontSize,
                                    iconLoader = iconLoader,
                                    labelColor = HomeLabel,
                                    editMode = editMode,
                                    reducedMotion = reducedMotion,
                                    onClick = { bounds, uptime -> onTapApp(app, bounds, uptime) },
                                    onClickWithColor = { bounds, uptime, color ->
                                        onTapAppFrom(app, bounds, uptime, LaunchOrigin.Dock(slotIndex), color)
                                    },
                                    bounce = returnAnimation.bounces(LaunchOrigin.Dock(slotIndex), app.key),
                                    onBounceFinished = onReturnAnimationFinished,
                                    onLongPress = {
                                        onLongPressItem(slot, SlotLocation.DockSlot(slotIndex))
                                    },
                                    onHoldStart = onHoldStart,
                                    onHoldEnd = onHoldEnd,
                                    onDragStart = {
                                        onDragStart(slot, SlotLocation.DockSlot(slotIndex), it)
                                    },
                                    onDrag = onDrag,
                                    onDragEnd = onDragEnd,
                                )
                            }
                        }

                        is ItemRef.Folder -> {
                            val folder = folders[slot.folderId]
                            if (folder != null) {
                                FolderIcon(
                                    folder = folder,
                                    iconLoader = iconLoader,
                                    draggedOut = drag.draggedOutOf(folder.id),
                                    apps = apps,
                                    iconEdge = iconEdge,
                                    cellWidth = labelWidth,
                                    fontSizePx = metrics.labelFontSize,
                                    editMode = editMode,
                                    reducedMotion = reducedMotion,
                                    labelColor = HomeLabel,
                                    onClick = { onTapFolder(folder.id) },
                                    onLongPress = { onLongPressFolder(folder) },
                                    onHoldStart = onHoldStart,
                                    onHoldEnd = onHoldEnd,
                                    onDragStart = {
                                        onDragStart(slot, SlotLocation.DockSlot(slotIndex), it)
                                    },
                                    onDrag = onDrag,
                                    onDragEnd = onDragEnd,
                                )
                            }
                        }

                        null -> {
                            var slotOrigin by remember { mutableStateOf(Offset.Zero) }
                            Box(
                                Modifier
                                    .width(cellWidth)
                                    .height(slotHeight)
                                    .onGloballyPositioned { slotOrigin = it.positionInRoot() }
                                    .pointerInput(slotIndex, editMode) {
                                        if (!editMode) {
                                            detectTapGestures(
                                                onTap = {
                                                    tapEmpty(slotOrigin + it, android.os.SystemClock.uptimeMillis())
                                                },
                                                onLongPress = { onLongPressEmpty(slotOrigin + it) },
                                            )
                                        }
                                    },
                            )
                        }
                    }
                    }
                }
            }
        },
        modifier = if (metrics.vertical) {
            Modifier
                .width(with(density) { metrics.dockContainerWidth.toDp() })
                .height(with(density) { metrics.dockContainerHeight.toDp() })
        } else {
            Modifier.fillMaxWidth().height(slotHeight)
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { measurable ->
            measurable.measure(
                androidx.compose.ui.unit.Constraints.fixed(
                    cellWidth.roundToPx(),
                    slotHeight.roundToPx(),
                ),
            )
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                placeable.place(
                    x = metrics.dockSlotLeft(index, rtl).roundToInt(),
                    y = metrics.dockSlotTop(index).roundToInt(),
                )
            }
        }
    }
}

/**
 * 013 (research R7, contract D1–D5): the dragged item stays composed (its gesture keeps receiving the
 * pointer) but is invisible and exposes no semantics, so only the drag image shows it.
 */
@Composable
internal fun DragSourceContainer(hidden: Boolean, content: @Composable () -> Unit) {
    Box(
        modifier = if (hidden) {
            Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}
        } else {
            Modifier
        },
        contentAlignment = Alignment.TopCenter,
    ) { content() }
}

/** 013 (contract F2): the app being dragged out of folder [folderId], if any. */
internal fun DragState?.draggedOutOf(folderId: String): AppKey? {
    val source = this?.source as? SlotLocation.InsideFolder ?: return null
    if (source.folderId != folderId) return null
    return (item as? ItemRef.App)?.key
}
