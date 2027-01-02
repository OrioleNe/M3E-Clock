package app.materialclock.core

import java.time.ZoneId

/**
 * Where the well-known zones are, as (latitude, longitude). A time zone is not a place, so there is
 * no general way to get these from the platform; this is a short table of the zones people pick
 * for a world clock. A zone that is not here simply gets no sunrise line.
 */
object CityCoords {
    private val table: Map<String, Pair<Double, Double>> = mapOf(
        "Asia/Ho_Chi_Minh" to (10.82 to 106.63), "Asia/Saigon" to (10.82 to 106.63),
        "Asia/Bangkok" to (13.75 to 100.50), "Asia/Tokyo" to (35.68 to 139.69),
        "Asia/Seoul" to (37.57 to 126.98), "Asia/Shanghai" to (31.23 to 121.47),
        "Asia/Hong_Kong" to (22.32 to 114.17), "Asia/Singapore" to (1.35 to 103.82),
        "Asia/Kolkata" to (28.61 to 77.21), "Asia/Calcutta" to (28.61 to 77.21),
        "Asia/Dubai" to (25.20 to 55.27), "Asia/Karachi" to (24.86 to 67.00),
        "Asia/Dhaka" to (23.81 to 90.41), "Asia/Jakarta" to (-6.20 to 106.85),
        "Asia/Manila" to (14.60 to 120.98), "Asia/Taipei" to (25.03 to 121.57),
        "Asia/Kuala_Lumpur" to (3.14 to 101.69), "Asia/Tehran" to (35.69 to 51.39),
        "Asia/Jerusalem" to (31.77 to 35.21), "Asia/Riyadh" to (24.71 to 46.68),
        "Asia/Baghdad" to (33.31 to 44.36), "Asia/Kabul" to (34.53 to 69.17),
        "Asia/Kathmandu" to (27.72 to 85.32), "Asia/Colombo" to (6.93 to 79.86),
        "Asia/Yangon" to (16.84 to 96.17), "Asia/Phnom_Penh" to (11.56 to 104.92),
        "Asia/Vientiane" to (17.97 to 102.60), "Asia/Ulaanbaatar" to (47.89 to 106.91),
        "Asia/Tashkent" to (41.30 to 69.24), "Asia/Almaty" to (43.24 to 76.89),
        "Europe/London" to (51.51 to -0.13), "Europe/Paris" to (48.85 to 2.35),
        "Europe/Berlin" to (52.52 to 13.40), "Europe/Madrid" to (40.42 to -3.70),
        "Europe/Rome" to (41.90 to 12.50), "Europe/Moscow" to (55.76 to 37.62),
        "Europe/Amsterdam" to (52.37 to 4.90), "Europe/Lisbon" to (38.72 to -9.14),
        "Europe/Stockholm" to (59.33 to 18.07), "Europe/Athens" to (37.98 to 23.73),
        "Europe/Kyiv" to (50.45 to 30.52), "Europe/Kiev" to (50.45 to 30.52),
        "Europe/Zurich" to (47.37 to 8.54), "Europe/Vienna" to (48.21 to 16.37),
        "Europe/Warsaw" to (52.23 to 21.01), "Europe/Dublin" to (53.35 to -6.26),
        "Europe/Istanbul" to (41.01 to 28.98), "Atlantic/Reykjavik" to (64.15 to -21.94),
        "America/New_York" to (40.71 to -74.00), "America/Chicago" to (41.88 to -87.63),
        "America/Denver" to (39.74 to -104.99), "America/Los_Angeles" to (34.05 to -118.24),
        "America/Phoenix" to (33.45 to -112.07), "America/Anchorage" to (61.22 to -149.90),
        "America/Toronto" to (43.65 to -79.38), "America/Vancouver" to (49.28 to -123.12),
        "America/Mexico_City" to (19.43 to -99.13), "America/Sao_Paulo" to (-23.55 to -46.63),
        "America/Argentina/Buenos_Aires" to (-34.60 to -58.38), "America/Bogota" to (4.71 to -74.07),
        "America/Lima" to (-12.05 to -77.04), "America/Santiago" to (-33.45 to -70.67),
        "America/Caracas" to (10.48 to -66.90), "America/Halifax" to (44.65 to -63.57),
        "Pacific/Honolulu" to (21.31 to -157.86), "Pacific/Auckland" to (-36.85 to 174.76),
        "Australia/Sydney" to (-33.87 to 151.21), "Australia/Melbourne" to (-37.81 to 144.96),
        "Australia/Perth" to (-31.95 to 115.86), "Australia/Brisbane" to (-27.47 to 153.03),
        "Africa/Cairo" to (30.04 to 31.24), "Africa/Johannesburg" to (-26.20 to 28.05),
        "Africa/Lagos" to (6.52 to 3.38), "Africa/Nairobi" to (-1.29 to 36.82),
        "Africa/Casablanca" to (33.57 to -7.59),
    )

    /**
     * Places that share a zone with a bigger city but see the sun at another time, by the name on
     * the row (accents and case ignored). The zone must match too.
     */
    private val named: Map<Pair<String, String>, Pair<Double, Double>> = listOf(
        Triple("America/Los_Angeles", "San Francisco", 37.77 to -122.42),
        Triple("America/Los_Angeles", "Seattle", 47.61 to -122.33),
        Triple("America/Los_Angeles", "Las Vegas", 36.17 to -115.14),
        Triple("America/Los_Angeles", "San Diego", 32.72 to -117.16),
        Triple("America/New_York", "Washington", 38.91 to -77.04),
        Triple("America/New_York", "Boston", 42.36 to -71.06),
        Triple("America/New_York", "Miami", 25.76 to -80.19),
        Triple("Asia/Ho_Chi_Minh", "Hà Nội", 21.03 to 105.85),
        Triple("Asia/Ho_Chi_Minh", "Hải Phòng", 20.86 to 106.68),
        Triple("Asia/Ho_Chi_Minh", "Huế", 16.46 to 107.59),
        Triple("Asia/Ho_Chi_Minh", "Đà Nẵng", 16.05 to 108.22),
        Triple("Asia/Ho_Chi_Minh", "Nha Trang", 12.24 to 109.19),
        Triple("Asia/Ho_Chi_Minh", "Đà Lạt", 11.94 to 108.46),
        Triple("Asia/Ho_Chi_Minh", "Cần Thơ", 10.05 to 105.75),
        Triple("Asia/Tokyo", "Osaka", 34.69 to 135.50),
        Triple("Asia/Shanghai", "Bắc Kinh", 39.90 to 116.41),
        Triple("Asia/Shanghai", "Beijing", 39.90 to 116.41),
        Triple("Asia/Kolkata", "Mumbai", 19.08 to 72.88),
    ).associate { (zone, city, at) -> (zone to CityNames.fold(city)) to at }

    fun of(zone: ZoneId, city: String): Pair<Double, Double>? {
        val id = if (zone.id == "Asia/Saigon") "Asia/Ho_Chi_Minh" else zone.id
        return named[id to CityNames.fold(city.trim())] ?: table[zone.id]
    }
}
