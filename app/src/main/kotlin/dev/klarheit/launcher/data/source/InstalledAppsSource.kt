package dev.klarheit.launcher.data.source

import dev.klarheit.launcher.model.InstalledApp
import kotlinx.coroutines.flow.Flow

/**
 * The installed-app seam. Production uses [LauncherAppsSource]; tests substitute
 * a deterministic list without touching the platform.
 */
interface InstalledAppsSource {
    suspend fun installedApps(): List<InstalledApp>

    fun changes(): Flow<Unit>
}
