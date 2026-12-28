package app.materialclock.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.materialclock.alarm.AlarmScheduler
import app.materialclock.alarm.AlarmService
import app.materialclock.alarm.Notifications
import app.materialclock.alarm.TimerOps
import app.materialclock.alarm.TimerScheduler
import app.materialclock.core.Alarm
import app.materialclock.core.ClockTimer
import app.materialclock.core.Lap
import app.materialclock.core.Stopwatch
import app.materialclock.core.TimerState
import app.materialclock.core.WorldCity
import app.materialclock.data.ClockSettings
import app.materialclock.data.ClockStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId

/**
 * A frame-paced clock, for anything that has to look continuous.
 *
 * `withFrameMillis` rather than a fixed `delay`: the stopwatch shows hundredths, and a counter
 * sampled on its own schedule beats against the display's refresh and visibly stutters. Tying the
 * read to Compose's own frame clock gives one sample per drawn frame, which is both the minimum
 * needed and the maximum useful. It also stops on its own when the composition leaves the screen.
 */
@Composable
fun rememberElapsedTicker(active: Boolean = true): State<Long> =
    produceState(initialValue = SystemClock.elapsedRealtime(), active) {
        while (active) {
            withFrameMillis { }
            value = SystemClock.elapsedRealtime()
        }
    }

/**
 * A wall-clock ticker at [periodMillis].
 *
 * The world clock and the alarm list change once a second at most, and waking every frame to
 * re-derive six time zones would burn battery for nothing. It re-aligns to the second boundary
 * each tick so the displayed seconds turn over when they should rather than drifting.
 */
@Composable
fun rememberWallTicker(periodMillis: Long = 1000L): State<Long> =
    produceState(initialValue = System.currentTimeMillis(), periodMillis) {
        while (true) {
            val now = System.currentTimeMillis()
            value = now
            delay(periodMillis - (now % periodMillis))
        }
    }

/**
 * The whole app's state, read from and written to [ClockStore].
 *
 * Nothing is held in memory as the source of truth. Every mutation writes the store and the flows
 * come back around. That is what makes a notification button and an on-screen button the same
 * operation, and what makes the app correct after being killed. The cost is one extra hop per
 * press, which for a clock is free.
 *
 * Scheduling is a *consequence* of a write, not a parallel path: `AlarmScheduler` and
 * `TimerScheduler` are called with the value that was just persisted, so the store and
 * `AlarmManager` cannot disagree.
 */
class ClockViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ClockStore(app)
    private val ctx get() = getApplication<Application>()

    val settings: StateFlow<ClockSettings> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ClockSettings())
    val alarms: StateFlow<List<Alarm>> =
        store.alarms.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val cities: StateFlow<List<WorldCity>> =
        store.cities.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val timers: StateFlow<List<ClockTimer>> =
        store.timers.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val stopwatch: StateFlow<Stopwatch> =
        store.stopwatch.stateIn(viewModelScope, SharingStarted.Eagerly, Stopwatch())

    init {
        // The first run has never scheduled anything, and a reinstall wipes AlarmManager. Doing it
        // on launch is cheap and covers both without a separate first-run flag.
        viewModelScope.launch {
            val savedSettings = store.settings.first()
            if (savedSettings.world.homeTimeZoneId == null) {
                val initialHomeZone = ZoneId.systemDefault().id
                store.update { current ->
                    if (current.world.homeTimeZoneId == null) {
                        current.copy(world = current.world.copy(homeTimeZoneId = initialHomeZone))
                    } else {
                        current
                    }
                }
            }
            Notifications.ensureChannels(ctx)
            AlarmScheduler.scheduleAll(ctx, store.alarmsNow())
        }
    }

    /* ── Settings ───────────────────────────────────────────────────────────────────────────── */

    /**
     * Returns Unit, not the Job, so it can be passed where `((ClockSettings) -> ClockSettings) ->
     * Unit` is expected. Nothing else has to be notified: silence-after, snooze length and the
     * timer sound are all read from the store at the moment they are needed, by whichever receiver
     * or service needs them.
     */
    fun updateSettings(block: (ClockSettings) -> ClockSettings) {
        viewModelScope.launch { store.update(block) }
    }

    suspend fun createBackup(): String = store.createBackup()

    suspend fun restoreBackup(encoded: String) {
        val previousIds = store.alarmsNow().map { it.id }.toSet()
        store.restoreBackup(encoded)
        val restoredAlarms = store.alarmsNow()
        val restoredIds = restoredAlarms.map { it.id }.toSet()
        (previousIds - restoredIds).forEach { AlarmScheduler.cancel(ctx, it) }
        AlarmScheduler.scheduleAll(ctx, restoredAlarms)
    }

    /* ── Alarms ─────────────────────────────────────────────────────────────────────────────── */

    fun toggleAlarm(id: Long) = viewModelScope.launch {
        val next = store.alarmsNow().map {
            if (it.id == id) it.copy(enabled = !it.enabled, snoozedUntilMillis = null, skipAtMillis = null) else it
        }
        store.putAlarms(next)
        next.firstOrNull { it.id == id }?.let { a ->
            if (a.enabled) AlarmScheduler.schedule(ctx, a) else AlarmScheduler.cancel(ctx, id)
        }
    }

    /** Skip the next ring of a repeating alarm, or take that back if one is already skipped. */
    fun toggleSkipNext(id: Long) = viewModelScope.launch {
        val now = java.time.ZonedDateTime.now()
        val next = store.alarmsNow().map { a ->
            when {
                a.id != id || a.isOneShot -> a
                a.skipAtMillis != null && a.skipAtMillis > now.toInstant().toEpochMilli() -> a.copy(skipAtMillis = null)
                else -> a.copy(
                    skipAtMillis = a.copy(skipAtMillis = null, snoozedUntilMillis = null).nextFire(now)?.toInstant()?.toEpochMilli(),
                    snoozedUntilMillis = null,
                )
            }
        }
        store.putAlarms(next)
        AlarmScheduler.cancel(ctx, id)
        next.firstOrNull { it.id == id && it.enabled }?.let { AlarmScheduler.schedule(ctx, it) }
    }

    /** Insert or replace. A null [Alarm.id] of 0 means "new", which is what the sheet sends. */
    fun saveAlarm(draft: Alarm) = viewModelScope.launch {
        val id = if (draft.id == 0L) store.nextId() else draft.id
        val alarm = draft.copy(id = id, snoozedUntilMillis = null, skipAtMillis = null)
        val current = store.alarmsNow()
        val next = if (current.any { it.id == id }) {
            current.map { if (it.id == id) alarm else it }
        } else {
            current + alarm
        }
        store.putAlarms(next.sortedWith(compareBy({ it.time.hour }, { it.time.minute })))
        AlarmScheduler.schedule(ctx, alarm)
    }

    /**
     * The bedtime schedule is two ordinary daily alarms. Their ids are remembered between runs so
     * that changing a time updates them in place and switching it off removes exactly them.
     */
    fun setBedtime(enabled: Boolean, bed: LocalTime, wake: LocalTime, bedLabel: String, wakeLabel: String) =
        viewModelScope.launch {
            val prefs = ctx.getSharedPreferences("bedtime", android.content.Context.MODE_PRIVATE)
            val existing = store.alarmsNow().map { it.id }.toSet()
            var bedId = prefs.getLong("bedId", 0L)
            var wakeId = prefs.getLong("wakeId", 0L)
            if (!enabled) {
                listOf(bedId, wakeId).filter { it != 0L && it in existing }.forEach { deleteAlarm(it).join() }
                prefs.edit().putLong("bedId", 0L).putLong("wakeId", 0L).apply()
                return@launch
            }
            if (bedId == 0L || bedId !in existing) bedId = store.nextId()
            if (wakeId == 0L || wakeId !in existing) wakeId = store.nextId()
            prefs.edit().putLong("bedId", bedId).putLong("wakeId", wakeId).apply()
            val every = DayOfWeek.entries.toSet()
            saveAlarm(Alarm(id = bedId, time = bed, label = bedLabel, days = every)).join()
            saveAlarm(Alarm(id = wakeId, time = wake, label = wakeLabel, days = every)).join()
        }

    fun deleteAlarm(id: Long) = viewModelScope.launch {
        AlarmScheduler.cancel(ctx, id)
        store.putAlarms(store.alarmsNow().filterNot { it.id == id })
    }

    /* ── World clock ────────────────────────────────────────────────────────────────────────── */

    fun editAlarms(order: List<Long>) = viewModelScope.launch {
        alarms.value.map { it.id }.filter { it !in order }.forEach { deleteAlarm(it).join() }
        val current = alarms.value.associateBy { it.id }
        store.putAlarms(order.mapNotNull { current[it] })
    }

    fun editCities(list: List<WorldCity>) = viewModelScope.launch { store.putCities(list) }

    fun setTimerSeconds(s: Int) {
        timerDigits = if (s <= 0) "" else "%d%02d%02d".format(s / 3600, s % 3600 / 60, s % 60).trimStart('0')
    }

    fun addCity(city: WorldCity) = viewModelScope.launch {
        val current = store.cities.first()
        if (current.none { it.zone == city.zone }) store.putCities(current + city)
    }

    fun removeCity(zone: ZoneId) = viewModelScope.launch {
        store.putCities(store.cities.first().filterNot { it.zone == zone })
    }

    /* ── Timer ──────────────────────────────────────────────────────────────────────────────── */

    /**
     * Digits fill from the right the way every phone keypad works: "2", "5" reads as 25 seconds,
     * then a third digit pushes it into minutes. Kept in memory rather than the store, because a
     * half-typed duration is not state worth surviving a reboot.
     */
    var timerDigits: String by mutableStateOf("")
        private set

    val draftDuration: Duration
        get() {
            val d = timerDigits.padStart(6, '0')
            return Duration.ofHours(d.substring(0, 2).toLong())
                .plusMinutes(d.substring(2, 4).toLong())
                .plusSeconds(d.substring(4, 6).toLong())
        }

    /** 6 digits is hh:mm:ss. A window too narrow for the hours column allows 4, which is mm:ss. */
    private var digitLimit = 6

    fun setDigitLimit(n: Int) {
        digitLimit = n
        if (n <= 4) {
            val t = timerDigits.takeLast(4).padStart(4, '0')
            timerDigits = "%02d%02d".format(t.take(2).toInt().coerceAtMost(59), t.drop(2).toInt().coerceAtMost(59)).trimStart('0')
        }
    }

    fun pressDigit(c: Char) {
        if (timerDigits.length >= digitLimit) return
        if (timerDigits.isEmpty() && c == '0') return
        timerDigits += c
        if (digitLimit <= 4) {
            // Tối đa 59:59
            val t = timerDigits.padStart(4, '0')
            timerDigits = "%02d%02d".format(t.take(2).toInt().coerceAtMost(59), t.drop(2).toInt().coerceAtMost(59)).trimStart('0')
        } else {
            // Tối đa 99:59:59
            val t = timerDigits.padStart(6, '0').chunked(2).map { it.toInt() }
            if (t[0] * 3600 + t[1] * 60 + t[2] > 359999) timerDigits = "995959"
        }
    }

    fun backspace() {
        timerDigits = timerDigits.dropLast(1)
    }

    /** The winder. Sets whole minutes, which is what a spring-wound dial can actually express. */
    fun windToMinutes(requested: Int) {
        val minutes = if (digitLimit <= 4) requested.coerceAtMost(59) else requested
        timerDigits = if (minutes <= 0) "" else "%d%02d00".format(minutes / 60, minutes % 60).trimStart('0')
    }

    fun startTimer(label: String? = null) = viewModelScope.launch {
        val total = draftDuration
        if (total.isZero) return@launch
        val t = ClockTimer(
            id = store.nextId(),
            label = label.orEmpty(),
            total = total,
            state = TimerState.RUNNING,
            deadlineElapsedMillis = SystemClock.elapsedRealtime() + total.toMillis(),
        )
        timerDigits = ""
        store.editTimers { it + t }
        TimerScheduler.sync(ctx, t)
    }

    fun toggleTimer(id: Long) = viewModelScope.launch { TimerOps.toggle(ctx, id) }

    fun addTimerMinute(id: Long) = viewModelScope.launch { TimerOps.addMinute(ctx, id) }

    fun startRoutine(focusMin: Int, breakMin: Int, rounds: Int) = viewModelScope.launch {
        val steps = buildList {
            repeat(rounds) { r ->
                add(focusMin * 60)
                if (r < rounds - 1) add(breakMin * 60)
            }
        }
        TimerOps.startRoutine(ctx, steps)
    }

    fun renameTimer(id: Long, label: String) = viewModelScope.launch { TimerOps.rename(ctx, id, label) }

    fun resetTimer(id: Long) = viewModelScope.launch { TimerOps.reset(ctx, id) }

    fun deleteTimer(id: Long) = viewModelScope.launch { TimerOps.delete(ctx, id) }

    /* ── Stopwatch ──────────────────────────────────────────────────────────────────────────── */

    fun toggleStopwatch() = viewModelScope.launch {
        val sw = store.stopwatch.first()
        val now = SystemClock.elapsedRealtime()
        val next = if (sw.running) {
            sw.copy(running = false, accumulated = sw.elapsed(now))
        } else {
            sw.copy(running = true, startedAtElapsed = now)
        }
        store.putStopwatch(next)
        Notifications.showStopwatch(ctx, next)
    }

    fun lap() = viewModelScope.launch {
        val sw = store.stopwatch.first()
        if (!sw.running) return@launch
        val total = sw.elapsed(SystemClock.elapsedRealtime())
        val previous = sw.laps.firstOrNull()?.total ?: Duration.ZERO
        // Newest first: the list is read from the top and the freshest lap is the one you took.
        val next = sw.copy(laps = listOf(Lap(sw.laps.size + 1, total.minus(previous), total)) + sw.laps)
        store.putStopwatch(next)
        Notifications.showStopwatch(ctx, next)
    }

    fun resetStopwatch() = viewModelScope.launch {
        store.putStopwatch(Stopwatch())
        Notifications.hideStopwatch(ctx)
    }

    /** Seeds a brand-new alarm for the editor: the next round hour, on no particular days. */
    fun blankAlarm(): Alarm = Alarm(
        id = 0L,
        time = LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0),
        label = "",
        days = emptySet<DayOfWeek>(),
    )
}
