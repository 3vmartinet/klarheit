package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.ui.components.HomeGeometry
import dev.klarheit.launcher.ui.components.IosGridMetrics
import dev.klarheit.launcher.ui.components.LandscapeGridMetrics

/**
 * 012 drawing constants of the dock's glass divider and inner shadow
 * (specs/012-dock-divider/data-model.md §2). Fixed translucent white/black: the divider sits
 * on the wallpaper, so it reads the same in light and dark mode on every background (V6).
 */
object DockDividerSpec {
    /** Layer 1: bright glass highlight, top band of the divider. */
    val HIGHLIGHT_HEIGHT = 1.5.dp
    const val HIGHLIGHT_TOP_ALPHA = 0.65f
    const val HIGHLIGHT_BOTTOM_ALPHA = 0.28f

    /** Layer 2: subtle dark seam directly beneath the highlight. */
    val SEAM_HEIGHT = 1.dp
    const val SEAM_ALPHA = 0.32f

    /** Layer 3: inner shadow (negative elevation), from the seam to the icons' vertical middle. */
    const val SHADOW_TOP_ALPHA = 0.30f
    const val SHADOW_MID_ALPHA = 0.10f
    const val SHADOW_MID_STOP = 0.45f

    internal val seamColor = Color.Black.copy(alpha = SEAM_ALPHA)
}

/**
 * 012 (contract V1–V6, G4, I3, P1): the dock's full-width glass divider and the inner shadow
 * beneath it, which together replace the 005 glass shelf. The layer starts at
 * [IosGridMetrics.dockDividerY] and ends at [IosGridMetrics.dockInsetBottomY]; HomeSurface
 * widens it to the physical window edges. Draw-only: no pointer input, no bitmaps, no layers.
 */
@Composable
fun DockDivider(metrics: HomeGeometry, modifier: Modifier = Modifier, rtl: Boolean = false) {
    when (metrics) {
        is IosGridMetrics -> HorizontalDockDivider(metrics, modifier)
        is LandscapeGridMetrics -> VerticalDockDivider(metrics, modifier, rtl)
    }
}

/**
 * 013 (research R9, contract L6): the landscape divider, a vertical band from the dock icons' horizontal
 * middle ([LandscapeGridMetrics.dockInsetX]) to [LandscapeGridMetrics.dockDividerX]: the 012 layers turned
 * by 90°, highlight on the grid side, seam inside it, inner shadow fading towards the dock. Mirrored in
 * RTL. HomeSurface places it and stretches it to the physical top and bottom edges.
 */
@Composable
private fun VerticalDockDivider(metrics: LandscapeGridMetrics, modifier: Modifier, rtl: Boolean) {
    val width = with(LocalDensity.current) { (metrics.dockDividerX - metrics.dockInsetX).toDp() }
    Spacer(
        modifier
            .fillMaxHeight()
            .width(width)
            .testTag("dock_divider")
            .drawWithCache {
                val w = size.width
                val h = size.height
                val highlight = DockDividerSpec.HIGHLIGHT_HEIGHT.toPx()
                val border = highlight + DockDividerSpec.SEAM_HEIGHT.toPx()
                // Distance from the grid-side edge, mapped to x (LTR: the right edge is the grid side).
                fun x(fromGridSide: Float): Float = if (rtl) fromGridSide else w - fromGridSide
                val highlightBrush = Brush.horizontalGradient(
                    0f to Color.White.copy(alpha = DockDividerSpec.HIGHLIGHT_TOP_ALPHA),
                    1f to Color.White.copy(alpha = DockDividerSpec.HIGHLIGHT_BOTTOM_ALPHA),
                    startX = x(0f),
                    endX = x(highlight),
                )
                val shadowBrush = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = DockDividerSpec.SHADOW_TOP_ALPHA),
                    DockDividerSpec.SHADOW_MID_STOP to Color.Black.copy(alpha = DockDividerSpec.SHADOW_MID_ALPHA),
                    1f to Color.Transparent,
                    startX = x(border),
                    endX = x(w),
                )
                fun band(from: Float, to: Float): Pair<Offset, Size> {
                    val a = x(from)
                    val b = x(to)
                    return Offset(minOf(a, b), 0f) to Size(kotlin.math.abs(b - a), h)
                }
                onDrawBehind {
                    band(0f, highlight).let { (o, sz) -> drawRect(brush = highlightBrush, topLeft = o, size = sz) }
                    band(highlight, border).let { (o, sz) -> drawRect(color = DockDividerSpec.seamColor, topLeft = o, size = sz) }
                    if (w > border) band(border, w).let { (o, sz) -> drawRect(brush = shadowBrush, topLeft = o, size = sz) }
                }
            },
    )
}

@Composable
private fun HorizontalDockDivider(metrics: IosGridMetrics, modifier: Modifier) {
    val height = with(LocalDensity.current) { (metrics.dockInsetBottomY - metrics.dockDividerY).toDp() }
    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .testTag("dock_divider")
            .drawWithCache {
                val w = size.width
                val highlight = DockDividerSpec.HIGHLIGHT_HEIGHT.toPx()
                val border = highlight + DockDividerSpec.SEAM_HEIGHT.toPx()
                // Brushes are built once per size, never per frame (P1).
                val highlightBrush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = DockDividerSpec.HIGHLIGHT_TOP_ALPHA),
                    1f to Color.White.copy(alpha = DockDividerSpec.HIGHLIGHT_BOTTOM_ALPHA),
                    startY = 0f,
                    endY = highlight,
                )
                // Layer 3: strongest under the seam, alpha 0 at the bottom (the icons' middle).
                val shadowBrush = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = DockDividerSpec.SHADOW_TOP_ALPHA),
                    DockDividerSpec.SHADOW_MID_STOP to Color.Black.copy(alpha = DockDividerSpec.SHADOW_MID_ALPHA),
                    1f to Color.Transparent,
                    startY = border,
                    endY = size.height,
                )
                onDrawBehind {
                    // Layer 1: glass highlight; layer 2: dark seam directly beneath it.
                    drawRect(brush = highlightBrush, topLeft = Offset.Zero, size = Size(w, highlight))
                    drawRect(
                        color = DockDividerSpec.seamColor,
                        topLeft = Offset(0f, highlight),
                        size = Size(w, border - highlight),
                    )
                    // Layer 3: the inner shadow (negative elevation), behind the dock icons.
                    if (size.height > border) {
                        drawRect(brush = shadowBrush, topLeft = Offset(0f, border), size = Size(w, size.height - border))
                    }
                }
            },
    )
}
