package com.example

import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.AlertUtils
import com.example.model.AppPreferences
import com.example.model.DailyForecast
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveEvent
import com.example.model.MoonPhase
import com.example.model.WallpaperPreferences
import com.example.model.WeatherAlert
import com.example.model.WeatherFormatter
import com.example.model.WeatherVariant
import com.example.ui.components.deduplicateAlertsForDisplay
import com.example.ui.components.effectiveDailyWeatherCode
import com.example.ui.screens.settings.countActiveDemoOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class RamusFixes015Test {

    @Test
    fun `formatPeriod separe toujours le jour et l heure clairement`() {
        val start = Instant.parse("2027-01-01T15:08:00Z").toEpochMilli()
        val end = Instant.parse("2027-01-02T09:30:00Z").toEpochMilli()
        val alert = WeatherAlert(
            id = "a1",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vigilance jaune vent",
            summary = "Rafales",
            area = "Pyrénées-Atlantiques",
            startsAtEpochMillis = start,
            endsAtEpochMillis = end,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = start
        )
        val label = AlertUtils.formatPeriod(alert, "Europe/Paris", 3600)
        assertEquals("01/01 à 16:08 – 02/01 à 10:30", label)
        assertFalse(label.contains("01/0116:08"))
    }

    @Test
    fun `deduplication meme source fusionne les doublons journaliers hors seismes`() {
        val now = Instant.parse("2027-01-01T10:00:00Z").toEpochMilli()
        val wind1 = WeatherAlert(
            id = "ma_1",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vigilance jaune vent matin",
            summary = "Vent fort",
            area = "Pyrénées-Atlantiques",
            startsAtEpochMillis = Instant.parse("2027-01-01T06:00:00Z").toEpochMilli(),
            endsAtEpochMillis = Instant.parse("2027-01-01T18:00:00Z").toEpochMilli(),
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = now
        )
        val wind2 = wind1.copy(
            id = "ma_2",
            title = "Vigilance jaune vent après-midi",
            startsAtEpochMillis = Instant.parse("2027-01-01T08:00:00Z").toEpochMilli(),
            endsAtEpochMillis = Instant.parse("2027-01-01T22:00:00Z").toEpochMilli()
        )
        val merged = deduplicateAlertsForDisplay(listOf(wind1, wind2), "Europe/Paris", 3600)
        assertEquals(1, merged.size)

        val windOrange = wind1.copy(id = "ma_3", severity = AlertSeverity.ORANGE)
        assertEquals(2, deduplicateAlertsForDisplay(listOf(wind1, windOrange), "Europe/Paris", 3600).size)

        val demoWind = wind1.copy(id = "demo_1", isDemo = true, source = AlertSource.DEMO)
        assertEquals(2, deduplicateAlertsForDisplay(listOf(wind1, demoWind), "Europe/Paris", 3600).size)

        val eq1 = wind1.copy(
            id = "eq_1",
            phenomenon = AlertPhenomenon.EARTHQUAKE,
            source = AlertSource.USGS,
            startsAtEpochMillis = Instant.parse("2027-01-01T06:00:00Z").toEpochMilli(),
            endsAtEpochMillis = Instant.parse("2027-01-01T14:00:00Z").toEpochMilli()
        )
        val eq2 = eq1.copy(
            id = "eq_2",
            title = "Autre séisme",
            startsAtEpochMillis = Instant.parse("2027-01-01T08:30:00Z").toEpochMilli(),
            endsAtEpochMillis = Instant.parse("2027-01-01T16:30:00Z").toEpochMilli()
        )
        assertEquals(2, deduplicateAlertsForDisplay(listOf(eq1, eq2), "Europe/Paris", 3600).size)
    }

    @Test
    fun `effectiveDailyWeatherCode corrige brouillard 95 pourcent en pluie ou neige`() {
        val rainyFog = DailyForecast(
            dateIso = "2027-01-03",
            weatherCode = 45,
            tempMaxC = 10.0,
            tempMinC = 4.0,
            sunriseIso = null,
            sunsetIso = null,
            uvIndexMax = 1.0,
            precipitationProbabilityMax = 95,
            windSpeedMaxKmh = 20.0,
            precipitationSumMm = 0.0
        )
        assertEquals(63, effectiveDailyWeatherCode(rainyFog))

        val snowyFog = rainyFog.copy(tempMaxC = 0.0, tempMinC = -3.0)
        assertEquals(73, effectiveDailyWeatherCode(snowyFog))

        val dryFog = rainyFog.copy(precipitationProbabilityMax = 10, precipitationSumMm = 0.0)
        assertEquals(45, effectiveDailyWeatherCode(dryFog))
    }

    @Test
    fun `formatTimestamp respecte le fuseau de la ville et se replie sur le fuseau local`() {
        val instantMs = Instant.parse("2027-01-01T15:08:00Z").toEpochMilli()
        assertEquals("16:08", WeatherFormatter.formatTimestamp(instantMs, "Europe/Paris", 3600))
        assertEquals("00:08", WeatherFormatter.formatTimestamp(instantMs, "Asia/Tokyo", 32400))

        val expectedLocal = Instant.ofEpochMilli(instantMs)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
        assertEquals(expectedLocal, WeatherFormatter.formatTimestamp(instantMs, null, null))
    }

    @Test
    fun `countActiveDemoOverrides detecte chaque type de simulation`() {
        val clean = countActiveDemoOverrides(AppPreferences(), WallpaperPreferences())
        assertEquals(0, clean)

        val all = countActiveDemoOverrides(
            AppPreferences(
                demoDisaster = DemoDisasterConfig(AlertPhenomenon.AVALANCHE, AlertSeverity.ORANGE),
                demoWeatherVariant = WeatherVariant.entries.first(),
                demoMoonPhase = MoonPhase.FULL_MOON,
                demoPrecipitationMmH = 8.0,
                demoForceNight = true
            ),
            WallpaperPreferences(demoFestiveEvent = FestiveEvent.NEW_YEAR)
        )
        assertTrue(all >= 6)
    }
}
