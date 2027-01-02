package app.materialclock.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import app.materialclock.core.CityNames
import app.materialclock.ui.sheets.AddCitySheet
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

/**
 * Chọn giờ theo máy, xem giờ tương ứng ở các thành phố đã thêm.
 *
 * Nút + thêm thành phố chỉ để so sánh: nó nhớ riêng ở đây và không đụng tới danh sách Giờ thế giới.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZoneConverter(cities: List<WorldCity>, onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("converter", Context.MODE_PRIVATE) }
    var extra by remember {
        mutableStateOf(
            prefs.getString("zones", "").orEmpty().split('|').filter { it.isNotBlank() }.mapNotNull { id ->
                runCatching {
                    val (city, region) = CityNames.lookup(id)
                    WorldCity(ZoneId.of(id), city, region)
                }.getOrNull()
            },
        )
    }
    fun saveExtra(list: List<WorldCity>) {
        extra = list
        prefs.edit().putString("zones", list.joinToString("|") { it.zone.id }).apply()
    }
    var adding by remember { mutableStateOf(false) }
    val extras = extra.filter { e -> cities.none { it.zone == e.zone } }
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
                    (cities + extras).forEach {
                        val t = base.withZoneSameInstant(it.zone)
                        val removable = it in extras
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(it.city, Modifier.weight(1f))
                            Text(t.format(DateTimeFormatter.ofPattern("HH:mm  dd/MM")), style = MaterialTheme.typography.titleMedium)
                            if (removable) {
                                IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = { saveExtra(extra.filter { e -> e.zone != it.zone }) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(app.materialclock.R.string.delete), modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Spacer(Modifier.size(28.dp))
                            }
                        }
                    }
                    IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = { adding = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(app.materialclock.R.string.action_add_city))
                    }
                }
            },
            confirmButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = onClose) { Text(stringResource(app.materialclock.R.string.close)) } },
            dismissButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { round++ }) { Text(stringResource(app.materialclock.R.string.reset)) } },
        )
    }
    if (adding) {
        AddCitySheet(
            existing = cities + extras,
            nowUtcMillis = System.currentTimeMillis(),
            onAdd = { saveExtra(extra + it) },
            onDismiss = { adding = false },
        )
    }
}
