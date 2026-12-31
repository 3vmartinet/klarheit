package dev.klarheit.launcher.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.icons.IconRimTone
import dev.klarheit.launcher.icons.IconRimToneDetector
import kotlin.math.roundToInt
import dev.klarheit.launcher.model.InstalledApp

@Composable
fun AppIcon(
    app: InstalledApp,
    iconEdge: Dp,
    iconSizePx: Int,
    cellWidth: Dp,
    fontSizePx: Float,
    iconLoader: IconLoader,
    showLabel: Boolean = true,
    labelColor: Color = MaterialTheme.colorScheme.onBackground,
    editMode: Boolean = false,
    reducedMotion: Boolean = false,
    onClick: (sourceBounds: android.graphics.Rect, upUptimeMs: Long) -> Unit,
    onLongPress: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    /**
     * 006 T020: when set, taps (gesture and TalkBack) call this instead of [onClick], with the
     * average colour of the loaded icon bitmap (null while it is not loaded yet).
     */
    onClickWithColor: ((sourceBounds: android.graphics.Rect, upUptimeMs: Long, iconColor: Int?) -> Unit)? = null,
    /**
     * 008 T026 (research R4, contract R4): bounce once (1.0 → 1.12 → 1.0 over 300 ms) when the
     * app this icon launched shows home again, then call [onBounceFinished].
     */
    bounce: Boolean = false,
    onBounceFinished: () -> Unit = {},
    /** 010 T003: test-only; passed to [IconLabel] (0 hides the label and its shadow). */
    textAlpha: Float = 1f,
) {
    val state = rememberJiggle(editMode && !reducedMotion)
    val bounceScale = remember { Animatable(1f) }
    val bounceDone by rememberUpdatedState(onBounceFinished)
    LaunchedEffect(bounce) {
        if (!bounce) return@LaunchedEffect
        if (!reducedMotion) {
            bounceScale.animateTo(BOUNCE_PEAK, tween(BOUNCE_HALF_MS, easing = FastOutSlowInEasing))
            bounceScale.animateTo(1f, tween(BOUNCE_HALF_MS, easing = FastOutSlowInEasing))
        }
        bounceScale.snapTo(1f)
        bounceDone()
    }
    // 011 research R5: null style = the saved choice is not read yet, so nothing loads (no flash).
    val iconStyle = LocalIconStyle.current?.effectiveFor(app)
    val loaded by produceState(
        initialValue = iconStyle?.let { iconLoader.cached(app, iconSizePx, it) },
        app.key,
        app.lastUpdateTime,
        iconSizePx,
        iconStyle?.cacheKeyPart,
        iconStyle == null,
    ) {
        if (iconStyle != null) value = iconLoader.load(app, iconSizePx, iconStyle)
    }
    val icon = loaded?.bitmap
    // A white glass rim is invisible on white/very light icons, so those switch to a dark rim.
    val rimTone = remember(icon) {
        icon?.let(IconRimToneDetector::forBitmap) ?: IconRimTone.Light
    }
    val click: (android.graphics.Rect, Long) -> Unit = { bounds, uptime ->
        val withColor = onClickWithColor
        if (withColor != null) withColor(bounds, uptime, icon?.let(::averageColor)) else onClick(bounds, uptime)
    }
    val description = remember(app.label, app.isWorkProfile) {
        if (app.isWorkProfile) "${app.label}, work profile" else app.label
    }
    // 005 T4: the tile's window bounds become the launch animation's origin.
    var tileBounds by remember { mutableStateOf(android.graphics.Rect()) }
    var pressState by remember { mutableStateOf(IconPressState.Raised) }
    // 006 US3: shadow, rim and gloss dimming follow the press (contract IC1–IC5).
    val chrome = rememberIconChrome(pressState, reducedMotion)
    val iconEdgePx = with(LocalDensity.current) { iconEdge.toPx() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(cellWidth),
    ) {
        Box(
            modifier = Modifier
                .size(iconEdge)
                .graphicsLayer {
                    rotationZ = state
                    scaleX = bounceScale.value
                    scaleY = bounceScale.value
                    alpha = if (app.isSuspended) 0.4f else 1f
                    // 006 T025: alpha without an offscreen layer, so the shadow is not clipped.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                // 006 T025: before the clip, or the shadow is clipped away.
                .iconChrome(iconEdgePx, chrome, rimTone)
                .clip(IosSquircle)
                // 011 research R6: only icons whose white was replaced drop the placeholder.
                .background(if (loaded?.edited == true) Color.Transparent else placeholderColor(app.key.packageName))
                .onGloballyPositioned { coordinates ->
                    val origin = coordinates.positionInWindow()
                    tileBounds = android.graphics.Rect(
                        origin.x.roundToInt(),
                        origin.y.roundToInt(),
                        (origin.x + coordinates.size.width).roundToInt(),
                        (origin.y + coordinates.size.height).roundToInt(),
                    )
                }
                .testTag("icon_${app.key.stableId}")
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    role = Role.Button
                    onClick(label = app.label) {
                        // TalkBack path (004 G9): same bounds, uptime now, same guard.
                        click(android.graphics.Rect(tileBounds), SystemClock.uptimeMillis())
                        true
                    }
                }
                .slotGestures(
                    key = app.key.stableId,
                    onTap = { upUptimeMs -> click(android.graphics.Rect(tileBounds), upUptimeMs) },
                    onPress = { pressState = IconPressState.Pressed },
                    onPressEnd = { pressState = IconPressState.Raised },
                    onLongPress = onLongPress,
                    onHoldStart = onHoldStart,
                    onHoldEnd = onHoldEnd,
                    onDragStart = onDragStart,
                    onDrag = onDrag,
                    onDragEnd = onDragEnd,
                ),
        ) {
            val bitmap = icon
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Gloss only on active, loaded icons; never on suspended apps or
                // placeholders (003 FR-008).
                if (!app.isSuspended) GlossyOverlay(alpha = chrome.glossAlpha)
            } else {
                Text(
                    text = app.label.firstOrNull()?.uppercase() ?: "?",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = (iconEdge.value * 0.36f).sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (pressState == IconPressState.Pressed) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = IosGridMetrics.PRESSED_SCRIM_ALPHA))
                        .testTag("pressed_${app.key.stableId}"),
                )
            }
            if (app.isWorkProfile) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(IosGridMetrics.LABEL_GAP_DP.dp))
            IconLabel(
                text = app.label,
                fontSizePx = fontSizePx,
                width = cellWidth,
                color = labelColor,
                textAlpha = textAlpha,
                modifier = Modifier.alpha(if (app.isSuspended) 0.6f else 1f),
            )
        }
    }
}

/** 006 (data-model `LaunchRecord.iconColor`): the ARGB average of an icon, via a 1 × 1 scale. */
internal fun averageColor(bitmap: ImageBitmap): Int {
    val source = bitmap.asAndroidBitmap()
    val one = android.graphics.Bitmap.createScaledBitmap(source, 1, 1, true)
    return one.getPixel(0, 0).also { if (one !== source) one.recycle() } or 0xFF000000.toInt()
}

@Composable
internal fun rememberJiggle(active: Boolean): Float {
    if (!active) return 0f
    val transition = rememberInfiniteTransition(label = "jiggle")
    val rotation by transition.animateFloat(
        initialValue = -1.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(160),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rotation",
    )
    return rotation
}

@Composable
fun MissingAppIcon(
    iconEdge: Dp,
    cellWidth: Dp,
    fontSizePx: Float,
    showLabel: Boolean = true,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val iconEdgePx = with(LocalDensity.current) { iconEdge.toPx() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(cellWidth),
    ) {
        Box(
            modifier = Modifier
                .size(iconEdge)
                // 006 T025: no gestures, so always raised.
                .iconChrome(iconEdgePx, IconChromeState.Raised)
                .clip(IosSquircle)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .alpha(0.7f),
        ) {
            Text(
                text = "?",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = (iconEdge.value * 0.36f).sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(IosGridMetrics.LABEL_GAP_DP.dp))
            IconLabel(
                text = "",
                fontSizePx = fontSizePx,
                width = cellWidth,
                color = labelColor,
            )
        }
    }
}

/** 008 research R4: the return bounce peaks at 1.12 (≤ 1.15) and lasts 2 × 150 ms (≤ 400 ms). */
private const val BOUNCE_PEAK = 1.12f
private const val BOUNCE_HALF_MS = 150
