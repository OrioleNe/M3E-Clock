package app.materialclock.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.materialclock.core.WorldCity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Chọn giờ theo máy, xem giờ tương ứng ở các thành phố đã thêm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZoneConverter(cities: List<WorldCity>, onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    key(round) {
        val now = remember { LocalTime.now() }
        val state = rememberTimePickerState(now.hour, now.minute, true)
        val base = ZonedDateTime.of(LocalDate.now(), LocalTime.of(state.hour, state.minute), ZoneId.systemDefault())
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(app.materialclock.R.string.convert_timezone)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeInput(state)
                    cities.forEach {
                        val t = base.withZoneSameInstant(it.zone)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(it.city, Modifier.weight(1f))
                            Text(t.format(DateTimeFormatter.ofPattern("HH:mm  dd/MM")), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(app.materialclock.R.string.close)) } },
            dismissButton = { TextButton(onClick = { round++ }) { Text(stringResource(app.materialclock.R.string.reset)) } },
        )
    }
}
