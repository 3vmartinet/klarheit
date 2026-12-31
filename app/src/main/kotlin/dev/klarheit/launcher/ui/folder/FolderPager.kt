package dev.klarheit.launcher.ui.folder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.LaunchOrigin
import dev.klarheit.launcher.ui.home.ReturnAnimation

/** 010 T003: height of the page-dots row (8 dp gap + 6 dp dot), reserved by the Safe. */
val FOLDER_DOTS_ROW: Dp = 14.dp

/** 010 T003: the 3-column cell geometry shared by folders and the Safe. */
data class FolderCellMetrics(val cellWidth: Dp, val cellHeight: Dp, val iconEdge: Dp) {
    companion object {
        /** `cellWidth = width / 3` (capped by [maxCell]), icon 0.64 × cell, 22 dp label. */
        fun of(width: Dp, maxCell: Dp = Dp.Infinity): FolderCellMetrics {
            val cellWidth = minOf(width / 3, maxCell)
            val iconEdge = cellWidth * 0.64f
            return FolderCellMetrics(cellWidth, iconEdge + 22.dp, iconEdge)
        }
    }
}

/**
 * 010 T003 (research R7): the 3 × 3 pages, page dots and empty message shared by
 * [FolderOverlay] and the Safe overlay. The host keeps its own card, title and drag bounds.
 */
@Composable
fun FolderPager(
    pages: List<Map<Int, AppKey>>,
    apps: Map<AppKey, InstalledApp>,
    iconLoader: IconLoader,
    reducedMotion: Boolean,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit,
    launchOrigin: (page: Int, cell: Int) -> LaunchOrigin,
    modifier: Modifier = Modifier,
    folderId: String = "",
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    userScrollEnabled: Boolean = true,
    /** 006 F1: the cell being dragged out of [page], drawn at α 0. */
    draggingCell: (page: Int) -> Int? = { null },
    onLongPressApp: (InstalledApp) -> Unit = {},
    onDragStart: (ItemRef, SlotLocation, Offset) -> Unit = { _, _, _ -> },
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    returnAnimation: ReturnAnimation = ReturnAnimation.None,
    onReturnAnimationFinished: () -> Unit = {},
    /** Shown instead of the pager when every page is empty (the Safe); null never shows it. */
    emptyMessage: String? = null,
    emptyTag: String = "",
    emptyColor: Color = MaterialTheme.colorScheme.onBackground,
    /** 010 T5: caps the cell edge so the Safe fits a landscape window. */
    maxCellSize: Dp = Dp.Infinity,
    /** 010 T2: keep the dots row's height even with a single page. */
    reserveDotsRow: Boolean = false,
    /** 010: the Safe tags its dots `safe_dots`; folders pass none. */
    dotsTag: String? = null,
    /** 010 T003: test-only; multiplies labels, their shadows and the empty message. */
    textAlpha: Float = 1f,
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val metrics = FolderCellMetrics.of(maxWidth, maxCellSize)
        val iconPx = with(density) { metrics.iconEdge.roundToPx() }
        val labelPx = with(density) { 11.dp.toPx() }
        val capped = metrics.cellWidth * 3 < maxWidth
        val pagerState = rememberPagerState(
            initialPage = initialPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
            pageCount = { pages.size },
        )
        val latestOnPageChanged by rememberUpdatedState(onPageChanged)
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { latestOnPageChanged(it) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val gridModifier = Modifier
                .height(metrics.cellHeight * 3)
                .then(if (capped) Modifier.width(metrics.cellWidth * 3) else Modifier)
            if (emptyMessage != null && pages.all { it.isEmpty() }) {
                Box(gridModifier, contentAlignment = Alignment.Center) {
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = emptyColor.copy(alpha = emptyColor.alpha * textAlpha),
                        modifier = Modifier.testTag(emptyTag),
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = gridModifier,
                    userScrollEnabled = pages.size > 1 && userScrollEnabled,
                    key = { it },
                    // 010 SC-004: keep the neighbour page composed, as the home pager does, so
                    // paging back does not rebuild its icons (5–6 janky frames per swipe).
                    beyondViewportPageCount = 1,
                ) { pageIndex ->
                    FolderGrid(
                        cells = pages[pageIndex],
                        apps = apps,
                        cellWidth = metrics.cellWidth,
                        cellHeight = metrics.cellHeight,
                        iconEdge = metrics.iconEdge,
                        iconSizePx = iconPx,
                        fontSizePx = labelPx,
                        iconLoader = iconLoader,
                        reducedMotion = reducedMotion,
                        onTapApp = onTapApp,
                        onTapAppFrom = onTapAppFrom,
                        folderId = folderId,
                        folderPage = pageIndex,
                        draggingCell = draggingCell(pageIndex),
                        onLongPressApp = onLongPressApp,
                        onDragStart = onDragStart,
                        onDrag = onDrag,
                        onDragEnd = onDragEnd,
                        returnAnimation = returnAnimation,
                        onReturnAnimationFinished = onReturnAnimationFinished,
                        launchOrigin = { cell -> launchOrigin(pageIndex, cell) },
                        textAlpha = textAlpha,
                    )
                }
            }
            if (pages.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .then(if (dotsTag != null) Modifier.testTag(dotsTag) else Modifier),
                ) {
                    repeat(pages.size) { index ->
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == pagerState.currentPage) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    },
                                ),
                        )
                    }
                }
            } else if (reserveDotsRow) {
                Spacer(Modifier.height(FOLDER_DOTS_ROW))
            }
        }
    }
}
