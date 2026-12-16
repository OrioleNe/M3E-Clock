package app.materialclock

import android.content.Intent
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.widget.Toast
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
    private var pip by mutableStateOf(false)
    private var lastAuto: Boolean? = null

    private fun floatMode() = when (CurrentTab.name) {
        "WORLD" -> "clock"; "TIMERS" -> "timer"; "STOPWATCH" -> "stopwatch"; else -> null
    }

    /** Chỉ thu nhỏ khi có gì để hiện: đồng hồ luôn có; hẹn giờ và bấm giờ phải đang chạy. */
    private fun canFloat() = when (floatMode()) {
        "clock" -> true
        "timer" -> FloatState.timer?.state == TimerState.RUNNING
        "stopwatch" -> FloatState.stopwatch.running
        else -> false
    }

    private fun pipParams(auto: Boolean): PictureInPictureParams =
        PictureInPictureParams.Builder().setAspectRatio(Rational(2, 1)).also {
            if (Build.VERSION.SDK_INT >= 31) it.setAutoEnterEnabled(auto)
        }.build()

    private fun refreshPip() {
        FloatState.mode = floatMode() ?: "clock"
        val ok = canFloat()
        if (ok != lastAuto) { lastAuto = ok; setPictureInPictureParams(pipParams(ok)) }
    }

    /** Từ menu ⋮ ở màn hình chính của app. */
    fun enterFloating() {
        if (canFloat()) enterPictureInPictureMode(pipParams(true))
        else Toast.makeText(this, "Hẹn giờ hoặc bấm giờ chưa chạy", Toast.LENGTH_SHORT).show()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && canFloat()) enterPictureInPictureMode(pipParams(true))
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
        // Edge-to-edge is enabled inside ClockTheme, where the effective dark/light state is known
        // and the system-bar icon contrast can be set to match it.
        setContent {
            if (pip) AndroidView(factory = { FloatView(it) }, modifier = Modifier.fillMaxSize())
            else ClockApp(startTab = startTab)
        }
        lifecycleScope.launch {
            val store = ClockStore(applicationContext)
            launch { store.timer.collect { FloatState.timer = it } }
            launch { store.stopwatch.collect { FloatState.stopwatch = it } }
            while (true) { refreshPip(); delay(300) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startTab = intent.getStringExtra(Notifications.EXTRA_TAB)
    }
}
