package app.materialclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The alarm going off, and everything that can invalidate a schedule.
 *
 * ## Why one receiver for four unrelated broadcasts
 *
 * Boot, "user changed the clock", "user changed time zone" and "we just updated the app" all mean
 * the same thing to this app. Every `AlarmManager` entry it owns is now either gone or wrong, so
 * re-derive them from the stored alarms. `AlarmManager` keeps nothing across a reboot, and an
 * alarm set for 07:00 in Montréal must still be 07:00 after landing in Paris, which means the
 * absolute instant has to be recomputed rather than preserved.
 *
 * `MY_PACKAGE_REPLACED` is the one people forget: installing a new build tears down the old
 * process's alarms, and without it every debug install silently disarms the user's clock.
 *
 * ## goAsync
 *
 * Reading DataStore suspends and `onReceive` runs on the main thread with a hard deadline. The
 * pending result keeps the process alive across the coroutine; `finish()` must be reached on every
 * path or the receiver leaks and the system eventually kills the app for it.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> fire(app, intent.getLongExtra(EXTRA_ID, -1L))
                    ACTION_TIMER_EXPIRED -> timerExpired(app, intent.getLongExtra(EXTRA_ID, -1L))
                    ACTION_NOTICE -> notice(app, intent.getLongExtra(EXTRA_ID, -1L))
                    ACTION_SKIP -> skip(app, intent.getLongExtra(EXTRA_ID, -1L), intent.getLongExtra(EXTRA_AT, 0L))
                    else -> reschedule(app)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun fire(context: Context, id: Long) {
        val store = ClockStore(context)
        val alarm = store.alarmsNow().firstOrNull { it.id == id } ?: return
        // A fresh occurrence starts quiet again; only a ring that came from a snooze keeps its count.
        if (alarm.snoozedUntilMillis == null) SnoozeCount.reset(context, id)

        // Clearing the snooze first matters: if the ring is what a snooze produced, leaving the
        // stamp in place would make `nextFire` keep returning a moment in the past forever.
        val cleared = store.alarmsNow().map { a ->
            when {
                a.id != id -> a
                // A one-shot has now happened. Disarm it rather than leave a dead row armed. That
                // holds *including* when this ring came from a snooze, the case an earlier version
                // missed: the snooze is that alarm's last occurrence, not an extra one, so
                // a one-shot snoozed at 06:45 and then dismissed at 06:55 must end up off. Pressing
                // Snooze again re-arms it, which is what ClockActionReceiver does deliberately.
                a.isOneShot -> a.copy(enabled = false, snoozedUntilMillis = null)
                else -> a.copy(snoozedUntilMillis = null)
            }
        }
        store.putAlarms(cleared)
        Notifications.hideUpcoming(context, id)
        cleared.firstOrNull { it.id == id }?.let { AlarmScheduler.schedule(context, it) }

        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmService::class.java)
                .setAction(AlarmService.ACTION_START)
                .putExtra(EXTRA_ID, alarm.id),
        )
    }

    private suspend fun notice(context: Context, id: Long) {
        val store = ClockStore(context)
        if (!store.settingsNow().alarms.preNotice) return
        val alarm = store.alarmsNow().firstOrNull { it.id == id } ?: return
        // A snoozed alarm is already on the person's mind.
        if (alarm.snoozedUntilMillis != null && alarm.snoozedUntilMillis > System.currentTimeMillis()) return
        val at = alarm.nextFire(java.time.ZonedDateTime.now())?.toInstant()?.toEpochMilli() ?: return
        if (at - System.currentTimeMillis() > AlarmScheduler.PRE_NOTICE_MILLIS + 5 * 60_000L) return
        Notifications.ensureChannels(context)
        Notifications.showUpcoming(context, alarm, at)
    }

    /** "Dismiss now" on the early notice: that one ring is called off. */
    private suspend fun skip(context: Context, id: Long, at: Long) {
        val store = ClockStore(context)
        val next = store.alarmsNow().map { a ->
            when {
                a.id != id -> a
                a.isOneShot -> a.copy(enabled = false, snoozedUntilMillis = null)
                else -> a.copy(skipAtMillis = at, snoozedUntilMillis = null)
            }
        }
        store.putAlarms(next)
        AlarmScheduler.cancel(context, id)
        next.firstOrNull { it.id == id && it.enabled }?.let { AlarmScheduler.schedule(context, it) }
    }

    private suspend fun timerExpired(context: Context, id: Long) {
        val store = ClockStore(context)
        var finished = false
        var advanced: app.materialclock.core.ClockTimer? = null
        // The timer stays in the list, counting below zero, until it is stopped on screen. A routine
        // with steps left moves to the next one instead and keeps going.
        store.editTimers { list ->
            list.map { t ->
                when {
                    t.id != id || t.state != app.materialclock.core.TimerState.RUNNING -> t
                    t.steps.isNotEmpty() && t.step < t.steps.lastIndex -> {
                        val length = java.time.Duration.ofSeconds(t.steps[t.step + 1].toLong())
                        t.copy(
                            step = t.step + 1,
                            total = length,
                            base = length,
                            pausedRemaining = length,
                            deadlineElapsedMillis = android.os.SystemClock.elapsedRealtime() + length.toMillis(),
                        ).also { advanced = it }
                    }
                    else -> {
                        finished = true
                        t.copy(state = app.materialclock.core.TimerState.FINISHED, pausedRemaining = java.time.Duration.ZERO)
                    }
                }
            }
        }
        advanced?.let {
            TimerScheduler.sync(context, it)
            Notifications.stepAlert(context, it)
            return
        }
        if (!finished) return
        // Only the ringer's own notification. An earlier version also posted a separate "Hết giờ"
        // and the shade showed the same sentence twice, one dismissible and one not.
        Notifications.hideTimer(context, id)
        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_START_TIMER),
        )
    }

    private suspend fun reschedule(context: Context) {
        val store = ClockStore(context)
        Notifications.ensureChannels(context)
        AlarmScheduler.scheduleAll(context, store.alarmsNow())
        // A reboot resets elapsedRealtime, so any stored deadline is meaningless. Rebuild the
        // timer's notification from what survived and let the store's own clamp decide.
        Notifications.hideLegacyTimer(context)
        store.timersNow().forEach { TimerScheduler.sync(context, it) }
    }

    companion object {
        const val ACTION_FIRE = "app.materialclock.FIRE"
        const val ACTION_TIMER_EXPIRED = "app.materialclock.TIMER_EXPIRED"
        const val EXTRA_ID = "id"
        const val ACTION_NOTICE = "app.materialclock.NOTICE"
        const val ACTION_SKIP = "app.materialclock.SKIP"
        const val EXTRA_AT = "at"
    }
}
