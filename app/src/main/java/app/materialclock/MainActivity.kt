package app.materialclock

import android.content.Intent
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import app.materialclock.core.TimerState
import app.materialclock.data.ClockStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.materialclock.alarm.Notifications
import app.materialclock.ui.ClockApp

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.materialclock.AppLanguage.wrap(newBase))
    }

    private var pip by mutableStateOf(false)
    private var lastAuto: Boolean? = null

    /** Tab hẹn giờ hoặc bấm giờ, nếu cái đó đang chạy thì bấm Home sẽ tự thu nhỏ. */
    private fun autoMode(): String? = when (CurrentTab.name) {
        "TIMERS" -> if (FloatState.timer?.state == TimerState.RUNNING) "timer" else null
        "STOPWATCH" -> if (FloatState.stopwatch.running) "stopwatch" else null
        else -> null   // Báo thức và Giờ thế giới: bấm Home không hiện gì
    }

    private fun pipParams(auto: Boolean): PictureInPictureParams =
        PictureInPictureParams.Builder().setAspectRatio(Rational(2, 1)).also {
            if (Build.VERSION.SDK_INT >= 31) it.setAutoEnterEnabled(auto)
        }.build()

    /** Đặt lại cờ tự thu nhỏ; gọi liên tục và mỗi khi app hiện lại để không bị sót. */
    private fun refreshPip(force: Boolean = false) {
        val mode = autoMode()
        FloatState.mode = mode ?: floatModeForButton()
        val ok = mode != null
        if (force || ok != lastAuto) { lastAuto = ok; setPictureInPictureParams(pipParams(ok)) }
    }

    private fun floatModeForButton(): String = when (CurrentTab.name) {
        "TIMERS" -> "timer"; "STOPWATCH" -> "stopwatch"; else -> "clock"
    }

    /** Từ menu ⋮: hiện hẹn giờ hoặc bấm giờ nếu đang có, không thì hiện đồng hồ (xem FloatView). */
    fun enterFloating() {
        FloatState.mode = floatModeForButton()
        enterPictureInPictureMode(pipParams(false))
    }

    override fun onResume() { super.onResume(); refreshPip(force = true) }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val mode = autoMode() ?: return
        refreshPip(force = true)
        // Android 12+ enters automatically from the params; explicit entry is for older versions.
        if (Build.VERSION.SDK_INT < 31 && !isInPictureInPictureMode) {
            FloatState.mode = mode
            enterPictureInPictureMode(pipParams(false))
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }

    /**
     * Which tab to open on.
     *
     * Tapping a timer or stopwatch notification should land on that tab, not on Alarms. The
     * activity is `singleTask`, so a second tap while it is already open arrives at [onNewIntent]
     * rather than through `onCreate`. Writing to state that the composition reads covers both.
     */
    private var startTab by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startTab = intent?.getStringExtra(Notifications.EXTRA_TAB)
        handleShortcut(intent)
        // Edge-to-edge is enabled inside ClockTheme, where the effective dark/light state is known
        // and the system-bar icon contrast can be set to match it.
        setContent {
            if (pip) AndroidView(factory = { FloatView(it) }, modifier = Modifier.fillMaxSize())
            else ClockApp(startTab = startTab)
        }
        lifecycleScope.launch {
            val store = ClockStore(applicationContext)
            launch {
                store.timers.collect { list ->
                    // The floating window has room for one: the running one that ends first.
                    FloatState.timer = list.filter { it.state == TimerState.RUNNING }.minByOrNull { it.deadlineElapsedMillis }
                        ?: list.firstOrNull { it.state == TimerState.PAUSED }
                }
            }
            launch { store.stopwatch.collect { FloatState.stopwatch = it } }
            while (true) { refreshPip(); delay(300) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startTab = intent.getStringExtra(Notifications.EXTRA_TAB)
        handleShortcut(intent)
    }

    /** What the three launcher shortcuts ask for. */
    private fun handleShortcut(intent: Intent?) {
        when (intent?.action) {
            ACTION_NEW_ALARM -> {
                startTab = Notifications.TAB_ALARMS
                app.materialclock.ui.LaunchRequest.newAlarm = true
            }
            ACTION_TIMER_5 -> {
                startTab = Notifications.TAB_TIMERS
                lifecycleScope.launch { app.materialclock.alarm.TimerOps.start(applicationContext, 300L) }
            }
            ACTION_STOPWATCH -> {
                startTab = Notifications.TAB_STOPWATCH
                Notifications.broadcast(applicationContext, app.materialclock.alarm.ClockActionReceiver.ACTION_SW_TOGGLE, 66).send()
            }
        }
    }

    private companion object {
        const val ACTION_NEW_ALARM = "app.materialclock.SHORTCUT_NEW_ALARM"
        const val ACTION_TIMER_5 = "app.materialclock.SHORTCUT_TIMER_5"
        const val ACTION_STOPWATCH = "app.materialclock.SHORTCUT_STOPWATCH"
    }
}
