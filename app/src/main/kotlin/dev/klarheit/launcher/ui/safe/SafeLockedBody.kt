package dev.klarheit.launcher.ui.safe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 010 data-model §2: the lock glyph's edge. */
private val GLYPH_EDGE = 56.dp

/**
 * 010 T009 (research R3): the locked Safe's only content, one centred frosted lock glyph.
 * No text, no skeleton grid, no app data and no icon loading. [color] is the active
 * palette's glyph colour; [glyphAlpha] is a test-only switch (0 hides the glyph).
 */
@Composable
fun SafeLockedBody(
    color: Color,
    modifier: Modifier = Modifier,
    glyphAlpha: Float = 1f,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("safe_locked")
            .semantics { contentDescription = "Safe, locked" },
        contentAlignment = Alignment.Center,
    ) {
        // The body is heavier than the shackle: lift the drawing so its visual mass is centred.
        Canvas(Modifier.size(GLYPH_EDGE).offset(y = -GLYPH_EDGE * 0.085f)) {
            if (glyphAlpha <= 0f) return@Canvas
            val w = size.width
            val h = size.height
            val bodyTop = h * 0.44f
            val bodyLeft = w * 0.16f
            val bodySize = Size(w * 0.68f, h * 0.52f)
            val stroke = w * 0.1f
            // Shackle: a U whose legs run into the body.
            val shackleWidth = w * 0.44f
            val shackleLeft = (w - shackleWidth) / 2f
            drawArc(
                color = color.copy(alpha = color.alpha * 0.85f * glyphAlpha),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(shackleLeft, h * 0.08f),
                size = Size(shackleWidth, shackleWidth),
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            val legTop = h * 0.08f + shackleWidth / 2f
            for (x in listOf(shackleLeft, shackleLeft + shackleWidth)) {
                drawLine(
                    color = color.copy(alpha = color.alpha * 0.85f * glyphAlpha),
                    start = Offset(x, legTop),
                    end = Offset(x, bodyTop + stroke),
                    strokeWidth = stroke,
                )
            }
            // Frosted body: a soft top-to-bottom fill with a light top edge.
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to color.copy(alpha = color.alpha * 0.95f * glyphAlpha),
                    1f to color.copy(alpha = color.alpha * 0.70f * glyphAlpha),
                    startY = bodyTop,
                    endY = bodyTop + bodySize.height,
                ),
                topLeft = Offset(bodyLeft, bodyTop),
                size = bodySize,
                cornerRadius = CornerRadius(w * 0.1f),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f * glyphAlpha),
                start = Offset(bodyLeft + w * 0.08f, bodyTop + 1.dp.toPx()),
                end = Offset(bodyLeft + bodySize.width - w * 0.08f, bodyTop + 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}
