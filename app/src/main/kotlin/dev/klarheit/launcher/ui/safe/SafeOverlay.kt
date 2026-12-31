package dev.klarheit.launcher.ui.safe

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.klarheit.launcher.ui.components.glassShadow
import dev.klarheit.launcher.ui.components.liquidGlass
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.components.GlassSpec
import dev.klarheit.launcher.ui.folder.FOLDER_DOTS_ROW
import dev.klarheit.launcher.ui.folder.FolderCellMetrics
import dev.klarheit.launcher.ui.folder.FolderPager
import dev.klarheit.launcher.ui.folder.safeFolder
import dev.klarheit.launcher.ui.home.HoistedWallpaper
import dev.klarheit.launcher.ui.home.LaunchOrigin

/** 010 T3: horizontal margin of the glass card, as the folder panel. */
private val PANEL_MARGIN = 28.dp

/** 010 R6: gap between the "Safe" title and the glass. */
private val TITLE_GAP = 12.dp

/** Folder interior padding: 20 dp each side, 24 dp top and bottom. */
private val INNER_H = 20.dp
private val INNER_V = 24.dp

/** 010 T5: space kept free above the title and below the panel. */
private val WINDOW_MARGIN = 16.dp

/** 010 data-model §2: fixed panel geometry for one Safe, the same locked and revealed. */
internal data class SafePanelGeometry(val metrics: FolderCellMetrics, val panelWidth: Dp, val panelHeight: Dp) {
    companion object {
        /**
         * The cell is the folder's width-based cell, capped so title + gap + panel fit the
         * window height (landscape, T5). The panel is 3 rows + the reserved dots row + padding.
         */
        fun of(windowWidth: Dp, windowHeight: Dp, titleHeight: Dp): SafePanelGeometry {
            val interiorWidth = (windowWidth - PANEL_MARGIN * 2 - INNER_H * 2).coerceAtLeast(48.dp)
            val fixed = titleHeight + TITLE_GAP + INNER_V * 2 + FOLDER_DOTS_ROW + WINDOW_MARGIN * 2
            // panel rows: 3 × (0.64 × cell + 22 dp)
            val maxCell = ((windowHeight - fixed - 66.dp) / 1.92f).coerceAtLeast(16.dp)
            val metrics = FolderCellMetrics.of(interiorWidth, maxCell)
            val gridWidth = metrics.cellWidth * 3
            return SafePanelGeometry(
                metrics = metrics,
                panelWidth = gridWidth + INNER_H * 2,
                panelHeight = metrics.cellHeight * 3 + FOLDER_DOTS_ROW + INNER_V * 2,
            )
        }
    }
}

/**
 * 010 T010 (research R6, R7): the pre-opened Safe. A full-screen scrim (`safe_panel`), the
 * "Safe" title above a fixed glass card (`safe_glass`), and either the locked glyph or the
 * real contents. While [revealed] is false nothing reads [safeKeys], [apps] or [iconLoader].
 *
 * [background] is the selected (effective) background; it drives the scrim and the backdrop.
 * [textAlpha] and [glyphAlpha] are test-only switches for the contrast and glyph checks.
 */
@Composable
fun SafeOverlay(
    revealed: Boolean,
    safeKeys: List<AppKey>?,
    apps: Map<AppKey, InstalledApp>,
    iconLoader: IconLoader,
    reducedMotion: Boolean,
    background: HomeBackground,
    hoistedWallpaper: HoistedWallpaper?,
    onTapApp: (InstalledApp, android.graphics.Rect, Long) -> Unit,
    onTapAppFrom: (InstalledApp, android.graphics.Rect, Long, LaunchOrigin, Int?) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f,
    glyphAlpha: Float = 1f,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = GlassSpec.palette(dark)
    // 010 A3/A4: Back closes a revealed Safe; a locked one consumes it so home never changes
    // behind the panel (Back on the system prompt itself still cancels the unlock).
    BackHandler(enabled = true) { if (revealed) onClose() }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.scrim(background))
            // Always enabled: the scrim takes every tap so nothing reaches the home surface.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (revealed) onClose() },
            )
            .testTag("safe_panel"),
    ) {
        val titleStyle = MaterialTheme.typography.headlineMedium
        val titleHeight = with(LocalDensity.current) { titleStyle.lineHeight.toDp() }
        val geometry = SafePanelGeometry.of(maxWidth, maxHeight, titleHeight)
        val windowPx = IntSize(constraints.maxWidth, constraints.maxHeight)
        val scrim = palette.scrim(background)
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Safe",
                // 010 R6: a contrasting shadow keeps the title legible on any wallpaper.
                style = titleStyle.copy(
                    shadow = Shadow(
                        color = palette.textShadow.copy(alpha = palette.textShadow.alpha * textAlpha),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f,
                    ),
                ),
                color = palette.text.copy(alpha = palette.text.alpha * textAlpha),
                modifier = Modifier.testTag("safe_title"),
            )
            Spacer(Modifier.height(TITLE_GAP))
            var panelBounds by remember { mutableStateOf(IntRect.Zero) }
            val backdrop = rememberGlassBackdrop(
                background = background,
                hoistedWallpaper = hoistedWallpaper,
                windowSizePx = windowPx,
                panelBounds = panelBounds,
            )
            Box(
                modifier = Modifier
                    .width(geometry.panelWidth)
                    .height(geometry.panelHeight)
                    .testTag("safe_glass")
                    .onGloballyPositioned { coordinates ->
                        val r = coordinates.boundsInRoot()
                        panelBounds = IntRect(
                            r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt(),
                        )
                    },
            ) {
                // 010 SC-004: the glass and its shadow sit in their own layer behind the
                // contents, so paging or the reveal fade redraws only the contents.
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer()
                        .glassShadow(palette)
                        .liquidGlass(palette, backdrop?.image, scrim),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(GlassSpec.CORNER_RADIUS))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(horizontal = INNER_H, vertical = INNER_V),
                ) {
                    // 010 data-model §4: the test hook for the backdrop actually drawn.
                    if (backdrop != null) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .testTag("safe_backdrop_ready")
                                .semantics {
                                    stateDescription = "${backdrop.key.background}:${backdrop.key.imageIdentity}"
                                },
                        )
                    }
                    // 010 FR-004: the body crossfades in ≤ 150 ms; under reduced motion it swaps in
                    // the same frame. (Crossfade keeps the old child composed ~100 ms past its fade.)
                    val body: @Composable (Boolean) -> Unit = { showContents ->
                        if (!showContents) {
                            SafeLockedBody(color = palette.glyph, glyphAlpha = glyphAlpha)
                        } else {
                            val folder = safeFolder(safeKeys.orEmpty())
                            FolderPager(
                                pages = folder.pages,
                                apps = apps,
                                iconLoader = iconLoader,
                                reducedMotion = reducedMotion,
                                onTapApp = onTapApp,
                                onTapAppFrom = onTapAppFrom,
                                launchOrigin = { _, _ -> LaunchOrigin.InSafe },
                                folderId = folder.id,
                                onLongPressApp = onLongPressApp,
                                emptyMessage = "No apps in Safe",
                                emptyTag = "safe_empty",
                                emptyColor = palette.text,
                                maxCellSize = geometry.metrics.cellWidth,
                                reserveDotsRow = true,
                                dotsTag = "safe_dots",
                                textAlpha = textAlpha,
                                modifier = Modifier.testTag("safe_content"),
                            )
                        }
                    }
                    // The locked body leaves composition the frame the fade completes; the contents
                    // only ever compose once revealed (S14).
                    val fade by animateFloatAsState(
                        targetValue = if (revealed) 1f else 0f,
                        animationSpec = if (reducedMotion) snap() else tween(REVEAL_MS),
                        label = "safe_reveal",
                    )
                    val progress = if (reducedMotion) (if (revealed) 1f else 0f) else fade
                    if (progress < 1f) {
                        Box(Modifier.matchParentSize().graphicsLayer { alpha = 1f - progress }) { body(false) }
                    }
                    if (revealed) {
                        Box(Modifier.matchParentSize().graphicsLayer { alpha = progress }) { body(true) }
                    }
                }
            }
        }
    }
}

/** 010 FR-004: the longest allowed reveal crossfade. */
internal const val REVEAL_MS = 150
