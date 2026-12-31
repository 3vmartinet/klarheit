package dev.klarheit.launcher.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.klarheit.launcher.icons.IconRimTone

/**
 * 006: the press state of one icon tile (data-model.md `IconPressState`).
 * Drives the shadow, rim and gloss dimming of [iconChrome] and the 005 scrim.
 */
enum class IconPressState { Raised, Pressed }

/** 006 contract IC1/IC2/IC4/IC5: rim, gloss and timing values. */
internal object ChromeSpec {
    // The shadow values live in ChromeTuning (tunable in debug builds).

    /** IC1: rim width as a share of the icon edge, never under 1 dp. */
    const val RIM_WIDTH = 0.014f
    const val RIM_BRIGHT = 0.85f
    const val RIM_FAINT = 0.20f
    /** IC2 alternative for white/very light icons, where a white rim would be invisible. */
    const val DARK_RIM_BRIGHT = 0.40f
    const val DARK_RIM_FAINT = 0.12f
    const val RIM_PRESSED_FACTOR = 0.45f
    const val GLOSS_PRESSED = 0.5f

    /** IC5 timings. */
    const val PRESS_IN_MS = 60
    const val PRESS_OUT_MS = 160
}

/** The animated press progress of one tile: 0 raised, 1 pressed. Read in the draw phase only. */
@Stable
class IconChromeState internal constructor(private val progressState: State<Float>) {
    val progress: Float get() = progressState.value

    /** 006 IC4: the gloss dims to half while pressed (app tiles only). */
    val glossAlpha: Float get() = lerp(1f, ChromeSpec.GLOSS_PRESSED, progress)

    companion object {
        /** Always raised, for tiles without gestures (`MissingAppIcon`) and previews. */
        val Raised = IconChromeState(androidx.compose.runtime.mutableFloatStateOf(0f))
    }
}

/** 006 IC5: 60 ms in, 160 ms out, `FastOutSlowIn`; instant under reduced motion. */
@Composable
fun rememberIconChrome(pressState: IconPressState, reducedMotion: Boolean): IconChromeState {
    val pressed = pressState == IconPressState.Pressed
    val duration = when {
        reducedMotion -> 0
        pressed -> ChromeSpec.PRESS_IN_MS
        else -> ChromeSpec.PRESS_OUT_MS
    }
    val progress = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(duration, easing = FastOutSlowInEasing),
        label = "icon_press",
    )
    return remember(progress) { IconChromeState(progress) }
}

/**
 * 006 FR-012–FR-016 (contract IC1–IC6, research §R7): the deep drop shadow behind the tile and
 * the liquid-glass rim over it. Place it **before** `.clip(IosSquircle)`, or the shadow is
 * clipped away. Draw-only: it changes neither the size nor the hit area of the tile.
 *
 * [rimTone] selects the white glass highlight ([IconRimTone.Light]) or the dark rim
 * ([IconRimTone.Dark]) used for icons with white/very light edges, where white is invisible.
 */
fun Modifier.iconChrome(
    iconEdgePx: Float,
    state: IconChromeState,
    rimTone: IconRimTone = IconRimTone.Light,
): Modifier {
    val cache = ChromeCache()
    return this
        .drawBehind { drawShadow(cache, iconEdgePx, state.progress) }
        .drawWithContent {
            drawContent()
            drawRim(cache, iconEdgePx, state.progress, rimTone)
        }
}

/** Per-modifier cache: the squircle outline and the shadow paint for the current size. */
private class ChromeCache {
    var size: Size = Size.Unspecified
    var outline: Path = Path()
    var rimPath: Path = Path()
    var rimInset: Float = -1f
    val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.BLACK
    }

    fun outlineFor(scope: DrawScope): Path {
        if (scope.size != size) {
            size = scope.size
            outline = squirclePath(scope, scope.size)
            rimInset = -1f
        }
        return outline
    }

    fun rimFor(scope: DrawScope, inset: Float): Path {
        outlineFor(scope)
        if (inset != rimInset) {
            rimInset = inset
            rimPath = squirclePath(scope, Size(size.width - 2 * inset, size.height - 2 * inset))
        }
        return rimPath
    }
}

private fun squirclePath(scope: DrawScope, size: Size): Path =
    when (val outline = IosSquircle.createOutline(size, LayoutDirection.Ltr, scope)) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }

private fun DrawScope.drawShadow(cache: ChromeCache, iconEdgePx: Float, progress: Float) {
    val path = cache.outlineFor(this)
    val alpha = lerp(ChromeTuning.shadowAlpha, ChromeTuning.pressedAlpha, progress)
    val dy = iconEdgePx * lerp(ChromeTuning.shadowOffset, ChromeTuning.pressedOffset, progress)
    val blur = iconEdgePx * lerp(ChromeTuning.shadowBlur, ChromeTuning.pressedBlur, progress)
    cache.paint.setShadowLayer(blur.coerceAtLeast(0.5f), 0f, dy, Color.Black.copy(alpha = alpha).toArgb())
    val canvas = drawContext.canvas.nativeCanvas
    val android = path.asAndroidPath()
    canvas.save()
    // research §R7: never paint inside the tile, so translucent tiles are not darkened.
    canvas.clipOutPath(android)
    canvas.drawPath(android, cache.paint)
    canvas.restore()
}

private fun DrawScope.drawRim(
    cache: ChromeCache,
    iconEdgePx: Float,
    progress: Float,
    rimTone: IconRimTone,
) {
    val width = maxOf(1.dp.toPx(), iconEdgePx * ChromeSpec.RIM_WIDTH)
    val inset = width / 2f
    val path = cache.rimFor(this, inset)
    val factor = lerp(1f, ChromeSpec.RIM_PRESSED_FACTOR, progress)
    val tint = if (rimTone == IconRimTone.Dark) Color.Black else Color.White
    val brightAlpha = if (rimTone == IconRimTone.Dark) ChromeSpec.DARK_RIM_BRIGHT else ChromeSpec.RIM_BRIGHT
    val faintAlpha = if (rimTone == IconRimTone.Dark) ChromeSpec.DARK_RIM_FAINT else ChromeSpec.RIM_FAINT
    // IC2: the sweep positions stay fixed; only the tint and alpha change for light icons.
    val bright = tint.copy(alpha = brightAlpha * factor)
    val faint = tint.copy(alpha = faintAlpha * factor)
    val mid = tint.copy(alpha = (brightAlpha + faintAlpha) / 2f * factor)
    // IC2: sweep angles run clockwise from 3 o'clock; bright at 45° (bottom-right) and
    // 225° (top-left), faint at 135° (bottom-left) and 315° (top-right). Screen-fixed, never
    // mirrored under RTL.
    val brush = Brush.sweepGradient(
        0f to mid,
        0.125f to bright,
        0.375f to faint,
        0.625f to bright,
        0.875f to faint,
        1f to mid,
        center = Offset(size.width / 2f, size.height / 2f),
    )
    translate(inset, inset) {
        drawPath(path = path, brush = brush, style = Stroke(width = width))
    }
}
