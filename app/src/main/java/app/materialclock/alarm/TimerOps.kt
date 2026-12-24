package app.materialclock.alarm

import android.content.Context
import android.os.SystemClock
import app.materialclock.core.ClockTimer
import app.materialclock.core.TimerState
import app.materialclock.data.ClockStore

/**
 * Every change to a timer, shared by the screen and the notification buttons so the two cannot
 * drift apart.
 */
object TimerOps {

    /** Tapping the dial: pause, resume, start again, or stop the ringing. */
    suspend fun toggle(context: Context, id: Long) = change(context, id) { t ->
        val now = SystemClock.elapsedRealtime()
        when (t.state) {
            TimerState.RUNNING -> t.copy(state = TimerState.PAUSED, pausedRemaining = t.remaining(now))
            TimerState.FINISHED -> t.rewound()
            else -> t.copy(state = TimerState.RUNNING, deadlineElapsedMillis = now + t.pausedRemaining.toMillis())
        }
    }

    suspend fun addMinute(context: Context, id: Long) = change(context, id) { t ->
        val minute = java.time.Duration.ofMinutes(1)
        when (t.state) {
            TimerState.RUNNING -> t.copy(
                total = t.total.plus(minute),
                deadlineElapsedMillis = t.deadlineElapsedMillis + minute.toMillis(),
            )
            // A finished timer starts over with one minute.
            TimerState.FINISHED -> t.copy(
                total = minute,
                state = TimerState.RUNNING,
                deadlineElapsedMillis = SystemClock.elapsedRealtime() + minute.toMillis(),
            )
            else -> t.copy(total = t.total.plus(minute), pausedRemaining = t.pausedRemaining.plus(minute))
        }
    }

    suspend fun rename(context: Context, id: Long, label: String) = change(context, id) { it.copy(label = label) }

    /** Starts a new timer; used by the home-screen widget. */
    suspend fun start(context: Context, seconds: Long) {
        if (seconds <= 0) return
        val store = ClockStore(context)
        val length = java.time.Duration.ofSeconds(seconds)
        val t = ClockTimer(
            id = store.nextId(),
            label = "",
            total = length,
            state = TimerState.RUNNING,
            deadlineElapsedMillis = SystemClock.elapsedRealtime() + length.toMillis(),
        )
        store.editTimers { it + t }
        TimerScheduler.sync(context, t)
    }

    /** Focus and break steps one after another; each hand-over rings briefly, the last one rings for real. */
    suspend fun startRoutine(context: Context, steps: List<Int>) {
        if (steps.isEmpty()) return
        val store = ClockStore(context)
        val first = java.time.Duration.ofSeconds(steps[0].toLong())
        val t = ClockTimer(
            id = store.nextId(),
            label = "",
            total = first,
            state = TimerState.RUNNING,
            deadlineElapsedMillis = SystemClock.elapsedRealtime() + first.toMillis(),
            steps = steps,
            step = 0,
        )
        store.editTimers { it + t }
        TimerScheduler.sync(context, t)
    }

    suspend fun reset(context: Context, id: Long) = change(context, id) { it.rewound() }

    suspend fun delete(context: Context, id: Long) {
        val store = ClockStore(context)
        var wasRinging = false
        store.editTimers { list ->
            wasRinging = list.any { it.id == id && it.state == TimerState.FINISHED }
            list.filterNot { it.id == id }
        }
        TimerScheduler.cancel(context, id)
        if (wasRinging) silenceIfDone(context, store)
    }

    /** The Stop button on the ringing notification. */
    suspend fun stopRinging(context: Context) {
        val store = ClockStore(context)
        store.editTimers { list -> list.map { if (it.state == TimerState.FINISHED) it.rewound() else it } }
        AlarmService.stop(context)
    }

    private fun ClockTimer.rewound(): ClockTimer {
        val first = steps.firstOrNull()?.let { java.time.Duration.ofSeconds(it.toLong()) } ?: base
        return copy(state = TimerState.IDLE, step = 0, total = first, base = first, pausedRemaining = first, deadlineElapsedMillis = 0L)
    }

    private suspend fun change(context: Context, id: Long, block: (ClockTimer) -> ClockTimer) {
        val store = ClockStore(context)
        var before: ClockTimer? = null
        var after: ClockTimer? = null
        store.editTimers { list ->
            list.map { t ->
                if (t.id != id) t else block(t).also { before = t; after = it }
            }
        }
        val next = after ?: return
        TimerScheduler.sync(context, next)
        if (before?.state == TimerState.FINISHED && after?.state != TimerState.FINISHED) silenceIfDone(context, store)
    }

    private suspend fun silenceIfDone(context: Context, store: ClockStore) {
        if (store.timersNow().none { it.state == TimerState.FINISHED }) AlarmService.stop(context)
    }
}
