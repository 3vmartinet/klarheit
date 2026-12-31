package dev.klarheit.launcher.di

import android.content.Context
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.SettingsRepository
import dev.klarheit.launcher.data.source.LauncherAppsSource
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LauncherAppsAppLauncher
import dev.klarheit.launcher.platform.MotionSettings
import dev.klarheit.launcher.platform.SystemMotionSettings
import dev.klarheit.launcher.platform.RoleRequester

/** Manual constructor injection; no DI framework is justified at this size. */
class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext

    val layoutRepository = LayoutRepository(applicationContext)
    val settingsRepository = SettingsRepository(applicationContext)
    val installedAppsRepository =
        InstalledAppsRepository(LauncherAppsSource(applicationContext))
    val iconLoader = IconLoader(applicationContext)
    /** 006 (contract L4, R4): read on every use, never cached. */
    val motionSettings: MotionSettings = SystemMotionSettings(applicationContext.contentResolver)
    val appLauncher: AppLauncher = LauncherAppsAppLauncher(applicationContext, motionSettings)
    val dockAppResolver = DockAppResolver(applicationContext)
    val roleRequester = RoleRequester(applicationContext)

    fun start() {
        installedAppsRepository.start()
    }
}
