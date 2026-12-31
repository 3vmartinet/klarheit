package dev.klarheit.launcher.platform

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Role ownership check, request intent and the API-29-safe settings fallback. */
class RoleRequester(private val context: Context) {
    private val roleManager: RoleManager? = context.getSystemService(RoleManager::class.java)

    fun isHomeRoleHeld(): Boolean {
        val manager = roleManager ?: return false
        return manager.isRoleAvailable(RoleManager.ROLE_HOME) &&
            manager.isRoleHeld(RoleManager.ROLE_HOME)
    }

    fun requestIntent(): Intent? {
        val manager = roleManager ?: return null
        if (!manager.isRoleAvailable(RoleManager.ROLE_HOME)) return null
        return manager.createRequestRoleIntent(RoleManager.ROLE_HOME)
    }

    fun homeSettingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)
}
