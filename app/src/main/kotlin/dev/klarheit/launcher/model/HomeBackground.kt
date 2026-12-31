package dev.klarheit.launcher.model

/**
 * The user's launcher background (005 data-model.md §1). Persisted by name;
 * anything unknown or missing decodes to [BLACK].
 */
enum class HomeBackground {
    BLACK,
    IOS6,
    IOS4,
    ;

    val isImage: Boolean get() = this != BLACK

    companion object {
        val DEFAULT: HomeBackground = BLACK

        fun fromStored(value: String?): HomeBackground =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
