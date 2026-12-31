package dev.klarheit.launcher.ui.home

import dev.klarheit.launcher.model.IconBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalViewConfiguration
import dev.klarheit.launcher.dev.AppDiagnostics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.LandscapePage
import dev.klarheit.launcher.layout.LandscapePages
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.ui.components.ChromeTuning
import dev.klarheit.launcher.ui.components.HomeGeometry
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.LandscapeGridMetrics
import dev.klarheit.launcher.ui.components.LocalLabelProtection
import dev.klarheit.launcher.ui.theme.HomeLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Stateless home surface: flat grid, fixed dock, page dots, drop feedback and a
 * floating drag ghost. Insets combine `safeDrawing` with any display cutout.
 */
@Composable
fun HomeSurface(
    state: HomeUiState,
    iconLoader: IconLoader,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    /** 006 T008: the surface's drop resolver, for drags that start outside it (folders). */
    onDropResolverChanged: (HomeDropResolver) -> Unit = {},
    /**
     * 010 T002: the wallpaper decoded once by [HomeScreen]. Absent (null) means "decode it
     * here" for older callers; a supplied pair with a null image never starts a second decode.
     */
    hoistedWallpaper: HoistedWallpaper? = null,
    /**
     * 012 T008: the safe area the surface keeps its content in, and by which the dock divider
     * is widened to the physical window edges. Test hook: production callers never pass it.
     */
    safeInsets: WindowInsets = WindowInsets.safeDrawing.union(WindowInsets.displayCutout),
) {
    // 005 B1–B4: the background is fixed behind everything, including system bar areas.
    // 013 (research R3): the full window size, before safe-area padding, for the landscape metrics.
    // 013 T049: read from the outer box's constraints in the same pass (no first frame sized from the safe
    // height, contract L1/L5).
    BoxWithConstraints(modifier.fillMaxSize()) {
    val windowSize = IntSize(constraints.maxWidth, constraints.maxHeight)
    val effectiveBackground = ChromeTuning.backgroundOverride ?: state.background
    if (hoistedWallpaper != null) {
        HomeBackgroundLayer(effectiveBackground, hoistedWallpaper)
    } else {
        HomeBackgroundLayer(effectiveBackground)
    }
    var surfaceOrigin by remember { mutableStateOf(Offset.Zero) }
    var menu by rememberSaveable(stateSaver = EmptyAreaMenuState.Saver) {
        mutableStateOf(EmptyAreaMenuState())
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(safeInsets)
            .onGloballyPositioned { surfaceOrigin = it.positionInRoot() },
    ) {
        // 007 M6: gesture lambdas outlive recompositions (PageGrid keys them on editMode only),
        // so read the newest drag and open folder.
        val currentDrag by rememberUpdatedState(state.drag)
        val currentOpenFolder by rememberUpdatedState(state.openFolderId)
        // E1/E5: long-press on empty space opens the menu (never in edit mode, 007: nor during
        // a drag or with a folder open).
        val openEmptyAreaMenu: (Offset) -> Unit = { rootPosition ->
            if (!state.editMode && currentDrag == null && currentOpenFolder == null) {
                menu = EmptyAreaMenuState(anchor = rootPosition - surfaceOrigin)
            }
        }
        val density = LocalDensity.current
        val haptics = LocalHapticFeedback.current

        // 008 T007 (research R5): one classifier for taps on empty space.
        var scrollToFirstPage: (Long) -> Unit = { _ -> }
        val tapScope = rememberCoroutineScope()
        val doubleTapTimeout = LocalViewConfiguration.current.doubleTapTimeoutMillis
        // 008 FR-001 (research R5): a double tap on empty space goes back to the first page.
        // The pager state is declared below; this lambda only runs after composition.
        val onDoubleTapEmpty: (Long) -> Unit = { lastTapUptime -> scrollToFirstPage(lastTapUptime) }
        // 008 FR-013: a triple tap asks to open the Safe (the activity runs the unlock).
        val onTripleTapEmpty: (Long) -> Unit = { _ -> actions.onSafeRequested() }
        val doubleTapHook by rememberUpdatedState(onDoubleTapEmpty)
        val tripleTapHook by rememberUpdatedState(onTripleTapEmpty)
        val tapSequence = remember(doubleTapTimeout, density) {
            TapSequence(
                timeoutMs = doubleTapTimeout,
                slopPx = with(density) { 100.dp.toPx() },
                scope = tapScope,
            ) { result, lastTapUptime ->
                val dt = android.os.SystemClock.uptimeMillis() - lastTapUptime
                AppDiagnostics.log("taps: ${result.name} dt=$dt")
                when (result) {
                    TapResult.Double -> doubleTapHook(lastTapUptime)
                    TapResult.Triple -> tripleTapHook(lastTapUptime)
                }
            }
        }
        // FR-003: taps on empty space count only when nothing else is active.
        val tapsBlocked = state.editMode || state.drag != null || state.openFolderId != null ||
            state.safeOpen || state.safeUnlocking ||
            menu.menuOpen || menu.confirmReset || menu.pickerOpen || menu.iconPickerOpen
        val currentTapsBlocked by rememberUpdatedState(tapsBlocked)
        LaunchedEffect(tapsBlocked) {
            if (tapsBlocked) tapSequence.reset()
        }
        val onTapEmpty: (Offset, Long) -> Unit = { rootPosition, uptime ->
            if (!currentTapsBlocked) tapSequence.onTap(rootPosition.x, rootPosition.y, uptime)
        }
        val layoutDirection = LocalLayoutDirection.current
        val rtl = layoutDirection == LayoutDirection.Rtl
        // 013 (research R1/R3): landscape when the safe area is wider than tall; sizes come from the
        // full window measured on the outer box.
        val landscape = maxWidth > maxHeight
        val metrics: HomeGeometry = remember(maxWidth, maxHeight, density, windowSize) {
            with(density) {
                if (landscape) {
                    LandscapeGridMetrics(
                        gridWidth = maxWidth.toPx(),
                        gridHeight = maxHeight.toPx(),
                        windowShortSide = minOf(windowSize.width, windowSize.height).toFloat()
                            .takeIf { it > 0f } ?: maxHeight.toPx(),
                        windowLongSide = maxOf(windowSize.width, windowSize.height).toFloat()
                            .takeIf { it > 0f } ?: maxWidth.toPx(),
                        density = density.density,
                        fontScale = density.fontScale,
                    )
                } else {
                    IosGridMetrics(
                        gridWidth = maxWidth.toPx(),
                        gridHeight = maxHeight.toPx(),
                        density = density.density,
                        fontScale = density.fontScale,
                    )
                }
            }
        }
        // 013 (research R4, contract M1–M9): the landscape page mapping; the ViewModel stays portrait.
        val portraitPages = remember(state.layout.pages, state.pageCount) {
            (0 until state.pageCount.coerceAtLeast(1)).map { state.layout.pages.getOrNull(it) ?: HomePage(it) }
        }
        val landscapePages: LandscapePages? = if (landscape) {
            remember(portraitPages, metrics.columns) { LandscapePages(portraitPages, metrics.columns) }
        } else {
            null
        }
        val currentLandscapePages by rememberUpdatedState(landscapePages)
        val pagerPageCount = landscapePages?.pageCount ?: state.pageCount
        val currentPagerPageCount by rememberUpdatedState(pagerPageCount)
        fun portraitOf(pagerPage: Int): Int = currentLandscapePages?.portraitPageOf(pagerPage) ?: pagerPage
        // Its own pager state per arrangement (data-model.md §5).
        val pagerState = key(landscape) {
            rememberPagerState(
                initialPage = landscapePages?.firstLandscapePageOf(state.currentPage) ?: state.currentPage,
                pageCount = { currentPagerPageCount },
            )
        }
        // The landscape page shown, so a mapping change keeps it (contract M8).
        val shownPage = remember(landscape) { arrayOfNulls<LandscapePage>(1) }
        // 008 T028: 100 ms (snap with reduced motion; amended from 150 ms after emulator timing), so 300 ms of tap window plus the scroll
        // stays within SC-002's 500 ms; the default spring would take 400–500 ms.
        scrollToFirstPage = { lastTapUptime ->
            if (pagerState.currentPage > 0) {
                tapScope.launch {
                    pagerState.animateScrollToPage(
                        0,
                        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 100),
                    )
                    actions.onPageChanged(0)
                    val shownMs = android.os.SystemClock.uptimeMillis() - lastTapUptime
                    AppDiagnostics.log("taps: page0 shownMs=$shownMs")
                }
            }
        }
        var gridOrigin by remember { mutableStateOf(Offset.Zero) }
        val latestResolver = remember(metrics, gridOrigin, rtl, landscapePages, pagerState) {
            HomeDropResolver(metrics, gridOrigin, rtl, landscapePages, visiblePage = { pagerState.currentPage })
        }
        LaunchedEffect(latestResolver) { onDropResolverChanged(latestResolver) }
        // Gesture lambdas may outlive a recomposition; always read the newest resolver.
        val resolver by rememberUpdatedState(latestResolver)
        val configuration = LocalConfiguration.current
        val initialConfiguration = remember { configuration }

        // 013 (contract D3): the arrangement a running drag started in, recorded during composition
        // (never on first composition a cancel). A rotation during a drag cancels it, and a drag end
        // arriving after the arrangement changed becomes a cancel.
        val dragArrangement = remember { arrayOfNulls<Boolean>(1) }
        if (state.drag == null) dragArrangement[0] = null else if (dragArrangement[0] == null) dragArrangement[0] = landscape
        val currentLandscape by rememberUpdatedState(landscape)
        LaunchedEffect(configuration, landscape) {
            val recorded = dragArrangement[0]
            val rotated = recorded != null && recorded != landscape
            if ((configuration !== initialConfiguration || rotated) && currentDrag != null) {
                actions.onDragCancel()
            }
        }
        val endDrag: () -> Unit = {
            val recorded = dragArrangement[0]
            if (recorded != null && recorded != currentLandscape) {
                actions.onDragCancel()
            } else {
                actions.onDragEnd(resolver.dropTarget(currentDrag, portraitOf(pagerState.currentPage)))
            }
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { page ->
                shownPage[0] = currentLandscapePages?.pages?.getOrNull(page)
                actions.onPageChanged(portraitOf(page))
            }
        }
        LaunchedEffect(state.currentPage, state.pageCount, landscapePages?.pages) {
            val pages = landscapePages
            if (pages == null) {
                val target = state.currentPage.coerceIn(0, state.pageCount - 1)
                if (pagerState.currentPage != target) pagerState.scrollToPage(target)
            } else {
                val shown = shownPage[0]
                val kept = shown?.takeIf { it.portraitPage == state.currentPage }?.let(pages::indexOf) ?: -1
                val target = if (kept >= 0) kept else pages.firstLandscapePageOf(state.currentPage)
                if (pagerState.currentPage != target) pagerState.scrollToPage(target)
                shownPage[0] = pages.pages[target]
            }
        }

        // 006 T011: off during a folder drag, so HomeScreen's handler cancels it. This
        // handler lives in a subcomposition and is registered last, so it would win.
        BackHandler(enabled = state.drag?.source !is SlotLocation.InsideFolder) {
            when {
                state.editMode -> actions.onEditModeChanged(false)
                pagerState.currentPage > 0 -> {
                    // 013 (contract M5): the landscape pager index; a continuation of page 0 also goes back.
                    if (landscape) tapScope.launch { pagerState.scrollToPage(0) }
                    actions.onPageChanged(0)
                }
                else -> Unit // never leave a blank home
            }
        }

        // Edge dwell: hold a dragged icon at a screen edge for 450 ms to page.
        val edgeZone = with(density) { 36.dp.toPx() }
        val localX = state.drag?.let { it.pointer.x - gridOrigin.x }
        val localY = state.drag?.let { it.pointer.y - gridOrigin.y }
        // 006 F3: a folder-source drag pages only after it has left the folder panel.
        val insideFolder = state.drag?.let { it.source is SlotLocation.InsideFolder && !it.leftFolder } == true
        val edgeDirection = when {
            state.drag == null || localX == null || localY == null || insideFolder -> 0
            // 013 (contract P2): landscape pages at the top and bottom edges of the grid area only: the
            // dock column's bottom slot lies in the bottom edge zone and must stay a drop target.
            metrics is LandscapeGridMetrics && metrics.mirrorX(localX, rtl) < metrics.gridAreaLeft -> 0
            landscape && localY < edgeZone -> -1
            landscape && localY > metrics.gridHeight - edgeZone -> 1
            landscape -> 0
            localX < edgeZone -> if (rtl) 1 else -1
            localX > metrics.gridWidth - edgeZone -> if (rtl) -1 else 1
            else -> 0
        }
        LaunchedEffect(edgeDirection, pagerState.currentPage, state.drag != null) {
            val drag = currentDrag ?: return@LaunchedEffect
            if (edgeDirection == 0) return@LaunchedEffect
            delay(450)
            val active = currentDrag ?: return@LaunchedEffect
            val target = (pagerState.currentPage + edgeDirection)
                .coerceIn(0, currentPagerPageCount - 1)
            if (target == pagerState.currentPage) return@LaunchedEffect
            pagerState.animateScrollToPage(
                target,
                animationSpec = if (reducedMotion) snap() else tween(durationMillis = 220),
            )
            actions.onDragMove(active.pointer, portraitOf(target), null, null)
        }

        LaunchedEffect(state.drag?.hoveredPage, state.drag?.hoveredCell, state.drag?.hoveredDockSlot) {
            if (state.drag != null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        // Home UI contract: page settle ≤ 300 ms (reduced motion: instant).
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapAnimationSpec = if (reducedMotion) {
                snap()
            } else {
                tween(durationMillis = 220, easing = FastOutSlowInEasing)
            },
        )

        val pagerModifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { gridOrigin = it.positionInRoot() }
        val pageContent: @Composable (Int) -> Unit = { pageIndex ->
            val page = if (landscapePages != null) {
                portraitPages[landscapePages.portraitPageOf(pageIndex)]
            } else {
                state.layout.pages.getOrNull(pageIndex) ?: HomePage(pageIndex)
            }
            PageGrid(
                page = page,
                drag = state.drag,
                portraitCellOf = if (landscapePages != null) {
                    { shown -> landscapePages.portraitCellOf(pageIndex, shown) }
                } else {
                    { shown -> shown }
                },
                apps = state.apps,
                folders = state.layout.folders,
                metrics = metrics,
                iconLoader = iconLoader,
                editMode = state.editMode,
                reducedMotion = reducedMotion,
                onTapApp = actions.onTapApp,
                onTapAppFrom = actions.onTapAppFrom,
                onTapFolder = actions.onTapFolder,
                onLongPressItem = { item, _ -> actions.onLongPressItem(item) },
                onLongPressFolder = actions.onLongPressFolder,
                onLongPressEmpty = openEmptyAreaMenu,
                onTapEmpty = onTapEmpty,
                returnAnimation = state.returnAnimation,
                onReturnAnimationFinished = actions.onReturnAnimationFinished,
                onHoldStart = {},
                onHoldEnd = {},
                onDragStart = { item, location, pointer ->
                    actions.onDragStart(item, location, pointer)
                    val hover = resolver.hover(pointer, pagerState.currentPage)
                    actions.onDragMove(pointer, hover.page ?: portraitOf(pagerState.currentPage), hover.cell, hover.dockSlot)
                },
                onDrag = { delta ->
                    val drag = currentDrag ?: return@PageGrid
                    val pointer = drag.pointer + delta
                    val hover = resolver.hover(pointer, pagerState.currentPage)
                    actions.onDragMove(pointer, hover.page ?: portraitOf(pagerState.currentPage), hover.cell, hover.dockSlot)
                },
                onDragEnd = endDrag,
            )
        }
        // 013 (research R12, FR-014/FR-016): label protection on image backgrounds, pager and dock only.
        CompositionLocalProvider(LocalLabelProtection provides effectiveBackground.isImage) {
        if (landscape) {
            VerticalPager(
                state = pagerState,
                modifier = pagerModifier,
                userScrollEnabled = !state.editMode && state.drag == null,
                beyondViewportPageCount = 1,
                key = { it },
                flingBehavior = pagerFlingBehavior,
            ) { pageIndex -> pageContent(pageIndex) }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = pagerModifier,
                userScrollEnabled = !state.editMode && state.drag == null,
                beyondViewportPageCount = 1,
                key = { it },
                flingBehavior = pagerFlingBehavior,
            ) { pageIndex -> pageContent(pageIndex) }
        }
        }

        // 012 (contract V1–V6, G4): the transparent dock's glass divider and inner shadow, behind
        // the dock row. Widened by the horizontal safe-area insets so it reaches the physical
        // window edges (clarification 2026-12-30): the layout reports the parent's width and
        // places the wider layer at the physical left edge, which RTL must not mirror.
        val insetLeftPx = safeInsets.getLeft(density, layoutDirection)
        val insetRightPx = safeInsets.getRight(density, layoutDirection)
        when (metrics) {
            is IosGridMetrics -> DockDivider(
                metrics = metrics,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(0, metrics.dockDividerY.roundToInt()) }
                    .layout { measurable, c ->
                        val w = c.maxWidth + insetLeftPx + insetRightPx
                        val p = measurable.measure(c.copy(minWidth = w, maxWidth = w))
                        layout(c.maxWidth, p.height) { p.place(-insetLeftPx, 0) }
                    },
            )
            // 013 (contract L6): the vertical band, widened by the vertical safe insets so it reaches
            // the physical top and bottom edges; placed at absolute x (mirrored for RTL).
            is LandscapeGridMetrics -> {
                val insetTopPx = safeInsets.getTop(density)
                val insetBottomPx = safeInsets.getBottom(density)
                DockDivider(
                    metrics = metrics,
                    rtl = rtl,
                    modifier = Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .layout { measurable, c ->
                            val w = (metrics.dockDividerX - metrics.dockInsetX).roundToInt().coerceAtLeast(1)
                            val h = c.maxHeight + insetTopPx + insetBottomPx
                            val p = measurable.measure(Constraints.fixed(w, h))
                            val left = if (rtl) metrics.gridWidth - metrics.dockDividerX else metrics.dockInsetX
                            layout(c.maxWidth, c.maxHeight) { p.place(left.roundToInt(), -insetTopPx) }
                        },
                )
            }
        }

        val dockModifier = if (metrics is LandscapeGridMetrics) {
            Modifier
                .align(AbsoluteAlignment.TopLeft)
                .absoluteOffset { IntOffset(metrics.dockOriginX(rtl).roundToInt(), 0) }
                .scrollable(
                    state = pagerState,
                    orientation = Orientation.Vertical,
                    enabled = !state.editMode && state.drag == null && pagerPageCount > 1,
                    reverseDirection = ScrollableDefaults.reverseDirection(
                        layoutDirection = layoutDirection,
                        orientation = Orientation.Vertical,
                        reverseScrolling = false,
                    ),
                    flingBehavior = pagerFlingBehavior,
                )
        } else {
            Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(0, metrics.dockOriginY.roundToInt()) }
                .scrollable(
                    state = pagerState,
                    orientation = Orientation.Horizontal,
                    enabled = !state.editMode && state.drag == null && state.pageCount > 1,
                    reverseDirection = ScrollableDefaults.reverseDirection(
                        layoutDirection = layoutDirection,
                        orientation = Orientation.Horizontal,
                        reverseScrolling = false,
                    ),
                    flingBehavior = pagerFlingBehavior,
                )
        }
        Box(modifier = dockModifier) {
          CompositionLocalProvider(LocalLabelProtection provides effectiveBackground.isImage) {
            DockRow(
                drag = state.drag,
                dock = state.layout.dock,
                apps = state.apps,
                folders = state.layout.folders,
                metrics = metrics,
                iconLoader = iconLoader,
                editMode = state.editMode,
                reducedMotion = reducedMotion,
                onTapApp = actions.onTapApp,
                onTapAppFrom = actions.onTapAppFrom,
                onTapFolder = actions.onTapFolder,
                onLongPressItem = { item, _ -> actions.onLongPressItem(item) },
                onLongPressFolder = actions.onLongPressFolder,
                onLongPressEmpty = openEmptyAreaMenu,
                onTapEmpty = onTapEmpty,
                returnAnimation = state.returnAnimation,
                onReturnAnimationFinished = actions.onReturnAnimationFinished,
                onHoldStart = {},
                onHoldEnd = {},
                onDragStart = { item, location, pointer ->
                    actions.onDragStart(item, location, pointer)
                },
                onDrag = { delta ->
                    val drag = currentDrag ?: return@DockRow
                    val pointer = drag.pointer + delta
                    val hover = resolver.hover(pointer, pagerState.currentPage)
                    actions.onDragMove(pointer, hover.page ?: portraitOf(pagerState.currentPage), hover.cell, hover.dockSlot)
                },
                onDragEnd = endDrag,
            )
          }
        }

        when (metrics) {
            is IosGridMetrics -> PageDots(
                metrics = metrics,
                pageCount = state.pageCount,
                currentPage = pagerState.currentPage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        IntOffset(
                            x = 0,
                            y = (metrics.dotsBottom - metrics.dotDiameter).roundToInt(),
                        )
                    },
            )
            // 013 (contract L5): one vertical line, centred on the dots column and vertically.
            is LandscapeGridMetrics -> PageDots(
                metrics = metrics,
                pageCount = pagerPageCount,
                currentPage = pagerState.currentPage,
                modifier = Modifier
                    .align(AbsoluteAlignment.CenterLeft)
                    .absoluteOffset {
                        IntOffset(
                            x = (metrics.mirrorX(metrics.dotsCentreX, rtl) - metrics.dotDiameter / 2f).roundToInt(),
                            y = 0,
                        )
                    },
            )
        }

        if (state.editMode) {
            TextButton(
                onClick = { actions.onEditModeChanged(false) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("edit_done"),
            ) {
                Text("Done", color = HomeLabel)
            }
        }

        DropTargetHighlight(
            drag = state.drag,
            page = pagerState.currentPage,
            metrics = metrics,
            rtl = rtl,
            landscapePages = landscapePages,
        )

        val drag = state.drag
        // 006 T011: folder-source drags draw their ghost in HomeScreen, above the folder overlay.
        if (drag != null && drag.source !is SlotLocation.InsideFolder) {
            DragGhost(
                item = drag.item,
                apps = state.apps,
                folders = state.layout.folders,
                metrics = metrics,
                iconLoader = iconLoader,
                pointer = drag.pointer,
                origin = gridOrigin,
                reducedMotion = reducedMotion,
            )
        }

        EmptyAreaMenu(
            state = menu,
            onBackground = { menu = EmptyAreaMenuState(pickerOpen = true) },
            onIconBackgrounds = { menu = EmptyAreaMenuState(iconPickerOpen = true) },
            onDismiss = { menu = EmptyAreaMenuState() },
            canReset = state.canReset,
            canUndoReset = state.canUndoReset,
            onReset = { menu = EmptyAreaMenuState(confirmReset = true) },
            onUndoReset = {
                menu = EmptyAreaMenuState()
                actions.onUndoReset()
            },
        )
        if (menu.confirmReset) {
            ResetConfirmDialog(
                onConfirm = {
                    menu = EmptyAreaMenuState()
                    actions.onReset()
                },
                onDismiss = { menu = EmptyAreaMenuState() },
            )
        }
        // 007 SC-005: log the time from Reset to the first frame showing its layout.
        val resetStarted = state.resetStartedAtNanos
        LaunchedEffect(resetStarted) {
            if (resetStarted == null) return@LaunchedEffect
            withFrameNanos { }
            val elapsedMs = (System.nanoTime() - resetStarted) / 1_000_000
            AppDiagnostics.log("RESET elapsedMs=$elapsedMs apps=${state.apps.size}")
            actions.onResetFrameLogged()
        }
        // 008 SC-005: log the time from Put to Safe to the first frame without the app.
        val safePutStarted = state.safePutStartedAtNanos
        LaunchedEffect(safePutStarted) {
            if (safePutStarted == null) return@LaunchedEffect
            withFrameNanos { }
            val elapsedMs = (System.nanoTime() - safePutStarted) / 1_000_000
            AppDiagnostics.log("SAFE put elapsedMs=$elapsedMs")
            actions.onSafePutFrameLogged()
        }
        if (menu.pickerOpen) {
            BackgroundPicker(
                current = state.background,
                onChoose = actions.onBackgroundChosen,
                onDismiss = { menu = EmptyAreaMenuState() },
            )
        }
        if (menu.iconPickerOpen) {
            IconBackgroundPicker(
                current = state.iconBackground ?: IconBackground.DEFAULT,
                onChoose = actions.onIconBackgroundChosen,
                onDismiss = { menu = EmptyAreaMenuState() },
            )
        }
    }
    }
}

@Composable
private fun DropTargetHighlight(
    drag: DragState?,
    page: Int,
    metrics: HomeGeometry,
    rtl: Boolean,
    /** 013: maps the hovered portrait cell to the shown landscape page and cell. */
    landscapePages: LandscapePages? = null,
) {
    if (drag == null) return
    val density = LocalDensity.current
    val shape = RoundedCornerShape(with(density) { (metrics.iconEdge * 0.22f).toDp() })
    val color = MaterialTheme.colorScheme.primary
    // 013 T048: the metrics x values are already mirrored for RTL, so place from the physical top-left
    // with absolute offsets (a start-aligned `offset` would mirror them a second time).
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
    if (drag.isOverDock && drag.hoveredDockSlot != null) {
        val edge = with(density) { metrics.iconEdge.toDp() }
        Box(
            modifier = Modifier
                .absoluteOffset {
                    IntOffset(
                        x = metrics.dockSlotIconLeft(drag.hoveredDockSlot, rtl).roundToInt(),
                        y = metrics.dockSlotIconTop(drag.hoveredDockSlot).roundToInt(),
                    )
                }
                .size(edge)
                .testTag("drop_highlight")
                .background(color.copy(alpha = 0.10f), shape)
                .border(with(density) { 2.dp }, color.copy(alpha = 0.6f), shape),
        )
    } else if (!drag.isOverDock && drag.hoveredCell != null) {
        val hoveredPage = drag.hoveredPage ?: return
        val (shownPage, shownCell) = if (landscapePages != null) {
            landscapePages.landscapeOf(hoveredPage, drag.hoveredCell) ?: return
        } else {
            hoveredPage to drag.hoveredCell
        }
        if (shownPage != page) return
        val width = with(density) { metrics.columnPitch.toDp() }
        val height = with(density) { metrics.rowPitch.toDp() }
        Box(
            modifier = Modifier
                .absoluteOffset {
                    IntOffset(
                        x = metrics.cellLeft(shownCell, rtl).roundToInt(),
                        y = metrics.cellTop(shownCell).roundToInt(),
                    )
                }
                .size(width, height)
                .testTag("drop_highlight")
                .background(color.copy(alpha = 0.08f), shape)
                .border(with(density) { 2.dp }, color.copy(alpha = 0.5f), shape),
        )
    }
    }
}
