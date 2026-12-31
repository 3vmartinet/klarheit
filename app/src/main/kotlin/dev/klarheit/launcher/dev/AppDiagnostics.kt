package dev.klarheit.launcher.dev

import android.os.Build
import android.os.StrictMode
import android.util.Log
import dev.klarheit.launcher.BuildConfig

/** Tagged diagnostics and a debug-only StrictMode policy. */
object AppDiagnostics {
    const val TAG = "Klarheit"

    fun log(message: String) {
        if (!BuildConfig.DEBUG) return
        Log.d(TAG, message)
    }

    fun warn(message: String, error: Throwable? = null) {
        Log.w(TAG, message, error)
    }

    fun installStrictMode() {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build(),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AppDiagnostics.log("StrictMode installed")
        }
    }
}
