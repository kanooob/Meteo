package com.example

import com.example.model.CurrentWeather
import com.example.model.DailyForecast
import com.example.model.SunCalculator
import com.example.model.SunPhase
import com.example.model.TimeOfDay
import com.example.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SunCalculatorTest {

    private fun buildSnapshot(
        timezone: String,
        utcOffsetSeconds: Int? = null,
        currentTimeIso: String = "2026-06-15T12:00",
        daily: List<DailyForecast>
    ): WeatherSnapshot = WeatherSnapshot(
        cityId = "test",
        timezone = timezone,
        utcOffsetSeconds = utcOffsetSeconds,
        fetchedAtEpochMillis = 0L,
        current = CurrentWeather(
            timeIso = currentTimeIso,
            temperatureC = 20.0,
            apparentTemperatureC = 20.0,
            relativeHumidity = 50,
            weatherCode = 0,
            windSpeedKmh = 10.0,
            windDirectionDeg = 180.0,
            windGustsKmh = 18.0,
            pressureHpa = 1015.0,
            isDay = true
        ),
        hourly = emptyList(),
        daily = daily
    )

    @Test
    fun `meme instant UTC donne des phases solaires differentes selon le fuseau de chaque ville`() {
        // 2026-06-15 11:00 UTC :
        // - Pau (Europe/Paris, UTC+2) -> 13:00 (DAY)
        // - Tokyo (Asia/Tokyo, UTC+9) -> 20:00 (AFTER_SUNSET / NIGHT)
        // - New York (America/New_York, UTC-4) -> 07:00 (DAY, peu après le lever)
        val instantMs = Instant.parse("2026-06-15T11:00:00Z").toEpochMilli()
        val deviceParis = ZoneId.of("Europe/Paris")

        val pauSnap = buildSnapshot(
            timezone = "Europe/Paris",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 25.0, 14.0, "2026-06-15T06:15", "2026-06-15T21:45", 8.0, 0, 15.0),
                DailyForecast("2026-06-16", 0, 24.0, 13.0, "2026-06-16T06:15", "2026-06-16T21:45", 8.0, 0, 15.0)
            )
        )
        val tokyoSnap = buildSnapshot(
            timezone = "Asia/Tokyo",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 28.0, 20.0, "2026-06-15T04:25", "2026-06-15T18:59", 9.0, 10, 12.0),
                DailyForecast("2026-06-16", 0, 27.0, 20.0, "2026-06-16T04:26", "2026-06-16T19:00", 9.0, 10, 12.0)
            )
        )
        val nySnap = buildSnapshot(
            timezone = "America/New_York",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 26.0, 18.0, "2026-06-15T05:24", "2026-06-15T20:29", 8.0, 5, 14.0)
            )
        )

        val pauStatus = SunCalculator.computeStatus(pauSnap, instantMs, deviceParis)
        assertEquals(SunPhase.DAYLIGHT, pauStatus.phase)
        assertEquals(TimeOfDay.DAY, pauStatus.timeOfDay)
        assertEquals("13:00", pauStatus.cityLocalTimeLabel)
        assertFalse(pauStatus.isDifferentFromDeviceTimezone)
        assertTrue(pauStatus.progress in 0.4f..0.5f)

        val tokyoStatus = SunCalculator.computeStatus(tokyoSnap, instantMs, deviceParis)
        assertEquals(SunPhase.AFTER_SUNSET, tokyoStatus.phase)
        assertEquals(TimeOfDay.NIGHT, tokyoStatus.timeOfDay)
        assertEquals("20:00", tokyoStatus.cityLocalTimeLabel)
        assertEquals("04:26", tokyoStatus.nextSunriseLabel) // lever du lendemain !
        assertEquals("UTC+9", tokyoStatus.timezoneOffsetLabel)
        assertTrue(tokyoStatus.isDifferentFromDeviceTimezone)
        assertEquals(1f, tokyoStatus.progress, 0.001f)

        val nyStatus = SunCalculator.computeStatus(nySnap, instantMs, deviceParis)
        assertEquals(SunPhase.DAYLIGHT, nyStatus.phase)
        assertEquals(TimeOfDay.DAY, nyStatus.timeOfDay)
        assertEquals("07:00", nyStatus.cityLocalTimeLabel)
        assertEquals("UTC-4", nyStatus.timezoneOffsetLabel)
        assertTrue(nyStatus.isDifferentFromDeviceTimezone)
        assertTrue(nyStatus.progress in 0.08f..0.15f)
    }

    @Test
    fun `etat avant le lever affiche nuit puis aube et prochain lever du jour`() {
        val snap = buildSnapshot(
            timezone = "Europe/Paris",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 24.0, 13.0, "2026-06-15T06:15", "2026-06-15T21:45", 7.0, 0, 10.0)
            )
        )

        val nightMs = Instant.parse("2026-06-15T01:30:00Z").toEpochMilli() // 03:30 Paris
        val nightStatus = SunCalculator.computeStatus(snap, nightMs, ZoneId.of("Europe/Paris"))
        assertEquals(SunPhase.BEFORE_SUNRISE, nightStatus.phase)
        assertEquals(TimeOfDay.NIGHT, nightStatus.timeOfDay)
        assertEquals("06:15", nightStatus.nextSunriseLabel)
        assertEquals(0f, nightStatus.progress, 0.001f)

        val dawnMs = Instant.parse("2026-06-15T04:00:00Z").toEpochMilli() // 06:00 Paris
        val dawnStatus = SunCalculator.computeStatus(snap, dawnMs, ZoneId.of("Europe/Paris"))
        assertEquals(SunPhase.BEFORE_SUNRISE, dawnStatus.phase)
        assertEquals(TimeOfDay.DAWN, dawnStatus.timeOfDay)
        assertEquals("06:15", dawnStatus.nextSunriseLabel)
    }

    @Test
    fun `conversion ISO avec decalage explicite vers le fuseau de la ville`() {
        val tokyoZone = ZoneId.of("Asia/Tokyo")
        assertEquals("19:00", SunCalculator.formatHourInZone("2026-06-15T10:00:00Z", tokyoZone))
        assertEquals("06:30", SunCalculator.formatHourInZone("2026-06-15T06:30", tokyoZone))

        val nyZone = ZoneId.of("America/New_York")
        assertEquals("20:30", SunCalculator.formatHourInZone("2026-06-16T00:30:00Z", nyZone))
    }

    @Test
    fun `repli sur utcOffsetSeconds si timezone vaut auto`() {
        val zone = SunCalculator.resolveZoneId(timezone = "auto", utcOffsetSeconds = 9 * 3600)
        assertEquals("19:00", SunCalculator.formatHourInZone("2026-06-15T10:00:00Z", zone))
    }

    @Test
    fun `cache hors ligne de la veille reste coherent en plein midi`() {
        val yesterdaySnap = buildSnapshot(
            timezone = "Europe/Paris",
            daily = listOf(
                DailyForecast("2026-06-14", 0, 24.0, 13.0, "2026-06-14T06:15", "2026-06-14T21:45", 7.0, 0, 10.0)
            )
        )
        // Ouverture le lendemain à 12:00 Paris (10:00 UTC)
        val noonNextDayMs = Instant.parse("2026-06-15T10:00:00Z").toEpochMilli()
        val status = SunCalculator.computeStatus(yesterdaySnap, noonNextDayMs, ZoneId.of("Europe/Paris"))
        assertEquals(SunPhase.DAYLIGHT, status.phase)
        assertEquals(TimeOfDay.DAY, status.timeOfDay)
        assertEquals("06:15", status.sunriseLabel)
        assertEquals("21:45", status.sunsetLabel)
    }

    @Test
    fun `crepuscule apres le coucher et changement de date Honolulu vs Sydney`() {
        val parisSnap = buildSnapshot(
            timezone = "Europe/Paris",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 25.0, 14.0, "2026-06-15T06:15", "2026-06-15T21:45", 8.0, 0, 10.0),
                DailyForecast("2026-06-16", 0, 25.0, 14.0, "2026-06-16T06:14", "2026-06-16T21:46", 8.0, 0, 10.0)
            )
        )
        // 22:00 Paris (20:00 UTC) = 15 min après le coucher -> crépuscule mais phase AFTER_SUNSET
        val duskMs = Instant.parse("2026-06-15T20:00:00Z").toEpochMilli()
        val duskStatus = SunCalculator.computeStatus(parisSnap, duskMs, ZoneId.of("Europe/Paris"))
        assertEquals(SunPhase.AFTER_SUNSET, duskStatus.phase)
        assertEquals(TimeOfDay.DUSK, duskStatus.timeOfDay)
        assertEquals("06:14", duskStatus.nextSunriseLabel)

        // Honolulu (UTC-10) -> 10:00 local; Sydney (UTC+10) -> 06:00 le lendemain (2026-06-16)
        val honoluluSnap = buildSnapshot(
            timezone = "Pacific/Honolulu",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 29.0, 23.0, "2026-06-15T05:50", "2026-06-15T19:15", 10.0, 10, 18.0)
            )
        )
        val sydneySnap = buildSnapshot(
            timezone = "Australia/Sydney",
            daily = listOf(
                DailyForecast("2026-06-15", 0, 18.0, 9.0, "2026-06-15T06:58", "2026-06-15T16:53", 3.0, 20, 14.0),
                DailyForecast("2026-06-16", 0, 17.0, 8.0, "2026-06-16T06:59", "2026-06-16T16:53", 3.0, 10, 12.0)
            )
        )
        val honoluluStatus = SunCalculator.computeStatus(honoluluSnap, duskMs, ZoneId.of("Europe/Paris"))
        assertEquals("10:00", honoluluStatus.cityLocalTimeLabel)
        assertEquals(SunPhase.DAYLIGHT, honoluluStatus.phase)
        assertEquals("UTC-10", honoluluStatus.timezoneOffsetLabel)

        val sydneyStatus = SunCalculator.computeStatus(sydneySnap, duskMs, ZoneId.of("Europe/Paris"))
        assertEquals("06:00", sydneyStatus.cityLocalTimeLabel)
        assertEquals(SunPhase.BEFORE_SUNRISE, sydneyStatus.phase)
        assertEquals("06:59", sydneyStatus.nextSunriseLabel)
        assertEquals("UTC+10", sydneyStatus.timezoneOffsetLabel)
    }
}
