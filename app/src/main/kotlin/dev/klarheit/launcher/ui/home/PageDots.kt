package dev.klarheit.launcher.ui.home

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.ui.components.HomeGeometry

/**
 * The page indicator: 006 raised beads (contract D1–D4, research §R8). Each dot has a soft drop
 * shadow, a radial body and a top specular highlight; the current page is opaque white, the
 * others translucent with a thin rim. The semantics are unchanged ("Page x of n").
 */
@Composable
fun PageDots(
    metrics: HomeGeometry,
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
    /** 013 (research R10, contract L5): one vertical line of beads in landscape. */
    vertical: Boolean = metrics.vertical,
) {
    if (pageCount <= 1) return
    val density = LocalDensity.current
    val diameter: Dp = with(density) { metrics.dotDiameter.toDp() }
    val spacing: Dp = with(density) { metrics.dotSpacingFor(pageCount).toDp() }
    val rimWidthPx = with(density) { 0.5.dp.toPx() }
    val semanticsModifier = modifier
        .testTag("dots")
        .semantics {
            contentDescription = "Page ${currentPage + 1} of $pageCount"
            stateDescription = "${currentPage + 1} of $pageCount"
        }
    val beads: @Composable () -> Unit = {
        repeat(pageCount) { index ->
            val current = index == currentPage
            val shadow = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            Canvas(Modifier.size(diameter)) { drawBead(current, shadow, rimWidthPx) }
        }
    }
    if (vertical) {
        Column(
            modifier = semanticsModifier,
            verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { beads() }
    } else {
        Row(
            modifier = semanticsModifier,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) { beads() }
    }
}

private val CurrentEdge = Color(0xFFD9D9D9)

private fun DrawScope.drawBead(current: Boolean, shadowPaint: android.graphics.Paint, rimWidthPx: Float) {
    val d = size.minDimension
    val r = d / 2f
    val centre = Offset(size.width / 2f, size.height / 2f)
    // D3: soft shadow, offset 0.12 d down, blur 0.15 d, black α 0.5.
    shadowPaint.color = Color.Black.copy(alpha = 0.5f).toArgb()
    shadowPaint.maskFilter = BlurMaskFilter((0.15f * d).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
    drawIntoCanvas { it.nativeCanvas.drawCircle(centre.x, centre.y + 0.12f * d, r, shadowPaint) }
    // D3/D4: radial body centred at (0.35 d, 0.30 d).
    val body = if (current) {
        listOf(Color.White, CurrentEdge)
    } else {
        listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.25f))
    }
    drawCircle(
        brush = Brush.radialGradient(body, center = Offset(0.35f * d, 0.30f * d), radius = d),
        radius = r,
        center = centre,
    )
    if (!current) {
        drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = r - rimWidthPx / 2f,
            center = centre,
            style = Stroke(width = rimWidthPx),
        )
    }
    // D3: specular highlight, an ellipse at the top, white α 0.6.
    drawOval(
        color = Color.White.copy(alpha = 0.6f),
        topLeft = Offset(centre.x - 0.28f * d, centre.y - 0.42f * d),
        size = Size(0.56f * d, 0.28f * d),
    )
}
