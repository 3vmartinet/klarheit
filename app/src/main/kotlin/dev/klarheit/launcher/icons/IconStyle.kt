package dev.klarheit.launcher.icons

import androidx.compose.runtime.Immutable
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.model.InstalledApp

/**
 * 011 data-model.md IconStyle: the icon background choice plus the system dark color it
 * resolves to. [cacheKeyPart] is empty for [IconBackground.ORIGINAL], so Original icons keep
 * today's cache keys and pixels (research R5).
 */
@Immutable
data class IconStyle(
    val background: IconBackground,
    val darkArgb: Int = FullBleedIconRenderer.DARK_NEUTRAL_PLATE,
) {
    val cacheKeyPart: String
        get() = when (background) {
            IconBackground.ORIGINAL -> ""
            IconBackground.TRANSPARENT -> "t"
            IconBackground.DARK -> "d" + Integer.toHexString(darkArgb)
        }

    /** Suspended apps always keep their Original look (spec edge case). */
    fun effectiveFor(app: InstalledApp): IconStyle = if (app.isSuspended) ORIGINAL else this

    companion object {
        val ORIGINAL = IconStyle(IconBackground.ORIGINAL)
    }
}
