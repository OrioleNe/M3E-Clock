package app.materialclock.data

import android.content.Context
import androidx.annotation.StringRes
import app.materialclock.R

/** What the person says their screen is. [AUTO] means "try to tell". */
enum class PanelPref(val key: String, @StringRes val labelRes: Int) {
    AUTO("auto", R.string.panel_auto),
    OLED("oled", R.string.panel_oled),
    LCD("lcd", R.string.panel_lcd),
}

/**
 * Whether the screen is an LCD, which matters for desk mode: a lit pixel on an OLED costs power
 * and a black one costs none, so a dark clock can stay up all night. An LCD backlight is on
 * whatever is drawn, so there desk mode and the screen saver end after one minute.
 *
 * Android has no API that says which panel a phone has, and the vendor files that do are closed to
 * apps. So this reads what the person chose. [PanelPref.AUTO] takes the screen to be OLED, because
 * the opposite mistake would cut desk mode short on a phone that does not need it; the setting is
 * there so an LCD owner can say so.
 */
object PanelType {
    private const val FILE = "display"
    private const val KEY = "panel"

    /** How long desk mode may run on an LCD. */
    const val LCD_LIMIT_MS = 60_000L

    fun preference(context: Context): PanelPref {
        val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, PanelPref.AUTO.key)
        return PanelPref.entries.firstOrNull { it.key == saved } ?: PanelPref.AUTO
    }

    fun set(context: Context, pref: PanelPref) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, pref.key).apply()
    }

    fun isLcd(context: Context): Boolean = when (preference(context)) {
        PanelPref.LCD -> true
        PanelPref.OLED -> false
        PanelPref.AUTO -> false // unknown is treated as OLED
    }
}
