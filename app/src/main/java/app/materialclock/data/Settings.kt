package app.materialclock.data

import app.materialclock.R
import app.materialclock.ui.theme.Palette
import java.time.DayOfWeek

/**
 * Every preference the app has, in one tree.
 *
 * Grouped by feature so the shared settings sheet can keep related preferences together without
 * turning persistence into a flat bag of unrelated scalars.
 */
data class ClockSettings(
    val alarms: AlarmSettings = AlarmSettings(),
    val world: WorldClockSettings = WorldClockSettings(),
    val timers: TimerSettings = TimerSettings(),
    val theme: ThemeSettings = ThemeSettings(),
)

data class AlarmSettings(
    /** How long a ringing alarm keeps ringing before it gives up. */
    /** Minutes a ringing alarm keeps going before it gives up. **0 means never.** */
    val silenceAfterMinutes: Int = 10,
    val snoozeMinutes: Int = 10,
    val weekStart: WeekStart = WeekStart.SYSTEM,
    val dismissMode: DismissMode = DismissMode.TAP,
    val volumeButtonAction: VolumeButtonAction = VolumeButtonAction.CONTROL_VOLUME,
    /** A quiet notification half an hour before an alarm, with a button to switch that ring off. */
    val preNotice: Boolean = true,
    /** Stopping an alarm takes solving a sum. */
    val mathToDismiss: Boolean = false,
    /** Stopping an alarm takes shaking the phone. Exclusive with [mathToDismiss]. */
    val shakeToDismiss: Boolean = false,
    /** Each snooze rings louder than the last. */
    val escalateOnSnooze: Boolean = false,
    /** After an alarm is stopped, say the time and date aloud. */
    val speakTime: Boolean = false,
    /** The ring screen starts dark and brightens while the alarm sounds. */
    val sunriseScreen: Boolean = false,
    val volumeRampSeconds: Int = 0,
)

data class WorldClockSettings(
    val showSeconds: Boolean = false,
    val hourFormat: HourFormat = HourFormat.H24,
    val autoHomeClock: Boolean = true,
    val homeTimeZoneId: String? = null,
)

data class TimerSettings(
    /** A `content://` ringtone URI, or null for the system default alarm sound. */
    val soundUri: String? = null,
    val vibrate: Boolean = true,
    val volumeRampSeconds: Int = 0,
)

data class ThemeSettings(
    /**
     * Wallpaper colour is the default, per the platform's own guidance: a clock is a background
     * app and should look like it belongs to the phone rather than to itself. [palette] is what it
     * falls back to when dynamic colour is off, or unavailable below API 31.
     */
    val dynamicColor: Boolean = true,
    val palette: Palette = Palette.CONCEPT,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val amoledBlack: Boolean = false,
)

enum class DarkMode(val labelRes: Int) {
    SYSTEM(R.string.mode_system), LIGHT(R.string.mode_light), DARK(R.string.mode_dark),
}

enum class HourFormat(val labelRes: Int) {
    SYSTEM(R.string.system), H12(R.string.hour_format_12), H24(R.string.hour_format_24),
}

enum class DismissMode(val labelRes: Int) { TAP(R.string.tap), SWIPE(R.string.swipe) }

enum class VolumeButtonAction(val labelRes: Int) {
    CONTROL_VOLUME(R.string.volume_control),
    SNOOZE(R.string.snooze),
    DISMISS(R.string.dismiss),
    NOTHING(R.string.do_nothing),
}

enum class WeekStart(val day: DayOfWeek?) {
    SYSTEM(null),
    FRIDAY(DayOfWeek.FRIDAY),
    SATURDAY(DayOfWeek.SATURDAY),
    SUNDAY(DayOfWeek.SUNDAY),
    MONDAY(DayOfWeek.MONDAY),
}

/**
 * The seven weekday letters, rotated to start on [start].
 *
 * The alarm tile draws these, so the setting has to reach all the way into the grid rather than
 * only into a picker. An app that starts the week on Monday in the editor and on Sunday in the
 * tile is worse than one that never offered the choice.
 */
fun WeekStart.order(systemFirstDay: DayOfWeek): List<DayOfWeek> {
    val first = day ?: systemFirstDay
    return (0..6).map { DayOfWeek.of((first.value - 1 + it) % 7 + 1) }
}
