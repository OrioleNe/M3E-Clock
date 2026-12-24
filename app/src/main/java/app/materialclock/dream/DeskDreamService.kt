package app.materialclock.dream

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import app.materialclock.AppLanguage
import kotlin.random.Random

/**
 * Desk mode as a screen saver: Settings, Display, Screen saver. Shows the time and date on black
 * while the phone charges. Plain views and the system's own [TextClock], which ticks by itself, so
 * the dream costs next to nothing to keep running. The block drifts a little every minute so that
 * no pixel stays lit in the same place all night.
 */
class DeskDreamService : DreamService() {

    private val handler = Handler(Looper.getMainLooper())
    private var block: LinearLayout? = null

    private val drift = object : Runnable {
        override fun run() {
            val d = resources.displayMetrics.density
            block?.translationX = Random.nextInt(-40, 41) * d
            block?.translationY = Random.nextInt(-60, 61) * d
            handler.postDelayed(this, 60_000L)
        }
    }

    // The date follows the language chosen in the app, not only the system's.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val metrics = resources.displayMetrics
        val shortSide = minOf(metrics.widthPixels, metrics.heightPixels).toFloat()
        val time = TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            setTextColor(Color.parseColor("#D9E2F5"))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextSize(
                TypedValue.COMPLEX_UNIT_PX,
                minOf(metrics.widthPixels * 0.30f, metrics.heightPixels * 0.5f),
            )
        }
        val date = TextClock(this).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            setTextColor(Color.parseColor("#8FA0BC"))
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_PX, shortSide * 0.05f)
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(time)
            addView(date)
        }
        block = column
        setContentView(
            FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                addView(
                    column,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER,
                    ),
                )
            },
        )
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        handler.postDelayed(drift, 60_000L)
        // An LCD backlight is lit whatever is on screen, so there the dream ends after a minute.
        if (app.materialclock.data.PanelType.isLcd(this)) handler.postDelayed({ finish() }, app.materialclock.data.PanelType.LCD_LIMIT_MS)
    }

    override fun onDreamingStopped() {
        handler.removeCallbacksAndMessages(null)
        super.onDreamingStopped()
    }
}
