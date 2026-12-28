package app.materialclock.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.materialclock.R
import app.materialclock.core.Alarm
import app.materialclock.core.ClockTimer
import app.materialclock.core.Lap
import app.materialclock.core.Stopwatch
import app.materialclock.core.TimerState
import app.materialclock.core.WorldCity
import app.materialclock.ui.theme.Palette
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import app.materialclock.core.CityNames
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.prefs: DataStore<Preferences> by preferencesDataStore("clock")

/**
 * Everything that has to survive the process.
 *
 * Preferences DataStore rather than Room: the whole dataset is a handful of alarms, a handful of
 * cities and two dozen scalars, and none of it is queried; it is read once at start and written
 * whole. A database would add a schema, a migration story and a code generator to store what fits
 * in a few kilobytes of JSON.
 *
 * Alarms and cities are JSON *strings* inside the preference file, using `org.json`, which is in
 * the platform. Adding kotlinx-serialization for two record types would be a plugin, a dependency
 * and a compiler step to save about forty lines.
 *
 * Reads are cold flows. Writes are suspending and atomic per call, so a crash mid-write leaves the
 * previous state rather than half of the new one. For the alarm list that is the difference between
 * an alarm that does not ring and an alarm list that cannot be parsed.
 */
class ClockStore(private val context: Context) {

    val settings: Flow<ClockSettings> = context.prefs.data.map { it.toSettings() }
    val alarms: Flow<List<Alarm>> = context.prefs.data.map { p ->
        p[KEY_ALARMS]?.let(::parseAlarms) ?: seedAlarms()
    }
    val cities: Flow<List<WorldCity>> = context.prefs.data.map { p ->
        p[KEY_CITIES]?.let(::parseCities) ?: seedCities()
    }
    val timers: Flow<List<ClockTimer>> = context.prefs.data.map { readTimers(it[KEY_TIMERS], it[KEY_TIMER]) }
    val stopwatch: Flow<Stopwatch> = context.prefs.data.map { p ->
        p[KEY_STOPWATCH]?.let(::parseStopwatch) ?: Stopwatch()
    }

    /** A one-shot read, for the receivers and services that have no scope to collect in. */
    suspend fun settingsNow(): ClockSettings = settings.first()
    suspend fun alarmsNow(): List<Alarm> = alarms.first()
    suspend fun timersNow(): List<ClockTimer> = timers.first()

    suspend fun createBackup(): String {
        val snapshot = context.prefs.data.first()
        val savedAlarms = snapshot[KEY_ALARMS]?.let(::parseAlarms) ?: seedAlarms()
        val savedCities = snapshot[KEY_CITIES]?.let(::parseCities) ?: seedCities()
        return JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", BACKUP_VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("alarms", JSONArray(encodeAlarms(savedAlarms)))
            .put("cities", JSONArray(encodeCities(savedCities)))
            .put("settings", snapshot.toSettings().toBackupJson())
            .toString(2)
    }

    /**
     * Validate the complete file before the single atomic preferences write. Running timer and
     * stopwatch state is intentionally not portable: both use elapsed-realtime values.
     */
    suspend fun restoreBackup(encoded: String) {
        require(encoded.length <= MAX_BACKUP_LENGTH) { "Backup file is too large" }
        val root = JSONObject(encoded)
        require(root.getString("format") == BACKUP_FORMAT) { "Not a Clock backup file" }
        require(root.getInt("version") == BACKUP_VERSION) { "Unsupported backup version" }

        val restoredAlarms = parseBackupAlarms(root.getJSONArray("alarms"))
        val restoredCities = parseBackupCities(root.getJSONArray("cities"))
        val restoredSettings = root.getJSONObject("settings").toClockSettings()
        val nextId = restoredAlarms.maxOfOrNull { it.id + 1 }?.coerceAtLeast(100L) ?: 100L

        context.prefs.edit { prefs ->
            prefs[KEY_ALARMS] = encodeAlarms(restoredAlarms)
            prefs[KEY_CITIES] = encodeCities(restoredCities)
            prefs.writeSettings(restoredSettings)
            prefs[KEY_NEXT_ID] = maxOf(prefs[KEY_NEXT_ID] ?: 100L, nextId)
        }
    }

    suspend fun putAlarms(list: List<Alarm>) {
        context.prefs.edit { it[KEY_ALARMS] = encodeAlarms(list) }
        app.materialclock.widget.NextAlarmWidget.refresh(context)
    }

    suspend fun putCities(list: List<WorldCity>) {
        context.prefs.edit { it[KEY_CITIES] = encodeCities(list) }
    }

    /** One atomic read-modify-write, so the app and a notification button cannot overwrite each other. */
    suspend fun editTimers(block: (List<ClockTimer>) -> List<ClockTimer>) {
        context.prefs.edit { p ->
            val next = block(readTimers(p[KEY_TIMERS], p[KEY_TIMER]))
            p[KEY_TIMERS] = JSONArray(next.map { JSONObject(encodeTimer(it)) }).toString()
            p.remove(KEY_TIMER)
        }
    }

    suspend fun putStopwatch(s: Stopwatch) {
        context.prefs.edit { it[KEY_STOPWATCH] = encodeStopwatch(s) }
    }

    /** Monotonic ids, so a rescheduled alarm never collides with a PendingIntent request code. */
    suspend fun nextId(): Long {
        var out = 0L
        context.prefs.edit { p ->
            out = (p[KEY_NEXT_ID] ?: 100L)
            p[KEY_NEXT_ID] = out + 1
        }
        return out
    }

    /* ── Widgets ────────────────────────────────────────────────────────────────────────── */

    /**
     * One key per widget id, not one blob holding them all.
     *
     * `DataStore.edit` is atomic per call but not across calls, and two config activities can be
     * alive at once, whether that is two widgets dropped in quick succession or a reconfigure
     * racing a pin callback. A shared map would lose the first write. Per-key also makes deletion
     * a `remove` and the orphan sweep a prefix scan.
     */
    fun widgetConfig(id: Int): Flow<WidgetConfig?> =
        context.prefs.data.map { p -> p[widgetKey(id)]?.let(::parseWidgetConfig) }

    suspend fun widgetConfigNow(id: Int): WidgetConfig? = widgetConfig(id).first()

    suspend fun putWidgetConfig(id: Int, config: WidgetConfig) {
        context.prefs.edit { it[widgetKey(id)] = encodeWidgetConfig(config) }
    }

    /**
     * Also the cancelled-add path: a host that never gets `RESULT_OK` deletes the id and sends
     * `onDeleted`, so one cleanup site covers both and the two cases need not be told apart.
     */
    suspend fun deleteWidgetConfigs(ids: IntArray) {
        context.prefs.edit { p -> ids.forEach { p.remove(widgetKey(it)) } }
    }

    /**
     * Restore-from-backup remap. Every removal happens before any write, in one transaction,
     * because an id may appear in both lists and a naive pairwise loop would delete what it just
     * wrote.
     */
    suspend fun remapWidgetConfigs(old: IntArray, new: IntArray) {
        context.prefs.edit { p ->
            val carried = old.map { p[widgetKey(it)] }
            old.forEach { p.remove(widgetKey(it)) }
            carried.forEachIndexed { i, value ->
                if (value != null && i < new.size) p[widgetKey(new[i])] = value
            }
        }
    }

    /** Safety net for records whose widget vanished without an `onDeleted` (a restore, a crash). */
    suspend fun sweepWidgetConfigs(liveIds: IntArray) {
        val live = liveIds.toHashSet()
        context.prefs.edit { p ->
            p.asMap().keys
                .map { it.name }
                .filter { it.startsWith(WIDGET_PREFIX) }
                .filter { it.removePrefix(WIDGET_PREFIX).toIntOrNull() !in live }
                .forEach { p.remove(stringPreferencesKey(it)) }
        }
    }

    suspend fun update(block: (ClockSettings) -> ClockSettings) {
        context.prefs.edit { p -> p.writeSettings(block(p.toSettings())) }
    }

    /** Báo thức mẫu, đặt tên theo ngôn ngữ máy tại thời điểm tạo. */
    private fun seedAlarms() = listOf(
        Alarm(1, LocalTime.of(6, 40), context.getString(R.string.seed_alarm_gym), setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
        Alarm(2, LocalTime.of(7, 15), context.getString(R.string.seed_alarm_work), Alarm.WEEKDAYS),
        Alarm(3, LocalTime.of(8, 0), context.getString(R.string.seed_alarm_standup), setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), enabled = false),
    )

    /** Thành phố mẫu; tên và quốc gia lấy theo ngôn ngữ máy tại thời điểm tạo. */
    private fun seedCities() = listOf("America/Los_Angeles", "Europe/London", "Asia/Tokyo").map { id ->
        val (city, region) = CityNames.lookup(id)
        WorldCity(ZoneId.of(id), city, region)
    }

    private companion object {
        const val BACKUP_FORMAT = "com.ori.deskclock.backup"
        const val BACKUP_VERSION = 1
        const val MAX_BACKUP_LENGTH = 1_048_576
        const val WIDGET_PREFIX = "widget:"
        fun widgetKey(id: Int) = stringPreferencesKey("$WIDGET_PREFIX$id")

        val KEY_ALARMS = stringPreferencesKey("alarms")
        val KEY_CITIES = stringPreferencesKey("cities")
        val KEY_TIMER = stringPreferencesKey("timer")
        val KEY_TIMERS = stringPreferencesKey("timers_v2")
        val KEY_STOPWATCH = stringPreferencesKey("stopwatch")
        val KEY_NEXT_ID = longPreferencesKey("nextId")

        val KEY_SILENCE = intPreferencesKey("silenceAfter")
        val KEY_SNOOZE = intPreferencesKey("snooze")
        val KEY_WEEK_START = stringPreferencesKey("weekStart")
        val KEY_DISMISS_MODE = stringPreferencesKey("dismissMode")
        val KEY_VOLUME_BUTTON_ACTION = stringPreferencesKey("volumeButtonAction")
        val KEY_ALARM_VOLUME_RAMP = intPreferencesKey("alarmVolumeRamp")
        val KEY_SECONDS = booleanPreferencesKey("showSeconds")
        val KEY_HOUR_FORMAT = stringPreferencesKey("hourFormat24")
        val KEY_AUTO_HOME_CLOCK = booleanPreferencesKey("autoHomeClock")
        val KEY_HOME_TIME_ZONE = stringPreferencesKey("homeTimeZone")
        val KEY_TIMER_SOUND = stringPreferencesKey("timerSound")
        val KEY_TIMER_VIBRATE = booleanPreferencesKey("timerVibrate")
        val KEY_TIMER_VOLUME_RAMP = intPreferencesKey("timerVolumeRamp")
        val KEY_DYNAMIC = booleanPreferencesKey("dynamicColor2")
        val KEY_PALETTE = stringPreferencesKey("palette")
        val KEY_DARK = stringPreferencesKey("darkMode")
        val KEY_AMOLED = booleanPreferencesKey("amoled")
    }
}

/* ── Settings ⇄ preferences ─────────────────────────────────────────────────────────────────── */

private fun Preferences.toSettings() = ClockSettings(
    alarms = AlarmSettings(
        silenceAfterMinutes = silenceMinutes(this[intPreferencesKey("silenceAfter")]),
        snoozeMinutes = (this[intPreferencesKey("snooze")] ?: 10).coerceIn(1, 30),
        weekStart = enumOr(this[stringPreferencesKey("weekStart")], WeekStart.SYSTEM),
        dismissMode = enumOr(this[stringPreferencesKey("dismissMode")], DismissMode.TAP),
        volumeButtonAction = enumOr(
            this[stringPreferencesKey("volumeButtonAction")],
            VolumeButtonAction.CONTROL_VOLUME,
        ),
        volumeRampSeconds = rampSeconds(this[intPreferencesKey("alarmVolumeRamp")]),
        preNotice = this[booleanPreferencesKey("preNotice")] ?: true,
        mathToDismiss = this[booleanPreferencesKey("mathToDismiss")] ?: false,
        shakeToDismiss = this[booleanPreferencesKey("shakeToDismiss")] ?: false,
        escalateOnSnooze = this[booleanPreferencesKey("escalateOnSnooze")] ?: false,
        speakTime = this[booleanPreferencesKey("speakTime")] ?: false,
        sunriseScreen = this[booleanPreferencesKey("sunriseScreen")] ?: false,
    ),
    world = WorldClockSettings(
        showSeconds = this[booleanPreferencesKey("showSeconds")] ?: false,
        hourFormat = enumOr(this[stringPreferencesKey("hourFormat24")], HourFormat.H24),
        autoHomeClock = this[booleanPreferencesKey("autoHomeClock")] ?: true,
        homeTimeZoneId = this[stringPreferencesKey("homeTimeZone")]
            ?.takeIf { runCatching { ZoneId.of(it) }.isSuccess },
    ),
    timers = TimerSettings(
        soundUri = this[stringPreferencesKey("timerSound")],
        vibrate = this[booleanPreferencesKey("timerVibrate")] ?: true,
        volumeRampSeconds = rampSeconds(this[intPreferencesKey("timerVolumeRamp")]),
    ),
    theme = ThemeSettings(
        dynamicColor = this[booleanPreferencesKey("dynamicColor2")] ?: true,
        palette = enumOr(this[stringPreferencesKey("palette")], Palette.CONCEPT),
        darkMode = enumOr(this[stringPreferencesKey("darkMode")], DarkMode.SYSTEM),
        amoledBlack = this[booleanPreferencesKey("amoled")] ?: false,
    ),
)

private fun silenceMinutes(value: Int?): Int = when (value) {
    30 -> 25
    else -> value?.takeIf { it in setOf(0, 1, 5, 10, 15, 20, 25) } ?: 10
}

private fun rampSeconds(value: Int?): Int {
    if (value == null || value <= 0) return 0
    return (((value.toLong() + 2) / 5) * 5).coerceIn(5, 60).toInt()
}

private fun androidx.datastore.preferences.core.MutablePreferences.writeSettings(s: ClockSettings) {
    this[intPreferencesKey("silenceAfter")] = s.alarms.silenceAfterMinutes
    this[intPreferencesKey("snooze")] = s.alarms.snoozeMinutes
    this[booleanPreferencesKey("preNotice")] = s.alarms.preNotice
    this[booleanPreferencesKey("mathToDismiss")] = s.alarms.mathToDismiss
    this[booleanPreferencesKey("shakeToDismiss")] = s.alarms.shakeToDismiss
    this[booleanPreferencesKey("escalateOnSnooze")] = s.alarms.escalateOnSnooze
    this[booleanPreferencesKey("speakTime")] = s.alarms.speakTime
    this[booleanPreferencesKey("sunriseScreen")] = s.alarms.sunriseScreen
    this[stringPreferencesKey("weekStart")] = s.alarms.weekStart.name
    this[stringPreferencesKey("dismissMode")] = s.alarms.dismissMode.name
    this[stringPreferencesKey("volumeButtonAction")] = s.alarms.volumeButtonAction.name
    this[intPreferencesKey("alarmVolumeRamp")] = s.alarms.volumeRampSeconds
    this[booleanPreferencesKey("showSeconds")] = s.world.showSeconds
    this[stringPreferencesKey("hourFormat24")] = s.world.hourFormat.name
    this[booleanPreferencesKey("autoHomeClock")] = s.world.autoHomeClock
    s.world.homeTimeZoneId
        ?.let { this[stringPreferencesKey("homeTimeZone")] = it }
        ?: remove(stringPreferencesKey("homeTimeZone"))
    s.timers.soundUri
        ?.let { this[stringPreferencesKey("timerSound")] = it }
        ?: remove(stringPreferencesKey("timerSound"))
    this[booleanPreferencesKey("timerVibrate")] = s.timers.vibrate
    this[intPreferencesKey("timerVolumeRamp")] = s.timers.volumeRampSeconds
    this[booleanPreferencesKey("dynamicColor2")] = s.theme.dynamicColor
    this[stringPreferencesKey("palette")] = s.theme.palette.name
    this[stringPreferencesKey("darkMode")] = s.theme.darkMode.name
    this[booleanPreferencesKey("amoled")] = s.theme.amoledBlack
}

private fun ClockSettings.toBackupJson() = JSONObject()
    .put(
        "alarms",
        JSONObject()
            .put("silenceAfterMinutes", alarms.silenceAfterMinutes)
            .put("snoozeMinutes", alarms.snoozeMinutes)
            .put("preNotice", alarms.preNotice)
            .put("mathToDismiss", alarms.mathToDismiss)
            .put("shakeToDismiss", alarms.shakeToDismiss)
            .put("escalateOnSnooze", alarms.escalateOnSnooze)
            .put("speakTime", alarms.speakTime)
            .put("sunriseScreen", alarms.sunriseScreen)
            .put("weekStart", alarms.weekStart.name)
            .put("dismissMode", alarms.dismissMode.name)
            .put("volumeButtonAction", alarms.volumeButtonAction.name)
            .put("volumeRampSeconds", alarms.volumeRampSeconds),
    )
    .put(
        "world",
        JSONObject()
            .put("showSeconds", world.showSeconds)
            .put("hourFormat", world.hourFormat.name)
            .put("autoHomeClock", world.autoHomeClock)
            .put("homeTimeZoneId", world.homeTimeZoneId ?: JSONObject.NULL),
    )
    .put(
        "timers",
        JSONObject()
            .put("soundUri", timers.soundUri ?: JSONObject.NULL)
            .put("vibrate", timers.vibrate)
            .put("volumeRampSeconds", timers.volumeRampSeconds),
    )
    .put(
        "theme",
        JSONObject()
            .put("dynamicColor", theme.dynamicColor)
            .put("palette", theme.palette.name)
            .put("darkMode", theme.darkMode.name)
            .put("amoledBlack", theme.amoledBlack),
    )

private fun JSONObject.toClockSettings(): ClockSettings {
    val alarmJson = getJSONObject("alarms")
    val silenceAfter = alarmJson.getInt("silenceAfterMinutes")
    val snooze = alarmJson.getInt("snoozeMinutes")
    val alarmRamp = alarmJson.getInt("volumeRampSeconds")
    require(silenceAfter in setOf(0, 1, 5, 10, 15, 20, 25)) { "Invalid silence-after value" }
    require(snooze in 1..30) { "Invalid snooze duration" }
    require(alarmRamp in 0..60 && (alarmRamp == 0 || alarmRamp % 5 == 0)) { "Invalid alarm volume ramp" }

    val worldJson = getJSONObject("world")
    val homeZoneId = worldJson.optionalBackupString("homeTimeZoneId")
    homeZoneId?.let { ZoneId.of(it) }

    val timerJson = getJSONObject("timers")
    val timerRamp = timerJson.getInt("volumeRampSeconds")
    require(timerRamp in 0..60 && (timerRamp == 0 || timerRamp % 5 == 0)) { "Invalid timer volume ramp" }

    val themeJson = getJSONObject("theme")
    return ClockSettings(
        alarms = AlarmSettings(
            silenceAfterMinutes = silenceAfter,
            snoozeMinutes = snooze,
            weekStart = alarmJson.backupEnum("weekStart"),
            dismissMode = alarmJson.backupEnum("dismissMode"),
            volumeButtonAction = alarmJson.backupEnum("volumeButtonAction"),
            volumeRampSeconds = alarmRamp,
            // Absent from backups made before these existed.
            preNotice = alarmJson.optBoolean("preNotice", true),
            mathToDismiss = alarmJson.optBoolean("mathToDismiss", false),
            shakeToDismiss = alarmJson.optBoolean("shakeToDismiss", false),
            escalateOnSnooze = alarmJson.optBoolean("escalateOnSnooze", false),
            speakTime = alarmJson.optBoolean("speakTime", false),
            sunriseScreen = alarmJson.optBoolean("sunriseScreen", false),
        ),
        world = WorldClockSettings(
            showSeconds = worldJson.getBoolean("showSeconds"),
            hourFormat = worldJson.backupEnum("hourFormat"),
            autoHomeClock = worldJson.getBoolean("autoHomeClock"),
            homeTimeZoneId = homeZoneId,
        ),
        timers = TimerSettings(
            soundUri = timerJson.optionalBackupString("soundUri"),
            vibrate = timerJson.getBoolean("vibrate"),
            volumeRampSeconds = timerRamp,
        ),
        theme = ThemeSettings(
            dynamicColor = themeJson.getBoolean("dynamicColor"),
            palette = themeJson.backupEnum("palette"),
            darkMode = themeJson.backupEnum("darkMode"),
            amoledBlack = themeJson.getBoolean("amoledBlack"),
        ),
    )
}

private inline fun <reified E : Enum<E>> JSONObject.backupEnum(name: String): E =
    runCatching { enumValueOf<E>(getString(name)) }
        .getOrElse { throw IllegalArgumentException("Invalid value for $name in backup", it) }

private fun JSONObject.optionalBackupString(name: String): String? =
    when (val value = opt(name)) {
        null, JSONObject.NULL -> null
        is String -> value
        else -> throw IllegalArgumentException("Invalid value for $name in backup")
    }

private fun parseBackupAlarms(array: JSONArray): List<Alarm> {
    require(array.length() <= 1000) { "Backup has too many alarms" }
    val alarms = (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val id = item.getLong("id")
        val timeSeconds = item.getLong("time")
        require(id in 1..Int.MAX_VALUE.toLong()) { "Invalid alarm id" }
        require(timeSeconds in 0..86_399) { "Invalid alarm time" }
        val daysJson = item.getJSONArray("days")
        val days = (0 until daysJson.length()).map { DayOfWeek.of(daysJson.getInt(it)) }.toSet()
        require(days.size == daysJson.length()) { "Duplicate alarm repeat days" }
        val sound = item.optionalBackupString("sound")
        val snoozed = item.optLong("snoozed").takeIf { it > 0L }
        Alarm(
            id = id,
            time = LocalTime.ofSecondOfDay(timeSeconds),
            label = item.getString("label").also { require(it.length <= 256) { "Alarm label too long" } },
            days = days,
            enabled = item.getBoolean("enabled"),
            vibrate = item.getBoolean("vibrate"),
            soundUri = sound,
            snoozedUntilMillis = snoozed,
            resumeOnEpochDay = item.optLong("resume").takeIf { it > 0L },
            onDateEpochDay = item.optLong("onDate").takeIf { it > 0L },
        )
    }
    require(alarms.map { it.id }.distinct().size == alarms.size) { "Duplicate alarm id" }
    return alarms
}

private fun parseBackupCities(array: JSONArray): List<WorldCity> {
    require(array.length() <= 1000) { "Backup has too many cities" }
    val cities = (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val zone = ZoneId.of(item.getString("zone"))
        val city = item.getString("city").also { require(it.length <= 128) { "City name too long" } }
        val region = item.getString("region").also { require(it.length <= 128) { "Region name too long" } }
        WorldCity(zone, city, region)
    }
    require(cities.map { it.zone }.distinct().size == cities.size) { "Duplicate city time zone" }
    return cities
}

/** Falls back rather than throwing: a preference file written by a newer build must not crash. */
private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback

/* ── JSON ───────────────────────────────────────────────────────────────────────────────────── */

private fun encodeAlarms(list: List<Alarm>) = JSONArray().apply {
    list.forEach { a ->
        put(
            JSONObject()
                .put("id", a.id)
                .put("time", a.time.toSecondOfDay())
                .put("label", a.label)
                .put("days", JSONArray(a.days.map { it.value }))
                .put("enabled", a.enabled)
                .put("vibrate", a.vibrate)
                .apply { a.soundUri?.let { put("sound", it) } }
                .apply { a.snoozedUntilMillis?.let { put("snoozed", it) } }
                .apply { a.skipAtMillis?.let { put("skip", it) } }
                .apply { a.resumeOnEpochDay?.let { put("resume", it) } }
                .apply { a.onDateEpochDay?.let { put("onDate", it) } }
        )
    }
}.toString()

private fun parseAlarms(s: String): List<Alarm> = runCatching {
    val arr = JSONArray(s)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val days = o.getJSONArray("days")
        Alarm(
            id = o.getLong("id"),
            time = LocalTime.ofSecondOfDay(o.getLong("time")),
            label = o.optString("label", ""),
            days = (0 until days.length()).map { DayOfWeek.of(days.getInt(it)) }.toSet(),
            enabled = o.optBoolean("enabled", true),
            vibrate = o.optBoolean("vibrate", true),
            soundUri = o.optString("sound").takeIf { it.isNotEmpty() },
            snoozedUntilMillis = o.optLong("snoozed").takeIf { it > 0L },
            skipAtMillis = o.optLong("skip").takeIf { it > 0L },
            resumeOnEpochDay = o.optLong("resume").takeIf { it > 0L },
            onDateEpochDay = o.optLong("onDate").takeIf { it > 0L },
        )
    }
}.getOrDefault(emptyList())

/* ── Widget config ⇄ JSON ───────────────────────────────────────────────────────────────── */

private fun encodeWidgetConfig(c: WidgetConfig) = JSONObject()
    .put("v", 1)
    .put("shape", c.shape.name)
    .put("pill", c.pillOrientation.name)
    .put("fit", c.fit.name)
    .put("fill", c.faceFill.name)
    .put("outline", c.outline.name)
    .put("hour", c.hourHand.name)
    .put("minute", c.minuteHand.name)
    .put("second", c.secondHand.name)
    .put("pin", c.centrePin)
    .put("numerals", c.numerals.name)
    .put("indices", c.indexSet.name)
    .put("minor", c.minorIndices.name)
    .put("numeralSize", c.numeralSize.name)
    .put("numeralLayout", c.numeralLayout.name)
    .put("numeralWidth", c.numeralWidth.name)
    .put("numeralWeight", c.numeralWeight.name)
    .put("numeralRound", c.numeralRound.name)
    .put("date", c.date.name)
    .put("datePos", c.datePosition.name)
    .put("colour", c.colour.name)
    .put("palette", c.palette.name)
    .toString()

/**
 * Never null and never throws.
 *
 * This is parsed inside a `BroadcastReceiver` with a ten-second deadline and no UI. A record from a
 * newer build, or a truncated write, must come back as a plain working circle, because the
 * alternative is a widget the user can neither see nor repair.
 */
private fun parseWidgetConfig(s: String): WidgetConfig = runCatching {
    val o = JSONObject(s)
    WidgetConfig(
        shape = enumOr(o.optString("shape"), FaceShape.CIRCLE),
        pillOrientation = enumOr(o.optString("pill"), PillOrientation.HORIZONTAL),
        fit = enumOr(o.optString("fit"), FitMode.STRETCH),
        faceFill = enumOr(o.optString("fill"), FaceFill.CONTAINER),
        outline = enumOr(o.optString("outline"), OutlineStyle.NONE),
        hourHand = enumOr(o.optString("hour"), HandStyle.BATON),
        minuteHand = enumOr(o.optString("minute"), HandStyle.BATON),
        secondHand = enumOr(o.optString("second"), HandStyle.OFF),
        centrePin = o.optBoolean("pin", true),
        numerals = enumOr(o.optString("numerals"), NumeralSystem.ARABIC),
        indexSet = enumOr(o.optString("indices"), IndexSet.QUARTERS),
        minorIndices = enumOr(o.optString("minor"), MinorIndex.DOTS),
        numeralSize = enumOr(o.optString("numeralSize"), NumeralSize.MEDIUM),
        numeralLayout = enumOr(o.optString("numeralLayout"), NumeralLayout.CIRCLE_UPRIGHT),
        numeralWidth = enumOr(o.optString("numeralWidth"), NumeralWidth.NORMAL),
        numeralWeight = enumOr(o.optString("numeralWeight"), NumeralWeight.MEDIUM),
        numeralRound = enumOr(o.optString("numeralRound"), NumeralRound.NONE),
        date = enumOr(o.optString("date"), DateMode.NONE),
        datePosition = enumOr(o.optString("datePos"), DatePosition.FOUR_THIRTY),
        colour = enumOr(o.optString("colour"), ColourSource.FOLLOW_APP),
        palette = enumOr(o.optString("palette"), Palette.CONCEPT),
    )
}.getOrDefault(WidgetConfig())

private fun encodeCities(list: List<WorldCity>) = JSONArray().apply {
    list.forEach {
        put(JSONObject().put("zone", it.zone.id).put("city", it.city).put("region", it.region))
    }
}.toString()

private fun parseCities(s: String): List<WorldCity> = runCatching {
    val arr = JSONArray(s)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        // A zone id can vanish between tzdb releases; drop the row rather than the whole list.
        runCatching {
            val id = o.getString("zone")
            val city = o.getString("city")
            val region = o.getString("region")
            val localized = CityNames.lookup(id)
            val isDefaultName = CityNames.isDefaultName(id, city)
            WorldCity(
                ZoneId.of(id),
                if (isDefaultName) localized.first else city,
                if (isDefaultName) localized.second else region,
            )
        }.getOrNull()
    }
}.getOrDefault(emptyList())

private fun encodeTimer(t: ClockTimer) = JSONObject()
    .put("id", t.id)
    .put("label", t.label)
    .put("total", t.total.toMillis())
    .put("state", t.state.name)
    .put("deadline", t.deadlineElapsedMillis)
    .put("paused", t.pausedRemaining.toMillis())
    .put("base", t.base.toMillis())
    .put("steps", JSONArray(t.steps))
    .put("step", t.step)
    .toString()

private fun parseTimer(s: String): ClockTimer? = runCatching {
    val o = JSONObject(s)
    ClockTimer(
        id = o.getLong("id"),
        label = o.getString("label"),
        total = Duration.ofMillis(o.getLong("total")),
        state = enumOr(o.getString("state"), TimerState.IDLE),
        deadlineElapsedMillis = o.getLong("deadline"),
        pausedRemaining = Duration.ofMillis(o.getLong("paused")),
        base = Duration.ofMillis(o.optLong("base", o.getLong("total"))),
        steps = o.optJSONArray("steps")?.let { a -> List(a.length()) { a.getInt(it) } } ?: emptyList(),
        step = o.optInt("step", 0),
    )
}.getOrNull()

/** [legacy] is the single timer written by older versions. */
private fun readTimers(list: String?, legacy: String?): List<ClockTimer> {
    if (list == null) return listOfNotNull(legacy?.let(::parseTimer))
    return runCatching {
        val a = JSONArray(list)
        (0 until a.length()).mapNotNull { parseTimer(a.getJSONObject(it).toString()) }
    }.getOrDefault(emptyList())
}

private fun encodeStopwatch(s: Stopwatch) = JSONObject()
    .put("running", s.running)
    .put("startedAt", s.startedAtElapsed)
    .put("accumulated", s.accumulated.toMillis())
    .put(
        "laps",
        JSONArray().apply {
            s.laps.forEach {
                put(
                    JSONObject().put("i", it.index)
                        .put("split", it.split.toMillis())
                        .put("total", it.total.toMillis())
                )
            }
        }
    )
    .toString()

private fun parseStopwatch(s: String): Stopwatch = runCatching {
    val o = JSONObject(s)
    val laps = o.getJSONArray("laps")
    Stopwatch(
        running = o.getBoolean("running"),
        startedAtElapsed = o.getLong("startedAt"),
        accumulated = Duration.ofMillis(o.getLong("accumulated")),
        laps = (0 until laps.length()).map {
            val l = laps.getJSONObject(it)
            Lap(l.getInt("i"), Duration.ofMillis(l.getLong("split")), Duration.ofMillis(l.getLong("total")))
        },
    )
}.getOrDefault(Stopwatch())
