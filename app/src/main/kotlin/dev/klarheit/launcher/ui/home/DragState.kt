package dev.klarheit.launcher.ui.home

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.ItemRef

/**
 * Data-only drag model. Gesture handling lives in the composables and only
 * publishes updates here, so drag state stays testable without Android input.
 */
@Immutable
data class DragState(
    val item: ItemRef,
    val source: SlotLocation,
    val pointer: Offset,
    val grabOffset: Offset = Offset.Zero,
    val hoveredPage: Int? = null,
    val hoveredCell: Int? = null,
    val hoveredDockSlot: Int? = null,
    val isOverDock: Boolean = false,
    /**
     * 006 (data-model `DragState.leftFolder`): for a drag whose [source] is
     * `SlotLocation.InsideFolder`, true once the pointer has left the folder panel.
     * Until then there is no drop target and no edge paging.
     */
    val leftFolder: Boolean = false,
)
