package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.model.InstalledApp

/** Everything the home screen renders, as one immutable snapshot. */
@Immutable
data class HomeUiState(
    val layout: HomeLayout = HomeLayout.empty(),
    val apps: Map<AppKey, InstalledApp> = emptyMap(),
    val currentPage: Int = 0,
    val openFolderId: String? = null,
    /** 006 (data-model `HomeUiState.openFolderPage`): the folder page shown; survives launches. */
    val openFolderPage: Int = 0,
    val editMode: Boolean = false,
    val drag: DragState? = null,
    val pageCount: Int = 1,
    val isDefaultLauncher: Boolean = false,
    /** 005 FR-012/FR-014: the chosen launcher background. */
    val background: HomeBackground = HomeBackground.DEFAULT,
    /**
     * 011 data-model.md `HomeUiState.iconBackground`: null until the saved choice is first read,
     * so icons never render in Original before a saved Dark/Transparent look (research R5).
     */
    val iconBackground: IconBackground? = IconBackground.DEFAULT,
    /** 006 (data-model `HomeUiState.returnAnimation`): the card drawn when returning from an app. */
    val returnAnimation: ReturnAnimation = ReturnAnimation.None,
    /** 007 FR-003 / contract M5: false while the stored layout is read-only (newer version). */
    val canReset: Boolean = true,
    /** 007 FR-011 / contract M7: a valid pre-reset copy exists and Reset is allowed. */
    val canUndoReset: Boolean = false,
    /** 007 SC-005: when the last Reset started (System.nanoTime); cleared once its frame is drawn. */
    val resetStartedAtNanos: Long? = null,
    /**
     * 010 data-model §1: the Safe surface is visible, pre-opened (`Locked`) from the triple tap
     * on, or `Revealed` after Granted/NoLock.
     */
    val safeOpen: Boolean = false,
    /** 010: the unlock succeeded (or no screen lock); only now may Safe contents be composed. */
    val safeRevealed: Boolean = false,
    /** 008: the unlock prompt is showing; a second triple tap is ignored meanwhile. */
    val safeUnlocking: Boolean = false,
    /** 008 SC-005: when the last Put to Safe started (System.nanoTime); cleared once drawn. */
    val safePutStartedAtNanos: Long? = null,
) {
    /** 010 data-model §1: visible with its contents still hidden (an unlock is in progress). */
    val safeLocked: Boolean get() = safeOpen && !safeRevealed

    val currentLayoutPage get() = layout.pages.getOrNull(currentPage) ?: layout.pages.first()
}

/** 006 (data-model `LaunchOrigin`): where the tapped icon sat. */
sealed interface LaunchOrigin {
    data class Page(val pageIndex: Int, val cell: Int) : LaunchOrigin

    data class Dock(val slot: Int) : LaunchOrigin

    data class InFolder(val folderId: String, val folderPage: Int, val folderCell: Int) : LaunchOrigin

    /** 008: launched from the Safe; the Safe closes, so there is never a return animation. */
    data object InSafe : LaunchOrigin
}

/** 006 (data-model `LaunchRecord`): one app the launcher opened, kept until it shows again. */
@Immutable
data class LaunchRecord(
    val app: AppKey,
    val origin: LaunchOrigin,
    /** Tile bounds in the window at tap time: the shrink target. */
    val iconBoundsInWindow: IntRect,
    /** ARGB average colour of the tile's icon, or its placeholder colour. */
    val iconColor: Int,
    val launchedAtElapsedMs: Long,
    /** Launcher root-view size at tap time; a different size on return means Fade. */
    val windowSizePx: IntSize,
    /** Set by a configuration change while the app was in front. */
    val boundsStale: Boolean = false,
)

/** 008 data-model UI state `returnAnimation` (research R4): no full-screen card any more. */
@Immutable
sealed interface ReturnAnimation {
    data object None : ReturnAnimation

    /** The icon at [origin] (on the grid, in the dock or in the still-open folder) bounces once. */
    data class Bounce(val origin: LaunchOrigin, val app: AppKey) : ReturnAnimation
}

/** 006 research §R2: a launch record older than this never bounces. */
const val RETURN_RECORD_MAX_AGE_MS: Long = 30 * 60_000L

/**
 * 008 contract R1–R3 (006 research §R2 validity rule). Pure; the clock is passed in.
 * No record → None. Bounce only when the record is fresh, the window size is unchanged, no
 * configuration change happened, and the app is still visible at its recorded origin;
 * otherwise None. A launch from the Safe never bounces. The layout revision is deliberately
 * ignored: unrelated edits bump it.
 */
fun decideReturn(
    record: LaunchRecord?,
    layout: HomeLayout,
    currentPage: Int,
    openFolderId: String?,
    openFolderPage: Int,
    windowSizePx: IntSize,
    nowElapsedMs: Long,
): ReturnAnimation {
    if (record == null) return ReturnAnimation.None
    if (record.boundsStale || record.windowSizePx != windowSizePx) return ReturnAnimation.None
    if (nowElapsedMs - record.launchedAtElapsedMs > RETURN_RECORD_MAX_AGE_MS) return ReturnAnimation.None
    val visible = when (val origin = record.origin) {
        is LaunchOrigin.Page ->
            origin.pageIndex == currentPage &&
                layout.pages.getOrNull(origin.pageIndex)?.cells?.get(origin.cell) == ItemRef.App(record.app)

        is LaunchOrigin.Dock ->
            layout.dock.slots.getOrNull(origin.slot) == ItemRef.App(record.app)

        is LaunchOrigin.InFolder ->
            openFolderId == origin.folderId &&
                openFolderPage == origin.folderPage &&
                layout.folders[origin.folderId]?.pages?.getOrNull(origin.folderPage)?.get(origin.folderCell) == record.app

        is LaunchOrigin.InSafe -> false
    }
    return if (visible) ReturnAnimation.Bounce(record.origin, record.app) else ReturnAnimation.None
}

/** 008 T026: true when [bounce] targets [app] at [origin]. */
fun ReturnAnimation.bounces(origin: LaunchOrigin, app: AppKey): Boolean =
    this is ReturnAnimation.Bounce && this.origin == origin && this.app == app

/** 010 contract S14: the only Safe keys the overlay may receive, null unless revealed. */
fun HomeUiState.safeOverlayKeys(): List<AppKey>? = layout.safe.takeIf { safeRevealed }
