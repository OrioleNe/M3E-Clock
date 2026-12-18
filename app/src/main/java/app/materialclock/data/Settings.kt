package app.materialclock.data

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

enum class DarkMode(val label: String) { SYSTEM("Theo máy"), LIGHT("Sáng"), DARK("Tối") }

enum class HourFormat(val label: String) { SYSTEM("Theo máy"), H12("12 giờ"), H24("24 giờ") }

enum class DismissMode(val label: String) { TAP("Nhấn"), SWIPE("Vuốt") }

enum class VolumeButtonAction(val label: String) {
    CONTROL_VOLUME("Điều khiển âm lượng"),
    SNOOZE("Báo lại"),
    DISMISS("Dừng"),
    NOTHING("Không làm gì cả"),
}

enum class WeekStart(val label: String, val day: DayOfWeek?) {
    SYSTEM("Máy", null),
    SATURDAY("T7", DayOfWeek.SATURDAY),
    SUNDAY("CN", DayOfWeek.SUNDAY),
    MONDAY("T2", DayOfWeek.MONDAY),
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
