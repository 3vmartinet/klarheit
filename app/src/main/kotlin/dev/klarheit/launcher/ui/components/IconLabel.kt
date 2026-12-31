package dev.klarheit.launcher.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.klarheit.launcher.R

/** The classic iPhone OS label face: TeX Gyre Heros Bold, a Helvetica clone (005 R3). */
val ClassicLabelFont: FontFamily = FontFamily(Font(R.font.tex_gyre_heros_bold, FontWeight.Bold))

/**
 * Centred single-line icon label (005 contract N5/N6): Heros Bold, ellipsised,
 * always with the classic dark shadow so it stays legible on image backgrounds.
 */
@Composable
fun IconLabel(
    text: String,
    fontSizePx: Float,
    width: Dp,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
    /** 010 T003: test-only; multiplies the text and both shadow paths (0 hides the label). */
    textAlpha: Float = 1f,
) {
    val density = LocalDensity.current
    val fontSizeSp = (fontSizePx / density.density).sp
    val lineHeightSp = ((fontSizePx * 1.18f) / density.density).sp
    // Heros' natural line box is ~1.46 em; the label must occupy exactly one
    // 1.18 em line (contract N6) so the row gap below it stays equal to the
    // column gap. The glyphs are centred in that box and never clipped.
    val lineHeightDp = with(density) { lineHeightSp.toDp() }
    // 006 follow-up: the label shadow, in shares of the icon edge (label font =
    // LABEL_FONT_RATIO × icon), so it reads as the same elevation as the tile.
    val iconEdgePx = fontSizePx / IosGridMetrics.LABEL_FONT_RATIO
    val legacy = ChromeTuning.labelAlpha < 0f
    val shadowAlpha = (if (legacy) 0.55f else ChromeTuning.labelAlpha) * textAlpha
    val shadowOffsetPx = if (legacy) with(density) { 1.dp.toPx() } else iconEdgePx * ChromeTuning.labelOffset
    val shadowBlurPx = if (legacy) with(density) { 2.dp.toPx() } else iconEdgePx * ChromeTuning.labelBlur
    val baseStyle = LocalTextStyle.current.copy(
        fontFamily = ClassicLabelFont,
        fontWeight = FontWeight.Bold,
        fontSize = fontSizeSp,
        lineHeight = lineHeightSp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )
    // A text Shadow is clipped to the text bounds when the label is ellipsised, which shows as
    // a hard-edged box once the blur grows. On API 31+ the shadow is a blurred copy of the text
    // with unbounded edges instead; older versions keep the text Shadow.
    val blurredCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // 013 (research R12, contract LP1–LP4): on image backgrounds a dilated dark copy of the text (a round-
    // joined stroke), softened by a small unbounded blur, under the drop shadow; one semantics node per name.
    val halo = labelHaloEnabled(LocalLabelProtection.current, Build.VERSION.SDK_INT)
    Box(
        modifier = modifier.width(width).height(lineHeightDp),
        contentAlignment = Alignment.Center,
    ) {
        if (halo) {
            val strokePx = with(density) { ChromeTuning.haloStrokeDp.dp.toPx() }
            val sigmaPx = with(density) { ChromeTuning.haloSoftnessDp.dp.toPx() }
            val blurRadius = with(density) { ((sigmaPx - 0.5f) / 0.577f).coerceAtLeast(0f).toDp() }
            Text(
                text = text,
                modifier = Modifier
                    .width(width)
                    .wrapContentHeight(unbounded = true)
                    .blur(blurRadius, BlurredEdgeTreatment.Unbounded)
                    .testTag("label_halo")
                    .clearAndSetSemantics {},
                color = Color.Black.copy(alpha = ChromeTuning.haloAlpha * textAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                softWrap = false,
                style = baseStyle.copy(drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round)),
            )
        }
        if (blurredCopy) {
            Text(
                text = text,
                modifier = Modifier
                    .width(width)
                    .wrapContentHeight(unbounded = true)
                    .offset { IntOffset(0, shadowOffsetPx.roundToInt()) }
                    .blur(with(density) { (shadowBlurPx / 2f).toDp() }, BlurredEdgeTreatment.Unbounded)
                    .clearAndSetSemantics {},
                color = Color.Black.copy(alpha = shadowAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                softWrap = false,
                style = baseStyle,
            )
        }
        Text(
            text = text,
            modifier = Modifier
                .width(width)
                .wrapContentHeight(unbounded = true),
            color = color.copy(alpha = color.alpha * textAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            softWrap = false,
            style = if (blurredCopy) {
                baseStyle
            } else {
                baseStyle.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = shadowAlpha),
                        offset = Offset(0f, shadowOffsetPx),
                        blurRadius = shadowBlurPx,
                    ),
                )
            },
        )
    }
}
