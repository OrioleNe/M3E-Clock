package app.materialclock.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.background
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
                val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
                order.forEach { i ->
                    key(i) {
                        var held by remember { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().height(56.dp)
                                .background(if (held) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(i in chosen, { on -> chosen = if (on) chosen + i else chosen - i })
                            Text(rows[i].first, Modifier.weight(1f))
                            // Giữ biểu tượng 3 gạch rồi kéo lên xuống để đổi thứ tự
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = "Giữ và kéo để đổi thứ tự",
                                modifier = Modifier.padding(12.dp).size(28.dp).pointerInput(Unit) {
                                    var acc = 0f
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { acc = 0f; held = true },
                                        onDragEnd = { held = false },
                                        onDragCancel = { held = false },
                                    ) { change, drag ->
                                        change.consume()
                                        acc += drag.y
                                        val at = order.indexOf(i)
                                        if (acc > rowPx / 2 && at < order.lastIndex) { move(at, 1); acc -= rowPx }
                                        else if (acc < -rowPx / 2 && at > 0) { move(at, -1); acc += rowPx }
                                    }
                                },
                            )
                        }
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
