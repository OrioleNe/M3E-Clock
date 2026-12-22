package app.materialclock.core

import android.content.Context
import android.content.res.Configuration
import android.icu.text.DisplayContext
import android.icu.text.MeasureFormat
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.ULocale
import app.materialclock.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/**
 * Words the platform already knows in every language it ships, so the app does not translate them.
 *
 * Weekday names, "today" / "tomorrow" and "5 minutes" with the right plural all come from ICU, the
 * same CLDR data the system uses. That makes them correct for any language the phone is set to, not
 * only the ones this app has a `strings.xml` for.
 */
object LocaleText {

    /**
     * Short weekday name ("Mon", "Th 2", "Mo."). A translation may still override the system's
     * choice by defining `day_mon` … `day_sun` for its language; that is how Vietnamese keeps "T.2".
     * A language that does not define them gets the same text as the English default, which is the
     * signal to use the system's name instead.
     */
    fun shortWeekday(context: Context, day: DayOfWeek): String {
        // Alarm cards ask on every redraw, and the lookup below builds a Context; do it once per
        // language and day.
        val key = context.resources.configuration.locales[0].toLanguageTag() + day.name
        return weekdayNames.getOrPut(key) { lookUpShortWeekday(context, day) }
    }

    private val weekdayNames = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun lookUpShortWeekday(context: Context, day: DayOfWeek): String {
        val id = when (day) {
            DayOfWeek.MONDAY -> R.string.day_mon
            DayOfWeek.TUESDAY -> R.string.day_tue
            DayOfWeek.WEDNESDAY -> R.string.day_wed
            DayOfWeek.THURSDAY -> R.string.day_thu
            DayOfWeek.FRIDAY -> R.string.day_fri
            DayOfWeek.SATURDAY -> R.string.day_sat
            DayOfWeek.SUNDAY -> R.string.day_sun
        }
        val own = context.getString(id)
        val english = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) },
        ).getString(id)
        return if (own != english) own else day.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

    /** "Today" or "Tomorrow" in the phone's language, capitalised for the start of a sentence. */
    fun relativeDay(context: Context, tomorrow: Boolean): String {
        val formatter = RelativeDateTimeFormatter.getInstance(
            ULocale.getDefault(),
            null,
            RelativeDateTimeFormatter.Style.LONG,
            DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE,
        )
        val text = formatter.format(
            if (tomorrow) RelativeDateTimeFormatter.Direction.NEXT else RelativeDateTimeFormatter.Direction.THIS,
            RelativeDateTimeFormatter.AbsoluteUnit.DAY,
        )
        // ICU has no entry for a handful of rare locales; the English string is better than nothing.
        return if (text.isNullOrBlank()) context.getString(if (tomorrow) R.string.tomorrow else R.string.today) else text
    }

    /** "1 minute", "5 minutes", "5 phút", "5 минут": the plural rule belongs to the language. */
    fun minutes(count: Int): String = measure(count, MeasureUnit.MINUTE)

    fun seconds(count: Int): String = measure(count, MeasureUnit.SECOND)

    private fun measure(count: Int, unit: MeasureUnit): String =
        MeasureFormat.getInstance(ULocale.getDefault(), MeasureFormat.FormatWidth.WIDE)
            .format(Measure(count, unit))
}
