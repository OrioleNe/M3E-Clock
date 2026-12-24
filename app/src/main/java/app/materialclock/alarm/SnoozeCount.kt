package app.materialclock.alarm

import android.content.Context

/** How many times the current ring of an alarm has been snoozed, for the "louder each time" option. */
object SnoozeCount {
    private fun prefs(c: Context) = c.getSharedPreferences("ring", Context.MODE_PRIVATE)

    fun get(c: Context, id: Long): Int = prefs(c).getInt("s$id", 0)

    fun bump(c: Context, id: Long) = prefs(c).edit().putInt("s$id", get(c, id) + 1).apply()

    fun reset(c: Context, id: Long) = prefs(c).edit().remove("s$id").apply()
}
