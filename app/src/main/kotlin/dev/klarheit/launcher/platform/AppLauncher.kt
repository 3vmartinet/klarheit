package dev.klarheit.launcher.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Trace
import android.os.UserManager
import android.view.View
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.InstalledApp

sealed interface LaunchResult {
    data object Success : LaunchResult

    data class Failure(val reason: String) : LaunchResult
}

/**
 * Where a launch starts on screen (005 contract T4): the launcher's root view and
 * the tapped icon tile's bounds relative to it (from `positionInWindow`).
 */
data class LaunchSource(val view: View, val boundsInView: Rect)

/** The seam that keeps launch/app-info/uninstall testable with a fake. */
interface AppLauncher {
    fun launch(app: InstalledApp, source: LaunchSource? = null): LaunchResult

    fun openAppInfo(app: InstalledApp): LaunchResult

    fun requestUninstall(app: InstalledApp): LaunchResult
}

class LauncherAppsAppLauncher(
    private val context: Context,
    /** 006 contract L4: no zoom when the system turned animations off. */
    private val motionSettings: MotionSettings = SystemMotionSettings(context.contentResolver),
) : AppLauncher {
    private val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager = context.getSystemService(UserManager::class.java)

    override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult = withUser(app) { user ->
        val component = ComponentName(app.key.packageName, app.key.className)
        Trace.beginSection("klarheit:startMainActivity")
        try {
            // 006 research §R1: the strategy decides the start path and its options.
            LaunchAnimator.launch(launcherApps, component, user, source, motionSettings)
        } finally {
            Trace.endSection()
        }
    }

    override fun openAppInfo(app: InstalledApp): LaunchResult = withUser(app) { user ->
        val component = ComponentName(app.key.packageName, app.key.className)
        launcherApps.startAppDetailsActivity(component, user, Rect(), null)
    }

    override fun requestUninstall(app: InstalledApp): LaunchResult = try {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.key.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        LaunchResult.Success
    } catch (error: Exception) {
        AppDiagnostics.log("Uninstall request failed: ${error.message}")
        LaunchResult.Failure(error.message ?: "Uninstall unavailable")
    }

    private inline fun withUser(app: InstalledApp, block: (android.os.UserHandle) -> Unit): LaunchResult {
        val user = userManager.getUserForSerialNumber(app.key.userSerial)
            ?: return LaunchResult.Failure("Profile unavailable")
        return try {
            block(user)
            LaunchResult.Success
        } catch (error: Exception) {
            AppDiagnostics.log("Platform action failed for ${app.key.stableId}: ${error.message}")
            LaunchResult.Failure(error.message ?: "Action failed")
        }
    }
}
