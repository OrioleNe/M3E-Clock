package app.materialclock;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.Rational;
import android.view.View;
import java.util.Calendar;
import java.util.Locale;

/** Floating clock shown in Picture-in-Picture, with a 3-2-1-0 bar before each new minute. */
public class FloatingClockActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new ClockView(this));
    }

    @Override protected void onResume() {
        super.onResume();
        if (!isInPictureInPictureMode()) {
            enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(2, 1)).build());
        }
    }

    @Override protected void onStop() {
        super.onStop();
        finish();
    }

    private static class ClockView extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ClockView(Context context) {
            super(context);
            setBackgroundColor(0xFF111318);
            mPaint.setTextAlign(Paint.Align.CENTER);
            mPaint.setTypeface(Typeface.DEFAULT_BOLD);
            mPaint.setFontFeatureSettings("tnum");
        }

        @Override protected void onDraw(Canvas canvas) {
            final Calendar c = Calendar.getInstance();
            final int s = c.get(Calendar.SECOND);
            final int ms = c.get(Calendar.MILLISECOND);
            final String text = String.format(Locale.US, "%02d:%02d:%02d.%03d",
                    c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), s, ms);
            final float w = getWidth();
            final float h = getHeight();
            mPaint.setTextSize(100);
            mPaint.setTextSize(Math.min(90 * w / mPaint.measureText(text), h * 0.35f));
            mPaint.setColor(Color.WHITE);
            canvas.drawText(text, w / 2, h * 0.45f, mPaint);
            if (s >= 56 || s == 0) {
                final float progress = s == 0 ? 1f : ((s - 56) * 1000 + ms) / 4000f;
                final float unit = Math.min(w / 2, h);
                final float y = h * 0.63f;
                mPaint.setColor(0xFF555555);
                canvas.drawRect(w * 0.1f, y, w * 0.9f, y + unit * 0.04f, mPaint);
                mPaint.setColor(0xFFA8C7FA);
                final android.graphics.Path wave = new android.graphics.Path();
                final float end = w * (0.1f + 0.8f * progress);
                for (float x = w * 0.1f; x <= end; x += 3) {
                    final float wy = y + unit * 0.02f + unit * 0.03f
                            * (float) Math.sin(x / (unit * 0.045f) - ms * Math.PI / 250);
                    if (x == w * 0.1f) wave.moveTo(x, wy); else wave.lineTo(x, wy);
                }
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(unit * 0.035f);
                mPaint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawPath(wave, mPaint);
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setTextSize(unit * 0.15f);
                for (int i = 0; i < 4; i++) {
                    mPaint.setColor(progress >= (i + 1) / 4f ? 0xFFA8C7FA : 0xFF888888);
                    canvas.drawText(String.valueOf(3 - i), w * (0.1f + 0.2f * (i + 1)),
                            y + unit * 0.23f, mPaint);
                }
            }
            postInvalidateOnAnimation();
        }
    }
}
