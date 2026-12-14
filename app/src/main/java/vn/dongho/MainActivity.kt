package vn.dongho

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var pip by mutableStateOf(false)
    private var settings by mutableStateOf(false)
    private var overlay: Overlay? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        S.load(this)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { App() }
    }

    override fun onResume() { super.onResume(); overlay?.hide() }

    override fun onPause() { super.onPause(); S.save(this) }

    private fun float() {
        if (!S.floating) { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(2, 1)).build()); return }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return
        }
        overlay?.hide()
        overlay = Overlay(applicationContext).also { it.show() }
        moveTaskToBack(true)
    }

    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (!S.floating) float() }

    override fun onPictureInPictureModeChanged(p: Boolean, c: Configuration) {
        super.onPictureInPictureModeChanged(p, c)
        pip = p
        if (p) settings = false
    }

    @Composable
    private fun App() {
        val main = Color(S.colors[S.color])
        val scheme = if (S.dark) darkColorScheme(primary = lerpWhite(main), onPrimary = Color.Black)
            else expressiveLightColorScheme().copy(primary = main, onPrimary = Color.White, surface = Color(0xFFEBEBEB), background = Color(0xFFEBEBEB))
        MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
            Surface(Modifier.fillMaxSize()) {
                if (settings && !pip) SettingsScreen() else ClockScreen()
            }
        }
    }

    private fun lerpWhite(c: Color) = androidx.compose.ui.graphics.lerp(c, Color.White, 0.5f)

    @Composable
    private fun ClockScreen() {
        var frame by remember { mutableLongStateOf(0L) }
        val tone = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
        DisposableEffect(Unit) { onDispose { tone.release() } }
        LaunchedEffect(Unit) {
            var last = -1L
            while (true) withFrameMillis {
                frame = it
                if (S.mode == 2 && S.running && S.elapsed() >= S.timer) S.reset()
                val second = System.currentTimeMillis() / 1000
                if (S.sound && second != last && S.bar() >= 0 && second % 60 >= 56) { last = second; tone.startTone(ToneGenerator.TONE_PROP_BEEP, 120) }
            }
        }
        Column(Modifier.fillMaxSize().then(if (pip) Modifier else Modifier.safeDrawingPadding().padding(16.dp)),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Card(Modifier.fillMaxWidth().then(if (pip) Modifier.fillMaxHeight() else Modifier.height(220.dp)), shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    val text = remember(frame, S.mode, S.precision, S.saved, S.timer) { S.text() }
                    val bar = remember(frame, S.mode) { S.bar() }
                    Text(text, color = MaterialTheme.colorScheme.primary, maxLines = 1,
                        fontSize = if (pip) 24.sp else 40.sp, fontWeight = FontWeight.Black,
                        fontFamily = listOf(FontFamily.Default, FontFamily.Monospace, FontFamily.Serif)[S.font])
                    if (bar >= 0) {
                        LinearWavyProgressIndicator(progress = { bar }, modifier = Modifier.fillMaxWidth(0.8f))
                        Row(Modifier.fillMaxWidth(0.8f)) {
                            for (i in 0..3) Text("${3 - i}", Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold,
                                color = if (bar >= (i + 1) / 4f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
            if (pip) return@Column
            Spacer(Modifier.weight(1f))
            if (S.mode == 2) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                Wheel(0, "Giờ", 99); Wheel(1, "Phút", 59); Wheel(2, "Giây", 59)
            }
            if (S.mode != 0) Choices(listOf((if (S.running) "Dừng" else "Bắt đầu") to { S.toggle() }, "Đặt lại" to { S.reset() }))
            Button(onClick = { float() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Bật đồng hồ nổi") }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                listOf("Đồng hồ", "Bấm giờ", "Hẹn giờ").forEachIndexed { i, name ->
                    ToggleButton(checked = S.mode == i, onCheckedChange = { S.reset(); S.mode = i }, modifier = Modifier.weight(1f)) { Text(name, maxLines = 1) }
                }
            }
            FilledTonalButton(onClick = { settings = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.align(Alignment.End)) { Text("⚙", fontSize = 24.sp) }
        }
    }

    @Composable
    private fun Choices(items: List<Pair<String, () -> Unit>>) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            items.forEach { (name, action) -> FilledTonalButton(onClick = action, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text(name) } }
        }
    }

    @Composable
    private fun Wheel(i: Int, label: String, max: Int) {
        val state = rememberLazyListState(S.pick[i])
        LaunchedEffect(state) {
            snapshotFlow { state.isScrollInProgress }.drop(1).filter { !it }.collect {
                val half = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.div(2) ?: 0
                S.choose(i, state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0)
            }
        }
        LaunchedEffect(S.pick[i]) { if (!state.isScrollInProgress) state.scrollToItem(S.pick[i]) }
        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label)
            Box(Modifier.height(144.dp)) {
                LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state), userScrollEnabled = !S.running,
                    contentPadding = PaddingValues(vertical = 48.dp), modifier = Modifier.fillMaxSize()) {
                    items(max + 1) { n ->
                        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                            Text(String.format(java.util.Locale.US, "%02d", n), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(top = 48.dp), 3.dp, MaterialTheme.colorScheme.primary)
                HorizontalDivider(Modifier.padding(top = 93.dp), 3.dp, MaterialTheme.colorScheme.primary)
            }
        }
    }

    @Composable
    private fun Item(onClick: () -> Unit, title: String, end: @Composable () -> Unit) {
        ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                end()
            }
        }
    }

    @Composable
    private fun Radios(title: String, options: List<String>, selected: Int, pick: (Int) -> Unit) {
        ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                options.forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().clickable { pick(i) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = i == selected, onClick = { pick(i) })
                        Text(name, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingsScreen() {
        BackHandler { settings = false }
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.fillMaxWidth()) {
                FilledTonalIconButton(onClick = { settings = false }) { Text("←", fontSize = 22.sp) }
                Text("Cài đặt", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Item({ S.dark = !S.dark }, "Chế độ tối") { Switch(checked = S.dark, onCheckedChange = { S.dark = it }) }
            Item({ S.color = (S.color + 1) % 4 }, "Màu chữ đồng hồ") { Box(Modifier.size(36.dp).background(Color(S.colors[S.color]), CircleShape)) }
            Item({ S.font = (S.font + 1) % 3 }, "Kiểu phông chữ đồng hồ") { Text(listOf("Mặc định", "Đơn cách", "Có chân")[S.font]) }
            Item({ S.sound = !S.sound }, "Hiệu ứng âm thanh đồng hồ") { Text(if (S.sound) "Tiếng bíp" else "Không có") }
            Radios("Chế độ hiển thị", listOf("Chế độ Ảnh trong ảnh", "Chế độ Cửa sổ nổi"), if (S.floating) 1 else 0) { S.floating = it == 1 }
            Radios("Độ chính xác hiển thị mili giây", listOf("Độ chính xác cao (100 ms)", "Độ chính xác cực cao (10 ms)", "Đầy đủ (1 ms)"), S.precision) { S.precision = it }
        }
    }
}
