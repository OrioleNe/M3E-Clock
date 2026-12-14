package vn.dongho

import android.content.Context
import android.graphics.*
import android.view.*

class Overlay(context: Context) : View(context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val p = WindowManager.LayoutParams((230 * d).toInt(), (100 * d).toInt(),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT)
    private var x0 = 0f; private var y0 = 0f; private var px = 0; private var py = 0; private var moved = false

    fun show() = wm.addView(this, p)
    fun hide() { if (isAttachedToWindow) wm.removeView(this) }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) { x0 = e.rawX; y0 = e.rawY; px = p.x; py = p.y; moved = false }
        if (e.action == MotionEvent.ACTION_MOVE) {
            val dx = e.rawX - x0; val dy = e.rawY - y0
            if (Math.abs(dx) + Math.abs(dy) > 8 * d) moved = true
            if (moved) { p.x = px + dx.toInt(); p.y = py + dy.toInt(); wm.updateViewLayout(this, p) }
        }
        if (e.action == MotionEvent.ACTION_UP && !moved) hide()
        return true
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = if (S.dark) 0xFF202224.toInt() else 0xFFF2F2F2.toInt()
        c.drawRoundRect(0f, 0f, w, h, 28 * d, 28 * d, paint)
        paint.color = S.colors[S.color]
        paint.typeface = Typeface.create(arrayOf(Typeface.DEFAULT, Typeface.MONOSPACE, Typeface.SERIF)[S.font], Typeface.BOLD)
        paint.textSize = 30 * d
        c.drawText(S.text(), w / 2, h * 0.45f, paint)
        val bar = S.bar()
        if (bar >= 0) {
            c.drawRect(w * 0.1f, h * 0.6f, w * (0.1f + 0.8f * bar), h * 0.65f, paint)
            paint.textSize = 14 * d
            for (i in 0..3) c.drawText("${3 - i}", w * (0.1f + 0.2f * (i + 1)), h * 0.87f, paint)
        }
        postInvalidateOnAnimation()
    }
}
