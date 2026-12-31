package com.example

import com.example.model.PrecipitationScale
import com.example.model.WeatherVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecipitationScaleTest {

    @Test
    fun `rain scale increases monotonically from barely visible drizzle to deluge`() {
        val drizzle = PrecipitationScale.rainParams(0.05, WeatherVariant.DRIZZLE, intensity = 1, isPouringOrStorm = false)
        val light = PrecipitationScale.rainParams(0.2, WeatherVariant.LIGHT_RAIN, intensity = 1, isPouringOrStorm = false)
        val clear = PrecipitationScale.rainParams(1.0, WeatherVariant.MODERATE_RAIN, intensity = 2, isPouringOrStorm = false)
        val shower = PrecipitationScale.rainParams(5.0, WeatherVariant.SHOWERS, intensity = 3, isPouringOrStorm = true)
        val deluge = PrecipitationScale.rainParams(12.0, WeatherVariant.POURING_RAIN, intensity = 3, isPouringOrStorm = true)
        val extreme = PrecipitationScale.rainParams(20.0, WeatherVariant.POURING_RAIN, intensity = 3, isPouringOrStorm = true)

        assertTrue("Bruine < 0.1 mm/h doit être très discrète", drizzle.dropCount in 6..14)
        assertTrue(drizzle.dropCount < light.dropCount)
        assertTrue(light.dropCount < clear.dropCount)
        assertTrue(clear.dropCount < shower.dropCount)
        assertTrue(shower.dropCount < deluge.dropCount)
        assertTrue(deluge.dropCount <= extreme.dropCount)
        assertEquals(PrecipitationScale.MAX_RAIN_DROPS, extreme.dropCount)

        assertTrue(drizzle.lengthScale < clear.lengthScale && clear.lengthScale < deluge.lengthScale)
        assertTrue(drizzle.thicknessScale < clear.thicknessScale && clear.thicknessScale < deluge.thicknessScale)
        assertTrue(drizzle.splashIntensity < clear.splashIntensity && clear.splashIntensity < deluge.splashIntensity)
        assertTrue(drizzle.rivuletIntensity < clear.rivuletIntensity && clear.rivuletIntensity < deluge.rivuletIntensity)

        // 0.2 mm/h et 5 mm/h doivent être visuellement très distincts
        assertTrue(shower.dropCount >= light.dropCount * 4)
    }

    @Test
    fun `missing data falls back strictly to legacy per-variant counts`() {
        assertEquals(
            30,
            PrecipitationScale.rainParams(null, WeatherVariant.DRIZZLE, intensity = 1, isPouringOrStorm = false).dropCount
        )
        assertEquals(
            46,
            PrecipitationScale.rainParams(null, WeatherVariant.LIGHT_RAIN, intensity = 1, isPouringOrStorm = false).dropCount
        )
        assertEquals(
            70,
            PrecipitationScale.rainParams(null, WeatherVariant.MODERATE_RAIN, intensity = 2, isPouringOrStorm = false).dropCount
        )
        assertEquals(
            104,
            PrecipitationScale.rainParams(null, WeatherVariant.POURING_RAIN, intensity = 3, isPouringOrStorm = true).dropCount
        )
        assertNull(PrecipitationScale.demoSnowfallFromMmH(null))
    }

    @Test
    fun `snow hail and sleet scale proportionally with caps`() {
        val snowLight = PrecipitationScale.snowParams(0.1, WeatherVariant.LIGHT_SNOW, intensity = 1)
        val snowHeavy = PrecipitationScale.snowParams(5.0, WeatherVariant.SNOW_DRIFTS, intensity = 3)
        assertTrue(snowLight.flakeCount < snowHeavy.flakeCount)
        assertTrue(snowHeavy.flakeCount <= PrecipitationScale.MAX_SNOW_FLAKES)

        val hailLight = PrecipitationScale.hailParams(0.2, intensity = 1)
        val hailHeavy = PrecipitationScale.hailParams(12.0, intensity = 3)
        assertTrue(hailLight.stoneCount < hailHeavy.stoneCount)
        assertTrue(hailHeavy.stoneCount <= PrecipitationScale.MAX_HAIL_STONES)

        val sleetLight = PrecipitationScale.sleetParams(0.2, WeatherVariant.SLEET, intensity = 1)
        val sleetHeavy = PrecipitationScale.sleetParams(6.0, WeatherVariant.SLEET, intensity = 3)
        assertTrue(sleetLight.rainCount < sleetHeavy.rainCount)
        assertTrue(sleetLight.snowCount < sleetHeavy.snowCount)
    }

    @Test
    fun `french rate labels match documented scale`() {
        assertEquals("Auto (réel)", PrecipitationScale.describeRateFr(null))
        assertEquals("Bruine à peine visible", PrecipitationScale.describeRateFr(0.05))
        assertEquals("Pluie très faible", PrecipitationScale.describeRateFr(0.2))
        assertEquals("Pluie nette", PrecipitationScale.describeRateFr(1.0))
        assertEquals("Averse franche", PrecipitationScale.describeRateFr(5.0))
        assertEquals("Déluge", PrecipitationScale.describeRateFr(12.0))
    }
}
