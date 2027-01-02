package app.materialclock.alarm

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * The card a ringing alarm or timer floats over whatever is on screen. Unlike a banner it stays
 * until it is answered; swiping it left or right answers it. Plain views: a service has no
 * lifecycle for Compose to hang on. All calls are made on the main thread.
 */
class RingOverlay(private val context: Context) {
    private var view: View? = null

    fun show(
        title: String,
        subtitle: String,
        stopLabel: String,
        moreLabel: String,
        onStop: () -> Unit,
        onMore: () -> Unit,
    ): Boolean {
        hide()
        val d = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()

        fun text(value: String, size: Float, color: Int) = TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = Typeface.DEFAULT_BOLD
        }

        fun button(value: String, fill: Int, ink: Int, action: () -> Unit) = text(value, 18f, ink).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(fill); cornerRadius = px(28).toFloat() }
            minHeight = px(56)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            // The pressed one takes room from its neighbour, as the app's button rows do.
            setOnTouchListener { v, e ->
                val to = when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> 1.35f
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
                    else -> null
                }
                val params = v.layoutParams as? LinearLayout.LayoutParams
                if (to != null && params != null) {
                    ValueAnimator.ofFloat(params.weight, to).setDuration(120).apply {
                        addUpdateListener { params.weight = it.animatedValue as Float; v.requestLayout() }
                        start()
                    }
                }
                false
            }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xFF1B2440.toInt()); cornerRadius = px(28).toFloat() }
            setPadding(px(20), px(16), px(20), px(16))
            elevation = px(8).toFloat()
            addView(text(title, 28f, Color.WHITE))
            addView(text(subtitle, 15f, 0xFFBFC6DC.toInt()))
            addView(
                LinearLayout(context).apply {
                    setPadding(0, px(12), 0, 0)
                    addView(
                        button(moreLabel, 0xFF323C5C.toInt(), Color.WHITE, onMore),
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            .apply { marginEnd = px(8) },
                    )
                    addView(
                        button(stopLabel, 0xFFBFD0FF.toInt(), 0xFF14214A.toInt(), onStop),
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                    )
                },
            )
        }

        val root = SwipeFrame(context, onStop).apply {
            setPadding(px(12), px(8), px(12), px(8))
            // No wider than a phone, on a tablet too.
            val width = minOf(context.resources.displayMetrics.widthPixels - px(24), px(480))
            addView(card, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT))
        }

        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }

        return runCatching {
            context.getSystemService(WindowManager::class.java).addView(root, params)
            view = root
        }.isSuccess
    }

    fun hide() {
        view?.let { v -> runCatching { context.getSystemService(WindowManager::class.java).removeView(v) } }
        view = null
    }

    /** Follows a sideways drag, even one that starts on a button, and dismisses past a quarter. */
    private class SwipeFrame(context: Context, private val onSwiped: () -> Unit) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) downX = ev.rawX
            return ev.actionMasked == MotionEvent.ACTION_MOVE && abs(ev.rawX - downX) > slop
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val dx = ev.rawX - downX
            val card = getChildAt(0)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> downX = ev.rawX
                MotionEvent.ACTION_MOVE -> {
                    card.translationX = dx
                    card.alpha = 1f - (abs(dx) / width).coerceAtMost(0.7f)
                }
                MotionEvent.ACTION_UP -> if (abs(dx) > width / 4f) {
                    card.animate().translationX(if (dx > 0) width.toFloat() else -width.toFloat())
                        .alpha(0f).setDuration(150).withEndAction(onSwiped).start()
                } else {
                    card.animate().translationX(0f).alpha(1f).setDuration(150).start()
                }
                MotionEvent.ACTION_CANCEL -> card.animate().translationX(0f).alpha(1f).setDuration(150).start()
            }
            return true
        }
    }

    companion object {
        /** Only over a phone in use: locked or dark, the full-screen alarm does the job. */
        fun usable(context: Context): Boolean =
            Settings.canDrawOverlays(context) &&
                context.getSystemService(PowerManager::class.java).isInteractive &&
                !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    }
}
