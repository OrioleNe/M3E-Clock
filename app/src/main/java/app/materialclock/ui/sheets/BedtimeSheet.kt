package app.materialclock.ui.sheets

import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Close
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.materialclock.R
import app.materialclock.ui.isLandscapeLayout
import java.time.LocalTime

/**
 * A sleep schedule: when to go to bed and when to get up. Switched on, it keeps two ordinary
 * daily alarms (one at each time) so that everything the alarms already do, ringing, snoozing,
 * showing in the list, applies; switched off, it removes them.
 */
@Composable
fun BedtimeSheet(
    onDismiss: () -> Unit,
    onApply: (enabled: Boolean, bed: LocalTime, wake: LocalTime, bedLabel: String, wakeLabel: String) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bedtime", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    var bed by remember { mutableStateOf(LocalTime.of(prefs.getInt("bedH", 23), prefs.getInt("bedM", 0))) }
    var wake by remember { mutableStateOf(LocalTime.of(prefs.getInt("wakeH", 6), prefs.getInt("wakeM", 30))) }
    var picking by remember { mutableIntStateOf(0) } // 1 = bed, 2 = wake
    val bedLabel = stringResource(R.string.menu_bedtime)
    val wakeLabel = stringResource(R.string.bedtime_wake)

    fun commit(e: Boolean, b: LocalTime, w: LocalTime) {
        prefs.edit()
            .putBoolean("enabled", e)
            // Switching it off is a "no thanks" too: the card at the top of the alarms does not
            // come back to ask again. The ⋮ menu still has it.
            .apply { if (!e) putBoolean("promptDismissed", true) }
            .putInt("bedH", b.hour).putInt("bedM", b.minute)
            .putInt("wakeH", w.hour).putInt("wakeM", w.minute)
            .apply()
        onApply(e, b, w, bedLabel, wakeLabel)
    }

    val minutes = ((wake.toSecondOfDay() - bed.toSecondOfDay() + 86_400) % 86_400) / 60

    ModalBottomSheet(
        onDismissRequest = {
            // Closed without turning it on: that is a refusal, and the card stops being shown.
            if (!enabled) prefs.edit().putBoolean("promptDismissed", true).apply()
            onDismiss()
        },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.menu_bedtime), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.size(4.dp))
            TimeRow(Icons.Outlined.Bedtime, bedLabel, bed) { picking = 1 }
            TimeRow(Icons.Outlined.LightMode, wakeLabel, wake) { picking = 2 }
            Text(
                stringResource(R.string.bedtime_duration, minutes / 60, minutes % 60),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.bedtime_on), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it; commit(it, bed, wake) },
                    thumbContent = if (enabled) {
                        {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (picking != 0) {
        val initial = if (picking == 1) bed else wake
        val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picking = 0 },
            text = {
                // The dial is tall; on its side the two boxes to type into are what fits.
                if (isLandscapeLayout() || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 640) {
                    TimeInput(state = state)
                } else {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                    val chosen = LocalTime.of(state.hour, state.minute)
                    if (picking == 1) bed = chosen else wake = chosen
                    picking = 0
                    if (enabled) commit(true, bed, wake)
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { picking = 0 }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun TimeRow(icon: ImageVector, label: String, time: LocalTime, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp).defaultMinSize(minHeight = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                "%02d:%02d".format(time.hour, time.minute),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * The strip at the top of the alarms. The first time, it offers the schedule and has a cross; if
 * the person closes it, or opens the sheet and leaves without turning it on, it is gone and the
 * ⋮ menu is the way back. Once the schedule is on, it stays at the top and shows the two times.
 * [version] changes whenever the stored state does, so that the card re-reads it.
 */
@Composable
fun BedtimeCard(version: Int, onOpen: () -> Unit, onDismissPrompt: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bedtime", Context.MODE_PRIVATE) }
    val enabled = remember(version) { prefs.getBoolean("enabled", false) }
    val dismissed = remember(version) { prefs.getBoolean("promptDismissed", false) }
    if (!enabled && dismissed) return
    val bed = remember(version) { LocalTime.of(prefs.getInt("bedH", 23), prefs.getInt("bedM", 0)) }
    val wake = remember(version) { LocalTime.of(prefs.getInt("wakeH", 6), prefs.getInt("wakeM", 30)) }
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp).defaultMinSize(minHeight = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Bedtime, contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.menu_bedtime), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enabled) {
                        "%02d:%02d → %02d:%02d".format(bed.hour, bed.minute, wake.hour, wake.minute)
                    } else {
                        stringResource(R.string.bedtime_prompt)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!enabled) {
                androidx.compose.material3.IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = onDismissPrompt) {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.bedtime_dismiss),
                    )
                }
            }
        }
    }
}
