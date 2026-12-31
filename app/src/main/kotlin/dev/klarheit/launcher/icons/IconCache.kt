package dev.klarheit.launcher.icons

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap

/**
 * 011 data-model.md Cached icon: a rendered tile and whether the white-background editor
 * changed it (only edited icons drop the placeholder under them, research R6).
 */
data class LoadedIcon(val bitmap: ImageBitmap, val edited: Boolean = false)

internal data class CachedIcon(val icon: LoadedIcon, val bytes: Int)

/** Bounded bitmap cache; the budget defaults to 5% of the heap. */
class IconCache(maxBytes: Int) {
    private val cache = object : LruCache<String, CachedIcon>(maxBytes.coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: CachedIcon): Int = value.bytes
    }

    fun get(key: String): LoadedIcon? = cache.get(key)?.icon

    fun put(key: String, icon: LoadedIcon, bytes: Int) {
        cache.put(key, CachedIcon(icon, bytes))
    }

    fun clear() = cache.evictAll()

    /** Number of cached icons (tests wait on it, since loads run on Dispatchers.IO). */
    internal val count: Int get() = cache.snapshot().size

    companion object {
        fun defaultMaxBytes(): Int =
            (Runtime.getRuntime().maxMemory() * 0.05).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
