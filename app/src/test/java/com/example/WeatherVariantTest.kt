package com.example

import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.VariantInput
import com.example.model.WeatherAlert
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

    private fun testAlert(
        phenomenon: AlertPhenomenon,
        severity: AlertSeverity = AlertSeverity.ORANGE,
        title: String = phenomenon.labelFr,
        summary: String = title,
        sustainedWindKmh: Double? = null,
        lat: Double? = null,
        lon: Double? = null,
        isDemo: Boolean = false
    ): WeatherAlert = WeatherAlert(
        id = "test_${phenomenon.name}_${title.hashCode()}",
        phenomenon = phenomenon,
        severity = severity,
        title = title,
        summary = summary,
        area = "Zone test",
        startsAtEpochMillis = 1_750_000_000_000L,
        endsAtEpochMillis = 1_750_086_400_000L,
        source = if (isDemo) AlertSource.DEMO else AlertSource.NWS,
        fetchedAtEpochMillis = 1_750_000_000_000L,
        eventLat = lat,
        eventLon = lon,
        isDemo = isDemo,
        sustainedWindKmh = sustainedWindKmh
    )

    @Test
    fun `selection automatique tropicale via alertes et echelle de Saffir-Simpson`() {
        fun tc(wind: Double, title: String = "Tropical Alert", lat: Double = 25.7, lon: Double = -80.2) =
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 65,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 28.0,
                    latitude = lat,
                    longitude = lon,
                    activeAlerts = listOf(
                        testAlert(
                            phenomenon = AlertPhenomenon.TROPICAL_CYCLONE,
                            title = title,
                            sustainedWindKmh = wind,
                            lat = lat,
                            lon = lon
                        )
                    )
                )
            ).variant

        assertEquals(WeatherVariant.TROPICAL_DEPRESSION, tc(50.0))
        assertEquals(WeatherVariant.TROPICAL_STORM, tc(95.0))
        assertEquals(WeatherVariant.HURRICANE_1, tc(135.0, "Hurricane Warning", 25.7, -80.2))
        assertEquals(WeatherVariant.HURRICANE_2, tc(165.0, "Hurricane Warning", 25.7, -80.2))
        assertEquals(WeatherVariant.HURRICANE_3, tc(195.0, "Hurricane Warning", 25.7, -80.2))
        assertEquals(WeatherVariant.HURRICANE_4, tc(225.0, "Hurricane Warning", 25.7, -80.2))
        assertEquals(WeatherVariant.HURRICANE_5, tc(270.0, "Hurricane Warning", 25.7, -80.2))
        // Bassins : Pacifique NW -> Typhon ; océan Indien / hémisphère sud -> Cyclone
        assertEquals(WeatherVariant.TYPHOON, tc(180.0, "Tropical Cyclone Alert", 26.2, 127.7))
        assertEquals(WeatherVariant.CYCLONE, tc(180.0, "Tropical Cyclone Alert", -21.1, 55.5))
    }

    @Test
    fun `selection automatique tornades depuis alertes officielles`() {
        fun tornado(title: String, severity: AlertSeverity = AlertSeverity.ORANGE) =
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 95,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 24.0,
                    activeAlerts = listOf(
                        testAlert(AlertPhenomenon.TORNADO, severity = severity, title = title)
                    )
                )
            ).variant

        assertEquals(WeatherVariant.FUNNEL_CLOUD, tornado("Funnel Cloud Advisory", AlertSeverity.YELLOW))
        assertEquals(WeatherVariant.WATERSPOUT, tornado("Special Marine Warning: Waterspout"))
        assertEquals(WeatherVariant.WEAK_TORNADO, tornado("Tornado Warning EF1", AlertSeverity.ORANGE))
        assertEquals(WeatherVariant.VIOLENT_TORNADO, tornado("Tornado Emergency EF4", AlertSeverity.RED))
        assertEquals(WeatherVariant.MULTIPLE_TORNADOES, tornado("Tornado outbreak: multiple tornadoes", AlertSeverity.RED))
    }

    @Test
    fun `selection automatique sable et poussiere via Open-Meteo Air Quality`() {
        fun dust(dustUg: Double?, pm10Ug: Double?, wind: Double, gusts: Double = wind + 10.0) =
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 0,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 32.0,
                    windSpeedKmh = wind,
                    windGustsKmh = gusts,
                    dustUgM3 = dustUg,
                    pm10UgM3 = pm10Ug
                )
            ).variant

        assertEquals(WeatherVariant.SAND_HAZE, dust(140.0, null, 12.0))
        assertEquals(WeatherVariant.SAND_HAZE, dust(null, 180.0, 10.0))
        assertEquals(WeatherVariant.DUST_CLOUD, dust(320.0, null, 28.0))
        assertEquals(WeatherVariant.SANDSTORM, dust(700.0, null, 42.0))
        assertEquals(WeatherVariant.HABOOB, dust(1800.0, null, 58.0, 80.0))
    }

    @Test
    fun `selection automatique brouillard cotier vent de terre vent faible et confort thermique`() {
        // Biarritz (côtier) avec brouillard et brise marine -> COASTAL_FOG
        assertEquals(
            WeatherVariant.COASTAL_FOG,
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 45,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 14.0,
                    relativeHumidity = 92,
                    windSpeedKmh = 14.0,
                    latitude = 43.4832,
                    longitude = -1.5586
                )
            ).variant
        )
        // Pau (intérieur des terres) sans visibilité ni vent -> ne devient PAS brouillard côtier
        assertNull(
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 45,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 10.0,
                    relativeHumidity = 80,
                    windSpeedKmh = 4.0,
                    latitude = 43.2951,
                    longitude = -0.3708
                )
            ).variant
        )

        // Vent de terre (secteur Est 90°, nuit ou air sec)
        assertEquals(
            WeatherVariant.LAND_WIND,
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 0,
                    timeOfDay = TimeOfDay.NIGHT,
                    temperatureC = 14.0,
                    relativeHumidity = 55,
                    windSpeedKmh = 28.0,
                    windGustsKmh = 38.0,
                    windDirectionDeg = 95.0
                )
            ).variant
        )

        // Vent faible (ciel calme)
        assertEquals(
            WeatherVariant.LIGHT_WIND,
            WeatherVariantSelector.select(
                VariantInput(
                    weatherCode = 1,
                    timeOfDay = TimeOfDay.DAY,
                    temperatureC = 18.0,
                    cloudCoverPercent = 20,
                    windSpeedKmh = 16.0,
                    windGustsKmh = 22.0
                )
            ).variant
        )

        // Confort thermique (repli quand aucun phénomène / vent fort ne s'applique)
        assertEquals(
            WeatherVariant.WARM,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.DAY, temperatureC = 26.5, cloudCoverPercent = 5, windSpeedKmh = 6.0)
            ).variant
        )
        assertEquals(
            WeatherVariant.MILD,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.NIGHT, temperatureC = 18.0, cloudCoverPercent = 5, windSpeedKmh = 5.0)
            ).variant
        )
        assertEquals(
            WeatherVariant.COOL,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.DAY, temperatureC = 11.0, cloudCoverPercent = 5, windSpeedKmh = 5.0)
            ).variant
        )
        assertEquals(
            WeatherVariant.CHILLY,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.DAY, temperatureC = 4.0, cloudCoverPercent = 5, windSpeedKmh = 5.0)
            ).variant
        )
    }

    @Test
    fun `ordre de priorite alerte puis phenomene puis vent puis temperature`() {
        // 1. Alerte officielle tornade > orage/pluie/vent/température (mais démo ignorée)
        val demoIgnored = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 63,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 27.0,
                precipitationMm = 3.0,
                activeAlerts = listOf(
                    testAlert(AlertPhenomenon.TORNADO, AlertSeverity.RED, "Tornado Emergency", isDemo = true)
                )
            )
        ).variant
        assertEquals(WeatherVariant.MODERATE_RAIN, demoIgnored)

        val realOverrides = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = 63,
                timeOfDay = TimeOfDay.DAY,
                temperatureC = 27.0,
                precipitationMm = 3.0,
                activeAlerts = listOf(
                    testAlert(AlertPhenomenon.TORNADO, AlertSeverity.RED, "Tornado Emergency", isDemo = false)
                )
            )
        ).variant
        assertEquals(WeatherVariant.VIOLENT_TORNADO, realOverrides)

        // 2. Phénomène en cours (pluie) > vent faible/température tiède
        assertEquals(
            WeatherVariant.LIGHT_RAIN,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 61, timeOfDay = TimeOfDay.DAY, temperatureC = 26.5, windSpeedKmh = 18.0, precipitationMm = 1.0)
            ).variant
        )

        // 3. Vent > température de confort
        assertEquals(
            WeatherVariant.LIGHT_WIND,
            WeatherVariantSelector.select(
                VariantInput(weatherCode = 0, timeOfDay = TimeOfDay.DAY, temperatureC = 26.5, cloudCoverPercent = 5, windSpeedKmh = 16.0)
            ).variant
        )
    }

    @Test
    fun `les 82 variantes sont toutes atteignables automatiquement via donnees ou alertes`() {
        val scenarios = listOf(
            // Ensoleillé
            VariantInput(1, TimeOfDay.DAY, 20.0, cloudCoverPercent = 30), // SUNNY_SLIGHT
            VariantInput(0, TimeOfDay.DAY, 20.0, cloudCoverPercent = 5),  // SUNNY_BRIGHT
            VariantInput(2, TimeOfDay.DAY, 20.0, cloudCoverPercent = 55), // SUNNY_BREAKS
            // Nuageux
            VariantInput(2, TimeOfDay.NIGHT, 16.0, cloudCoverPercent = 50), // PARTLY_CLOUDY
            VariantInput(2, TimeOfDay.DAY, 16.0, cloudCoverPercent = 85),   // VEILED
            VariantInput(3, TimeOfDay.DAY, 15.0, cloudCoverPercent = 95, relativeHumidity = 65), // OVERCAST
            VariantInput(3, TimeOfDay.DAY, 12.0, cloudCoverPercent = 98, relativeHumidity = 92), // GREY
            // Pluie
            VariantInput(51, TimeOfDay.DAY, 14.0, precipitationMm = 0.2),   // DRIZZLE
            VariantInput(61, TimeOfDay.DAY, 14.0, precipitationMm = 1.0),   // LIGHT_RAIN
            VariantInput(63, TimeOfDay.DAY, 14.0, precipitationMm = 4.0),   // MODERATE_RAIN
            VariantInput(65, TimeOfDay.DAY, 14.0, precipitationMm = 10.0),  // POURING_RAIN
            VariantInput(81, TimeOfDay.DAY, 14.0, precipitationMm = 3.0, precipitationProbability = 80), // SHOWERS
            VariantInput(80, TimeOfDay.DAY, 14.0, precipitationMm = 1.5, precipitationProbability = 35), // SCATTERED_RAIN
            // Orages
            VariantInput(95, TimeOfDay.DAY, 25.0, precipitationMm = 1.5, precipitationProbability = 30), // ISOLATED_THUNDERSTORMS
            VariantInput(95, TimeOfDay.DAY, 25.0, precipitationMm = 2.0, precipitationProbability = 80), // STORMY
            VariantInput(95, TimeOfDay.NIGHT, 24.0, precipitationMm = 10.0, windGustsKmh = 88.0), // SEVERE_THUNDERSTORM
            VariantInput(99, TimeOfDay.DAY, 22.0, precipitationMm = 6.0),   // HAIL_STORM
            VariantInput(95, TimeOfDay.DUSK, 28.0, precipitationMm = 0.0),  // DRY_THUNDERSTORM
            VariantInput(95, TimeOfDay.NIGHT, 23.0, precipitationMm = 4.5, capeJkg = 1500.0), // HEAVY_THUNDERSTORM
            // Neige
            VariantInput(71, TimeOfDay.DAY, -1.0, windSpeedKmh = 8.0),      // LIGHT_SNOW
            VariantInput(73, TimeOfDay.DAY, 0.8, windSpeedKmh = 10.0),      // WET_SNOW
            VariantInput(73, TimeOfDay.DAY, -7.0, windSpeedKmh = 20.0),     // POWDER_SNOW
            VariantInput(77, TimeOfDay.DAY, -1.0, windSpeedKmh = 12.0),     // SNOW_PELLETS
            VariantInput(73, TimeOfDay.DAY, -4.0, windSpeedKmh = 34.0),     // SNOW_DRIFTS
            // Grésil & verglas
            VariantInput(61, TimeOfDay.DAY, 0.5, snowfallCm = 0.5),         // SLEET
            VariantInput(56, TimeOfDay.DAY, -0.5),                          // FREEZING_SLEET
            VariantInput(66, TimeOfDay.DAY, -1.0),                          // FREEZING_RAIN
            VariantInput(2, TimeOfDay.NIGHT, -1.5, relativeHumidity = 92, previousHourPrecipitationMm = 1.0), // BLACK_ICE
            // Brume & brouillard
            VariantInput(45, TimeOfDay.DAY, 20.0, relativeHumidity = 50),   // DRY_MIST
            VariantInput(45, TimeOfDay.DAY, 12.0, relativeHumidity = 94, visibilityMeters = 500.0), // HUMID_MIST
            VariantInput(45, TimeOfDay.DAWN, 6.0, relativeHumidity = 95),   // MORNING_FOG
            VariantInput(45, TimeOfDay.DAY, 9.0, visibilityMeters = 120.0), // DENSE_FOG
            VariantInput(48, TimeOfDay.DAWN, -2.0, relativeHumidity = 96),  // FREEZING_FOG
            VariantInput(45, TimeOfDay.DAY, 11.0, cloudCoverPercent = 50),  // FOG_BANKS
            VariantInput(45, TimeOfDay.DAY, 14.0, relativeHumidity = 92, windSpeedKmh = 15.0, isCoastalCity = true), // COASTAL_FOG
            // Vent
            VariantInput(1, TimeOfDay.DAY, 18.0, cloudCoverPercent = 20, windSpeedKmh = 15.0), // LIGHT_WIND
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 28.0, windDirectionDeg = 180.0), // MODERATE_WIND
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 42.0),      // STRONG_WIND
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 66.0),      // VIOLENT_WIND
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 54.0),      // GALE
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 30.0, windGustsKmh = 62.0), // GUSTY
            VariantInput(0, TimeOfDay.NIGHT, 14.0, relativeHumidity = 55, windSpeedKmh = 28.0, windDirectionDeg = 95.0), // LAND_WIND
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 28.0, windDirectionDeg = 270.0), // WEST_WIND
            // Tempêtes
            VariantInput(1, TimeOfDay.DAY, 18.0, windSpeedKmh = 82.0, windGustsKmh = 105.0), // TEMPEST
            VariantInput(75, TimeOfDay.DAY, -4.0, windSpeedKmh = 42.0, snowfallCm = 2.0), // WINTER_STORM
            VariantInput(75, TimeOfDay.NIGHT, -8.0, windSpeedKmh = 60.0),   // BLIZZARD
            VariantInput(0, TimeOfDay.DAY, 34.0, windSpeedKmh = 40.0, dustUgM3 = 650.0), // SANDSTORM
            VariantInput(0, TimeOfDay.DAY, 34.0, windSpeedKmh = 56.0, windGustsKmh = 80.0, dustUgM3 = 1800.0), // HABOOB
            VariantInput(0, TimeOfDay.DAY, 30.0, windSpeedKmh = 10.0, dustUgM3 = 140.0), // SAND_HAZE
            VariantInput(0, TimeOfDay.DAY, 32.0, windSpeedKmh = 28.0, dustUgM3 = 320.0), // DUST_CLOUD
            // Tropical
            VariantInput(65, TimeOfDay.DAY, 28.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, sustainedWindKmh = 50.0))), // TROPICAL_DEPRESSION
            VariantInput(65, TimeOfDay.DAY, 28.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, sustainedWindKmh = 95.0))), // TROPICAL_STORM
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = -21.1, longitude = 55.5, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Tropical Cyclone Alert", sustainedWindKmh = 170.0))), // CYCLONE
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 26.2, longitude = 127.7, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Tropical Cyclone Alert", sustainedWindKmh = 170.0))), // TYPHOON
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 25.7, longitude = -80.2, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Hurricane", sustainedWindKmh = 135.0))), // HURRICANE_1
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 25.7, longitude = -80.2, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Hurricane", sustainedWindKmh = 165.0))), // HURRICANE_2
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 25.7, longitude = -80.2, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Hurricane", sustainedWindKmh = 195.0))), // HURRICANE_3
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 25.7, longitude = -80.2, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Hurricane", sustainedWindKmh = 225.0))), // HURRICANE_4
            VariantInput(65, TimeOfDay.DAY, 28.0, latitude = 25.7, longitude = -80.2, activeAlerts = listOf(testAlert(AlertPhenomenon.TROPICAL_CYCLONE, title = "Hurricane", sustainedWindKmh = 265.0))), // HURRICANE_5
            // Chaud
            VariantInput(0, TimeOfDay.NIGHT, 18.0, cloudCoverPercent = 5),  // MILD
            VariantInput(0, TimeOfDay.DAY, 26.5, cloudCoverPercent = 5),    // WARM
            VariantInput(0, TimeOfDay.DAY, 30.0, relativeHumidity = 40),    // HEAT
            VariantInput(0, TimeOfDay.DAY, 32.0, relativeHumidity = 68),    // SWELTERING_HEAT
            VariantInput(0, TimeOfDay.DAY, 37.0, relativeHumidity = 30),    // HEAT_WAVE
            VariantInput(0, TimeOfDay.DAY, 42.0, relativeHumidity = 18),    // TORRID
            // Sec
            VariantInput(0, TimeOfDay.DAY, 32.0, relativeHumidity = 25, dryDaysCount = 24), // DROUGHT
            VariantInput(0, TimeOfDay.DAY, 30.0, relativeHumidity = 18),    // ARID
            // Froid
            VariantInput(0, TimeOfDay.DAY, 10.5, cloudCoverPercent = 5),    // COOL
            VariantInput(0, TimeOfDay.DAY, 4.0, cloudCoverPercent = 5),     // CHILLY
            VariantInput(0, TimeOfDay.DAY, -2.5, apparentTemperatureC = -6.0), // FREEZING_COLD
            VariantInput(0, TimeOfDay.DAY, -0.5, cloudCoverPercent = 10),   // FROST
            VariantInput(0, TimeOfDay.DAWN, 0.2, dewPointC = -0.3, relativeHumidity = 94, windSpeedKmh = 5.0), // HOAR_FROST
            VariantInput(0, TimeOfDay.DAY, -8.0),                           // HARD_FROST
            VariantInput(0, TimeOfDay.DAY, -15.0),                          // COLD_WAVE
            // Humide
            VariantInput(2, TimeOfDay.DAY, 22.0, relativeHumidity = 82),    // MUGGY
            VariantInput(2, TimeOfDay.DAY, 26.0, relativeHumidity = 80, dewPointC = 21.0), // STIFLING
            VariantInput(2, TimeOfDay.DAY, 24.0, relativeHumidity = 92, dewPointC = 22.0), // SATURATED
            // Tornade
            VariantInput(95, TimeOfDay.DAY, 24.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TORNADO, AlertSeverity.YELLOW, "Funnel cloud"))), // FUNNEL_CLOUD
            VariantInput(95, TimeOfDay.DAY, 24.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TORNADO, AlertSeverity.ORANGE, "Waterspout warning"))), // WATERSPOUT
            VariantInput(95, TimeOfDay.DAY, 24.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TORNADO, AlertSeverity.ORANGE, "Tornado Warning EF1"))), // WEAK_TORNADO
            VariantInput(95, TimeOfDay.DAY, 24.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TORNADO, AlertSeverity.RED, "Tornado Emergency EF4"))), // VIOLENT_TORNADO
            VariantInput(95, TimeOfDay.DAY, 24.0, activeAlerts = listOf(testAlert(AlertPhenomenon.TORNADO, AlertSeverity.RED, "Multiple tornadoes reported"))) // MULTIPLE_TORNADOES
        )

        val reached = scenarios.mapNotNull { WeatherVariantSelector.select(it).variant }.toSet()
        val missing = WeatherVariant.entries.toSet() - reached
        assertTrue(
            "Variantes jamais atteintes (${missing.size}) : $missing",
            missing.isEmpty()
        )
        assertEquals(82, reached.size)
    }
}
