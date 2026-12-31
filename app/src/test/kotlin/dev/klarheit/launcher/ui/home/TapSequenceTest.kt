package dev.klarheit.launcher.ui.home

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Test

/** 008 contract rows T1–T5 (research R5). The test clock drives both the taps and the delay. */
@OptIn(ExperimentalCoroutinesApi::class)
class TapSequenceTest {

    private val scope = TestScope(StandardTestDispatcher())
    private val results = mutableListOf<Pair<TapResult, Long>>()
    private val sequence = TapSequence(timeoutMs = 300, slopPx = 100f, scope = scope) { result, lastTap ->
        results += result to lastTap
    }

    private fun now() = scope.testScheduler.currentTime

    private fun tap(x: Float = 50f, y: Float = 50f) = sequence.onTap(x, y, now())

    private fun pass(ms: Long) {
        scope.advanceTimeBy(ms)
        scope.runCurrent()
    }

    @Test
    fun `two taps give Double once, no later than the timeout after the second tap (T1)`() {
        tap()
        pass(150)
        tap()
        val secondTap = now()
        pass(299)
        assertThat(results).isEmpty()
        pass(1)
        assertThat(results).containsExactly(TapResult.Double to secondTap)
        pass(2_000)
        assertThat(results).hasSize(1)
    }

    @Test
    fun `three taps give Triple once and no Double (T2)`() {
        tap()
        pass(150)
        tap()
        pass(150)
        tap()
        val third = now()
        assertThat(results).containsExactly(TapResult.Triple to third)
        pass(2_000)
        assertThat(results).containsExactly(TapResult.Triple to third)
    }

    @Test
    fun `taps further apart than the timeout give nothing (T3)`() {
        tap()
        pass(400)
        tap()
        pass(2_000)
        assertThat(results).isEmpty()
    }

    @Test
    fun `taps further apart than the slop give nothing (T4)`() {
        tap(10f, 10f)
        pass(100)
        tap(10f, 160f)
        pass(2_000)
        assertThat(results).isEmpty()
    }

    @Test
    fun `reset restarts the sequence (T5)`() {
        tap()
        pass(100)
        tap()
        sequence.reset()
        pass(2_000)
        assertThat(results).isEmpty()

        tap()
        pass(100)
        sequence.reset()
        tap()
        pass(100)
        tap()
        pass(300)
        assertThat(results.map { it.first }).containsExactly(TapResult.Double)
    }

    @Test
    fun `a fourth quick tap starts a new sequence`() {
        repeat(3) {
            tap()
            pass(100)
        }
        tap()
        pass(2_000)
        assertThat(results.map { it.first }).containsExactly(TapResult.Triple)
    }
}
