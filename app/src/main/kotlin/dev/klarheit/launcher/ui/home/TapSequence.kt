package dev.klarheit.launcher.ui.home

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** 008 research R5: what a run of quick taps on empty space amounts to. */
enum class TapResult { Double, Triple }

/**
 * 008 research R5: a pure classifier for taps on empty space.
 *
 * A tap joins the current run when it comes within [timeoutMs] of the previous tap and within
 * [slopPx] of the run's first tap; otherwise it starts a new run. The third tap of a run emits
 * [TapResult.Triple] at once. Two taps emit [TapResult.Double] only once the rest of the window
 * has passed with no third tap, so a triple tap never also scrolls. [onResult] receives the
 * result and the uptime of the run's last tap. No Android types: the caller passes the time.
 */
class TapSequence(
    private val timeoutMs: Long,
    private val slopPx: Float,
    private val scope: CoroutineScope,
    private val onResult: (TapResult, Long) -> Unit,
) {
    private var count = 0
    private var firstX = 0f
    private var firstY = 0f
    private var lastTapAt = 0L
    private var pendingDouble: Job? = null

    fun onTap(x: Float, y: Float, uptimeMillis: Long) {
        val joins = count > 0 &&
            uptimeMillis - lastTapAt <= timeoutMs &&
            hypot(x - firstX, y - firstY) <= slopPx
        if (!joins) {
            reset()
            firstX = x
            firstY = y
        }
        count++
        lastTapAt = uptimeMillis
        when (count) {
            2 -> {
                pendingDouble?.cancel()
                pendingDouble = scope.launch {
                    delay(timeoutMs)
                    val at = lastTapAt
                    reset()
                    onResult(TapResult.Double, at)
                }
            }

            3 -> {
                reset()
                onResult(TapResult.Triple, uptimeMillis)
            }
        }
    }

    /** Forget the current run (FR-003: something else became active). */
    fun reset() {
        pendingDouble?.cancel()
        pendingDouble = null
        count = 0
    }
}
