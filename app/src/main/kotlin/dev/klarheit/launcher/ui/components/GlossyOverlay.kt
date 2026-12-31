package dev.klarheit.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag

/** Bottom of the dome arc as a fraction of the tile edge (003 FR-007: ~45–50%). */
const val GLOSS_DOME_BOTTOM: Float = 0.48f

/**
 * Classic iOS 1 dome sheen: a translucent white gradient over the upper half of
 * the tile ending in a crisp curved arc, plus a thin top-edge highlight. Static,
 * non-interactive and drawn inside the parent's squircle clip, so it can never
 * bleed outside the tile (FR-007/FR-008).
 */
@Composable
fun GlossyOverlay(modifier: Modifier = Modifier, alpha: Float = 1f) {
    // 006 T003: dimmed (0.5) while the tile is pressed.
    Canvas(modifier.fillMaxSize().testTag("gloss")) {
        val w = size.width
        val h = size.height
        // A wide ellipse whose lower edge forms the arc: flat across the middle,
        // curving up toward the sides like the original iPhone OS icon gloss.
        val dome = Path().apply {
            addOval(
                Rect(
                    left = -0.45f * w,
                    top = -0.95f * h,
                    right = 1.45f * w,
                    bottom = GLOSS_DOME_BOTTOM * h,
                ),
            )
        }
        drawPath(
            path = dome,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.50f),
                1f to Color.White.copy(alpha = 0.12f),
                startY = 0f,
                endY = GLOSS_DOME_BOTTOM * h,
            ),
            alpha = alpha,
        )
        // Subtle top-edge highlight.
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.35f),
                1f to Color.Transparent,
                startY = 0f,
                endY = 0.07f * h,
            ),
            topLeft = Offset.Zero,
            size = size.copy(height = 0.07f * h),
            alpha = alpha,
        )
    }
}
