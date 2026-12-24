package app.materialclock.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import app.materialclock.AppLanguage
import app.materialclock.R
import app.materialclock.alarm.ClockActionReceiver
import app.materialclock.alarm.Notifications

/**
 * Four buttons on the home screen: three timer lengths and the stopwatch. The lengths are the
 * first three saved presets, or 5, 10 and 15 minutes when there are none. A tap starts a timer or
 * toggles the stopwatch without opening the app.
 */
class QuickTimerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        private val SLOTS = intArrayOf(R.id.quick_0, R.id.quick_1, R.id.quick_2)

        /** Redraws every placed copy, after the presets change. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, QuickTimerWidget::class.java))
            ids.forEach { manager.updateAppWidget(it, build(context)) }
        }

        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick)
            val saved = context.getSharedPreferences("presets", Context.MODE_PRIVATE).all.values
                .mapNotNull { it as? Int }
                .filter { it > 0 }
            val lengths = (saved.distinct().sorted() + listOf(300, 600, 900)).distinct().take(3)
            lengths.forEachIndexed { slot, secs ->
                views.setTextViewText(SLOTS[slot], label(secs))
                views.setOnClickPendingIntent(
                    SLOTS[slot],
                    // The length rides in the id extra. Each slot has its own request code so the
                    // three PendingIntents are not folded into one.
                    Notifications.broadcast(context, ClockActionReceiver.ACTION_TIMER_START, 60 + slot, secs.toLong()),
                )
            }
            views.setTextViewText(R.id.quick_sw, AppLanguage.wrap(context).getString(R.string.tab_stopwatch))
            views.setOnClickPendingIntent(
                R.id.quick_sw,
                Notifications.broadcast(context, ClockActionReceiver.ACTION_SW_TOGGLE, 64),
            )
            return views
        }

        private fun label(secs: Int): String =
            if (secs >= 3600) "%d:%02d:%02d".format(secs / 3600, secs % 3600 / 60, secs % 60)
            else "%d:%02d".format(secs / 60, secs % 60)
    }
}
