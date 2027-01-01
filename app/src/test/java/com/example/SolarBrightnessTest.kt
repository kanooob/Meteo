package com.example

import com.example.data.remote.CurrentDto
import com.example.data.remote.DailyDto
import com.example.data.remote.HourlyDto
import com.example.data.remote.OpenMeteoForecastDto
import com.example.data.remote.OpenMeteoMapper
import com.example.model.AppIconPalette
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.SceneBrightnessResolver
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import com.example.ui.background.WeatherScenePalette
import com.example.ui.screens.settings.SettingsCategory
import com.example.ui.screens.settings.summaryFr
import com.example.wallpaper.AppIconManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SolarBrightnessTest {

    @Test
    fun `clear midday radiation yields bright ambient and low diffuse ratio`() {
        val scene = WeatherScene(
            kind = SceneKind.CLEAR_DAY,
            timeOfDay = TimeOfDay.DAY,
            intensity = 0,
            windSpeedKmh = 8.0,
            windDirectionDeg = 270.0,
            cloudCoverage = 0.05f,
            sunProgress = 0.5f,
            shortwaveRadiationWm2 = 820.0,
            directRadiationWm2 = 720.0,
            diffuseRadiationWm2 = 100.0
        )
        val b = SceneBrightnessResolver.resolve(scene)
        assertTrue(b.fromRadiationData)
        assertTrue("Expected bright midday >= 0.90, got ${b.ambient}", b.ambient >= 0.90f)
        assertTrue("Expected low diffuse ratio < 0.2, got ${b.diffuseRatio}", b.diffuseRatio < 0.2f)
        assertTrue(SceneBrightnessResolver.isVisuallyBright(scene))
    }

    @Test
    fun `daytime rain stays diffuse and noticeably brighter than night or heavy storm`() {
        val dayRain = WeatherScene(
            kind = SceneKind.RAIN,
            timeOfDay = TimeOfDay.DAY,
            intensity = 2,
            windSpeedKmh = 18.0,
            windDirectionDeg = 260.0,
            cloudCoverage = 0.92f,
            sunProgress = 0.45f,
            shortwaveRadiationWm2 = 140.0,
            directRadiationWm2 = 15.0,
            diffuseRadiationWm2 = 125.0
        )
        val nightRain = dayRain.copy(
            timeOfDay = TimeOfDay.NIGHT,
            sunProgress = null,
            shortwaveRadiationWm2 = 0.0,
            directRadiationWm2 = 0.0,
            diffuseRadiationWm2 = 0.0
        )
        val severeStorm = dayRain.copy(
            kind = SceneKind.THUNDERSTORM,
            variant = WeatherVariant.SEVERE_THUNDERSTORM,
            shortwaveRadiationWm2 = 60.0,
            directRadiationWm2 = 5.0,
            diffuseRadiationWm2 = 55.0
        )

        val dayB = SceneBrightnessResolver.resolve(dayRain)
        val nightB = SceneBrightnessResolver.resolve(nightRain)
        val stormB = SceneBrightnessResolver.resolve(severeStorm)

        assertTrue("Day rain should stay >= 0.58, got ${dayB.ambient}", dayB.ambient >= 0.58f)
        assertTrue("Day rain should be diffuse >= 0.8, got ${dayB.diffuseRatio}", dayB.diffuseRatio >= 0.8f)
        assertTrue("Night rain should stay dark <= 0.16, got ${nightB.ambient}", nightB.ambient <= 0.16f)
        assertTrue("Severe storm should stay capped <= 0.42, got ${stormB.ambient}", stormB.ambient <= 0.42f)
        assertTrue(SceneBrightnessResolver.isVisuallyBright(dayRain))
        assertFalse(SceneBrightnessResolver.isVisuallyBright(nightRain))

        val daySkyMid = WeatherScenePalette.skyColors(dayRain)[2]
        val nightSkyMid = WeatherScenePalette.skyColors(nightRain)[2]
        val dayLum = WallpaperPaletteResolver.luminance(daySkyMid)
        val nightLum = WallpaperPaletteResolver.luminance(nightSkyMid)
        assertTrue(
            "Day rain sky luminance ($dayLum) must be much brighter than night rain ($nightLum)",
            dayLum - nightLum >= 0.30f
        )
    }

    @Test
    fun `missing solar radiation falls back cleanly using sunProgress and cloud cover`() {
        val overcastNoData = WeatherScene(
            kind = SceneKind.CLOUDY,
            timeOfDay = TimeOfDay.DAY,
            intensity = 1,
            windSpeedKmh = 10.0,
            windDirectionDeg = 200.0,
            cloudCoverage = 0.85f,
            sunProgress = 0.5f,
            shortwaveRadiationWm2 = null,
            directRadiationWm2 = null,
            diffuseRadiationWm2 = null
        )
        val b = SceneBrightnessResolver.resolve(overcastNoData)
        assertFalse(b.fromRadiationData)
        assertTrue("Expected bright overcast daylight >= 0.64, got ${b.ambient}", b.ambient >= 0.64f)

        val duskNoData = overcastNoData.copy(
            timeOfDay = TimeOfDay.DUSK,
            kind = SceneKind.CLEAR_DAWN_DUSK,
            sunProgress = 0.98f
        )
        val duskB = SceneBrightnessResolver.resolve(duskNoData)
        assertTrue("Expected soft dusk in 0.24..0.52, got ${duskB.ambient}", duskB.ambient in 0.24f..0.52f)
    }

    @Test
    fun `daytime heavy showers fog and snow remain brighter than night`() {
        val kinds = listOf(SceneKind.HEAVY_SHOWERS, SceneKind.FOG, SceneKind.SNOW)
        for (kind in kinds) {
            val day = WeatherScene(
                kind = kind,
                timeOfDay = TimeOfDay.DAY,
                intensity = 2,
                windSpeedKmh = 14.0,
                windDirectionDeg = 250.0,
                cloudCoverage = 0.9f,
                sunProgress = 0.5f
            )
            val night = day.copy(timeOfDay = TimeOfDay.NIGHT, sunProgress = null)
            val dayLum = WallpaperPaletteResolver.luminance(WeatherScenePalette.skyColors(day)[2])
            val nightLum = WallpaperPaletteResolver.luminance(WeatherScenePalette.skyColors(night)[2])
            assertTrue("$kind day lum ($dayLum) must exceed night lum ($nightLum)", dayLum > nightLum + 0.25f)
        }
    }

    @Test
    fun `open meteo mapper maps solar radiation fields and clamps negatives`() {
        val dto = OpenMeteoForecastDto(
            latitude = 43.2951,
            longitude = -0.3708,
            timezone = "Europe/Paris",
            utcOffsetSeconds = 3600,
            current = CurrentDto(
                time = "2027-01-01T12:00",
                temperature2m = 13.0,
                apparentTemperature = 12.0,
                relativeHumidity2m = 72,
                weatherCode = 61,
                windSpeed10m = 11.0,
                windDirection10m = 270.0,
                windGusts10m = 18.0,
                pressureMsl = 1014.0,
                isDay = 1,
                cloudCover = 90,
                shortwaveRadiation = 155.5,
                directRadiation = -2.0,
                diffuseRadiation = 142.3
            ),
            hourly = HourlyDto(
                time = listOf("2027-01-01T12:00"),
                temperature2m = listOf(13.0),
                weatherCode = listOf(61),
                precipitationProbability = listOf(80),
                precipitation = listOf(1.4),
                isDay = listOf(1),
                shortwaveRadiation = listOf(155.5),
                directRadiation = listOf(-1.0),
                diffuseRadiation = listOf(142.3)
            ),
            daily = DailyDto(
                time = listOf("2027-01-01"),
                weatherCode = listOf(61),
                temperature2mMax = listOf(14.0),
                temperature2mMin = listOf(7.0)
            )
        )
        val snap = OpenMeteoMapper.toSnapshot("pau", dto, fetchedAtEpochMillis = 1000L)
        assertEquals(155.5, snap.current.shortwaveRadiationWm2 ?: -1.0, 0.01)
        assertEquals(0.0, snap.current.directRadiationWm2 ?: -1.0, 0.01)
        assertEquals(142.3, snap.current.diffuseRadiationWm2 ?: -1.0, 0.01)
        assertEquals(155.5, snap.hourly.first().shortwaveRadiationWm2 ?: -1.0, 0.01)
        assertEquals(0.0, snap.hourly.first().directRadiationWm2 ?: -1.0, 0.01)
        assertEquals(142.3, snap.hourly.first().diffuseRadiationWm2 ?: -1.0, 0.01)
    }

    @Test
    fun `settings summaries avoid ambiguous Auto prefixes`() {
        val wpPrefs = WallpaperPreferences(
            holdNightUntilWake = false,
            forceNightOnDnd = true,
            forceNightOnSilent = true,
            forceNightOnBedtime = false
        )
        val summary = SettingsCategory.NIGHT.summaryFr(
            appPrefs = AppPreferences(),
            wpPrefs = wpPrefs,
            cities = listOf(City.DEFAULT_PAU),
            isLiveWallpaperActive = true,
            isPowerSaveMode = false,
            activeAlertsCount = 0,
            appVersion = "0.14.0"
        )
        assertFalse("Unexpected 'Auto (' in: $summary", summary.contains("Auto ("))
        assertTrue(summary.contains("Déclencheurs :"))
    }

    @Test
    fun `static palette resolver respects custom colors and icon palette`() {
        val customPrefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.CUSTOM,
            customPrimaryArgb = 0x112233,
            customSecondaryArgb = 0x445566,
            customTertiaryArgb = 0x778899
        )
        val customResolved = AppIconManager.resolveStaticPaletteColors(customPrefs)
        assertEquals(0xFF112233.toInt(), customResolved.primaryArgb)
        assertEquals(0xFF445566.toInt(), customResolved.secondaryArgb)
        assertEquals(0xFF778899.toInt(), customResolved.tertiaryArgb)

        val forestPrefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.WEATHER_DEFAULT,
            staticIconPaletteId = AppIconPalette.FOREST.name
        )
        val forestResolved = AppIconManager.resolveStaticPaletteColors(forestPrefs)
        assertEquals(AppIconPalette.FOREST.bgTopArgb, forestResolved.primaryArgb)
        assertEquals(AppIconPalette.FOREST.bgBottomArgb, forestResolved.secondaryArgb)
        assertEquals(AppIconPalette.FOREST.sunArgb, forestResolved.tertiaryArgb)
    }
}
