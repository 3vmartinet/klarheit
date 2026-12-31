package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.ui.folder.FolderContextMenu
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.folder.RenameFolderDialog
import dev.klarheit.launcher.ui.safe.SafeOverlay
import dev.klarheit.launcher.ui.components.ChromeTuning
import dev.klarheit.launcher.ui.components.LocalIconStyle
import dev.klarheit.launcher.ui.components.rememberIconStyle
import androidx.compose.runtime.CompositionLocalProvider
import kotlin.math.roundToInt

/** Production wrapper: menus, folder overlay, event snackbars and the surface. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    viewModel: HomeViewModel,
    iconLoader: IconLoader,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var menuApp by remember { mutableStateOf<InstalledApp?>(null) }
    /** 006 T012: the folder holding [menuApp], when the menu was opened inside a folder. */
    var menuFolderId by remember { mutableStateOf<String?>(null) }
    /** 008 S10: [menuApp] was long-pressed inside the Safe (never sets [menuFolderId]). */
    var menuInSafe by remember { mutableStateOf(false) }
    /** 006 T008: the surface's drop resolver, shared with folder-source drags. */
    var dropResolver by remember { mutableStateOf<HomeDropResolver?>(null) }
    // Pointer deltas accumulate on the ViewModel's live drag: composition state can lag
    // several move events behind, which would lose deltas (006 T013).
    val liveDrag: () -> DragState? = { viewModel.state.value.drag }
    var menuFolder by remember { mutableStateOf<Folder?>(null) }
    var renameFolder by remember { mutableStateOf<Folder?>(null) }
    var movingApp by remember { mutableStateOf<InstalledApp?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    // Read during composition; the tap lambda wraps the tile bounds with it (005 T4).
    val rootView = LocalView.current
    val launchApp: (InstalledApp, android.graphics.Rect, Long) -> Unit = { app, bounds, uptime ->
        viewModel.onAppTap(app, LaunchSource(rootView, bounds), uptime)
    }
    // 006 T020: production taps carry their origin and icon colour, creating the launch record.
    val launchAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, origin, color ->
            viewModel.onAppTap(app, LaunchSource(rootView, bounds), uptime, origin, color)
        }

    val actions = HomeActions(
        onTapApp = launchApp,
        onTapAppFrom = launchAppFrom,
        onTapFolder = viewModel::onOpenFolder,
        onLongPressItem = { item ->
            when (item) {
                is ItemRef.App -> {
                    menuApp = state.apps[item.key]
                    menuFolderId = null
                    menuInSafe = false
                }
                is ItemRef.Folder -> menuFolder = state.layout.folders[item.folderId]
            }
        },
        onLongPressFolder = { folder -> menuFolder = folder },
        onAppInfo = { app ->
            menuApp = null
            viewModel.onAppInfo(app)
        },
        onUninstall = { app ->
            menuApp = null
            viewModel.onUninstall(app)
        },
        onDragStart = viewModel::onDragStart,
        onDragMove = { pointer, page, cell, dockSlot ->
            viewModel.onDragUpdate(
                pointer = pointer,
                hoveredPage = page,
                hoveredCell = cell,
                hoveredDockSlot = dockSlot,
                isOverDock = dockSlot != null,
            )
        },
        onDragEnd = { target: SlotLocation? -> viewModel.onDragEnd(target) },
        onDragCancel = viewModel::onDragCancel,
        onPageChanged = viewModel::onPageChanged,
        onEditModeChanged = viewModel::onEditModeChanged,
        onBackgroundChosen = viewModel::onBackgroundChosen,
        onIconBackgroundChosen = viewModel::onIconBackgroundChosen,
        onReset = viewModel::onReset,
        onUndoReset = viewModel::onUndoReset,
        onResetFrameLogged = viewModel::onResetFrameLogged,
        onPutToSafe = viewModel::onPutToSafe,
        onRemoveFromSafe = viewModel::onRemoveFromSafe,
        onSafeRequested = viewModel::onSafeRequested,
        onCloseSafe = viewModel::onCloseSafe,
        onSafePutFrameLogged = viewModel::onSafePutFrameLogged,
        onReturnAnimationFinished = viewModel::onReturnAnimationFinished,
    )

    // 011 research R5: every icon below renders with the saved icon background (null until read).
    val iconStyle = rememberIconStyle(state.iconBackground)
    CompositionLocalProvider(LocalIconStyle provides iconStyle) {
        // 010 T002: the window is measured once and the wallpaper decoded once, then shared by the
        // home background and the Safe glass.
        // 013 T053: the root position of this box, where the folder-source drag image is drawn.
        var screenOrigin by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { screenOrigin = it.positionInRoot() }) {
            val density = LocalDensity.current
            val windowW = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
            val windowH = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
            val effectiveBackground = ChromeTuning.backgroundOverride ?: state.background
            val wallpaper = rememberWallpaper(effectiveBackground, windowW, windowH)
            HomeSurface(
                state = state,
                iconLoader = iconLoader,
                actions = actions,
                reducedMotion = reducedMotion,
                onDropResolverChanged = { dropResolver = it },
                hoistedWallpaper = wallpaper,
            )

            // 006 T011: the overlay stays composed during a drag out of it, even once it hides,
            // so the dragged icon's gesture survives.
            val folderSource = state.drag?.source as? SlotLocation.InsideFolder
            val openFolder = (state.openFolderId ?: folderSource?.folderId)?.let { state.layout.folders[it] }
            if (openFolder != null) {
                FolderOverlay(
                    folder = openFolder,
                    apps = state.apps,
                    iconLoader = iconLoader,
                    reducedMotion = reducedMotion,
                    onTapApp = launchApp,
                    onTapAppFrom = launchAppFrom,
                    initialPage = state.openFolderPage,
                    onPageChanged = viewModel::onFolderPageChanged,
                    onClose = viewModel::onCloseFolder,
                    imageBackground = state.background.isImage,
                    drag = state.drag,
                    onLongPressApp = { app ->
                        menuApp = app
                        menuFolderId = openFolder.id
                        menuInSafe = false
                    },
                    onDragStart = { item, location, pointer ->
                        viewModel.onDragStart(item, location, pointer)
                        viewModel.onDragUpdate(pointer = pointer, hoveredPage = state.currentPage)
                    },
                    onDrag = { delta ->
                        val drag = liveDrag()
                        if (drag != null) {
                            val pointer = drag.pointer + delta
                            val hover = dropResolver?.hover(pointer)
                            viewModel.onDragUpdate(
                                pointer = pointer,
                                // 013 (research R6): the resolver maps the surface's visible landscape page.
                                hoveredPage = hover?.page ?: viewModel.state.value.currentPage,
                                hoveredCell = hover?.cell,
                                hoveredDockSlot = hover?.dockSlot,
                                isOverDock = hover?.dockSlot != null,
                            )
                        }
                    },
                    onDragEnd = {
                        viewModel.onDragEnd(dropResolver?.dropTarget(liveDrag(), viewModel.state.value.currentPage))
                    },
                    onFolderDragExit = viewModel::onFolderDragExit,
                    currentDrag = liveDrag,
                    returnAnimation = state.returnAnimation,
                    onReturnAnimationFinished = viewModel::onReturnAnimationFinished,
                )
            }

            // 010 T011: the Safe is pre-opened from the triple tap (Locked) and revealed in place
            // after the unlock. It only ever receives Safe keys once revealed (contract S14).
            if (state.safeOpen) {
                SafeOverlay(
                    revealed = state.safeRevealed,
                    safeKeys = state.safeOverlayKeys(),
                    apps = state.apps,
                    iconLoader = iconLoader,
                    reducedMotion = reducedMotion,
                    background = effectiveBackground,
                    hoistedWallpaper = wallpaper,
                    onTapApp = launchApp,
                    onTapAppFrom = launchAppFrom,
                    onLongPressApp = { app ->
                        menuApp = app
                        menuFolderId = null
                        menuInSafe = true
                    },
                    onClose = viewModel::onCloseSafe,
                )
            }

            // 006 T011: the ghost of a folder-source drag floats above the folder overlay.
            val resolver = dropResolver
            val drag = state.drag
            if (drag != null && folderSource != null && resolver != null) {
                DragGhost(
                    item = drag.item,
                    apps = state.apps,
                    folders = state.layout.folders,
                    metrics = resolver.metrics,
                    iconLoader = iconLoader,
                    pointer = drag.pointer,
                    // The pointer is in root coordinates; this box (not the padded pager) is the parent.
                    origin = screenOrigin,
                    reducedMotion = reducedMotion,
                )
            }
            // 006 T011: Back during a folder drag cancels it (the overlay's own handler is off).
            BackHandler(enabled = folderSource != null) { viewModel.onDragCancel() }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .testTag("snackbar"),
            )
        }

        // 010 T020 (FR-010): a Safe app's menu never outlives the revealed Safe (closed by ON_STOP,
        // a launch, Reset or a later lock). Hidden at once, then cleared.
        val safeMenuStale = menuInSafe && !state.safeRevealed
        LaunchedEffect(safeMenuStale) {
            if (safeMenuStale) {
                menuApp = null
                menuInSafe = false
            }
        }
        menuApp?.takeUnless { safeMenuStale }?.let { app ->
            IconContextMenu(
                app = app,
                onDismiss = {
                    menuApp = null
                    menuInSafe = false
                },
                onAppInfo = {
                    menuApp = null
                    viewModel.onAppInfo(app)
                },
                onMove = {
                    menuApp = null
                    movingApp = app
                },
                onUninstall = {
                    menuApp = null
                    menuInSafe = false
                    viewModel.onUninstall(app)
                },
                onPutToSafe = {
                    menuApp = null
                    menuFolderId = null
                    viewModel.onPutToSafe(app)
                },
                folderName = menuFolderId?.let { state.layout.folders[it]?.name },
                inSafe = menuInSafe,
                onRemoveFromSafe = {
                    menuApp = null
                    menuInSafe = false
                    viewModel.onRemoveFromSafe(app)
                },
                onRemoveFromFolder = {
                    val folderId = menuFolderId
                    menuApp = null
                    menuFolderId = null
                    if (folderId != null) viewModel.onRemoveFromFolder(folderId, app.key)
                },
            )
        }

        menuFolder?.let { folder ->
            FolderContextMenu(
                folder = folder,
                onDismiss = { menuFolder = null },
                onOpen = {
                    menuFolder = null
                    viewModel.onOpenFolder(folder.id)
                },
                onRename = {
                    menuFolder = null
                    renameFolder = folder
                },
                onDelete = {
                    menuFolder = null
                    viewModel.onDissolveFolder(folder.id)
                },
            )
        }

        renameFolder?.let { folder ->
            RenameFolderDialog(
                folder = folder,
                onDismiss = { renameFolder = null },
                onConfirm = { name ->
                    renameFolder = null
                    viewModel.onRenameFolder(folder.id, name)
                },
            )
        }

        movingApp?.let { app ->
            val source = viewModel.locationOf(app.key)
            MoveIconDialog(
                appLabel = app.label,
                pageCount = state.pageCount,
                initialPage = (source as? SlotLocation.Page)?.pageIndex ?: 0,
                onDismiss = { movingApp = null },
                onMove = { page, cell ->
                    movingApp = null
                    if (source != null) viewModel.onMove(source, SlotLocation.Page(page, cell))
                },
            )
        }
    } // 011 LocalIconStyle
}
