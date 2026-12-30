package com.example.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * État solaire réel pour une ville donnée, calculé dans son fuseau horaire local.
 */
enum class SunPhase {
    BEFORE_SUNRISE,
    DAYLIGHT,
    AFTER_SUNSET,
    UNAVAILABLE
}

/**
 * Résultat complet du calcul solaire pour la carte Soleil et le fond dynamique animé.
 */
data class SunStatus(
    val phase: SunPhase,
    val timeOfDay: TimeOfDay,
    /** Position normalisée entre le lever (0f) et le coucher (1f). Vaut 0f avant le lever et 1f après le coucher. */
    val progress: Float,
    val cityZoneId: ZoneId,
    val cityLocalNow: ZonedDateTime,
    val sunriseTime: ZonedDateTime?,
    val sunsetTime: ZonedDateTime?,
    val nextSunriseTime: ZonedDateTime?,
    val sunriseLabel: String,
    val sunsetLabel: String,
    val nextSunriseLabel: String?,
    val cityLocalTimeLabel: String,
    val timezoneOffsetLabel: String,
    val isDifferentFromDeviceTimezone: Boolean,
    val isDaylightNow: Boolean
)

/**
 * Utilitaire pur et testable (sans dépendance Android) pour résoudre les fuseaux horaires
 * et calculer les heures de lever/coucher du soleil dans le fuseau réel de la ville.
 */
object SunCalculator {

    private const val TWILIGHT_MINUTES_BEFORE = 45L
    private const val TWILIGHT_MINUTES_AFTER = 45L
    private val HOUR_MINUTE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Résout un [ZoneId] fiable à partir du nom IANA Open-Meteo (`timezone=auto`),
     * avec repli sur `utcOffsetSeconds` si le nom est absent, `"auto"` ou inconnu.
     */
    fun resolveZoneId(
        timezone: String?,
        utcOffsetSeconds: Int? = null,
        fallbackZoneId: ZoneId = ZoneOffset.UTC
    ): ZoneId {
        val candidate = timezone?.trim().orEmpty()
        if (candidate.isNotEmpty() && !candidate.equals("auto", ignoreCase = true)) {
            runCatching { ZoneId.of(candidate) }.getOrNull()?.let { return it }
        }
        if (utcOffsetSeconds != null && utcOffsetSeconds in -64800..64800) {
            return ZoneOffset.ofTotalSeconds(utcOffsetSeconds)
        }
        return fallbackZoneId
    }

    /**
     * Parse une date/heure ISO dans le fuseau horaire de la ville :
     * - Si la chaîne contient un décalage (`Z`, `+02:00`, `-07:00`), elle est convertie vers [cityZone].
     * - Si la chaîne est locale (`2026-06-15T06:15`), elle est interprétée directement dans [cityZone].
     */
    fun parseIsoInZone(iso: String?, cityZone: ZoneId): ZonedDateTime? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()

        // 1) Chaîne avec fuseau explicite (Z ou +HH:MM / -HH:MM)
        if (hasExplicitOffset(trimmed)) {
            try {
                return OffsetDateTime.parse(trimmed).atZoneSameInstant(cityZone)
            } catch (_: DateTimeParseException) {
                try {
                    return Instant.parse(trimmed).atZone(cityZone)
                } catch (_: DateTimeParseException) {
                    // Tente le format local ci-dessous si atypique
                }
            }
        }

        // 2) Chaîne locale renvoyée par Open-Meteo avec timezone=auto
        return try {
            val normalized = if (trimmed.length >= 19) trimmed.substring(0, 19)
            else if (trimmed.length >= 16) trimmed.substring(0, 16)
            else trimmed
            LocalDateTime.parse(normalized).atZone(cityZone)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    /**
     * Parse une chaîne ISO locale sans fuseau (compatibilité).
     */
    fun parseLocalDateTime(iso: String?): LocalDateTime? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        if (hasExplicitOffset(trimmed)) {
            runCatching { return OffsetDateTime.parse(trimmed).toLocalDateTime() }
        }
        return try {
            val cleaned = when {
                trimmed.length >= 19 && trimmed[10] == 'T' -> trimmed.substring(0, 19)
                trimmed.length >= 16 -> trimmed.substring(0, 16)
                else -> trimmed
            }
            LocalDateTime.parse(cleaned)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    /**
     * Calcule l'état solaire complet pour un [snapshot] à l'instant [nowEpochMillis],
     * dans le fuseau horaire réel de la ville.
     */
    fun computeStatus(
        snapshot: WeatherSnapshot,
        nowEpochMillis: Long = System.currentTimeMillis(),
        deviceZoneId: ZoneId = ZoneId.systemDefault()
    ): SunStatus {
        val cityZone = resolveZoneId(
            timezone = snapshot.timezone,
            utcOffsetSeconds = snapshot.utcOffsetSeconds,
            fallbackZoneId = deviceZoneId
        )

        val cityLocalNow = if (snapshot.timezone.isBlank() ||
            (snapshot.timezone.equals("auto", ignoreCase = true) && snapshot.utcOffsetSeconds == null)
        ) {
            // Ancien cache sans fuseau exploitable : utilise l'heure locale capturée par Open-Meteo
            parseIsoInZone(snapshot.current.timeIso, cityZone)
                ?: Instant.ofEpochMilli(nowEpochMillis).atZone(cityZone)
        } else {
            Instant.ofEpochMilli(nowEpochMillis).atZone(cityZone)
        }

        val todayDate = cityLocalNow.toLocalDate()
        val todayIndex = findDailyIndexForDate(snapshot.daily, todayDate)
        val todayForecast = todayIndex?.let { snapshot.daily.getOrNull(it) } ?: snapshot.daily.firstOrNull()
        val tomorrowForecast = when {
            todayIndex != null -> snapshot.daily.getOrNull(todayIndex + 1)
            snapshot.daily.size > 1 -> snapshot.daily.getOrNull(1)
            else -> null
        }

        // Si le cache ne contient plus exactement la date du jour (ex. hors ligne prolongé),
        // réaligne les heures solaires sur la date locale courante pour éviter un faux « nuit en plein midi ».
        val alignToToday = todayIndex == null && todayForecast != null
        val sunriseIso = if (alignToToday) {
            alignIsoToDate(todayForecast.sunriseIso, cityZone, todayDate)
        } else {
            todayForecast?.sunriseIso
        }
        val sunsetIso = if (alignToToday) {
            alignIsoToDate(todayForecast.sunsetIso, cityZone, todayDate)
        } else {
            todayForecast?.sunsetIso
        }
        val tomorrowSunriseIso = if (alignToToday) {
            alignIsoToDate(tomorrowForecast?.sunriseIso ?: todayForecast.sunriseIso, cityZone, todayDate.plusDays(1))
        } else {
            tomorrowForecast?.sunriseIso
        }

        return computeStatusForDay(
            cityNow = cityLocalNow,
            cityZone = cityZone,
            sunriseIso = sunriseIso,
            sunsetIso = sunsetIso,
            tomorrowSunriseIso = tomorrowSunriseIso,
            fallbackIsDay = snapshot.current.isDay,
            deviceZoneId = deviceZoneId
        )
    }

    private fun alignIsoToDate(iso: String?, cityZone: ZoneId, targetDate: LocalDate): String? {
        val parsed = parseIsoInZone(iso, cityZone) ?: return iso
        return parsed.toLocalTime().atDate(targetDate).atZone(cityZone).toOffsetDateTime().toString()
    }

    /**
     * Calcul pur directement à partir d'un [ZonedDateTime] local de la ville et des heures ISO.
     */
    fun computeStatusForDay(
        cityNow: ZonedDateTime,
        cityZone: ZoneId,
        sunriseIso: String?,
        sunsetIso: String?,
        tomorrowSunriseIso: String? = null,
        fallbackIsDay: Boolean = true,
        deviceZoneId: ZoneId = ZoneId.systemDefault()
    ): SunStatus {
        val sunrise = parseIsoInZone(sunriseIso, cityZone)
        val sunset = parseIsoInZone(sunsetIso, cityZone)
        val tomorrowSunrise = parseIsoInZone(tomorrowSunriseIso, cityZone)

        val currentOffset = cityZone.rules.getOffset(cityNow.toInstant())
        val deviceOffset = deviceZoneId.rules.getOffset(cityNow.toInstant())
        val offsetLabel = formatUtcOffset(currentOffset)
        val differentFromDevice = currentOffset != deviceOffset

        val localTimeLabel = cityNow.format(HOUR_MINUTE_FORMATTER)

        if (sunrise == null || sunset == null || !sunset.isAfter(sunrise)) {
            return SunStatus(
                phase = SunPhase.UNAVAILABLE,
                timeOfDay = if (fallbackIsDay) TimeOfDay.DAY else TimeOfDay.NIGHT,
                progress = if (fallbackIsDay) 0.5f else 0f,
                cityZoneId = cityZone,
                cityLocalNow = cityNow,
                sunriseTime = sunrise,
                sunsetTime = sunset,
                nextSunriseTime = tomorrowSunrise ?: sunrise,
                sunriseLabel = sunrise?.format(HOUR_MINUTE_FORMATTER) ?: "--:--",
                sunsetLabel = sunset?.format(HOUR_MINUTE_FORMATTER) ?: "--:--",
                nextSunriseLabel = (tomorrowSunrise ?: sunrise)?.format(HOUR_MINUTE_FORMATTER),
                cityLocalTimeLabel = localTimeLabel,
                timezoneOffsetLabel = offsetLabel,
                isDifferentFromDeviceTimezone = differentFromDevice,
                isDaylightNow = fallbackIsDay
            )
        }

        val phase = when {
            cityNow.isBefore(sunrise) -> SunPhase.BEFORE_SUNRISE
            cityNow.isAfter(sunset) -> SunPhase.AFTER_SUNSET
            else -> SunPhase.DAYLIGHT
        }

        val progress = when (phase) {
            SunPhase.BEFORE_SUNRISE -> 0f
            SunPhase.AFTER_SUNSET -> 1f
            SunPhase.DAYLIGHT -> {
                val totalSeconds = Duration.between(sunrise, sunset).seconds.coerceAtLeast(1L).toFloat()
                val elapsedSeconds = Duration.between(sunrise, cityNow).seconds.toFloat()
                (elapsedSeconds / totalSeconds).coerceIn(0f, 1f)
            }
            SunPhase.UNAVAILABLE -> 0.5f
        }

        val dawnStart = sunrise.minusMinutes(TWILIGHT_MINUTES_BEFORE)
        val dawnEnd = sunrise.plusMinutes(TWILIGHT_MINUTES_AFTER)
        val duskStart = sunset.minusMinutes(TWILIGHT_MINUTES_BEFORE)
        val duskEnd = sunset.plusMinutes(TWILIGHT_MINUTES_AFTER)

        val timeOfDay = when {
            !cityNow.isBefore(dawnStart) && !cityNow.isAfter(dawnEnd) -> TimeOfDay.DAWN
            !cityNow.isBefore(duskStart) && !cityNow.isAfter(duskEnd) -> TimeOfDay.DUSK
            cityNow.isAfter(dawnEnd) && cityNow.isBefore(duskStart) -> TimeOfDay.DAY
            else -> TimeOfDay.NIGHT
        }

        val nextSunrise = when (phase) {
            SunPhase.BEFORE_SUNRISE -> sunrise
            SunPhase.AFTER_SUNSET -> tomorrowSunrise ?: sunrise.plusDays(1)
            SunPhase.DAYLIGHT -> tomorrowSunrise ?: sunrise.plusDays(1)
            SunPhase.UNAVAILABLE -> tomorrowSunrise ?: sunrise
        }

        return SunStatus(
            phase = phase,
            timeOfDay = timeOfDay,
            progress = progress,
            cityZoneId = cityZone,
            cityLocalNow = cityNow,
            sunriseTime = sunrise,
            sunsetTime = sunset,
            nextSunriseTime = nextSunrise,
            sunriseLabel = sunrise.format(HOUR_MINUTE_FORMATTER),
            sunsetLabel = sunset.format(HOUR_MINUTE_FORMATTER),
            nextSunriseLabel = nextSunrise.format(HOUR_MINUTE_FORMATTER),
            cityLocalTimeLabel = localTimeLabel,
            timezoneOffsetLabel = offsetLabel,
            isDifferentFromDeviceTimezone = differentFromDevice,
            isDaylightNow = phase == SunPhase.DAYLIGHT
        )
    }

    /**
     * Formate une chaîne ISO en `HH:mm` dans le fuseau horaire de la ville.
     */
    fun formatHourInZone(iso: String?, cityZone: ZoneId): String {
        if (iso.isNullOrBlank()) return "--:--"
        parseIsoInZone(iso, cityZone)?.let { return it.format(HOUR_MINUTE_FORMATTER) }
        return if (iso.length >= 16) iso.substring(11, 16) else iso
    }

    fun formatUtcOffset(offset: ZoneOffset): String {
        val totalSeconds = offset.totalSeconds
        if (totalSeconds == 0) return "UTC"
        val sign = if (totalSeconds > 0) "+" else "-"
        val absSeconds = kotlin.math.abs(totalSeconds)
        val hours = absSeconds / 3600
        val minutes = (absSeconds % 3600) / 60
        return if (minutes == 0) "UTC$sign$hours" else String.format(java.util.Locale.US, "UTC%s%d:%02d", sign, hours, minutes)
    }

    private fun findDailyIndexForDate(daily: List<DailyForecast>, targetDate: LocalDate): Int? {
        if (daily.isEmpty()) return null
        val targetStr = targetDate.toString()
        val exact = daily.indexOfFirst { it.dateIso == targetStr }
        return if (exact >= 0) exact else null
    }

    private fun hasExplicitOffset(iso: String): Boolean {
        if (iso.endsWith("Z", ignoreCase = true)) return true
        val tIndex = iso.indexOf('T')
        if (tIndex < 0 || tIndex >= iso.lastIndex) return false
        val timePart = iso.substring(tIndex + 1)
        return timePart.contains('+') || timePart.contains('-')
    }
}
