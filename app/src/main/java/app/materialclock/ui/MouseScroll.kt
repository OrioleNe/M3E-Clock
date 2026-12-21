package app.materialclock.ui

import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Makes a horizontally scrolling container usable with a mouse.
 *
 * Compose's own scrolling ignores a mouse *drag* (it is meant for touch) and only turns the wheel
 * into movement along the container's own axis, so the ordinary vertical wheel does nothing on a
 * row that scrolls sideways. This adds both: the wheel scrolls the row, and click-and-drag
 * scrolls it with the same momentum a finger flick has. Touch input is left alone.
 */
@Composable
fun Modifier.mouseScrollable(state: ScrollableState): Modifier {
    val scope = rememberCoroutineScope()
    return this
        .pointerInput(state) {
            val wheelStep = 64.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Scroll) {
                        val delta = event.changes.first().scrollDelta
                        val amount = delta.y + delta.x
                        if (amount != 0f) {
                            state.dispatchRawDelta(amount * wheelStep)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        }
        .pointerInput(state) {
            var fling: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type != PointerType.Mouse) return@awaitEachGesture
                fling?.cancel()
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                if (slop != null) {
                    horizontalDrag(slop.id) { change ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        state.dispatchRawDelta(-change.positionChange().x)
                        change.consume()
                    }
                    val velocity = tracker.calculateVelocity().x
                    if (abs(velocity) > 50f) {
                        fling = scope.launch {
                            var last = 0f
                            animateDecay(0f, -velocity, FloatExponentialDecaySpec(frictionMultiplier = 1.2f)) { value, _ ->
                                state.dispatchRawDelta(value - last)
                                last = value
                            }
                        }
                    }
                }
            }
        }
}
