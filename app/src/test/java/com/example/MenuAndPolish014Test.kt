package com.example

import com.example.data.repository.WeatherRepository
import com.example.model.AppIconPalette
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CurrentWeather
import com.example.model.DailyForecast
import com.example.model.FestiveEvent
import com.example.model.HourlyForecast
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherSnapshot
import com.example.ui.components.computePrecipitationSummary
import com.example.ui.components.computePressureTrend
import com.example.ui.screens.settings.SettingsCategory
import com.example.ui.screens.settings.countActiveDemoOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuAndPolish014Test {

    @Test
    fun `settings search matches accents-insensitively and finds isolated demo`() {
        val iconMatches = SettingsCategory.filterByQuery("icone")
        assertTrue(SettingsCategory.COLORS in iconMatches)

        val moonMatches = SettingsCategory.filterByQuery("lune")
        assertTrue(SettingsCategory.DEMO in moonMatches)
        assertTrue(SettingsCategory.NIGHT in moonMatches)

        val alertsMatches = SettingsCategory.filterByQuery("reliefweb")
        assertEquals(listOf(SettingsCategory.ALERTS), alertsMatches)

        assertTrue(SettingsCategory.DEMO.isIsolatedDemo)
        assertEquals(9, SettingsCategory.entries.size)
    }

    @Test
    fun `demo override counter counts app and wallpaper demo settings together`() {
        assertEquals(0, countActiveDemoOverrides(AppPreferences(), WallpaperPreferences()))
        val count = countActiveDemoOverrides(
            AppPreferences(demoForceNight = true, demoPrecipitationMmH = 2.0),
            WallpaperPreferences(demoFestiveEvent = FestiveEvent.NEW_YEAR)
        )
        assertEquals(3, count)
    }

    @Test
    fun `custom color source resolves exact user RGB colors and tints scene`() {
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.CUSTOM,
            customPrimaryArgb = 0xFF226655.toInt(),
            customSecondaryArgb = 0xFF55AA88.toInt(),
            customTertiaryArgb = 0xFFFFCC77.toInt(),
            paletteIntensity = 0.7f
        )
        val scene = WeatherScene(
            kind = SceneKind.CLEAR_DAY,
            timeOfDay = TimeOfDay.DAY,
            intensity = 0,
            windSpeedKmh = 5.0,
            windDirectionDeg = 0.0,
            cloudCoverage = 0.2f
        )
        val resolved = WallpaperPaletteResolver.resolve(prefs, scene, intArrayOf(0xFF1760B8.toInt(), 0xFF5FB0F0.toInt()))
        assertEquals(0xFF226655.toInt(), resolved.primaryArgb)
        assertEquals(0xFF55AA88.toInt(), resolved.secondaryArgb)
        assertEquals(0xFFFFCC77.toInt(), resolved.tertiaryArgb)
        assertTrue(resolved.shouldTintScene)
    }

    @Test
    fun `app icon palette closestTo maps green to forest and purple to lavender`() {
        assertEquals(AppIconPalette.FOREST, AppIconPalette.closestTo(0xFF2E8566.toInt()))
        assertEquals(AppIconPalette.LAVENDER, AppIconPalette.closestTo(0xFF7B67C7.toInt()))
        assertEquals(AppIconPalette.OCEAN, AppIconPalette.fromNameOrDefault("UNKNOWN"))
    }

    @Test
    fun `search ranking puts Brest France before Brest Belarus`() {
        val brestBy = City(
            id = "brest_by",
            name = "Brest",
            country = "Belarus",
            region = "Brest",
            latitude = 52.0975,
            longitude = 23.6877
        )
        val brestFr = City(
            id = "brest_fr",
            name = "Brest",
            country = "France",
            region = "Bretagne",
            latitude = 48.3904,
            longitude = -4.4861
        )
        val ranked = WeatherRepository.rankSearchCities(
            cities = listOf(brestBy, brestFr),
            query = "Brest",
            referenceLat = 43.2951,
            referenceLon = -0.3708,
            referenceCountry = "France",
            deviceCountryCode = "FR",
            deviceLanguage = "fr"
        )
        assertEquals("brest_fr", ranked.first().id)
        assertEquals("brest_by", ranked.last().id)
    }

    @Test
    fun `pressure trend and precipitation summary stay coherent`() {
        val snapshot = WeatherSnapshot(
            cityId = "test",
            fetchedAtEpochMillis = 0L,
            timezone = "Europe/Paris",
            utcOffsetSeconds = 3600,
            current = CurrentWeather(
                timeIso = "2027-01-01T10:00",
                temperatureC = 14.0,
                apparentTemperatureC = 13.0,
                weatherCode = 61,
                isDay = true,
                relativeHumidity = 80,
                windSpeedKmh = 12.0,
                windGustsKmh = 20.0,
                windDirectionDeg = 270.0,
                pressureHpa = 1010.0
            ),
            hourly = listOf(
                HourlyForecast("2027-01-01T10:00", 14.0, 61, 40, 1.2, true, pressureHpa = 1010.0),
                HourlyForecast("2027-01-01T11:00", 13.5, 61, 75, 2.3, true, pressureHpa = 1006.0)
            ),
            daily = listOf(
                DailyForecast(
                    dateIso = "2027-01-01",
                    weatherCode = 61,
                    tempMaxC = 16.0,
                    tempMinC = 9.0,
                    sunriseIso = "2027-01-01T08:00",
                    sunsetIso = "2027-01-01T17:30",
                    uvIndexMax = 1.0,
                    precipitationProbabilityMax = 75,
                    windSpeedMaxKmh = 10.0,
                    precipitationSumMm = 3.5
                )
            )
        )
        val trend = computePressureTrend(snapshot)
        assertEquals(-4.0, trend.deltaHpa ?: 0.0, 0.01)
        assertTrue(trend.shortLabelFr.startsWith("En baisse"))
        assertTrue(trend.detailLabelFr.startsWith("En baisse"))

        val precip = computePrecipitationSummary(snapshot)
        assertEquals(3.5, precip.totalMm24h, 0.01)
        assertEquals(75, precip.maxProbabilityPercent)
    }
}
