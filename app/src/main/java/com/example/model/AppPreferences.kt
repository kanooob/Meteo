package com.example.model

import kotlin.math.roundToInt

enum class TemperatureUnit(val symbol: String, val labelFr: String) {
    CELSIUS("°C", "Celsius (°C)"),
    FAHRENHEIT("°F", "Fahrenheit (°F)")
}

enum class WindSpeedUnit(val symbol: String, val labelFr: String) {
    KMH("km/h", "Kilomètres/heure (km/h)"),
    MS("m/s", "Mètres/seconde (m/s)")
}

data class AppPreferences(
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val windSpeedUnit: WindSpeedUnit = WindSpeedUnit.KMH,
    val defaultCityId: String = City.PAU_ID,
    val animationsEnabled: Boolean = true,
    val disasterEffectsEnabled: Boolean = true,
    val demoDisaster: DemoDisasterConfig? = null,
    val demoWeatherVariant: WeatherVariant? = null,
    val demoPhenomena: Set<ScenePhenomenon> = emptySet(),
    val demoMoonPhase: MoonPhase? = null,
    /** Quantité de précipitations (mm/h) forcée en mode démo pour tester l'échelle de pluie/neige/grêle. */
    val demoPrecipitationMmH: Double? = null,
    /** Force le ciel de nuit en mode démo afin de visualiser pleine lune / nouvelle lune même en journée. */
    val demoForceNight: Boolean = false
)

object WeatherFormatter {
    fun convertTemp(celsius: Double, unit: TemperatureUnit): Int {
        return when (unit) {
            TemperatureUnit.CELSIUS -> celsius.roundToInt()
            TemperatureUnit.FAHRENHEIT -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
        }
    }

    fun formatTemp(celsius: Double, unit: TemperatureUnit, includeUnit: Boolean = false): String {
        val value = convertTemp(celsius, unit)
        return if (includeUnit) "$value${unit.symbol}" else "$value°"
    }

    fun formatWind(kmh: Double, unit: WindSpeedUnit): String {
        return when (unit) {
            WindSpeedUnit.KMH -> "${kmh.roundToInt()} km/h"
            WindSpeedUnit.MS -> {
                val ms = kmh / 3.6
                String.format(java.util.Locale.FRANCE, "%.1f m/s", ms)
            }
        }
    }

    fun formatHourLabel(isoTime: String, timezoneId: String? = null, utcOffsetSeconds: Int? = null): String {
        if (!timezoneId.isNullOrBlank()) {
            val zone = SunCalculator.resolveZoneId(timezoneId, utcOffsetSeconds)
            return SunCalculator.formatHourInZone(isoTime, zone)
        }
        return if (isoTime.length >= 16) isoTime.substring(11, 16) else isoTime
    }

    private val TIME_FORMATTER_HH_MM: java.time.format.DateTimeFormatter =
        java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.FRANCE)

    fun formatTimestamp(
        epochMillis: Long,
        timezoneId: String? = null,
        utcOffsetSeconds: Int? = null
    ): String {
        val zone = SunCalculator.resolveZoneId(
            timezone = timezoneId,
            utcOffsetSeconds = utcOffsetSeconds,
            fallbackZoneId = java.time.ZoneId.systemDefault()
        )
        return java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .format(TIME_FORMATTER_HH_MM)
    }

    fun formatDayLabel(dateIso: String, index: Int): String {
        if (index == 0) return "Aujourd'hui"
        return try {
            val date = java.time.LocalDate.parse(dateIso)
            val raw = date.dayOfWeek.getDisplayName(
                java.time.format.TextStyle.SHORT,
                java.util.Locale.FRANCE
            )
            raw.replaceFirstChar { it.titlecase(java.util.Locale.FRANCE) }
        } catch (_: Exception) {
            dateIso
        }
    }

    fun formatPrecipitationMm(mm: Double): String = when {
        mm < 0.005 -> "0 mm"
        mm < 0.1 -> "< 0,1 mm"
        else -> String.format(java.util.Locale.FRANCE, "%.1f mm", mm)
    }

    fun formatPressure(hpa: Double): String = "${hpa.roundToInt()} hPa"

    fun formatCoordinates(lat: Double, lon: Double): String {
        val latDir = if (lat >= 0) "N" else "S"
        val lonDir = if (lon >= 0) "E" else "O"
        return String.format(
            java.util.Locale.FRANCE,
            "%.2f° %s, %.2f° %s",
            kotlin.math.abs(lat),
            latDir,
            kotlin.math.abs(lon),
            lonDir
        )
    }
}
