package app.materialclock.alarm

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.materialclock.R
import app.materialclock.core.TimerState
import app.materialclock.data.ClockSettings
import app.materialclock.data.ClockStore
import app.materialclock.ui.theme.ClockTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * What a finished timer puts on a locked phone. With the screen in use, the system shows the
 * notification that carries this as a banner that stays up instead, with its Stop button.
 */
class TimerRingActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.materialclock.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setVolumeControlStream(AudioManager.STREAM_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        val app = applicationContext
        val store = ClockStore(app)

        setContent {
            val settings by store.settings.collectAsStateWithLifecycle(initialValue = ClockSettings())
            // Stopped from the banner or the app: this screen has nothing left to say.
            LaunchedEffect(Unit) {
                store.timers.collect { list ->
                    if (list.none { it.state == TimerState.FINISHED }) finish()
                }
            }
            ClockTheme(settings.theme) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Text(stringResource(R.string.timer_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.timer_finished), style = MaterialTheme.typography.displayMedium)
                        Button(
                            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                            onClick = {
                                sendBroadcast(
                                    Intent(app, ClockActionReceiver::class.java)
                                        .setAction(ClockActionReceiver.ACTION_TIMER_STOP),
                                )
                                finish()
                            },
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(72.dp),
                        ) { Text(stringResource(R.string.stopwatch_stop), style = MaterialTheme.typography.titleLarge) }
                        FilledTonalButton(
                            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                            onClick = {
                                // Its own scope: restarting the timer closes this screen part-way.
                                CoroutineScope(Dispatchers.Default).launch {
                                    store.timersNow()
                                        .filter { it.state == TimerState.FINISHED }
                                        .forEach { TimerOps.addMinute(app, it.id) }
                                }
                            },
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp),
                        ) { Text(stringResource(R.string.timer_add_minute), style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            25,
            Intent(context, TimerRingActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
