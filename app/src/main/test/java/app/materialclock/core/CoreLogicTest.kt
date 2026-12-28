package app.materialclock.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The clock's own arithmetic. No Android classes, so these run on the build machine in seconds. */
class CoreLogicTest {
    private val hcm = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = ZonedDateTime.of(2026, 12, 27, 10, 0, 0, 0, hcm)

    @Test
    fun sunTimesInHoChiMinhCity() {
        val t = assertNotNull(Sun.times(10.82, 106.63, LocalDate.of(2026, 12, 27), hcm))
        // Around 06:13 and 17:37; a few minutes either side is fine for a clock's caption.
        assertTrue(t.rise in LocalTime.of(6, 0)..LocalTime.of(6, 30), "rise was ${t.rise}")
        assertTrue(t.set in LocalTime.of(17, 25)..LocalTime.of(17, 50), "set was ${t.set}")
    }

    @Test
    fun sunTimesNeverRiseInThePolarNight() {
        assertNull(Sun.times(69.65, 18.96, LocalDate.of(2026, 12, 21), ZoneId.of("Europe/Oslo")))
    }

    @Test
    fun alarmOnADateRingsOnlyOnThatDate() {
        val alarm = Alarm(1, LocalTime.of(8, 0), onDateEpochDay = LocalDate.of(2027, 1, 15).toEpochDay())
        assertEquals(LocalDate.of(2027, 1, 15), alarm.nextFire(now)?.toLocalDate())
        assertNull(alarm.copy(onDateEpochDay = LocalDate.of(2026, 12, 20).toEpochDay()).nextFire(now))
    }

    @Test
    fun pausedAlarmSkipsToTheResumeDay() {
        val alarm = Alarm(
            2, LocalTime.of(8, 0),
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
            resumeOnEpochDay = LocalDate.of(2027, 1, 11).toEpochDay(),
        )
        val next = assertNotNull(alarm.nextFire(now))
        assertTrue(!next.toLocalDate().isBefore(LocalDate.of(2027, 1, 11)))
        assertTrue(next.dayOfWeek in alarm.days)
    }

    @Test
    fun disabledAlarmNeverRings() {
        assertNull(Alarm(3, LocalTime.of(8, 0), enabled = false).nextFire(now))
    }

    @Test
    fun consecutiveDaysFormOneRun() {
        val week = DayOfWeek.entries
        val weekdays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
        assertEquals(listOf(weekdays.toList()), dayRuns(week, weekdays))
    }

    @Test
    fun aRunCanWrapPastTheEndOfTheWeek() {
        val runs = dayRuns(DayOfWeek.entries, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY))
        assertEquals(1, runs.size)
        assertEquals(DayOfWeek.SATURDAY, runs[0].first())
        assertEquals(DayOfWeek.MONDAY, runs[0].last())
    }

    @Test
    fun separatedDaysAreSeparateRuns() {
        val runs = dayRuns(DayOfWeek.entries, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(3, runs.size)
    }
}
