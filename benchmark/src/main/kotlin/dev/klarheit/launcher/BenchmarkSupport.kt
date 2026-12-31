package dev.klarheit.launcher.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

const val PACKAGE = "dev.klarheit.launcher"

/**
 * The benchmark task reinstalls the target app, which can clear its default
 * home role. Grant it again so `pressHome()` reaches the launcher under test.
 */
fun ensureHomeRole(device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())) {
    val holders = device.executeShellCommand("cmd role get-role-holders android.app.role.HOME")
    if (PACKAGE !in holders) {
        device.executeShellCommand("cmd role add-role-holder android.app.role.HOME $PACKAGE")
    }
    if (startHome(device)) return
    // A killed home process leaves ActivityManager with a resumed task whose
    // process is gone. Re-sending the home intent is then answered with
    // START_DELIVERED_TO_TOP and nothing is drawn, so clear the task record
    // with a force-stop before retrying.
    device.executeShellCommand("am force-stop $PACKAGE")
    check(startHome(device)) { "launcher did not reach the foreground" }
}

/** Sends the home intent and reports whether the launcher's window appeared. */
fun startHome(device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())): Boolean {
    device.executeShellCommand(
        "am start -a android.intent.action.MAIN -c android.intent.category.HOME",
    )
    val visible = device.wait(Until.hasObject(By.pkg(PACKAGE)), 8_000)
    device.waitForIdle()
    return visible
}
