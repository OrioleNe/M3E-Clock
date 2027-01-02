package app.materialclock.ui.sheets

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.materialclock.R

/** One thing that can keep an alarm from being heard, and the system screen that fixes it. */
private class Problem(val message: Int, val action: String, val ownPackage: Boolean, val hideable: Boolean = false)

private fun firstProblem(context: Context, batteryHidden: Boolean): Problem? {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
        return Problem(R.string.warn_notifications, Settings.ACTION_APP_NOTIFICATION_SETTINGS, false)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    ) {
        return Problem(R.string.warn_exact, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    ) {
        return Problem(R.string.warn_fullscreen, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, true)
    }
    if (!batteryHidden &&
        !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    ) {
        // The list of apps, not the direct request: that one needs a permission stores restrict.
        return Problem(R.string.warn_battery, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, false, hideable = true)
    }
    return null
}

/** Shown at the top of the alarms only while something could stop one; gone once it is fixed. */
@Composable
fun ReliabilityCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("reliability", Context.MODE_PRIVATE) }
    var tick by remember { mutableIntStateOf(0) }
    // Looked at again on every return, which is when the person has just changed a setting.
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose {}
    }
    val problem = remember(tick) { firstProblem(context, prefs.getBoolean("batteryHidden", false)) } ?: return

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.warn_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(problem.message), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (problem.hideable) {
                    TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { prefs.edit().putBoolean("batteryHidden", true).apply(); tick++ }) {
                        Text(stringResource(R.string.warn_hide), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                Button(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                    runCatching {
                        val intent = Intent(problem.action)
                        if (problem.ownPackage) intent.data = Uri.parse("package:${context.packageName}")
                        if (problem.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    }
                }) { Text(stringResource(R.string.warn_fix)) }
            }
        }
    }
}
