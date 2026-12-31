package dev.klarheit.launcher.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import dev.klarheit.launcher.BuildConfig
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.HomeBackground

/**
 * The tunable icon and label elevation (006 IC3/IC4 follow-up). The defaults are the shipped
 * values. Debug builds can change them live for side-by-side screenshots:
 *
 * `adb shell am broadcast -a dev.klarheit.launcher.DEBUG_CHROME --ef a 0.45 --ef o 0.06
 *   --ef b 0.14 --ef la 0.8 --ef lo 0.03 --ef lb 0.04 --es bg IOS6` (`--ez reset true` restores
 *   the defaults).
 *
 * - `a`, `o`, `b`: raised shadow alpha, y offset and blur, as shares of the icon edge;
 * - `la`, `lo`, `lb`: label shadow alpha, offset and blur, also as shares of the icon edge;
 *   `la` below 0 keeps the 005 label shadow (α 0.55, 1 dp, 2 dp);
 * - `ha`, `hs`, `hb`: 013 label halo alpha, stroke width (dp) and softness σ (dp) on image backgrounds;
 *   `ha 0` shows the unprotected label;
 * - `bg`: draws this background instead of the stored one (screenshots only).
 */
object ChromeTuning {
    // Variant V2 of the 2026-12-11 elevation review (lighter, softer than the first 0.60/0.06/0.10).
    const val DEFAULT_ALPHA = 0.40f
    const val DEFAULT_OFFSET = 0.06f
    const val DEFAULT_BLUR = 0.18f
    /** The label takes the icon's elevation (variant V2); below 0 alpha means 005. */
    const val DEFAULT_LABEL_ALPHA = 0.80f
    const val DEFAULT_LABEL_OFFSET = 0.04f
    const val DEFAULT_LABEL_BLUR = 0.06f
    /** 013 (research R12, data-model.md §7): the label halo on image backgrounds, tuned with T044. */
    const val DEFAULT_HALO_ALPHA = 0.55f
    const val DEFAULT_HALO_STROKE_DP = 2.5f
    const val DEFAULT_HALO_SOFTNESS_DP = 0.75f

    var shadowAlpha by mutableFloatStateOf(DEFAULT_ALPHA)
    var shadowOffset by mutableFloatStateOf(DEFAULT_OFFSET)
    var shadowBlur by mutableFloatStateOf(DEFAULT_BLUR)
    var labelAlpha by mutableFloatStateOf(DEFAULT_LABEL_ALPHA)
    var labelOffset by mutableFloatStateOf(DEFAULT_LABEL_OFFSET)
    var labelBlur by mutableFloatStateOf(DEFAULT_LABEL_BLUR)
    var haloAlpha by mutableFloatStateOf(DEFAULT_HALO_ALPHA)
    var haloStrokeDp by mutableFloatStateOf(DEFAULT_HALO_STROKE_DP)
    var haloSoftnessDp by mutableFloatStateOf(DEFAULT_HALO_SOFTNESS_DP)
    var backgroundOverride by mutableStateOf<HomeBackground?>(null)

    /** IC4: pressed keeps the 005 ratios to the raised values (0.35/0.60, 1/3, 0.4). */
    val pressedAlpha: Float get() = shadowAlpha * (0.35f / 0.60f)
    val pressedOffset: Float get() = shadowOffset / 3f
    val pressedBlur: Float get() = shadowBlur * 0.4f

    const val DEBUG_ACTION = "dev.klarheit.launcher.DEBUG_CHROME"

    fun installDebugOverride(context: Context) {
        if (!BuildConfig.DEBUG) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getBooleanExtra("reset", false)) {
                    shadowAlpha = DEFAULT_ALPHA
                    shadowOffset = DEFAULT_OFFSET
                    shadowBlur = DEFAULT_BLUR
                    labelAlpha = DEFAULT_LABEL_ALPHA
                    labelOffset = DEFAULT_LABEL_OFFSET
                    labelBlur = DEFAULT_LABEL_BLUR
                    haloAlpha = DEFAULT_HALO_ALPHA
                    haloStrokeDp = DEFAULT_HALO_STROKE_DP
                    haloSoftnessDp = DEFAULT_HALO_SOFTNESS_DP
                    backgroundOverride = null
                }
                shadowAlpha = intent.getFloatExtra("a", shadowAlpha)
                shadowOffset = intent.getFloatExtra("o", shadowOffset)
                shadowBlur = intent.getFloatExtra("b", shadowBlur)
                labelAlpha = intent.getFloatExtra("la", labelAlpha)
                labelOffset = intent.getFloatExtra("lo", labelOffset)
                labelBlur = intent.getFloatExtra("lb", labelBlur)
                haloAlpha = intent.getFloatExtra("ha", haloAlpha)
                haloStrokeDp = intent.getFloatExtra("hs", haloStrokeDp)
                haloSoftnessDp = intent.getFloatExtra("hb", haloSoftnessDp)
                intent.getStringExtra("bg")?.let { name ->
                    backgroundOverride = HomeBackground.entries.firstOrNull { it.name == name }
                }
                AppDiagnostics.log(
                    "chrome: a=$shadowAlpha o=$shadowOffset b=$shadowBlur la=$labelAlpha lo=$labelOffset lb=$labelBlur ha=$haloAlpha hs=$haloStrokeDp hb=$haloSoftnessDp bg=$backgroundOverride",
                )
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(DEBUG_ACTION), ContextCompat.RECEIVER_EXPORTED)
    }
}
