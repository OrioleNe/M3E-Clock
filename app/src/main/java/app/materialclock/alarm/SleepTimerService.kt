package app.materialclock.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import app.materialclock.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stops whatever music is playing after a set time: the volume eases to zero over the last half
 * minute, then a pause key press and audio focus take playback away, and the volume is put back so
 * the next song is not silent. It needs no permission beyond the foreground service the alarm
 * already uses.
 */
class SleepTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var restoreVolume = -1
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START) begin(intent.getIntExtra(EXTRA_MINUTES, 30)) else stopSelf()
        return START_NOT_STICKY
    }

    private fun begin(minutes: Int) {
        job?.cancel()
        Notifications.ensureChannels(this)
        val total = minutes * 60_000L
        endAtElapsed = SystemClock.elapsedRealtime() + total
        val n = notification(total)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
        val am = getSystemService<AudioManager>()
        if (am == null) {
            stopSelf()
            return
        }
        job = scope.launch {
            delay((total - FADE_MS).coerceAtLeast(0L))
            val start = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            restoreVolume = start
            if (start > 0) {
                val step = FADE_MS / start
                for (v in start - 1 downTo 0) {
                    delay(step)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                }
            } else {
                delay(FADE_MS)
            }
            pausePlayback(am)
            delay(1000)
            if (start > 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, start, 0)
            restoreVolume = -1
            stopSelf()
        }
    }

    private fun pausePlayback(am: AudioManager) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        // Players that ignore the key still give way when someone else takes audio focus.
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener { }
            .build()
        focus = request
        am.requestAudioFocus(request)
    }

    private fun notification(totalMillis: Long): Notification {
        val stop = PendingIntent.getService(
            this,
            40,
            Intent(this, SleepTimerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(getString(R.string.menu_sleep_timer))
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(System.currentTimeMillis() + totalMillis)
            .setShowWhen(true)
            .setContentIntent(Notifications.openApp(this, Notifications.TAB_TIMERS))
            .addAction(0, getString(R.string.sleep_timer_off), stop)
            .build()
    }

    override fun onDestroy() {
        job?.cancel()
        // Cancelled mid-fade: give the volume back.
        if (restoreVolume >= 0) {
            getSystemService<AudioManager>()?.setStreamVolume(AudioManager.STREAM_MUSIC, restoreVolume, 0)
        }
        val am = getSystemService<AudioManager>()
        focus?.let { am?.abandonAudioFocusRequest(it) }
        endAtElapsed = 0L
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "app.materialclock.SLEEP_START"
        private const val ACTION_STOP = "app.materialclock.SLEEP_STOP"
        private const val EXTRA_MINUTES = "minutes"
        private const val NOTIFICATION_ID = 4
        private const val FADE_MS = 30_000L

        /** When the music will stop, in elapsed-realtime millis; 0 when no timer is running. */
        @Volatile
        var endAtElapsed: Long = 0L

        val active: Boolean get() = endAtElapsed > SystemClock.elapsedRealtime()

        fun start(context: Context, minutes: Int) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SleepTimerService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_MINUTES, minutes),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SleepTimerService::class.java))
        }
    }
}
