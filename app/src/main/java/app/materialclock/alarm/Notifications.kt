package app.materialclock.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.materialclock.MainActivity
import app.materialclock.R
import app.materialclock.core.ClockTimer
import app.materialclock.core.Stopwatch
import app.materialclock.core.TimerState
import app.materialclock.core.clockFormat

/**
 * Every channel and every notification the app posts.
 *
 * ## The timer and stopwatch notifications carry no service
 *
 * They do not need one. A countdown is a *deadline*, not a process: the remaining time is
 * `deadline − elapsedRealtime()`, correct whether or not this app has run since. So the ongoing
 * notification is posted once with `setUsesChronometer` and the system renders the ticking digits
 * itself, at zero cost to the app, for as long as the notification exists. Notifications outlive
 * the process that posted them. A foreground service would burn a wakelock to recompute a number
 * the platform can derive from a timestamp.
 *
 * `setChronometerCountDown(true)` is what makes the timer count *down* rather than up; it needs
 * API 24 and the app's floor is 26. The expiry itself is an exact alarm, so nothing has to be
 * awake to notice it.
 *
 * The ringer is the one thing that does take a foreground service, because looping audio is real
 * ongoing work (see [AlarmService]).
 */
object Notifications {

    const val CHANNEL_ALARM = "alarm"
    /** For a ring the floating card already announces, so that no banner lands on top of it. */
    const val CHANNEL_QUIET = "ringing_quiet"
    const val CHANNEL_TIMER = "timer"
    const val CHANNEL_STOPWATCH = "stopwatch"

    const val ID_RINGING = 1
    const val ID_TIMER = 2
    const val ID_STOPWATCH = 3
    const val CHANNEL_UPCOMING = "upcoming"
    const val CHANNEL_STEP = "step"
    private const val ID_UPCOMING_BASE = 1000

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService<NotificationManager>() ?: return

        // No sound on the channel: the ringer plays its own looping audio, and a channel sound
        // would fire a second, one-shot copy over the top of it.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, context.getString(R.string.alarm_title), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.alarm_ringing)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPCOMING, context.getString(R.string.alarm_pre_notice), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET, context.getString(R.string.alarm_ringing), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
        )
        // Unlike the timer channel this one has a sound: it marks the hand-over between two steps.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STEP, context.getString(R.string.menu_routine), NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, context.getString(R.string.timer_title), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.timer_running)
                setSound(null, null)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STOPWATCH, context.getString(R.string.tab_stopwatch), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.stopwatch_running)
                setSound(null, null)
            }
        )
    }

    /* ── Upcoming alarm ─────────────────────────────────────────────────────────────────────── */

    fun showUpcoming(context: Context, alarm: app.materialclock.core.Alarm, at: Long) {
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(at))
        val dismiss = PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_SKIP)
                .putExtra(AlarmReceiver.EXTRA_ID, alarm.id)
                .putExtra(AlarmReceiver.EXTRA_AT, at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(context, CHANNEL_UPCOMING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(context.getString(R.string.alarm_upcoming, time))
            .setContentText(alarm.label.ifBlank { context.getString(R.string.alarm_title) })
            .setContentIntent(openApp(context, TAB_ALARMS))
            .setTimeoutAfter((at - System.currentTimeMillis()).coerceAtLeast(1_000L))
            .addAction(0, context.getString(R.string.alarm_dismiss_early), dismiss)
        post(context, ID_UPCOMING_BASE + alarm.id.toInt(), b.build())
    }

    fun hideUpcoming(context: Context, id: Long) {
        NotificationManagerCompat.from(context).cancel(ID_UPCOMING_BASE + id.toInt())
    }

    /* ── Timer ──────────────────────────────────────────────────────────────────────────────── */

    fun showTimer(context: Context, timer: ClockTimer) {
        val running = timer.state == TimerState.RUNNING
        val b = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(if (timer.steps.isNotEmpty()) routineTitle(context, timer) else timer.label.ifBlank { context.getString(R.string.timer_title) } + " · " + timer.base.clockFormat())
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context, TAB_TIMERS))
            .addAction(
                0,
                if (running) context.getString(R.string.timer_pause) else context.getString(R.string.timer_resume),
                broadcast(context, ClockActionReceiver.ACTION_TIMER_TOGGLE, timerCode(timer.id, 0), timer.id),
            )
            .addAction(0, context.getString(R.string.timer_add_minute), broadcast(context, ClockActionReceiver.ACTION_TIMER_ADD, timerCode(timer.id, 1), timer.id))
            .addAction(0, context.getString(R.string.timer_cancel), broadcast(context, ClockActionReceiver.ACTION_TIMER_CANCEL, timerCode(timer.id, 2), timer.id))

        if (running) {
            // The platform ticks this. `when` is the moment it reaches zero.
            b.setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(System.currentTimeMillis() + timer.remaining(SystemClock.elapsedRealtime()).toMillis())
                .setShowWhen(true)
        } else {
            b.setUsesChronometer(false)
                .setShowWhen(false)
                .setContentText(context.getString(R.string.timer_paused_state, timer.pausedRemaining.clockFormat()))
        }
        post(context, timerNotificationId(timer.id), b.build())
    }

    /** "Focus · 2/4" or "Break · 2/4". */
    fun routineTitle(context: Context, timer: app.materialclock.core.ClockTimer): String {
        val kind = context.getString(if (timer.step % 2 == 0) R.string.routine_focus else R.string.routine_break)
        return listOfNotNull(timer.label.takeIf { it.isNotBlank() }, kind, "${timer.step / 2 + 1}/${(timer.steps.size + 1) / 2}")
            .joinToString(" · ")
    }

    /** A short chime and a heads-up when a routine moves on to its next step. */
    fun stepAlert(context: Context, timer: app.materialclock.core.ClockTimer) {
        ensureChannels(context)
        val n = NotificationCompat.Builder(context, CHANNEL_STEP)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(routineTitle(context, timer))
            .setContentText(java.time.Duration.ofSeconds(timer.steps[timer.step].toLong()).clockFormat())
            .setAutoCancel(true)
            .setTimeoutAfter(15_000L)
            .setContentIntent(openApp(context, TAB_TIMERS))
            .build()
        post(context, 1_500_000 + timer.id.toInt(), n)
    }

    fun hideTimer(context: Context, id: Long) {
        NotificationManagerCompat.from(context).cancel(timerNotificationId(id))
    }

    /** The single notification older versions posted. */
    fun hideLegacyTimer(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_TIMER)
    }

    private fun timerNotificationId(id: Long) = 1_000_000 + id.toInt()

    private fun timerCode(id: Long, action: Int) = 2_000_000 + id.toInt() * 4 + action

    /* ── Stopwatch ──────────────────────────────────────────────────────────────────────────── */

    fun showStopwatch(context: Context, sw: Stopwatch) {
        val b = NotificationCompat.Builder(context, CHANNEL_STOPWATCH)
            .setSmallIcon(R.drawable.ic_stat_stopwatch)
            .setContentTitle(context.getString(R.string.tab_stopwatch))
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context, TAB_STOPWATCH))
            .addAction(
                0,
                if (sw.running) context.getString(R.string.stopwatch_stop) else context.getString(R.string.stopwatch_start),
                broadcast(context, ClockActionReceiver.ACTION_SW_TOGGLE, 30),
            )
            .addAction(
                0,
                if (sw.running) context.getString(R.string.stopwatch_lap) else context.getString(R.string.stopwatch_reset),
                broadcast(
                    context,
                    if (sw.running) ClockActionReceiver.ACTION_SW_LAP else ClockActionReceiver.ACTION_SW_RESET,
                    31,
                ),
            )

        if (sw.running) {
            // Counting up: `when` is the instant it started, which the platform subtracts from now.
            b.setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - sw.elapsed(SystemClock.elapsedRealtime()).toMillis())
                .setShowWhen(true)
        } else {
            b.setUsesChronometer(false)
                .setShowWhen(false)
                .setContentText(sw.accumulated.clockFormat(withHours = true))
        }
        post(context, ID_STOPWATCH, b.build())
    }

    fun hideStopwatch(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_STOPWATCH)
    }

    /* ── Plumbing ───────────────────────────────────────────────────────────────────────────── */

    const val TAB_ALARMS = "alarms"
    const val TAB_TIMERS = "timers"
    const val TAB_STOPWATCH = "stopwatch"
    const val EXTRA_TAB = "tab"

    fun openApp(context: Context, tab: String): PendingIntent = PendingIntent.getActivity(
        context,
        tab.hashCode(),
        Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_TAB, tab),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun broadcast(context: Context, action: String, requestCode: Int, id: Long = 0L): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, ClockActionReceiver::class.java).setAction(action)
                .putExtra(AlarmReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Posts, unless the user said no.
     *
     * `POST_NOTIFICATIONS` is a runtime permission from API 33 and every one of these calls sits
     * on a path that must not throw, whether a receiver, a service or a coroutine with no UI.
     * Checking here once is cheaper than a try/catch at every call site and it fails the way it
     * should: the alarm still rings, it is just not announced.
     */
    private fun post(context: Context, id: Int, n: android.app.Notification) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        runCatching { nm.notify(id, n) }
    }
}
