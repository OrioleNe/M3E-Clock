package app.materialclock.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.materialclock.R

/** Focus and break lengths and the number of rounds, for a Pomodoro or an interval workout. */
@Composable
fun RoutineDialog(onDismiss: () -> Unit, onStart: (focusMin: Int, breakMin: Int, rounds: Int) -> Unit) {
    var focus by rememberSaveable { mutableIntStateOf(25) }
    var rest by rememberSaveable { mutableIntStateOf(5) }
    var rounds by rememberSaveable { mutableIntStateOf(4) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_routine)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StepperRow(
                    stringResource(R.string.routine_focus),
                    stringResource(R.string.sleep_minutes, focus),
                    onMinus = { focus = (focus - 5).coerceAtLeast(5) },
                    onPlus = { focus = (focus + 5).coerceAtMost(120) },
                )
                StepperRow(
                    stringResource(R.string.routine_break),
                    stringResource(R.string.sleep_minutes, rest),
                    onMinus = { rest = (rest - 1).coerceAtLeast(1) },
                    onPlus = { rest = (rest + 1).coerceAtMost(30) },
                )
                StepperRow(
                    stringResource(R.string.routine_rounds),
                    rounds.toString(),
                    onMinus = { rounds = (rounds - 1).coerceAtLeast(1) },
                    onPlus = { rounds = (rounds + 1).coerceAtMost(20) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(focus, rest, rounds); onDismiss() }) {
                Text(stringResource(R.string.routine_start))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun StepperRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        IconButton(onClick = onMinus) { Icon(Icons.Rounded.Remove, contentDescription = null) }
        Text(value, Modifier.widthIn(min = 72.dp), textAlign = TextAlign.Center)
        IconButton(onClick = onPlus) { Icon(Icons.Rounded.Add, contentDescription = null) }
    }
}
