package app.materialclock.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sunrise and sunset from latitude, longitude and the date, with no network and no data file: the
 * "sunrise equation" (Meeus), accurate to a minute or two away from the poles. Good enough for a
 * line under a city in a clock.
 */
object Sun {
    data class Times(val rise: LocalTime, val set: LocalTime)

    /** Null near the poles when the sun does not rise or does not set on that date. */
    fun times(latitude: Double, longitude: Double, date: LocalDate, zone: ZoneId): Times? {
        fun rad(d: Double) = d * PI / 180.0
        // Whole days since 2000-01-01 12:00 UT, counted to the date's noon.
        val n = (date.toEpochDay() - 10957).toDouble()
        // Mean solar noon at this longitude: it comes earlier in UT the further east you are.
        val jStar = n - longitude / 360.0
        val m = (357.5291 + 0.98560028 * jStar).mod(360.0)
        val c = 1.9148 * sin(rad(m)) + 0.02 * sin(rad(2 * m)) + 0.0003 * sin(rad(3 * m))
        val lambda = (m + c + 180.0 + 102.9372).mod(360.0)
        val transit = 2451545.0 + jStar + 0.0053 * sin(rad(m)) - 0.0069 * sin(rad(2 * lambda))
        val sinDelta = sin(rad(lambda)) * sin(rad(23.4397))
        val cosDelta = cos(kotlin.math.asin(sinDelta))
        val cosOmega = (sin(rad(-0.833)) - sin(rad(latitude)) * sinDelta) / (cos(rad(latitude)) * cosDelta)
        if (cosOmega < -1.0 || cosOmega > 1.0) return null
        val omega = acos(cosOmega) * 180.0 / PI
        fun local(julian: Double): LocalTime {
            val millis = ((julian - 2440587.5) * 86_400_000.0).toLong()
            return Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        }
        return Times(rise = local(transit - omega / 360.0), set = local(transit + omega / 360.0))
    }
}
