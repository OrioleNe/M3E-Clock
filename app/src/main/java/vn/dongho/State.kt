package vn.dongho

import android.os.SystemClock
import androidx.compose.runtime.*
import java.util.*

object S {
    var mode by mutableIntStateOf(0)
    var running by mutableStateOf(false)
    var base = 0L
    var saved by mutableLongStateOf(0L)
    var timer by mutableLongStateOf(0L)
    var dark by mutableStateOf(false)
    var color by mutableIntStateOf(0)
    var font by mutableIntStateOf(0)
    var sound by mutableStateOf(false)
    var precision by mutableIntStateOf(2)
    var floating by mutableStateOf(false)
    val colors = intArrayOf(0xFF52967A.toInt(), 0xFF1F5FA8.toInt(), 0xFFB03A2E.toInt(), 0xFF6A45A8.toInt())

    val pick = mutableStateListOf(0, 0, 0)
    fun choose(i: Int, v: Int) {
        if (running || pick[i] == v) return
        pick[i] = v
        saved = 0
        timer = (pick[0] * 3600L + pick[1] * 60 + pick[2]) * 1000
    }
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("s", 0)
    fun load(c: android.content.Context) = prefs(c).run {
        dark = getBoolean("dark", false); color = getInt("color", 0); font = getInt("font", 0)
        sound = getBoolean("sound", false); precision = getInt("precision", 2); floating = getBoolean("floating", false)
    }
    fun save(c: android.content.Context) = prefs(c).edit().putBoolean("dark", dark).putInt("color", color).putInt("font", font)
        .putBoolean("sound", sound).putInt("precision", precision).putBoolean("floating", floating).apply()

    fun elapsed() = saved + if (running) SystemClock.elapsedRealtime() - base else 0
    fun reset() { running = false; saved = 0; timer = 0; for (i in 0..2) pick[i] = 0 }
    fun toggle() {
        if (running) { saved = elapsed(); running = false }
        else if (mode == 1 || timer > saved) { base = SystemClock.elapsedRealtime(); running = true }
    }
    // 0..1 trong 4 giây cuối (giữ đầy ở giây 00), -1 nếu ẩn
    fun bar(): Float {
        val c = Calendar.getInstance()
        val s = c.get(Calendar.SECOND)
        return if (mode != 0) -1f else if (s == 0) 1f else if (s >= 56) ((s - 56) * 1000 + c.get(Calendar.MILLISECOND)) / 4000f else -1f
    }
    fun text(): String {
        val t = if (mode == 2) maxOf(0, timer - elapsed()) else elapsed()
        val c = Calendar.getInstance()
        val full = if (mode == 0) String.format(Locale.US, "%02d:%02d:%02d.%03d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND), c.get(Calendar.MILLISECOND))
            else String.format(Locale.US, "%02d:%02d:%02d.%03d", t / 3600000, t / 60000 % 60, t / 1000 % 60, t % 1000)
        return full.dropLast(2 - precision)
    }
}
