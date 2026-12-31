package dev.klarheit.launcher.ui.home

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import dev.klarheit.launcher.R
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.ui.theme.HomeBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** The bundled artwork for an image background, or null for Black (data-model.md §1). */
@DrawableRes
fun HomeBackground.drawableRes(): Int? = when (this) {
    HomeBackground.BLACK -> null
    HomeBackground.IOS6 -> R.drawable.wallpaper_ios6
    HomeBackground.IOS4 -> R.drawable.wallpaper_ios4
}

/**
 * 010 T002 (research R4): a decoded wallpaper paired with the background it was decoded for.
 * [image] is null for `BLACK` and while a decode is still running.
 */
@Immutable
data class HoistedWallpaper(val background: HomeBackground, val image: ImageBitmap?)

/**
 * 010 T002: decodes [background] once for a [targetW] × [targetH] px window, off the main
 * thread. The previous pair stays until the new decode finishes (never a blank frame).
 */
@Composable
fun rememberWallpaper(background: HomeBackground, targetW: Int, targetH: Int): HoistedWallpaper {
    val resources = LocalContext.current.resources
    val wallpaper by produceState(HoistedWallpaper(background, null), background, targetW, targetH) {
        val res = background.drawableRes()
        value = if (res == null) {
            HoistedWallpaper(background, null)
        } else {
            val image = withContext(Dispatchers.IO) {
                runCatching { decodeForWindow(resources, res, targetW, targetH) }
                    .onFailure { AppDiagnostics.log("Wallpaper decode failed: ${it.message}") }
                    .getOrNull()
            }
            HoistedWallpaper(background, image)
        }
    }
    return wallpaper
}

/**
 * Full-screen, fixed launcher background (005 contract B1–B5). Black is drawn
 * at once; wallpapers decode off the main thread, downsampled to the window,
 * and replace the black only when ready (never a blank white frame).
 */
@Composable
fun HomeBackgroundLayer(background: HomeBackground, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val targetW = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
        val targetH = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
        HomeBackgroundLayer(background, rememberWallpaper(background, targetW, targetH))
    }
}

/** 010 T002: draws an already decoded [wallpaper]; never decodes. */
@Composable
fun HomeBackgroundLayer(
    background: HomeBackground,
    wallpaper: HoistedWallpaper,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(HomeBlack)) {
        if (background.drawableRes() == null) return@Box
        wallpaper.image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().testTag("home_background_ready"),
            )
        }
    }
}

/** Decodes with inSampleSize so the bitmap still covers [targetW] × [targetH] when cropped. */
internal fun decodeForWindow(resources: Resources, @DrawableRes res: Int, targetW: Int, targetH: Int): ImageBitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, res, bounds)
    // Size the image must keep so a centre crop still covers the window.
    val coverScale = max(targetW.toFloat() / bounds.outWidth, targetH.toFloat() / bounds.outHeight)
    val needW = ceil(bounds.outWidth * coverScale).toInt()
    val needH = ceil(bounds.outHeight * coverScale).toInt()
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= needW && bounds.outHeight / (sample * 2) >= needH) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeResource(resources, res, options).asImageBitmap()
}

/** A small preview of [background] for the picker (black box for Black). */
@Composable
fun BackgroundThumbnail(background: HomeBackground, modifier: Modifier = Modifier) {
    Box(modifier.background(HomeBlack)) {
        HomeBackgroundLayer(background, Modifier.fillMaxSize())
    }
}
