package com.example

import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.VariantInput
import com.example.model.WeatherVariant
import com.example.model.WeatherVariantSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherVariantTest {

    @Test
    fun `pluie distingue crachin pluie fine moderee battante et averses`() {
        val drizzle = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 51,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 14.0,
                relativeHumidity = 92,
                precipitationMm = 0.2
            )
        )
        assertEquals(WeatherVariant.DRIZZLE, drizzle.variant)
        assertEquals("Crachin", drizzle.variant?.labelFr)

        val lightRain = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 61,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 13.0,
                precipitationMm = 1.0
            )
        )
        assertEquals(WeatherVariant.LIGHT_RAIN, lightRain.variant)

        val moderateRain = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 63,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 12.0,
                precipitationMm = 4.2
            )
        )
        assertEquals(WeatherVariant.MODERATE_RAIN, moderateRain.variant)

        val pouring = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 65,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 15.0,
                precipitationMm = 11.4
            )
        )
        assertEquals(WeatherVariant.POURING_RAIN, pouring.variant)
        assertEquals("Pluie battante", pouring.variant?.labelFr)

        val scattered = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 80,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 16.0,
                precipitationMm = 1.2,
                precipitationProbability = 35
            )
        )
        assertEquals(WeatherVariant.SCATTERED_RAIN, scattered.variant)
    }

    @Test
    fun `orages distinguent orage sec grele lourd violent et isole`() {
        val dryStorm = WeatherVariantSelector.select(
            VariantInput(weatherCode = 95, timeOfDay = TimeOfDay.DUSK, temperatureC = 28.0, precipitationMm = 0.0)
        )
        assertEquals(WeatherVariant.DRY_THUNDERSTORM, dryStorm.variant)

        val hailStorm = WeatherVariantSelector.select(
            VariantInput(weatherCode = 99, timeOfDay = TimeOfDay.DAY, temperatureC = 22.0, precipitationMm = 6.0)
        )
        assertEquals(WeatherVariant.HAIL_STORM, hailStorm.variant)

        val severeStorm = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 95,
                timeOfDay = TimeOfDay.NIGHT,
                temperatureC = 24.0,
                precipitationMm = 10.0,
                windGustsKmh = 88.0,
                capeJkg = 2700.0
            )
        )
        assertEquals(WeatherVariant.SEVERE_THUNDERSTORM, severeStorm.variant)

        val heavyStorm = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 95,
                timeOfDay = TimeOfDay.NIGHT,
                temperatureC = 23.0,
                precipitationMm = 4.5,
                cloudCoverPercent = 96,
                capeJkg = 1500.0
            )
        )
        assertEquals(WeatherVariant.HEAVY_THUNDERSTORM, heavyStorm.variant)

        val isolatedStorm = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 95,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 25.0,
                precipitationMm = 1.5,
                precipitationProbability = 30
            )
        )
        assertEquals(WeatherVariant.ISOLATED_THUNDERSTORMS, isolatedStorm.variant)
    }

    @Test
    fun `brouillard givrant dense matinal et fallback sans donnees`() {
        val freezingFog = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 48,
                timeOfDay = TimeOfDay.DAWN,
                temperatureC = -2.0,
                relativeHumidity = 96
            )
        )
        assertEquals(WeatherVariant.FREEZING_FOG, freezingFog.variant)
        assertEquals("Brouillard givrant", freezingFog.variant?.labelFr)

        val denseFog = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 45,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 9.0,
                visibilityMeters = 120.0
            )
        )
        assertEquals(WeatherVariant.DENSE_FOG, denseFog.variant)

        val morningFog = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 45,
                timeOfDay = TimeOfDay.DAWN,
                temperatureC = 6.0,
                relativeHumidity = 95
            )
        )
        assertEquals(WeatherVariant.MORNING_FOG, morningFog.variant)

        // Sans visibilité ni signal particulier en plein jour, retomber sur le code WMO de base
        val fallbackFog = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 45,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 10.0,
                relativeHumidity = 80
            )
        )
        assertNull(fallbackFog.variant)
    }

    @Test
    fun `neige verglas et gelee blanche`() {
        val wetSnow = WeatherVariantSelector.select(
            VariantInput(weatherCode = 73, timeOfDay = TimeOfDay.DAY, temperatureC = 0.8, windSpeedKmh = 10.0)
        )
        assertEquals(WeatherVariant.WET_SNOW, wetSnow.variant)

        val powderSnow = WeatherVariantSelector.select(
            VariantInput(weatherCode = 73, timeOfDay = TimeOfDay.DAY, temperatureC = -7.0, windSpeedKmh = 20.0)
        )
        assertEquals(WeatherVariant.POWDER_SNOW, powderSnow.variant)

        val blizzard = WeatherVariantSelector.select(
            VariantInput(weatherCode = 75, timeOfDay = TimeOfDay.NIGHT, temperatureC = -8.0, windSpeedKmh = 60.0)
        )
        assertEquals(WeatherVariant.BLIZZARD, blizzard.variant)

        val blackIce = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 2,
                timeOfDay = TimeOfDay.NIGHT,
                temperatureC = -1.5,
                relativeHumidity = 92,
                previousHourPrecipitationMm = 1.2
            )
        )
        assertEquals(WeatherVariant.BLACK_ICE, blackIce.variant)

        val hoarFrost = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 0,
                timeOfDay = TimeOfDay.DAWN,
                temperatureC = 0.2,
                dewPointC = -0.3,
                relativeHumidity = 94,
                windSpeedKmh = 5.0
            )
        )
        assertEquals(WeatherVariant.HOAR_FROST, hoarFrost.variant)
        assertEquals("Gelée blanche", hoarFrost.variant?.labelFr)
    }

    @Test
    fun `vent canicule secheresse et phenomenes secondaires justifies`() {
        val westWind = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 1,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 18.0,
                windSpeedKmh = 28.0,
                windGustsKmh = 40.0,
                windDirectionDeg = 270.0
            )
        )
        assertEquals(WeatherVariant.WEST_WIND, westWind.variant)

        val heatWave = WeatherVariantSelector.select(
            VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.DAY, temperatureC = 37.0, relativeHumidity = 30)
        )
        assertEquals(WeatherVariant.HEAT_WAVE, heatWave.variant)

        val drought = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 0,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 32.0,
                relativeHumidity = 25,
                dryDaysCount = 24
            )
        )
        assertEquals(WeatherVariant.DROUGHT, drought.variant)
        assertTrue(drought.dryIntensity > 0.6f)

        // Arc-en-ciel après averse + soleil bas
        val rainbow = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 2,
                timeOfDay = TimeOfDay.DUSK,
                temperatureC = 19.0,
                cloudCoverPercent = 50,
                precipitationMm = 0.0,
                previousHourPrecipitationMm = 2.1,
                sunProgress = 0.90f
            )
        )
        assertTrue(ScenePhenomenon.RAINBOW in rainbow.phenomena)

        // Aurore boréale JAMAIS inventée sans indice Kp réel
        val clearArcticNoKp = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 0,
                timeOfDay = TimeOfDay.NIGHT,
                temperatureC = -4.0,
                cloudCoverPercent = 0,
                latitude = 68.0,
                auroraKp = null
            )
        )
        assertFalse(ScenePhenomenon.AURORA in clearArcticNoKp.phenomena)
        assertTrue(ScenePhenomenon.SHOOTING_STARS in clearArcticNoKp.phenomena)

        val clearArcticHighKp = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 0,
                timeOfDay = TimeOfDay.NIGHT,
                temperatureC = -4.0,
                cloudCoverPercent = 0,
                latitude = 68.0,
                auroraKp = 6.2f
            )
        )
        assertTrue(ScenePhenomenon.AURORA in clearArcticHighKp.phenomena)
    }

    @Test
    fun `demo haboob et ouragan construisent des scenes distinctes`() {
        val haboob = WeatherVariant.HABOOB.toDemoScene()
        assertEquals(SceneKind.FOG, haboob.kind)
        assertEquals("Haboob", haboob.displayLabelFr(45))

        val cat5 = WeatherVariant.HURRICANE_5.toDemoScene()
        assertEquals(SceneKind.HEAVY_SHOWERS, cat5.kind)
        assertEquals(5, cat5.variant?.hurricaneCategory)
        assertNotEquals(haboob.transitionKey, cat5.transitionKey)
    }
}
