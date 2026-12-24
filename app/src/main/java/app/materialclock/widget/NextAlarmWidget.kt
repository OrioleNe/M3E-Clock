package app.materialclock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.materialclock.AppLanguage
import app.materialclock.R
import app.materialclock.alarm.AlarmReceiver
import app.materialclock.core.Alarm
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** The next alarm to ring, with a button that skips just that one ring. */
class NextAlarmWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
    }

    companion object {
        /** Redraws every placed copy. Called whenever the alarms are written. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.Default).launch {
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, NextAlarmWidget::class.java))
                if (ids.isEmpty()) return@launch
                val views = build(app, ClockStore(app).alarmsNow())
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }

        private fun build(context: Context, alarms: List<Alarm>): RemoteViews {
            val c = AppLanguage.wrap(context)
            val locale = c.resources.configuration.locales[0]
            val views = RemoteViews(context.packageName, R.layout.widget_next)
            views.setTextViewText(R.id.next_label, c.getString(R.string.widget_next_label))
            val now = ZonedDateTime.now()
            val next = alarms.filter { it.enabled }
                .mapNotNull { a -> a.nextFire(now)?.let { a to it } }
                .minByOrNull { it.second }
            if (next == null) {
                views.setTextViewText(R.id.next_time, "--:--")
                views.setTextViewText(R.id.next_when, c.getString(R.string.alarm_not_scheduled))
                views.setViewVisibility(R.id.next_skip, View.GONE)
            } else {
                val (alarm, at) = next
                views.setTextViewText(R.id.next_time, "%02d:%02d".format(at.hour, at.minute))
                val day = DateTimeFormatter.ofPattern("EEE d/M", locale).format(at)
                views.setTextViewText(R.id.next_when, if (alarm.label.isBlank()) day else "${alarm.label} · $day")
                views.setViewVisibility(R.id.next_skip, View.VISIBLE)
                views.setTextViewText(R.id.next_skip, c.getString(R.string.widget_next_skip))
                views.setOnClickPendingIntent(
                    R.id.next_skip,
                    PendingIntent.getBroadcast(
                        context,
                        70,
                        Intent(context, AlarmReceiver::class.java)
                            .setAction(AlarmReceiver.ACTION_SKIP)
                            .putExtra(AlarmReceiver.EXTRA_ID, alarm.id)
                            .putExtra(AlarmReceiver.EXTRA_AT, at.toInstant().toEpochMilli()),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
            return views
        }
    }
}
