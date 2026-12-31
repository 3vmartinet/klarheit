package dev.klarheit.launcher

import android.app.Application
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.di.AppContainer

class KlarheitApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppDiagnostics.installStrictMode()
        container = AppContainer(this)
        container.start()
        // 006 T016: debug builds accept a launch-strategy override over adb.
        dev.klarheit.launcher.platform.LaunchAnimator.installDebugOverride(this)
        dev.klarheit.launcher.ui.components.ChromeTuning.installDebugOverride(this)
    }
}
