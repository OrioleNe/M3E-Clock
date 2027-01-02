package app.materialclock.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape

/** Chọn nhiều để xóa, đổi thứ tự. [rows] là (tên, khóa sắp xếp). */
@Composable
fun ListEditor(title: String, rows: List<Pair<String, Int>>, onClose: () -> Unit, onSave: (List<Int>) -> Unit) {
    val orderState = remember { mutableStateOf(rows.indices.toList()) }
    var order by orderState
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    val moveItem: (Int, Int) -> Unit = { at, by ->
        val current = orderState.value
        val to = at + by
        if (to in current.indices) orderState.value = current.toMutableList().also { it.add(to, it.removeAt(at)) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column {
                Row {
                    TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { chosen = if (chosen.size == order.size) emptySet() else order.toSet() }) { Text(stringResource(app.materialclock.R.string.select_all)) }
                    TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { order = order.sortedBy { rows[it].second } }) { Text(stringResource(app.materialclock.R.string.sort_by_time)) }
                }
                val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(order, key = { it }) { i ->
                        var dragging by remember { mutableStateOf(false) }
                        var dragOffset by remember { mutableFloatStateOf(0f) }
                        val dragScope = rememberCoroutineScope()
                        var settle by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                        // Let go: the row eases the last bit into its slot instead of snapping.
                        val release: () -> Unit = {
                            dragging = false
                            settle = dragScope.launch {
                                androidx.compose.animation.core.animate(dragOffset, 0f, animationSpec = spring(stiffness = 500f)) { v, _ -> dragOffset = v }
                            }
                        }
                        val elevation by animateDpAsState(
                            targetValue = if (dragging) 8.dp else 0.dp,
                            animationSpec = spring(stiffness = 500f),
                            label = "drag elevation",
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (dragging) 1.03f else 1f,
                            animationSpec = spring(stiffness = 500f),
                            label = "drag scale",
                        )
                        val shape = RoundedCornerShape(20.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                // The row being dragged must not animate its own placement. When it swaps
                                // with a neighbour its slot jumps a whole row while the finger offset is
                                // corrected at once; a placement animation on top of that slides it
                                // backwards for a moment, against the finger. The neighbours still glide.
                                .animateItem(
                                    placementSpec = if (dragging) {
                                        null
                                    } else {
                                        spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)
                                    },
                                )
                                .zIndex(if (dragging || dragOffset != 0f) 1f else 0f)
                                .graphicsLayer {
                                    translationY = dragOffset
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .shadow(elevation, shape)
                                .background(
                                    if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                    shape,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(i in chosen, { on -> chosen = if (on) chosen + i else chosen - i })
                            Text(rows[i].first, Modifier.weight(1f))
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = stringResource(app.materialclock.R.string.drag_to_reorder),
                                modifier = Modifier.padding(12.dp).size(28.dp).pointerInput(i, rowPx) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { settle?.cancel(); dragOffset = 0f; dragging = true },
                                        onDragEnd = { release() },
                                        onDragCancel = { release() },
                                    ) { change, drag ->
                                        change.consume()
                                        dragOffset += drag.y
                                        var at = orderState.value.indexOf(i)
                                        while (dragOffset > rowPx / 2 && at < orderState.value.lastIndex) {
                                            moveItem(at, 1)
                                            dragOffset -= rowPx
                                            at++
                                        }
                                        while (dragOffset < -rowPx / 2 && at > 0) {
                                            moveItem(at, -1)
                                            dragOffset += rowPx
                                            at--
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), enabled = chosen.isNotEmpty(), onClick = { order = order - chosen; chosen = emptySet() }) { Text(stringResource(app.materialclock.R.string.delete_selected)) }
            }
        },
        confirmButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { onSave(order); onClose() }) { Text(stringResource(app.materialclock.R.string.save)) } },
        dismissButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = onClose) { Text(stringResource(app.materialclock.R.string.cancel)) } },
    )
}

/** Bộ đếm giờ đặt sẵn, tự đặt tên. */
@Composable
fun TimerPresets(seconds: Int, onPick: (Int) -> Unit) {
    val ctxW = LocalContext.current
    val prefs = ctxW.getSharedPreferences("presets", Context.MODE_PRIVATE)
    var all by remember { mutableStateOf(prefs.all.mapValues { it.value as Int }) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    fun reload() { all = prefs.all.mapValues { it.value as Int } }
    val presetScroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(presetScroll).mouseScrollable(presetScroll)) {
        AssistChip(onClick = { naming = true }, enabled = seconds > 0, label = { Text("+ ${stringResource(app.materialclock.R.string.save)}") })
        all.forEach { (label, s) ->
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            InputChip(selected = false, onClick = { onPick(s) }, label = { Text(label) },
                trailingIcon = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { prefs.edit().remove(label).apply(); reload(); app.materialclock.widget.QuickTimerWidget.refresh(ctxW) }) { Text("×") } })
        }
    }
    if (naming) AlertDialog(
        onDismissRequest = { naming = false },
        title = { Text(stringResource(app.materialclock.R.string.preset_name)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { prefs.edit().putInt(name.ifBlank { "${seconds}s" }, seconds).apply(); reload(); app.materialclock.widget.QuickTimerWidget.refresh(ctxW); naming = false; name = "" }) { Text(stringResource(app.materialclock.R.string.add)) } },
        dismissButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { naming = false }) { Text(stringResource(app.materialclock.R.string.cancel)) } },
    )
}
