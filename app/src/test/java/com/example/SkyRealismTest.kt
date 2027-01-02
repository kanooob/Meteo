package com.example

import com.example.model.CloudLayers
import com.example.model.ClimateZone
import com.example.model.GroundPhysicsResolver
import com.example.model.LivingDetailsResolver
import com.example.model.NightSkyResolver
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.Season
import com.example.model.SeasonResolver
import com.example.model.SunCalculator
import com.example.model.TimeOfDay
import com.example.model.VariantInput
import com.example.model.WaterBodyHelper
import com.example.model.WeatherVariantSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SkyRealismTest {

    @Test
    fun solarPosition_isHigherAtSummerNoonThanWinterNoon_andNegativeAtMidnight() {
        val summerNoon = Instant.parse("2026-06-21T12:00:00Z").toEpochMilli()
        val winterNoon = Instant.parse("2026-12-21T12:00:00Z").toEpochMilli()
        val midnight = Instant.parse("2026-06-21T00:00:00Z").toEpochMilli()

        val pauSummer = SunCalculator.computeSolarPosition(summerNoon, 43.30, -0.37)
        val pauWinter = SunCalculator.computeSolarPosition(winterNoon, 43.30, -0.37)
        val pauNight = SunCalculator.computeSolarPosition(midnight, 43.30, -0.37)

        assertTrue("Summer noon sun must be above horizon", pauSummer.isAboveHorizon)
        assertTrue("Winter noon sun must be above horizon", pauWinter.isAboveHorizon)
        assertTrue("Summer noon altitude should exceed winter noon", pauSummer.altitudeDeg > pauWinter.altitudeDeg + 30.0)
        assertFalse("Midnight sun in Pau must be below horizon", pauNight.isAboveHorizon)
        assertNull("skyArcProgress should be null below horizon", pauNight.skyArcProgress)
    }

    @Test
    fun cloudLayers_uniformOvercastOnlyWhenAllThreeLayersCovered() {
        val partialHighOnly = CloudLayers.resolve(
            lowPercent = 10, midPercent = 15, highPercent = 95,
            totalPercent = 95, weatherCode = 3
        )
        assertTrue(partialHighOnly.fromLayerData)
        assertFalse("High cirrus alone should not force uniform overcast", partialHighOnly.isUniformOvercast)

        val fullThree = CloudLayers.resolve(
            lowPercent = 90, midPercent = 85, highPercent = 80,
            totalPercent = 100, weatherCode = 3
        )
        assertTrue(fullThree.isUniformOvercast)

        val fallback = CloudLayers.resolve(
            lowPercent = null, midPercent = null, highPercent = null,
            totalPercent = 50, weatherCode = 2
        )
        assertFalse(fallback.fromLayerData)
        assertFalse(fallback.isUniformOvercast)
    }

    @Test
    fun seasonResolver_flipsHemispheresAndRespectsClimateZones() {
        val julyDate = LocalDate.of(2026, 7, 15)
        val janDate = LocalDate.of(2026, 1, 15)
        val octDate = LocalDate.of(2026, 10, 20)

        val northSummer = SeasonResolver.resolve(julyDate, 45.0)
        val southWinter = SeasonResolver.resolve(julyDate, -33.9)
        val northWinter = SeasonResolver.resolve(janDate, 45.0)
        val northAutumn = SeasonResolver.resolve(octDate, 45.0)
        val tropical = SeasonResolver.resolve(janDate, 5.0)

        assertEquals(Season.SUMMER, northSummer.season)
        assertEquals(Season.WINTER, southWinter.season)
        assertEquals(Season.WINTER, northWinter.season)
        assertEquals(1.0f, northWinter.bareBranchesFactor, 0.01f)
        assertEquals(Season.AUTUMN, northAutumn.season)
        assertEquals(ClimateZone.TROPICAL, tropical.climateZone)
        assertEquals(0f, tropical.bareBranchesFactor, 0.01f)
    }

    @Test
    fun groundPhysics_handlesSnowMeltPuddleDryingAndFogLift() {
        val coldSnow = GroundPhysicsResolver.resolve(
            currentTempC = -2.0, recentSnowfallCm = 4.0, currentSnowfallCm = 0.0,
            hoursSinceRain = null, shortwaveRadiationWm2 = 80.0, sunAltitudeDeg = 12.0,
            relativeHumidity = 70, dewPointC = -6.0, weatherCode = 1
        )
        val warmSnow = GroundPhysicsResolver.resolve(
            currentTempC = 11.0, recentSnowfallCm = 4.0, currentSnowfallCm = 0.0,
            hoursSinceRain = null, shortwaveRadiationWm2 = 350.0, sunAltitudeDeg = 28.0,
            relativeHumidity = 55, dewPointC = 2.0, weatherCode = 1
        )
        assertTrue("Snow must melt faster in warm weather", coldSnow.snowGroundTarget > warmSnow.snowGroundTarget)

        val wetAfterRain = GroundPhysicsResolver.resolve(
            currentTempC = 10.0, recentSnowfallCm = 0.0, currentSnowfallCm = 0.0,
            hoursSinceRain = 1, shortwaveRadiationWm2 = 50.0, sunAltitudeDeg = 10.0,
            relativeHumidity = 85, dewPointC = 8.0, weatherCode = 2
        )
        val drySunnyAfterRain = GroundPhysicsResolver.resolve(
            currentTempC = 24.0, recentSnowfallCm = 0.0, currentSnowfallCm = 0.0,
            hoursSinceRain = 4, shortwaveRadiationWm2 = 650.0, sunAltitudeDeg = 45.0,
            relativeHumidity = 45, dewPointC = 11.0, weatherCode = 0
        )
        assertTrue("Puddles should dry over time with sun/heat", wetAfterRain.puddleResidualTarget > drySunnyAfterRain.puddleResidualTarget)

        val dawnFog = GroundPhysicsResolver.resolve(
            currentTempC = 7.0, recentSnowfallCm = 0.0, currentSnowfallCm = 0.0,
            hoursSinceRain = null, shortwaveRadiationWm2 = 10.0, sunAltitudeDeg = 1.0,
            relativeHumidity = 96, dewPointC = 6.5, weatherCode = 45
        )
        val liftedFog = GroundPhysicsResolver.resolve(
            currentTempC = 11.0, recentSnowfallCm = 0.0, currentSnowfallCm = 0.0,
            hoursSinceRain = null, shortwaveRadiationWm2 = 290.0, sunAltitudeDeg = 16.0,
            relativeHumidity = 90, dewPointC = 10.0, weatherCode = 45
        )
        assertTrue("Morning fog should lift as sun climbs", dawnFog.morningFogLiftFactor > liftedFog.morningFogLiftFactor)
    }

    @Test
    fun nightSky_gatesMilkyWayStarsEarthshineAndMeteorShowers() {
        val clearNewMoonStars = NightSkyResolver.starVisibility(0.0f, true, 0.0f)
        val fullMoonUpStars = NightSkyResolver.starVisibility(1.0f, true, 0.0f)
        val fullMoonDownStars = NightSkyResolver.starVisibility(1.0f, false, 0.0f)
        val cloudyStars = NightSkyResolver.starVisibility(0.0f, false, 0.9f)

        assertTrue(clearNewMoonStars > fullMoonUpStars)
        assertEquals(clearNewMoonStars, fullMoonDownStars, 0.001f)
        assertEquals(0f, cloudyStars, 0.001f)

        assertTrue(NightSkyResolver.milkyWayVisibility(0.0f, true, 0.05f) > 0.5f)
        assertEquals(0f, NightSkyResolver.milkyWayVisibility(0.85f, true, 0.0f), 0.001f)
        assertEquals(0f, NightSkyResolver.milkyWayVisibility(0.0f, false, 0.5f), 0.001f)

        assertTrue(NightSkyResolver.earthshineIntensity(0.12f) > NightSkyResolver.earthshineIntensity(0.95f))

        assertNotNull(NightSkyResolver.activeMeteorShower(LocalDate.of(2026, 8, 12)))
        assertEquals("Perséides", NightSkyResolver.activeMeteorShower(LocalDate.of(2026, 8, 12))?.nameFr)
        assertNotNull(NightSkyResolver.activeMeteorShower(LocalDate.of(2026, 12, 13)))
        assertNull(NightSkyResolver.activeMeteorShower(LocalDate.of(2026, 3, 15)))
    }

    @Test
    fun livingDetails_waterBodiesAndBirdsAndRainbowGating() {
        assertTrue("Brest should be coastal water body", WaterBodyHelper.hasNearbyWater(48.39, -4.49))
        assertTrue("Geneva should be lakeside water body", WaterBodyHelper.hasNearbyWater(46.20, 6.14))
        assertTrue("Annecy should be lakeside", WaterBodyHelper.isLikelyLakeside(45.90, 6.13))
        assertFalse("Pau should not have coastal or major lake water band", WaterBodyHelper.hasNearbyWater(43.30, -0.37))

        assertTrue(
            LivingDetailsResolver.shouldShowBirds(
                TimeOfDay.DAWN, 8.0, SceneKind.CLEAR_DAWN_DUSK, 0.0, 8.0, 0.2f
            )
        )
        assertFalse(
            LivingDetailsResolver.shouldShowBirds(
                TimeOfDay.DAWN, 8.0, SceneKind.HEAVY_SHOWERS, 12.0, 22.0, 0.9f
            )
        )
        assertFalse(
            LivingDetailsResolver.shouldShowBirds(
                TimeOfDay.NIGHT, -20.0, SceneKind.CLEAR_NIGHT, 0.0, 5.0, 0.0f
            )
        )

        val validRainbow = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 80,
                timeOfDay = TimeOfDay.DUSK,
                temperatureC = 17.0,
                cloudCoverPercent = 55,
                precipitationMm = 1.2,
                sunAltitudeDeg = 18.0
            )
        )
        assertTrue(ScenePhenomenon.RAINBOW in validRainbow.phenomena)

        val highSunNoRainbow = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 80,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 22.0,
                cloudCoverPercent = 55,
                precipitationMm = 1.2,
                sunAltitudeDeg = 60.0
            )
        )
        assertFalse(ScenePhenomenon.RAINBOW in highSunNoRainbow.phenomena)

        val noRainNoRainbow = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 0,
                timeOfDay = TimeOfDay.DAWN,
                temperatureC = 14.0,
                cloudCoverPercent = 10,
                precipitationMm = 0.0,
                previousHourPrecipitationMm = 0.0,
                sunAltitudeDeg = 12.0
            )
        )
        assertFalse(ScenePhenomenon.RAINBOW in noRainNoRainbow.phenomena)
    }
}
