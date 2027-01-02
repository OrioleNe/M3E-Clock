package app.materialclock.alarm

import kotlinx.coroutines.isActive
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.materialclock.R
import app.materialclock.core.TimerState
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The ringer.
 *
 * ## Why this one *is* a foreground service
 *
 * Unlike the timer and stopwatch notifications, which are a timestamp the platform renders, a
 * ringing alarm is genuine ongoing work: a looping `MediaPlayer` and a repeating vibration that
 * must keep running with the screen off and the app long since swapped out. That is what a
 * foreground service is for. It is started from an exact alarm's broadcast, which grants the
 * temporary allowlist that makes a background start legal.
 *
 * The declared type is `mediaPlayback`, an honest description of what it does; there is no
 * alarm-specific type in the enum.
 *
 * ## Audio
 *
 * `USAGE_ALARM` is the whole ballgame. It routes to the alarm stream, so the alarm sounds at alarm
 * volume rather than media volume, it survives Do Not Disturb, and it keeps playing when the user
 * is on a call. `setLooping` because an alarm that plays a four-second ringtone once is not one.
 *
 * ## Giving up
 *
 * [app.materialclock.data.AlarmSettings.silenceAfterMinutes] is enforced here rather than by the
 * UI, because by then there may be no UI. When it expires the service stops itself, which is also
 * what makes the notification disappear.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var silenceJob: Job? = null
    private var rampJob: Job? = null
    private val overlay by lazy { RingOverlay(this) }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.ensureChannels(this)
        when (intent?.action) {
            ACTION_START -> startRinging(intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L))
            ACTION_START_TIMER -> startTimerChime()
            else -> stopSelf()
        }
        // Not sticky: a restarted ringer with no intent has no idea which alarm it is, and an
        // alarm that resurrects itself after the user killed the app is a bug report.
        return START_NOT_STICKY
    }

    private fun startRinging(id: Long) {
        scope.launch {
            val store = ClockStore(this@AlarmService)
            val alarm = store.alarmsNow().firstOrNull { it.id == id }
            val settings = store.settingsNow()
            val label = alarm?.label?.ifBlank { null } ?: getString(R.string.alarm_title)

            val guarded = settings.alarms.mathToDismiss || settings.alarms.shakeToDismiss
            val floating = RingOverlay.usable(this@AlarmService)
            foreground(ringingNotification(this@AlarmService, id, label, guarded, floating))
            if (floating) main.post { announceAlarm(id, label, guarded) }
            val loudness = if (settings.alarms.escalateOnSnooze) {
                (0.5f + 0.25f * SnoozeCount.get(this@AlarmService, id)).coerceAtMost(1f)
            } else {
                1f
            }
            play(
                alarm?.soundUri?.let(Uri::parse) ?: defaultAlarmUri(),
                settings.alarms.volumeRampSeconds,
                loudness,
            )
            if (alarm?.vibrate != false) vibrate(ALARM_PATTERN)

            silenceJob = launch {
                // 0 is "Không bao giờ". Multiplying it out would `delay(0)` and stop the service on the
                // next dispatch, so the alarm would silence itself the instant it started ringing.
                val minutes = settings.alarms.silenceAfterMinutes
                if (minutes <= 0) return@launch
                delay(minutes * 60_000L)
                stopSelf()
            }
        }
    }

    private fun startTimerChime() {
        scope.launch {
            val settings = ClockStore(this@AlarmService).settingsNow()
            val floating = RingOverlay.usable(this@AlarmService)
            foreground(timerNotification(this@AlarmService, floating))
            if (floating) main.post { announceTimer() }
            play(
                settings.timers.soundUri?.let(Uri::parse) ?: defaultAlarmUri(),
                settings.timers.volumeRampSeconds,
            )
            if (settings.timers.vibrate) vibrate(TIMER_PATTERN)
            silenceJob = launch {
                val minutes = settings.alarms.silenceAfterMinutes
                if (minutes <= 0) return@launch
                delay(minutes * 60_000L)
                stopSelf()
            }
        }
    }

    private fun announceAlarm(id: Long, label: String, guarded: Boolean) {
        // Stopped while this was waiting its turn on the main thread.
        if (!scope.isActive) return
        val open = Intent(this, AlarmRingActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(AlarmReceiver.EXTRA_ID, id)
            .putExtra(AlarmRingActivity.EXTRA_LABEL, label)
        // A sum or a shake is asked for on the alarm screen, so go straight to it; shaking only
        // works while it is open.
        if (guarded) {
            runCatching { startActivity(open) }
            return
        }
        val words = app.materialclock.AppLanguage.wrap(this)
        val now = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        val shown = overlay.show(
            title = now,
            subtitle = label,
            stopLabel = words.getString(R.string.dismiss),
            moreLabel = words.getString(R.string.snooze),
            onStop = { overlay.hide(); send(ClockActionReceiver.ACTION_DISMISS, id) },
            onMore = { overlay.hide(); send(ClockActionReceiver.ACTION_SNOOZE, id) },
        )
        if (!shown) runCatching { startActivity(open) }
    }

    private fun announceTimer() {
        if (!scope.isActive) return
        val words = app.materialclock.AppLanguage.wrap(this)
        val appContext = applicationContext
        val shown = overlay.show(
            title = words.getString(R.string.timer_finished),
            subtitle = words.getString(R.string.timer_title),
            stopLabel = words.getString(R.string.stopwatch_stop),
            moreLabel = words.getString(R.string.timer_add_minute),
            onStop = { overlay.hide(); send(ClockActionReceiver.ACTION_TIMER_STOP, 0L) },
            onMore = {
                overlay.hide()
                // Its own scope: restarting the timer ends this service part-way.
                CoroutineScope(Dispatchers.Default).launch {
                    ClockStore(appContext).timersNow()
                        .filter { it.state == TimerState.FINISHED }
                        .forEach { TimerOps.addMinute(appContext, it.id) }
                }
            },
        )
        if (!shown) {
            runCatching {
                startActivity(Intent(this, TimerRingActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun send(action: String, id: Long) {
        runCatching { Notifications.broadcast(this, action, 30, id).send() }
    }

    private fun foreground(n: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(Notifications.ID_RINGING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Notifications.ID_RINGING, n)
        }
    }

    private fun play(uri: Uri, rampSeconds: Int, maxVolume: Float = 1f) {
        rampJob?.cancel()
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        val rampDuration = if (rampSeconds <= 0) 0 else rampSeconds.coerceIn(5, 60)
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                if (rampDuration > 0) setVolume(0f, 0f) else if (maxVolume < 1f) setVolume(maxVolume, maxVolume)
                prepare()
                start()
            }
        }.onFailure {
            // A ringtone the user picked can be deleted, or live on an unmounted SD card. Silence
            // is not an acceptable alarm, so fall back rather than let the exception kill it.
            runCatching {
                player = MediaPlayer.create(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                    ?.apply {
                        isLooping = true
                        if (rampDuration > 0) setVolume(0f, 0f) else if (maxVolume < 1f) setVolume(maxVolume, maxVolume)
                        start()
                    }
            }
        }
        val activePlayer = player
        if (activePlayer != null && rampDuration > 0) {
            val steps = rampDuration * 10
            rampJob = scope.launch {
                for (step in 1..steps) {
                    if (player !== activePlayer) return@launch
                    val volume = step.toFloat() / steps * maxVolume
                    activePlayer.setVolume(volume, volume)
                    delay(100)
                }
            }
        }
    }

    private fun vibrate(pattern: LongArray) {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService<Vibrator>()
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // Index 0 restarts the pattern from its first element, i.e. repeat forever.
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
    }

    override fun onDestroy() {
        overlay.hide()
        silenceJob?.cancel()
        rampJob?.cancel()
        runCatching { player?.stop() }
        player?.release()
        player = null
        vibrator?.cancel()
        scope.cancel()
        NotificationManagerCompat.from(this).cancel(Notifications.ID_RINGING)
        super.onDestroy()
    }

    private fun defaultAlarmUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    companion object {
        const val ACTION_START = "app.materialclock.RING"
        const val ACTION_START_TIMER = "app.materialclock.RING_TIMER"

        /** Half a second on, half off: insistent without being a klaxon. */
        private val ALARM_PATTERN = longArrayOf(0, 500, 500)
        private val TIMER_PATTERN = longArrayOf(0, 300, 200, 300, 900)

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }

        private fun ringingNotification(context: Context, id: Long, label: String, math: Boolean, quiet: Boolean) =
            NotificationCompat.Builder(context, if (quiet) Notifications.CHANNEL_QUIET else Notifications.CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(label)
                .setContentText(context.getString(R.string.alarm_title))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                // The full-screen intent is what wakes the device and puts the dismiss screen in
                // front of a locked phone. It degrades to a heads-up banner where the permission
                // is not held. That is still usable, since both actions are on the notification.
                .apply { if (!quiet) setFullScreenIntent(AlarmRingActivity.intent(context, id, label), true) }
                .setContentIntent(AlarmRingActivity.intent(context, id, label))
                .addAction(0, context.getString(R.string.snooze), Notifications.broadcast(context, ClockActionReceiver.ACTION_SNOOZE, 10, id))
                // With a sum required, the only way to stop it is the alarm screen.
                .apply { if (!math) addAction(0, context.getString(R.string.dismiss), Notifications.broadcast(context, ClockActionReceiver.ACTION_DISMISS, 11, id)) }
                .build()

        private fun timerNotification(context: Context, quiet: Boolean) =
            NotificationCompat.Builder(context, if (quiet) Notifications.CHANNEL_QUIET else Notifications.CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle(context.getString(R.string.timer_title))
                .setContentText(context.getString(R.string.timer_finished))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                // Keeps the banner on screen until it is answered, instead of sliding away after a few
                // seconds with the sound still going; on a locked phone it opens the screen.
                .apply { if (!quiet) setFullScreenIntent(TimerRingActivity.intent(context), true) }
                .setContentIntent(Notifications.openApp(context, Notifications.TAB_TIMERS))
                .addAction(0, context.getString(R.string.stopwatch_stop), Notifications.broadcast(context, ClockActionReceiver.ACTION_TIMER_STOP, 24))
                .build()
    }
}
