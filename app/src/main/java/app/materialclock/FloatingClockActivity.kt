package app.materialclock

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.View
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.materialclock.core.ClockTimer
import app.materialclock.core.Stopwatch
import app.materialclock.core.TimerState
import app.materialclock.data.ClockStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Cửa sổ nổi (Ảnh trong ảnh). Chế độ lấy từ extra "mode": clock, timer hoặc stopwatch.
 * Hẹn giờ hoặc bấm giờ chưa chạy thì không hiện gì và đóng ngay.
 */
class FloatingClockActivity : ComponentActivity() {
    private var timer: ClockTimer? = null
    private var stopwatch = Stopwatch()
    private var mode = "clock"

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        mode = intent.getStringExtra("mode") ?: "clock"
        setContentView(FloatView(this))
    }

    override fun onResume() {
        super.onResume()
        if (isInPictureInPictureMode) return
        lifecycleScope.launch {
            val store = ClockStore(applicationContext)
            timer = store.timer.first()
            stopwatch = store.stopwatch.first()
            val ok = when (mode) {
                "timer" -> timer?.state == TimerState.RUNNING
                "stopwatch" -> stopwatch.running
                else -> true
            }
            if (!ok) { finish(); return@launch }
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(2, 1)).build())
        }
    }

    override fun onStop() { super.onStop(); finish() }

    private inner class FloatView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
        }
        init { setBackgroundColor(0xFF111318.toInt()) }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val unit = minOf(w / 2, h)
            var text: String
            var progress = -1f      // 0..1, âm là không vẽ thanh
            var countdown = false
            val now = SystemClock.elapsedRealtime()
            val t = timer
            when {
                mode == "timer" && t != null && t.state == TimerState.RUNNING -> {
                    val ms = t.remaining(now).toMillis()
                    text = String.format(Locale.US, "%02d:%02d:%02d.%02d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000 / 10)
                    progress = t.fractionLeft(now); countdown = true
                }
                mode == "stopwatch" && stopwatch.running -> {
                    val ms = stopwatch.elapsed(now).toMillis()
                    text = String.format(Locale.US, "%02d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms % 1000 / 10)
                }
                else -> {
                    val cal = Calendar.getInstance()
                    val s = cal.get(Calendar.SECOND); val ms = cal.get(Calendar.MILLISECOND)
                    text = String.format(Locale.US, "%02d:%02d:%02d.%03d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), s, ms)
                    if (s >= 56 || s == 0) progress = if (s == 0) 1f else ((s - 56) * 1000 + ms) / 4000f
                }
            }
            paint.textSize = 100f
            paint.textSize = minOf(90 * w / paint.measureText(text), h * 0.35f)
            paint.color = Color.WHITE
            c.drawText(text, w / 2, h * 0.45f, paint)
            if (progress >= 0f) {
                val y = h * 0.63f
                val end = w * (0.1f + 0.8f * progress)
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = unit * 0.035f
                paint.color = 0xFF555555.toInt()
                c.drawLine(w * 0.1f, y + unit * 0.02f, w * 0.9f, y + unit * 0.02f, paint)
                // Sóng chạy theo thời gian; thanh hẹn giờ co dần về bên trái
                val wave = Path()
                var x = w * 0.1f
                val phase = (now % 1000) * Math.PI / 250
                while (x <= end) {
                    val wy = y + unit * 0.02f + unit * 0.03f * Math.sin(x / (unit * 0.045f) - phase).toFloat()
                    if (x == w * 0.1f) wave.moveTo(x, wy) else wave.lineTo(x, wy)
                    x += 3f
                }
                paint.color = 0xFFA8C7FA.toInt()
                c.drawPath(wave, paint)
                paint.style = Paint.Style.FILL
                if (!countdown && mode == "clock") {
                    paint.textSize = unit * 0.15f
                    for (i in 0..3) {
                        paint.color = if (progress >= (i + 1) / 4f) 0xFFA8C7FA.toInt() else 0xFF888888.toInt()
                        c.drawText("${3 - i}", w * (0.1f + 0.2f * (i + 1)), y + unit * 0.23f, paint)
                    }
                }
            }
            postInvalidateOnAnimation()
        }
    }
}
