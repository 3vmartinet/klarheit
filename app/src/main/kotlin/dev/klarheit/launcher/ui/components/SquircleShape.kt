package dev.klarheit.launcher.ui.components

import androidx.compose.ui.graphics.asComposePath
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.toPath

/**
 * iOS continuous-corner square (squircle), built from a [RoundedPolygon] with
 * radius 0.2237 × edge and corner smoothing 0.6, cached per size.
 */
@Immutable
class SquircleShape(
    private val cornerRatio: Float = 0.2237f,
    private val cornerSmoothing: Float = 0.6f,
) : Shape {
    private val cache = HashMap<Long, Path>()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, 0f, 0f))
        }
        val key = (size.width.toBits().toLong() shl 32) xor size.height.toBits().toLong()
        val path = cache.getOrPut(key) {
            val radius = size.minDimension * cornerRatio
            RoundedPolygon.rectangle(
                width = size.width,
                height = size.height,
                rounding = CornerRounding(radius, cornerSmoothing),
                centerX = size.width / 2f,
                centerY = size.height / 2f,
            ).toPath().asComposePath()
        }
        return Outline.Generic(path)
    }
}

val IosSquircle: Shape = SquircleShape()
