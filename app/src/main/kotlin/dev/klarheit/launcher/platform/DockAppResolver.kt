package dev.klarheit.launcher.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Process
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import dev.klarheit.launcher.layout.DOCK_SLOTS
import dev.klarheit.launcher.model.AppKey

/** Initial dock slot categories in fixed left-to-right order (0..3). */
enum class DockCategory {
    TELEPHONE,
    SMS,
    WEB_BROWSER,
    /** 008 FR-005 (research R7): the default still-image camera, replacing the music player. */
    CAMERA,
}

/**
 * Resolves initial preferred dock apps for [DockCategory] slots using system
 * defaults first, then category-matching installed apps, mapped strictly to
 * launchable [AppKey] entries in the loaded installed-app list.
 */
open class DockAppResolver(private val context: Context) {

    open fun resolvePreferredDock(installed: List<AppKey>): List<AppKey?> {
        if (installed.isEmpty()) return List(DOCK_SLOTS) { null }
        val currentUserSerial = currentUserSerial()
        val used = HashSet<AppKey>(DOCK_SLOTS)
        return DockCategory.entries.map { category ->
            val resolved = resolveCategory(category, installed, currentUserSerial, used)
            if (resolved != null) used += resolved
            resolved
        }
    }

    private fun resolveCategory(
        category: DockCategory,
        installed: List<AppKey>,
        currentUserSerial: Long,
        used: Set<AppKey>,
    ): AppKey? {
        for (packageName in primaryDefaultPackages(category)) {
            val match = findInstalledAppKey(
                candidatePackages = setOf(packageName),
                installed = installed,
                currentUserSerial = currentUserSerial,
                used = used,
            )
            if (match != null) return match
        }
        val fallbackPackages = fallbackPackages(category)
        if (fallbackPackages.isEmpty()) return null
        return findInstalledAppKey(
            candidatePackages = fallbackPackages,
            installed = installed,
            currentUserSerial = currentUserSerial,
            used = used,
        )
    }

    private fun primaryDefaultPackages(category: DockCategory): List<String> = when (category) {
        DockCategory.TELEPHONE -> buildList {
            telecomDefaultDialer()?.let(::add)
            resolveDefaultActivityPackage(Intent(Intent.ACTION_DIAL))?.let(::add)
        }

        DockCategory.SMS -> buildList {
            defaultSmsPackage()?.let(::add)
            resolveDefaultActivityPackage(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            )?.let(::add)
        }

        DockCategory.WEB_BROWSER -> buildList {
            resolveDefaultActivityPackage(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://")),
            )?.let(::add)
        }

        DockCategory.CAMERA -> buildList {
            resolveDefaultActivityPackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))?.let(::add)
        }
    }.distinct()

    private fun fallbackPackages(category: DockCategory): Set<String> = when (category) {
        DockCategory.TELEPHONE -> queryActivityPackages(Intent(Intent.ACTION_DIAL))
        DockCategory.SMS -> (
            queryActivityPackages(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            ) + queryActivityPackages(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            )
            )

        DockCategory.WEB_BROWSER -> (
            queryActivityPackages(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            ) + queryActivityPackages(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://"))
                    .addCategory(Intent.CATEGORY_BROWSABLE),
            )
            )

        DockCategory.CAMERA -> (
            queryActivityPackages(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) +
                queryActivityPackages(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            )
    }

    private fun telecomDefaultDialer(): String? = try {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    } catch (_: SecurityException) {
        null
    }

    private fun defaultSmsPackage(): String? = try {
        Telephony.Sms.getDefaultSmsPackage(context)
    } catch (_: SecurityException) {
        null
    }

    private fun resolveDefaultActivityPackage(intent: Intent): String? {
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?: return null
        return info.nonResolverPackageName()
    }

    private fun queryActivityPackages(intent: Intent): Set<String> =
        context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.nonResolverPackageName() }
            .toSet()

    private fun currentUserSerial(): Long {
        val userManager = context.getSystemService(UserManager::class.java) ?: return 0L
        return userManager.getSerialNumberForUser(Process.myUserHandle())
    }

    private fun findInstalledAppKey(
        candidatePackages: Set<String>,
        installed: List<AppKey>,
        currentUserSerial: Long,
        used: Set<AppKey>,
    ): AppKey? {
        val currentProfileMatch = installed.firstOrNull { key ->
            key.userSerial == currentUserSerial &&
                key.packageName in candidatePackages &&
                key !in used
        }
        if (currentProfileMatch != null) return currentProfileMatch
        return installed.firstOrNull { key ->
            key.packageName in candidatePackages && key !in used
        }
    }

    private fun ResolveInfo.nonResolverPackageName(): String? {
        val activity = activityInfo ?: return null
        val pkg = activity.packageName ?: return null
        val simpleName = activity.name?.substringAfterLast('.')
        if (pkg == "android" || simpleName == "ResolverActivity") return null
        return pkg
    }
}
