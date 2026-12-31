package dev.klarheit.launcher.data.source

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/** Raised when a profile is locked; the caller must keep the previous app set. */
class ProfileLockedException(message: String) : IllegalStateException(message)

/**
 * The only source of installed apps. Uses LauncherApps, never QUERY_ALL_PACKAGES,
 * and touches the package manager only off the main thread.
 */
class LauncherAppsSource(private val context: Context) : InstalledAppsSource {
    private val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager = context.getSystemService(UserManager::class.java)

    override suspend fun installedApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val profiles = try {
            launcherApps.profiles
        } catch (error: SecurityException) {
            AppDiagnostics.log("Cannot read launcher profiles: ${error.message}")
            emptyList()
        }
        val currentUser = Process.myUserHandle()
        val result = LinkedHashMap<AppKey, InstalledApp>()
        AppDiagnostics.log("Profiles: ${profiles.size}")

        for (user in profiles) {
            if (!userManager.isUserUnlocked(user)) {
                throw ProfileLockedException("Profile ${userManager.getSerialNumberForUser(user)} is locked")
            }
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (error: IllegalStateException) {
                throw ProfileLockedException(error.message ?: "Profile unavailable")
            } catch (error: SecurityException) {
                AppDiagnostics.log("Cannot list activities for ${userManager.getSerialNumberForUser(user)}")
                continue
            }
            AppDiagnostics.log(
                "Activities for ${userManager.getSerialNumberForUser(user)}: ${activities.size}",
            )

            for (info in activities) {
                val component = info.componentName ?: continue
                val packageName = component.packageName
                val serial = userManager.getSerialNumberForUser(user)
                val key = AppKey(packageName, component.className, serial)
                if (result.containsKey(key)) continue

                val appInfo = info.applicationInfo
                val suspended = appInfo != null &&
                    (appInfo.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
                val enabled = launcherApps.isPackageEnabled(packageName, user)
                val isOtherProfile = serial != userManager.getSerialNumberForUser(currentUser)

                result[key] = InstalledApp(
                    key = key,
                    label = InstalledApp.labelOrPackage(info.label, packageName),
                    isWorkProfile = isOtherProfile,
                    isSuspended = suspended,
                    lastUpdateTime = info.firstInstallTime,
                    isEnabled = enabled,
                    canUninstall = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0,
                )
            }
        }
        result.values.toList()
    }

    /** Package and profile changes, registered only while collected. */
    override fun changes(): Flow<Unit> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) {
                AppDiagnostics.log("Change: package added $packageName")
                trySend(Unit)
            }

            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                AppDiagnostics.log("Change: package removed $packageName")
                trySend(Unit)
            }

            override fun onPackageChanged(packageName: String, user: UserHandle) {
                AppDiagnostics.log("Change: package changed $packageName")
                trySend(Unit)
            }

            override fun onPackagesAvailable(
                packageNames: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) {
                AppDiagnostics.log("Change: packages available ${packageNames.size} replacing=$replacing")
                trySend(Unit)
            }

            override fun onPackagesUnavailable(
                packageNames: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) {
                AppDiagnostics.log("Change: packages unavailable ${packageNames.size} replacing=$replacing")
                trySend(Unit)
            }

            override fun onPackagesSuspended(packageNames: Array<String>, user: UserHandle) {
                AppDiagnostics.log("Change: packages suspended ${packageNames.size}")
                trySend(Unit)
            }

            override fun onPackagesUnsuspended(packageNames: Array<String>, user: UserHandle) {
                AppDiagnostics.log("Change: packages unsuspended ${packageNames.size}")
                trySend(Unit)
            }
        }

        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                AppDiagnostics.log("Change broadcast: ${intent?.action}")
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_USER_UNLOCKED)
        }

        launcherApps.registerCallback(callback)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        awaitClose {
            launcherApps.unregisterCallback(callback)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
