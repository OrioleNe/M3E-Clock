package app.materialclock.ui.sheets

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.materialclock.R
import app.materialclock.alarm.SleepTimerService

/** Pick how long until the music stops. Shows a way to cancel when one is already running. */
@Composable
fun SleepTimerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val active = SleepTimerService.active
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer_title)) },
        text = {
            // Scrolls in a window too short for all six.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                listOf(15, 30, 45, 60, 90, 120).forEach { minutes ->
                    TextButton(
                        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                        onClick = {
                            SleepTimerService.start(context, minutes)
                            Toast.makeText(
                                context,
                                context.getString(R.string.sleep_timer_started, minutes),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.sleep_minutes, minutes)) }
                }
            }
        },
        confirmButton = {
            if (active) {
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { SleepTimerService.stop(context); onDismiss() }) {
                    Text(stringResource(R.string.sleep_timer_off))
                }
            }
        },
        dismissButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
