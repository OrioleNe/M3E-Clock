package app.materialclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.materialclock.core.Lap
import app.materialclock.core.Stopwatch
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * The buttons on the notifications, and nothing else.
 *
 * Every one of these does exactly what the equivalent button in the app does, by writing the same
 * store, which is the reason the app needs no code to hear about it. `ClockStore` exposes flows,
 * the view model collects them, so pausing a timer from the shade updates the running screen
 * behind it with no broadcast, no binder and no event bus.
 */
class ClockActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            val store = ClockStore(app)
            try {
                when (intent.action) {
                    ACTION_SNOOZE -> snooze(app, store, id)
                    ACTION_DISMISS -> {
                        AlarmService.stop(app)
                        if (store.settingsNow().alarms.speakTime) speakTime(app)
                    }
                    ACTION_TIMER_TOGGLE -> TimerOps.toggle(app, id)
                    ACTION_TIMER_ADD -> TimerOps.addMinute(app, id)
                    ACTION_TIMER_CANCEL -> TimerOps.delete(app, id)
                    ACTION_TIMER_STOP -> TimerOps.stopRinging(app)
                    // From the home-screen widget: the "id" extra carries the length in seconds.
                    ACTION_TIMER_START -> TimerOps.start(app, id)
                    ACTION_SW_TOGGLE -> stopwatchToggle(app, store)
                    ACTION_SW_LAP -> stopwatchLap(app, store)
                    ACTION_SW_RESET -> {
                        store.putStopwatch(Stopwatch())
                        Notifications.hideStopwatch(app)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun snooze(context: Context, store: ClockStore, id: Long) {
        AlarmService.stop(context)
        if (id >= 0) SnoozeCount.bump(context, id)
        val minutes = store.settingsNow().alarms.snoozeMinutes
        val due = System.currentTimeMillis() + minutes * 60_000L
        val updated = store.alarmsNow().map {
            // Re-arming matters for a one-shot: firing disabled it, and a snooze has to bring it
            // back or the second ring never happens.
            if (it.id == id) it.copy(snoozedUntilMillis = due, enabled = true) else it
        }
        store.putAlarms(updated)
        updated.firstOrNull { it.id == id }?.let { AlarmScheduler.schedule(context, it) }
    }

    private suspend fun stopwatchToggle(context: Context, store: ClockStore) {
        val sw = store.stopwatch.first()
        val now = SystemClock.elapsedRealtime()
        val next = if (sw.running) {
            sw.copy(running = false, accumulated = sw.elapsed(now))
        } else {
            sw.copy(running = true, startedAtElapsed = now)
        }
        store.putStopwatch(next)
        Notifications.showStopwatch(context, next)
    }

    private suspend fun stopwatchLap(context: Context, store: ClockStore) {
        val sw = store.stopwatch.first()
        if (!sw.running) return
        val total = sw.elapsed(SystemClock.elapsedRealtime())
        val previous = sw.laps.firstOrNull()?.total ?: Duration.ZERO
        val next = sw.copy(laps = listOf(Lap(sw.laps.size + 1, total.minus(previous), total)) + sw.laps)
        store.putStopwatch(next)
        Notifications.showStopwatch(context, next)
    }

    /** Reads the time and date aloud, then lets go. Gives up after a few seconds rather than hang. */
    private suspend fun speakTime(context: Context) {
        kotlinx.coroutines.withTimeoutOrNull(9_000L) {
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                var engine: android.speech.tts.TextToSpeech? = null
                engine = android.speech.tts.TextToSpeech(context) { status ->
                    val tts = engine
                    if (status != android.speech.tts.TextToSpeech.SUCCESS || tts == null) {
                        if (cont.isActive) cont.resumeWith(Result.success(Unit))
                        return@TextToSpeech
                    }
                    val locale = app.materialclock.AppLanguage.wrap(context).resources.configuration.locales[0]
                    tts.language = locale
                    tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            tts.shutdown()
                            if (cont.isActive) cont.resumeWith(Result.success(Unit))
                        }

                        @Deprecated("Required by the base class")
                        override fun onError(utteranceId: String?) {
                            tts.shutdown()
                            if (cont.isActive) cont.resumeWith(Result.success(Unit))
                        }
                    })
                    val now = java.time.ZonedDateTime.now()
                    val text = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
                        .withLocale(locale).format(now) + ", " +
                        java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", locale).format(now)
                    tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "time")
                }
                cont.invokeOnCancellation { engine?.shutdown() }
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "app.materialclock.SNOOZE"
        const val ACTION_DISMISS = "app.materialclock.DISMISS"
        const val ACTION_TIMER_TOGGLE = "app.materialclock.TIMER_TOGGLE"
        const val ACTION_TIMER_ADD = "app.materialclock.TIMER_ADD"
        const val ACTION_TIMER_CANCEL = "app.materialclock.TIMER_CANCEL"
        const val ACTION_TIMER_START = "app.materialclock.TIMER_START"
        const val ACTION_TIMER_STOP = "app.materialclock.TIMER_STOP"
        const val ACTION_SW_TOGGLE = "app.materialclock.SW_TOGGLE"
        const val ACTION_SW_LAP = "app.materialclock.SW_LAP"
        const val ACTION_SW_RESET = "app.materialclock.SW_RESET"
    }
}
