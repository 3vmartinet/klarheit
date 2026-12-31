package dev.klarheit.launcher

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.unit.IntSize
import android.content.pm.LauncherApps
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.ui.home.HomeRoute
import dev.klarheit.launcher.ui.home.HomeViewModel
import dev.klarheit.launcher.ui.home.SafeUnlockDriver
import dev.klarheit.launcher.platform.PlatformSafeAuthenticator
import dev.klarheit.launcher.ui.theme.KlarheitTheme

/**
 * Single-activity home shell. Widget pin requests are declined silently and no
 * other intent is turned into an action (contracts/platform-contract.md §4).
 */
class MainActivity : ComponentActivity() {

    private val container
        get() = (application as KlarheitApplication).container

    private val viewModel by viewModels<HomeViewModel> {
        HomeViewModel.factory(
            layoutRepository = container.layoutRepository,
            installedAppsRepository = container.installedAppsRepository,
            appLauncher = container.appLauncher,
            dockAppResolver = container.dockAppResolver,
            settingsRepository = container.settingsRepository,
            motionSettings = container.motionSettings,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isDefaultLauncher = container.roleRequester.isHomeRoleHeld()
        applySystemBarStyle(isDefaultLauncher)
        handleIntent(intent)
        viewModel.onRoleChecked(isDefaultLauncher)
        // 008 research R2: the activity, not the view model, runs the Safe unlock prompt.
        SafeUnlockDriver(this, viewModel, PlatformSafeAuthenticator(this))
        setContent {
            KlarheitTheme {
                val state = viewModel.state.collectAsStateWithLifecycle().value
                LaunchedEffect(state.isDefaultLauncher) {
                    applySystemBarStyle(state.isDefaultLauncher)
                }
                HomeRoute(
                    state = state,
                    viewModel = viewModel,
                    roleRequester = container.roleRequester,
                    iconLoader = container.iconLoader,
                )
            }
        }
    }

    private fun applySystemBarStyle(isDefaultLauncher: Boolean) {
        val style = if (isDefaultLauncher) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onRoleChecked(container.roleRequester.isHomeRoleHeld())
    }

    /** 006 research §R2: the launcher is visible again; play the return card if a launch is pending. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppDiagnostics.log("return: window focus")
            viewModel.onLauncherVisible(IntSize(window.decorView.width, window.decorView.height))
        }
    }

    /** 006: rotation and similar are handled here (manifest configChanges); stored icon bounds go stale. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppDiagnostics.log("return: configuration changed")
        viewModel.onConfigurationChanged()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET,
            LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT,
            -> Unit // Declined: no widget or shortcut is added, no dialog appears.
        }
    }
}
