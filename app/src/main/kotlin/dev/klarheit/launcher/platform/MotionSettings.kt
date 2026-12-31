package dev.klarheit.launcher.platform

import android.content.ContentResolver
import android.provider.Settings

/**
 * 006 (contract L4, R4): whether the system has turned animations off. Read on
 * every call, never cached, so a change in Developer options applies at once.
 */
fun interface MotionSettings {
    fun animationsOff(): Boolean
}

/** Reads the global animator and transition scales; either at 0 means "off". */
class SystemMotionSettings(private val resolver: ContentResolver) : MotionSettings {
    override fun animationsOff(): Boolean =
        scale(Settings.Global.ANIMATOR_DURATION_SCALE) == 0f ||
            scale(Settings.Global.TRANSITION_ANIMATION_SCALE) == 0f

    private fun scale(name: String): Float = Settings.Global.getFloat(resolver, name, 1f)
}
