package dev.klarheit.launcher.model

/** A launchable installed app as resolved from the platform. */
data class InstalledApp(
    val key: AppKey,
    val label: String,
    val isWorkProfile: Boolean = false,
    val isSuspended: Boolean = false,
    val lastUpdateTime: Long = 0L,
    val isEnabled: Boolean = true,
    /**
     * 008 data-model `InstalledApp.canUninstall`: false for system apps (`FLAG_SYSTEM`, updated
     * system apps included), which cannot be uninstalled. True by default for fakes.
     */
    val canUninstall: Boolean = true,
) {
    companion object {
        /** Empty system labels fall back to the package name (data-model `InstalledApp.label`). */
        fun labelOrPackage(rawLabel: CharSequence?, packageName: String): String =
            rawLabel?.toString()?.takeIf { it.isNotBlank() } ?: packageName
    }
}
