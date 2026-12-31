package dev.klarheit.launcher.model

/**
 * 011 data-model.md IconBackground: how icons with a white background are drawn.
 * Persisted by name; anything unknown or missing decodes to [ORIGINAL].
 */
enum class IconBackground {
    ORIGINAL,
    TRANSPARENT,
    DARK,
    ;

    companion object {
        val DEFAULT: IconBackground = ORIGINAL

        fun fromStored(value: String?): IconBackground =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
