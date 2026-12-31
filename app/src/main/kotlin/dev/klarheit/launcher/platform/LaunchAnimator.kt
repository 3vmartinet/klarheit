package dev.klarheit.launcher.platform

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.os.UserHandle
import androidx.core.content.ContextCompat
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.BuildConfig

/**
 * 006 research §R1: how an app window is opened so it grows from the tapped icon.
 *
 * - [LaunchStrategy.S1]: direct `Activity.startActivity` with `makeScaleUpAnimation`.
 * - [LaunchStrategy.S2]: the same start with `makeClipRevealAnimation`.
 * - [LaunchStrategy.S3]: `makeCustomAnimation` with the nearest generated pivot resource.
 * - [LaunchStrategy.LEGACY]: the 005 path, `LauncherApps.startMainActivity` with scale-up
 *   options (Android 17 ignores them and plays the system slide).
 *
 * Work-profile apps always go through `LauncherApps.startMainActivity`, with the same options.
 */
enum class LaunchStrategy { S1, S2, S3, LEGACY }

object LaunchAnimator {

    /**
     * The T016 spike (research §R1 "Spike result", 2026-12-11): on Android 17 the shell plays its
     * default open transition for every launch from this launcher, whatever the options
     * (S1, S2 and S3 alike), so the 005 path is kept (S4). S1 stays the choice on SDK ≤ 32,
     * where scale-up from the calling activity is honoured.
     */
    val DEFAULT: LaunchStrategy =
        if (android.os.Build.VERSION.SDK_INT <= 32) LaunchStrategy.S1 else LaunchStrategy.LEGACY

    /** Debug builds only: set over adb, see [installDebugOverride]. */
    @Volatile
    var debugOverride: LaunchStrategy? = null
        private set

    val current: LaunchStrategy get() = debugOverride ?: DEFAULT

    const val DEBUG_ACTION = "dev.klarheit.launcher.DEBUG_LAUNCH_STRATEGY"

    /**
     * Debug builds only: `adb shell am broadcast -a dev.klarheit.launcher.DEBUG_LAUNCH_STRATEGY
     * --es s S1` picks a strategy for the spike recordings; `--es s default` clears it.
     */
    fun installDebugOverride(context: Context) {
        if (!BuildConfig.DEBUG) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val name = intent.getStringExtra("s")
                debugOverride = LaunchStrategy.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                AppDiagnostics.log("Launch strategy override: ${debugOverride ?: "default ($DEFAULT)"}")
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DEBUG_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    /**
     * Side-effect free options for [strategy], or null when animations are off (contract L4)
     * or there are no usable tile bounds. S1 and S2 need [LaunchSource.view].
     */
    fun options(source: LaunchSource?, strategy: LaunchStrategy, motion: MotionSettings): ActivityOptions? {
        if (motion.animationsOff()) return null
        if (source == null) return null
        val bounds = source.boundsInView
        if (bounds.isEmpty) return null
        return runCatching {
            when (strategy) {
                LaunchStrategy.S1, LaunchStrategy.LEGACY -> ActivityOptions.makeScaleUpAnimation(
                    source.view,
                    bounds.left,
                    bounds.top,
                    bounds.width(),
                    bounds.height(),
                )

                LaunchStrategy.S2 -> ActivityOptions.makeClipRevealAnimation(
                    source.view,
                    bounds.left,
                    bounds.top,
                    bounds.width(),
                    bounds.height(),
                )

                LaunchStrategy.S3 -> {
                    val enter = pivotAnimation(source)
                    val exit = animId(source, "launch_zoom_exit_hold")
                    if (enter == 0 || exit == 0) {
                        null
                    } else {
                        ActivityOptions.makeCustomAnimation(source.view.context, enter, exit)
                    }
                }
            }
        }.getOrNull()
    }

    /** Starts [component] for [user] with the current strategy. Throws on failure. */
    fun launch(
        launcherApps: LauncherApps,
        component: ComponentName,
        user: UserHandle,
        source: LaunchSource?,
        motion: MotionSettings,
        strategy: LaunchStrategy = current,
    ) {
        val sourceBounds = source?.let(::screenBounds)
        val options = options(source, strategy, motion)?.toBundle()
        val activity = source?.view?.context?.findActivity()
        val direct = strategy != LaunchStrategy.LEGACY && user == Process.myUserHandle() && activity != null
        if (direct) {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            intent.sourceBounds = sourceBounds
            activity!!.startActivity(intent, options)
        } else {
            launcherApps.startMainActivity(component, user, sourceBounds ?: Rect(), options)
        }
    }

    private fun screenBounds(source: LaunchSource): Rect {
        val location = IntArray(2)
        source.view.getLocationOnScreen(location)
        return Rect(source.boundsInView).apply { offset(location[0], location[1]) }
    }

    /** S3: the generated `launch_zoom_cXX_rYY` resource nearest to the icon centre (9 × 20 grid). */
    private fun pivotAnimation(source: LaunchSource): Int {
        val view = source.view
        if (view.width <= 0 || view.height <= 0) return 0
        val bounds = source.boundsInView
        val column = ((bounds.exactCenterX() / view.width) * PIVOT_COLUMNS).toInt().coerceIn(0, PIVOT_COLUMNS - 1)
        val row = ((bounds.exactCenterY() / view.height) * PIVOT_ROWS).toInt().coerceIn(0, PIVOT_ROWS - 1)
        return animId(source, "launch_zoom_c%02d_r%02d".format(column, row))
    }

    /** Generated resources are looked up by name, so builds without them (S1/S2) still compile. */
    @Suppress("DiscouragedApi")
    private fun animId(source: LaunchSource, name: String): Int =
        source.view.resources.getIdentifier(name, "anim", source.view.context.packageName)

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private const val PIVOT_COLUMNS = 9
    private const val PIVOT_ROWS = 20
}
