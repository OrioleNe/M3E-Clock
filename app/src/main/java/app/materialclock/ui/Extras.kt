package app.materialclock.ui

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** Chọn nhiều để xóa, đổi thứ tự. [rows] là (tên, khóa sắp xếp). */
@Composable
fun ListEditor(title: String, rows: List<Pair<String, Int>>, onClose: () -> Unit, onSave: (List<Int>) -> Unit) {
    var order by remember { mutableStateOf(rows.indices.toList()) }
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    fun move(at: Int, by: Int) {
        val to = at + by
        if (to in order.indices) order = order.toMutableList().also { it.add(to, it.removeAt(at)) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row {
                    TextButton(onClick = { chosen = if (chosen.size == order.size) emptySet() else order.toSet() }) { Text("Tất cả") }
                    TextButton(onClick = { order = order.sortedBy { rows[it].second } }) { Text("Xếp theo giờ") }
                }
                order.forEachIndexed { at, i ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(i in chosen, { on -> chosen = if (on) chosen + i else chosen - i })
                        Text(rows[i].first, Modifier.weight(1f))
                        TextButton(onClick = { move(at, -1) }) { Text("↑") }
                        TextButton(onClick = { move(at, 1) }) { Text("↓") }
                    }
                }
                TextButton(enabled = chosen.isNotEmpty(), onClick = { order = order - chosen; chosen = emptySet() }) { Text("Xóa mục đã chọn") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(order); onClose() }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Hủy") } },
    )
}

/** Bộ đếm giờ đặt sẵn, tự đặt tên. */
@Composable
fun TimerPresets(seconds: Int, onPick: (Int) -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("presets", Context.MODE_PRIVATE)
    var all by remember { mutableStateOf(prefs.all.mapValues { it.value as Int }) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    fun reload() { all = prefs.all.mapValues { it.value as Int } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        AssistChip(onClick = { naming = true }, enabled = seconds > 0, label = { Text("+ Lưu") })
        all.forEach { (label, s) ->
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            InputChip(selected = false, onClick = { onPick(s) }, label = { Text(label) },
                trailingIcon = { TextButton(onClick = { prefs.edit().remove(label).apply(); reload() }) { Text("×") } })
        }
    }
    if (naming) AlertDialog(
        onDismissRequest = { naming = false },
        title = { Text("Tên bộ đếm giờ") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { prefs.edit().putInt(name.ifBlank { "${seconds}s" }, seconds).apply(); reload(); naming = false; name = "" }) { Text("Thêm") } },
        dismissButton = { TextButton(onClick = { naming = false }) { Text("Hủy") } },
    )
}
