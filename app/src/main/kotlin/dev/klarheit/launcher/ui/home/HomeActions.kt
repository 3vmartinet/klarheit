package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef

/**
 * Callbacks the home surface needs. Keeping them in one value lets screenshot
 * tests render the exact production surface with no-op actions.
 */
@Immutable
data class HomeActions(
    /** 005 T3/T4: the tapped app, its tile's window bounds and the up event's uptime. */
    val onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit = { _, _, _ -> },
    /** 006 T020: a tap with its origin and sampled icon colour; defaults to [onTapApp]. */
    val onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit =
        { app, bounds, uptime, _, _ -> onTapApp(app, bounds, uptime) },
    val onTapFolder: (String) -> Unit = {},
    val onLongPressItem: (ItemRef) -> Unit = {},
    val onLongPressFolder: (Folder) -> Unit = {},
    val onAppInfo: (InstalledApp) -> Unit = {},
    val onUninstall: (InstalledApp) -> Unit = {},
    val onDragStart: (ItemRef, SlotLocation, Offset) -> Unit = { _, _, _ -> },
    val onDragMove: (Offset, Int, Int?, Int?) -> Unit = { _, _, _, _ -> },
    val onDragEnd: (SlotLocation?) -> Unit = {},
    val onDragCancel: () -> Unit = {},
    val onPageChanged: (Int) -> Unit = {},
    val onEditModeChanged: (Boolean) -> Unit = {},
    /** 005 E3: a background thumbnail was tapped; apply and persist it. */
    val onBackgroundChosen: (HomeBackground) -> Unit = {},
    /** 011 contract IB4: an icon background was tapped; apply and persist it. */
    val onIconBackgroundChosen: (dev.klarheit.launcher.model.IconBackground) -> Unit = {},
    /** 007 FR-005: the Reset confirmation was accepted. */
    val onReset: () -> Unit = {},
    /** 007 FR-011: Undo Reset was chosen. */
    val onUndoReset: () -> Unit = {},
    /** 007 SC-005: the first frame of the reset layout was drawn and logged. */
    val onResetFrameLogged: () -> Unit = {},
    /** 008 FR-012: hide the app in the Safe. */
    val onPutToSafe: (InstalledApp) -> Unit = {},
    /** 008 FR-015: take the app out of the Safe. */
    val onRemoveFromSafe: (InstalledApp) -> Unit = {},
    /** 008 FR-013: a triple tap on empty space asks to open the Safe. */
    val onSafeRequested: () -> Unit = {},
    /** 008 FR-014a: the Safe panel was closed. */
    val onCloseSafe: () -> Unit = {},
    /** 008 SC-005: the first frame without the hidden app was drawn and logged. */
    val onSafePutFrameLogged: () -> Unit = {},
    /** 008 T026 (contract R4): the return bounce has finished. */
    val onReturnAnimationFinished: () -> Unit = {},
)
