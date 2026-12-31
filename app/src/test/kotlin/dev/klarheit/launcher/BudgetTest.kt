package dev.klarheit.launcher

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.icons.IconCache
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.SnapshotCodec
import dev.klarheit.launcher.model.AppKey
import org.junit.Test

/** T087: the two budgets from plan.md are enforced by tests, not by convention. */
class BudgetTest {

    @Test
    fun aHundredAppSnapshotStaysUnder64Kilobytes() {
        val keys = (0 until 100).map { index ->
            val packageName = "com.example.with.a.deliberately.long.package.name.$index"
            AppKey(
                packageName = packageName,
                className = "$packageName.AVeryLongActivityNameForBudgetTesting",
                userSerial = 0,
            )
        }
        val snapshot = SnapshotCodec.fromRuntime(
            layout = LayoutEngine.initialise(keys),
            appVersion = "1.0",
            savedAtEpochMillis = 1_796_000_000_000L,
        )
        val bytes = SnapshotCodec.encode(snapshot).encodeToByteArray().size
        assertThat(bytes).isAtMost(64 * 1024)
    }

    @Test
    fun theIconCacheBudgetIsFivePercentOfTheHeap() {
        val fivePercent = (Runtime.getRuntime().maxMemory() * 0.05).toLong()
        assertThat(IconCache.defaultMaxBytes().toLong()).isAtMost(fivePercent)
    }
}
