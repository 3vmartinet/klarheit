package dev.klarheit.launcher.ui.components

import android.os.Trace
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

private enum class GesturePhase {
    Pending,
    Cancelled,
    LongPressed,
    Dragging,
    Completed,
}

/**
 * Tap, hold-and-release menu, and 300 ms / 8 dp long-press drag in one detector.
 *
 * Uses an explicit [GesturePhase] state machine so any movement beyond touch slop
 * before the 300 ms hold threshold, any ancestor consumption (such as pager
 * swipes, boundary overscrolls, or snap-back drags), or multi-touch cancels both
 * pending tap and pending long-press recognition irreversibly.
 *
 * The long-press timer is evaluated from pointer-event timestamps rather than a
 * child coroutine: `AwaitPointerEventScope` is a restricted suspension scope, so
 * it cannot start timers. A stationary 300 ms hold is still recognised on release,
 * and the first move after the threshold arms and consumes the drag before the
 * pager can steal it.
 */
@Composable
fun Modifier.slotGestures(
    key: Any,
    enabled: Boolean = true,
    onTap: (upUptimeMs: Long) -> Unit,
    onLongPress: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onPress: () -> Unit = {},
    onPressEnd: () -> Unit = {},
): Modifier {
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    val dragSlopPx = with(LocalDensity.current) { 8.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val longPressMillis = 300L
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val holdStart by rememberUpdatedState(onHoldStart)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val dragStart by rememberUpdatedState(onDragStart)
    val dragDelta by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val press by rememberUpdatedState(onPress)
    val pressEnd by rememberUpdatedState(onPressEnd)

    return this
        .onGloballyPositioned { coordinates ->
            rootOffset = coordinates.positionInRoot()
        }
        .pointerInput(key, enabled) {
            if (!enabled) return@pointerInput
            val touchSlopPx = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val primaryPointerId = down.id
                val downPosition = down.position
                val downTimestampMs = down.uptimeMillis
                var phase = if (down.isConsumed) GesturePhase.Cancelled else GesturePhase.Pending
                var totalDisplacement = Offset.Zero
                var last = downPosition
                // 005 T2: iOS-style pressed state while the touch may still become a tap.
                var pressed = phase == GesturePhase.Pending
                if (pressed) press()
                fun releasePress() {
                    if (pressed) {
                        pressed = false
                        pressEnd()
                    }
                }

                try {
                    while (phase != GesturePhase.Cancelled && phase != GesturePhase.Completed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == primaryPointerId } ?: break
                        val elapsed = change.uptimeMillis - downTimestampMs

                        // Any additional pointer while pending cancels tap and hold detection.
                        if (phase == GesturePhase.Pending && event.changes.any { it.id != primaryPointerId }) {
                            phase = GesturePhase.Cancelled
                            break
                        }

                        // Check hold threshold before adding this event's delta so a stationary
                        // 300 ms wait followed by a drag move still arms LongPressed first.
                        if (
                            phase == GesturePhase.Pending &&
                            elapsed >= longPressMillis &&
                            !change.isConsumed &&
                            hypot(totalDisplacement.x.toDouble(), totalDisplacement.y.toDouble()) <= touchSlopPx
                        ) {
                            phase = GesturePhase.LongPressed
                            releasePress()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            holdStart()
                        }

                        val delta = change.position - last
                        last = change.position
                        totalDisplacement += delta

                        if (phase == GesturePhase.Pending) {
                            val movedPastSlop =
                                hypot(totalDisplacement.x.toDouble(), totalDisplacement.y.toDouble()) > touchSlopPx
                            if (change.isConsumed || movedPastSlop) {
                                phase = GesturePhase.Cancelled
                                break
                            }
                        }

                        if (change.changedToUpIgnoreConsumed()) {
                            when (phase) {
                                GesturePhase.Dragging -> {
                                    dragEnd()
                                    phase = GesturePhase.Completed
                                }
                                GesturePhase.LongPressed -> {
                                    longPress()
                                    phase = GesturePhase.Completed
                                }
                                GesturePhase.Pending -> {
                                    if (change.changedToUp()) {
                                        releasePress()
                                        Trace.beginSection("klarheit:tapUp")
                                        try {
                                            tap(change.uptimeMillis)
                                        } finally {
                                            Trace.endSection()
                                        }
                                        phase = GesturePhase.Completed
                                    } else {
                                        phase = GesturePhase.Cancelled
                                    }
                                }
                                GesturePhase.Cancelled, GesturePhase.Completed -> Unit
                            }
                            break
                        }

                        if (phase == GesturePhase.LongPressed &&
                            hypot(totalDisplacement.x.toDouble(), totalDisplacement.y.toDouble()) > dragSlopPx
                        ) {
                            phase = GesturePhase.Dragging
                            dragStart(rootOffset + downPosition)
                        }
                        if (phase == GesturePhase.Dragging) {
                            dragDelta(delta)
                            change.consume()
                        }
                    }
                } finally {
                    releasePress()
                    when (phase) {
                        GesturePhase.Dragging -> dragEnd()
                        GesturePhase.LongPressed -> holdEnd()
                        GesturePhase.Pending, GesturePhase.Cancelled, GesturePhase.Completed -> Unit
                    }
                }
            }
        }
}
