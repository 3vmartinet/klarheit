package dev.klarheit.launcher.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates `app/src/main/baseline-prof.txt` (T082). Run with the
 * `androidx.benchmark.enabledRules=BaselineProfile` instrumentation argument
 * against the profileable `benchmark` build type.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileBenchmark {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate(): Unit {
        ensureHomeRole()
        baselineProfileRule.collect(
            packageName = PACKAGE,
            outputFilePrefix = "klarheit",
            includeInStartupProfile = true,
        ) {
            ensureHomeRole()
            pressHome()
            device.wait(Until.hasObject(By.pkg(PACKAGE)), 5_000)
            device.waitForIdle()

            val y = device.displayHeight / 2
            val left = (device.displayWidth * 0.2f).toInt()
            val right = (device.displayWidth * 0.8f).toInt()
            repeat(4) {
                device.swipe(right, y, left, y, 120)
                device.waitForIdle()
            }
            repeat(3) {
                device.swipe(left, y, right, y, 120)
                device.waitForIdle()
            }
            device.click(device.displayWidth / 6, (device.displayHeight * 0.12f).toInt())
            device.waitForIdle()
        }
    }
}
