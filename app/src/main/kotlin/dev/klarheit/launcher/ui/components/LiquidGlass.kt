package dev.klarheit.launcher.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.ui.theme.LabelOnDark
import dev.klarheit.launcher.ui.theme.LabelOnLight
import dev.klarheit.launcher.ui.theme.Paper

/**
 * 010 T015 (research R5/R9, data-model §3): one light or dark palette for the Safe's Liquid
 * Glass. Chosen from `MaterialTheme.colorScheme.background.luminance() < 0.5` (the source the
 * app labels use), never from `isSystemInDarkTheme()` directly.
 */
@Immutable
data class GlassPalette(
    val dark: Boolean,
    /** Translucent tint over the blurred backdrop (dark 0.35–0.65 black, light 0.50–0.75 paper). */
    val tint: Color,
    /** Top and bottom of the vertical sheen. */
    val sheenTop: Color,
    val sheenBottom: Color,
    val rimHighlight: Color,
    val rimLowlight: Color,
    val innerEdgeTop: Color,
    val innerEdgeBottom: Color,
    val grain: Color,
    /** Title, labels and the empty message. */
    val text: Color,
    /** A contrasting shadow behind the title. */
    val textShadow: Color,
    val glyph: Color,
    /** Scrim alphas (V10): on image backgrounds and on `BLACK`. */
    private val scrimColor: Color,
    private val scrimImageAlpha: Float,
    private val scrimBlackAlpha: Float,
) {
    /** 010 V10: the theme-matched veil behind the title and the panel. */
    fun scrim(background: HomeBackground): Color =
        scrimColor.copy(alpha = if (background.isImage) scrimImageAlpha else scrimBlackAlpha)
}

/** 010 R9: every Liquid Glass constant in one place. */
object GlassSpec {
    val CORNER_RADIUS = 36.dp
    val RIM_MIN_WIDTH = 1.5.dp
    /** Rim width = max(1.5 dp, 0.0045 × panel width) (≈ 1.5 dp on a phone). */
    const val RIM_WIDTH_SHARE = 0.0045f
    val INNER_EDGE_WIDTH = 1.dp
    /** The outer ring where the backdrop is redrawn at [REFRACTION_SCALE]. */
    val REFRACTION_RING = 8.dp
    const val REFRACTION_SCALE = 1.02f
    val GRAIN_SPACING = 3.dp
    val SHADOW_RADIUS = 24.dp
    val SHADOW_OFFSET_Y = 10.dp
    const val SHADOW_ALPHA = 0.35f

    val Dark = GlassPalette(
        dark = true,
        tint = Color.Black.copy(alpha = 0.45f),
        sheenTop = Color.White.copy(alpha = 0.14f),
        sheenBottom = Color.White.copy(alpha = 0.04f),
        rimHighlight = Color.White.copy(alpha = 0.60f),
        rimLowlight = Color.White.copy(alpha = 0.12f),
        innerEdgeTop = Color.White.copy(alpha = 0.22f),
        innerEdgeBottom = Color.Black.copy(alpha = 0.30f),
        grain = Color.White.copy(alpha = 0.03f),
        text = LabelOnDark,
        textShadow = Color.Black.copy(alpha = 0.55f),
        glyph = LabelOnDark.copy(alpha = 0.85f),
        scrimColor = Color.Black,
        scrimImageAlpha = 0.60f,
        scrimBlackAlpha = 0.60f,
    )

    val Light = GlassPalette(
        dark = false,
        tint = Paper.copy(alpha = 0.60f),
        sheenTop = Color.White.copy(alpha = 0.40f),
        sheenBottom = Color.White.copy(alpha = 0.10f),
        rimHighlight = Color.White.copy(alpha = 0.95f),
        rimLowlight = Color.Black.copy(alpha = 0.10f),
        innerEdgeTop = Color.White.copy(alpha = 0.70f),
        innerEdgeBottom = Color.Black.copy(alpha = 0.12f),
        grain = Color.Black.copy(alpha = 0.025f),
        text = LabelOnLight,
        textShadow = Color.White.copy(alpha = 0.60f),
        glyph = LabelOnLight.copy(alpha = 0.70f),
        scrimColor = Paper,
        scrimImageAlpha = 0.70f,
        scrimBlackAlpha = 0.85f,
    )

    fun palette(dark: Boolean): GlassPalette = if (dark) Dark else Light
}

private fun roundRectPath(size: Size, inset: Float, radius: Float): Path = Path().apply {
    addRoundRect(
        RoundRect(
            left = inset, top = inset, right = size.width - inset, bottom = size.height - inset,
            cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
        ),
    )
}

/**
 * 010 T015: the soft drop shadow under the card, drawn outside it only (`clipOutPath`), so the
 * translucent glass never shows a dark slab through itself. Put it before any clip.
 */
fun Modifier.glassShadow(palette: GlassPalette): Modifier = drawBehind {
    val radius = GlassSpec.CORNER_RADIUS.toPx()
    val card = roundRectPath(size, 0f, radius)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        setShadowLayer(
            GlassSpec.SHADOW_RADIUS.toPx(),
            0f,
            GlassSpec.SHADOW_OFFSET_Y.toPx(),
            Color.Black.copy(alpha = GlassSpec.SHADOW_ALPHA * if (palette.dark) 1.4f else 1f).toArgb(),
        )
    }
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        native.save()
        native.clipOutPath(card.asAndroidPath())
        native.drawPath(card.asAndroidPath(), paint)
        native.restore()
    }
}

/**
 * 010 T015 (research R5, data-model §3): the Liquid Glass card. Draws, inside the card's own
 * bounds: the frosted [backdrop] (the wallpaper behind the card, already cropped and blurred)
 * veiled like the scene around it by [scrim], or a theme gradient on `BLACK`; the tint; a
 * vertical sheen; a refraction ring (the backdrop at 1.02× in the outer ring); a fixed brushed
 * grain; a 1 dp inner edge; and a rim lit from fixed screen angles (top-left and bottom-right
 * bright, the other corners dim) that RTL never mirrors. Clip the content separately.
 */
fun Modifier.liquidGlass(palette: GlassPalette, backdrop: ImageBitmap?, scrim: Color): Modifier =
    drawWithCache {
        val radius = GlassSpec.CORNER_RADIUS.toPx()
        val card = roundRectPath(size, 0f, radius)
        val ringWidth = GlassSpec.REFRACTION_RING.toPx()
        val ring = Path().apply {
            fillType = PathFillType.EvenOdd
            addPath(card)
            addPath(roundRectPath(size, ringWidth, radius))
        }
        val rimWidth = max(GlassSpec.RIM_MIN_WIDTH.toPx(), GlassSpec.RIM_WIDTH_SHARE * size.width)
        val rimPath = roundRectPath(size, rimWidth / 2f, radius)
        val edgeWidth = GlassSpec.INNER_EDGE_WIDTH.toPx()
        val edgePath = roundRectPath(size, rimWidth + edgeWidth / 2f, radius)
        // Sweep angles run clockwise from +x on screen: 225° is top-left, 45° bottom-right.
        val rimBrush = Brush.sweepGradient(
            0.000f to palette.rimLowlight.lerpTo(palette.rimHighlight, 0.5f),
            0.125f to palette.rimHighlight,
            0.375f to palette.rimLowlight,
            0.625f to palette.rimHighlight,
            0.875f to palette.rimLowlight,
            1.000f to palette.rimLowlight.lerpTo(palette.rimHighlight, 0.5f),
            center = Offset(size.width / 2f, size.height / 2f),
        )
        val edgeBrush = Brush.verticalGradient(
            0f to palette.innerEdgeTop,
            0.5f to Color.Transparent,
            1f to palette.innerEdgeBottom,
        )
        val sheen = Brush.verticalGradient(0f to palette.sheenTop, 1f to palette.sheenBottom)
        val blackFill = if (palette.dark) {
            Brush.verticalGradient(0f to Color(0xFF2A2A31), 1f to Color(0xFF111114))
        } else {
            Brush.verticalGradient(0f to Color(0xFFF6F4EF), 1f to Color(0xFFE4E1DA))
        }
        val grainStep = GlassSpec.GRAIN_SPACING.toPx()
        // Brushed grain: horizontal hairlines every ~3 dp, lengths and offsets from a fixed-seed
        // sequence so identical renders are pixel-identical.
        val cardSize = size
        val hairlines = Path()
        run {
            var seed = 0x2545F491L
            fun next(): Float {
                seed = (seed * 6364136223846793005L + 1442695040888963407L)
                return ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF.toFloat()
            }
            var y = grainStep / 2f
            while (y < cardSize.height) {
                var x = next() * grainStep * 4f
                while (x < cardSize.width) {
                    val length = grainStep * (2f + next() * 6f)
                    hairlines.moveTo(x, y)
                    hairlines.lineTo((x + length).coerceAtMost(cardSize.width), y)
                    x += length + grainStep * (1f + next() * 5f)
                }
                y += grainStep
            }
        }
        val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        onDrawBehind {
            clipPath(card) {
                if (backdrop != null) {
                    drawImage(backdrop, dstOffset = IntOffset.Zero, dstSize = dst, filterQuality = FilterQuality.Low)
                    drawRect(scrim)
                    // The refraction ring: the same backdrop, slightly magnified at the edge.
                    clipPath(ring) {
                        scale(GlassSpec.REFRACTION_SCALE) {
                            drawImage(backdrop, dstOffset = IntOffset.Zero, dstSize = dst, filterQuality = FilterQuality.Low)
                            drawRect(scrim)
                        }
                    }
                } else {
                    drawRect(blackFill)
                }
                drawRect(palette.tint)
                drawRect(sheen)
                // One path for the whole grain: a single draw call per frame.
                drawPath(hairlines, palette.grain, style = Stroke(width = 1f))
                drawPath(edgePath, edgeBrush, style = Stroke(edgeWidth))
                drawPath(rimPath, rimBrush, style = Stroke(rimWidth))
            }
        }
    }

private fun Color.lerpTo(other: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(this, other, t)
