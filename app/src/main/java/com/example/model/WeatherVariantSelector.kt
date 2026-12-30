package com.example.model

import kotlin.math.abs

/**
 * Entrée pure et testable utilisée par [WeatherVariantSelector] pour calculer la variante
 * météo fine sans inventer de condition non justifiée par les données.
 */
data class VariantInput(
    val weatherCode: Int,
    val timeOfDay: TimeOfDay,
    val temperatureC: Double,
    val apparentTemperatureC: Double = temperatureC,
    val relativeHumidity: Int? = null,
    val windSpeedKmh: Double = 0.0,
    val windGustsKmh: Double = windSpeedKmh,
    val windDirectionDeg: Double = 0.0,
    val cloudCoverPercent: Int? = null,
    val precipitationMm: Double? = null,
    val rainMm: Double? = null,
    val showersMm: Double? = null,
    val snowfallCm: Double? = null,
    val precipitationProbability: Int? = null,
    val previousHourPrecipitationMm: Double? = null,
    val dewPointC: Double? = null,
    val visibilityMeters: Double? = null,
    val capeJkg: Double? = null,
    val sunProgress: Float? = null,
    val dryDaysCount: Int? = null,
    val latitude: Double? = null,
    /** Indice Kp géomagnétique réel (optionnel, null si non disponible -> aucune aurore inventée). */
    val auroraKp: Float? = null,
    val hasWildfireOrSmokeAlert: Boolean = false
)

data class VariantSelection(
    val variant: WeatherVariant?,
    val dryIntensity: Float = 0f,
    val phenomena: Set<ScenePhenomenon> = emptySet()
)

/**
 * Sélecteur pur (testable en JUnit) qui affine un code WMO en [WeatherVariant] uniquement
 * lorsque les données météorologiques disponibles le justifient.
 * Sinon, retourne `variant = null` pour retomber sur la scène et le libellé WMO de base.
 */
object WeatherVariantSelector {

    fun select(input: VariantInput): VariantSelection {
        val dryIntensity = computeDryIntensity(input)
        val variant = selectVariant(input)
        val phenomena = selectPhenomena(input, variant)
        return VariantSelection(
            variant = variant,
            dryIntensity = dryIntensity,
            phenomena = phenomena
        )
    }

    private fun computeDryIntensity(input: VariantInput): Float {
        val days = input.dryDaysCount ?: return 0f
        if (days < 7) return 0f
        return ((days - 6) / 24f).coerceIn(0.25f, 1.0f)
    }

    private fun selectVariant(input: VariantInput): WeatherVariant? {
        val code = input.weatherCode
        val temp = input.temperatureC
        val apparent = input.apparentTemperatureC
        val rh = input.relativeHumidity
        val wind = input.windSpeedKmh
        val gusts = maxOf(input.windGustsKmh, wind)
        val dir = ((input.windDirectionDeg % 360.0) + 360.0) % 360.0
        val cloud = input.cloudCoverPercent
        val totalPrecip = input.precipitationMm
            ?: listOfNotNull(input.rainMm, input.showersMm).takeIf { it.isNotEmpty() }?.sum()
        val prob = input.precipitationProbability
        val dew = input.dewPointC
        val vis = input.visibilityMeters
        val cape = input.capeJkg
        val tod = input.timeOfDay
        val spread = if (dew != null) temp - dew else null

        // 1. Orages & grêle (codes 95, 96, 99)
        when (code) {
            96, 99 -> return WeatherVariant.HAIL_STORM
            95 -> {
                if (totalPrecip != null && totalPrecip <= 0.05) {
                    return WeatherVariant.DRY_THUNDERSTORM
                }
                if ((totalPrecip != null && totalPrecip >= 8.0) || gusts >= 75.0 || (cape != null && cape >= 2500.0)) {
                    return WeatherVariant.SEVERE_THUNDERSTORM
                }
                if ((totalPrecip != null && totalPrecip >= 4.0) ||
                    ((cloud == null || cloud >= 90) && cape != null && cape >= 1200.0)
                ) {
                    return WeatherVariant.HEAVY_THUNDERSTORM
                }
                if (prob != null && prob <= 45) {
                    return WeatherVariant.ISOLATED_THUNDERSTORMS
                }
                return WeatherVariant.STORMY
            }
        }

        // 2. Brouillard & brume (codes 45, 48)
        when (code) {
            48 -> return WeatherVariant.FREEZING_FOG
            45 -> {
                if (temp <= 0.0 && (rh == null || rh >= 88)) {
                    return WeatherVariant.FREEZING_FOG
                }
                if (vis != null && vis < 250.0) {
                    return WeatherVariant.DENSE_FOG
                }
                if (tod == TimeOfDay.DAWN) {
                    return WeatherVariant.MORNING_FOG
                }
                if (cloud != null && cloud in 25..75) {
                    return WeatherVariant.FOG_BANKS
                }
                if (rh != null && rh < 60 && temp >= 16.0) {
                    return WeatherVariant.DRY_MIST
                }
                if (rh != null && rh >= 90 && vis != null && vis >= 400.0) {
                    return WeatherVariant.HUMID_MIST
                }
                if (vis != null && vis < 600.0) {
                    return WeatherVariant.DENSE_FOG
                }
                // Pas assez de signaux pour distinguer -> fallback WMO "Brouillard"
                return null
            }
        }

        // 3. Bruine & pluie verglaçantes (codes 56, 57, 66, 67)
        when (code) {
            56, 57 -> return if (temp <= -1.5) WeatherVariant.BLACK_ICE else WeatherVariant.FREEZING_SLEET
            66, 67 -> return WeatherVariant.FREEZING_RAIN
        }

        // 4. Neige (codes 71, 73, 75, 77, 85, 86)
        if (code in setOf(71, 73, 75, 77, 85, 86)) {
            if (code == 77) return WeatherVariant.SNOW_PELLETS
            if (wind >= 55.0 || gusts >= 75.0) return WeatherVariant.BLIZZARD
            if (wind >= 38.0 && ((totalPrecip ?: 0.0) >= 1.5 || (input.snowfallCm ?: 0.0) >= 1.0)) {
                return WeatherVariant.WINTER_STORM
            }
            if (wind >= 30.0 && temp <= -2.0) return WeatherVariant.SNOW_DRIFTS
            if (temp >= 0.0) return WeatherVariant.WET_SNOW
            if (temp <= -5.0 && wind >= 15.0) return WeatherVariant.POWDER_SNOW
            if (code == 71 || code == 85 || (input.snowfallCm != null && input.snowfallCm in 0.01..0.8)) {
                return WeatherVariant.LIGHT_SNOW
            }
            if (code == 75 || code == 86) {
                return if (wind >= 24.0) WeatherVariant.SNOW_DRIFTS else WeatherVariant.POWDER_SNOW
            }
            return WeatherVariant.LIGHT_SNOW
        }

        // 5. Bruine (codes 51, 53, 55)
        if (code in setOf(51, 53, 55)) {
            return WeatherVariant.DRIZZLE
        }

        // 6. Pluie & averses (codes 61, 63, 65, 80, 81, 82)
        if (code in setOf(61, 63, 65, 80, 81, 82)) {
            // Pluie par température négative -> verglas ou grésil
            if (temp <= -0.2) return WeatherVariant.FREEZING_RAIN
            if (temp <= 1.5 && input.snowfallCm != null && input.snowfallCm > 0.0) {
                return WeatherVariant.SLEET
            }
            // Vent extrême avec pluie forte -> tempête
            if (gusts >= 92.0 || wind >= 72.0) {
                return WeatherVariant.TEMPEST
            }
            // Crachin si très faible intensité + air saturé
            if (totalPrecip != null && totalPrecip in 0.01..0.39 && (rh == null || rh >= 85)) {
                return WeatherVariant.DRIZZLE
            }
            if (code in setOf(80, 81, 82)) {
                if (totalPrecip != null && totalPrecip >= 7.5 && (prob == null || prob >= 75)) {
                    return WeatherVariant.POURING_RAIN
                }
                if (prob != null && prob in 1..54) {
                    return WeatherVariant.SCATTERED_RAIN
                }
                return WeatherVariant.SHOWERS
            }
            // Codes 61, 63, 65 : intensité réelle prioritaire sur le code WMO
            if (totalPrecip != null) {
                return when {
                    totalPrecip >= 7.5 -> WeatherVariant.POURING_RAIN
                    totalPrecip >= 2.0 -> WeatherVariant.MODERATE_RAIN
                    totalPrecip >= 0.4 -> WeatherVariant.LIGHT_RAIN
                    totalPrecip > 0.0 -> WeatherVariant.DRIZZLE
                    code == 65 -> WeatherVariant.POURING_RAIN
                    code == 63 -> WeatherVariant.MODERATE_RAIN
                    else -> WeatherVariant.LIGHT_RAIN
                }
            }
            return when (code) {
                65 -> WeatherVariant.POURING_RAIN
                63 -> WeatherVariant.MODERATE_RAIN
                else -> WeatherVariant.LIGHT_RAIN
            }
        }

        // 7. Verglas noir hors précipitations actives (chaussée humide gelée de nuit ou à l'aube)
        val recentWet = (input.previousHourPrecipitationMm ?: 0.0) >= 0.3
        if (temp <= 0.0 && (tod == TimeOfDay.NIGHT || tod == TimeOfDay.DAWN) && recentWet && (rh == null || rh >= 85)) {
            return WeatherVariant.BLACK_ICE
        }

        // 8. Gelée blanche au petit matin (T proche de 0, humidité élevée, point de rosée proche)
        if (tod == TimeOfDay.DAWN && temp in -5.0..1.5 && rh != null && rh >= 84 &&
            (spread == null || spread <= 2.2) && wind < 15.0
        ) {
            return WeatherVariant.HOAR_FROST
        }

        // 9. Tempête / vent fort sans précipitations
        if (gusts >= 92.0 || wind >= 75.0) return WeatherVariant.TEMPEST
        if (wind >= 62.0) return WeatherVariant.VIOLENT_WIND
        if (wind >= 50.0 || gusts >= 75.0) return WeatherVariant.GALE
        if (gusts - wind >= 24.0 && gusts >= 45.0) return WeatherVariant.GUSTY
        if (wind >= 38.0) return WeatherVariant.STRONG_WIND

        // 10. Extrêmes thermiques (chaud / canicule / froid / gel)
        if (temp >= 40.0) return WeatherVariant.TORRID
        if (temp >= 35.0) return WeatherVariant.HEAT_WAVE
        if (temp >= 31.0 && rh != null && rh >= 60) return WeatherVariant.SWELTERING_HEAT
        if (input.dryDaysCount != null && input.dryDaysCount >= 21 && (rh == null || rh < 45)) {
            return WeatherVariant.DROUGHT
        }
        if (temp >= 28.0 && rh != null && rh < 22) return WeatherVariant.ARID
        if (temp >= 29.0 && tod == TimeOfDay.DAY) return WeatherVariant.HEAT

        if (temp <= -12.0) return WeatherVariant.COLD_WAVE
        if (temp <= -6.0) return WeatherVariant.HARD_FROST
        if (temp <= -1.0 && apparent <= -4.0) return WeatherVariant.FREEZING_COLD
        if (temp <= 0.0 && (cloud == null || cloud <= 45)) return WeatherVariant.FROST

        // 11. Humidité lourde
        if (temp >= 22.0 && rh != null && rh >= 88 && (dew == null || dew >= 20.0)) {
            return WeatherVariant.SATURATED
        }
        if (temp >= 25.0 && rh != null && rh >= 75 && (dew == null || dew >= 19.0)) {
            return WeatherVariant.STIFLING
        }
        if (temp >= 21.0 && rh != null && rh >= 78 && code in 1..3) {
            return WeatherVariant.MUGGY
        }

        // 12. Vent modéré avec direction notable (si ciel calme)
        if (wind in 22.0..37.9 && code in 0..2) {
            return if (dir in 235.0..305.0) WeatherVariant.WEST_WIND else WeatherVariant.MODERATE_WIND
        }

        // 13. Nuances de ciel (WMO 0, 1, 2, 3) selon la couverture nuageuse réelle
        return when (code) {
            0 -> when {
                cloud != null && cloud >= 20 -> WeatherVariant.SUNNY_BREAKS
                tod == TimeOfDay.DAY && (cloud == null || cloud <= 10) -> WeatherVariant.SUNNY_BRIGHT
                else -> null
            }
            1 -> when {
                tod == TimeOfDay.DAY && cloud != null && cloud in 20..45 -> WeatherVariant.SUNNY_SLIGHT
                tod == TimeOfDay.DAY && cloud != null && cloud in 46..70 -> WeatherVariant.SUNNY_BREAKS
                cloud != null && cloud <= 30 -> WeatherVariant.PARTLY_CLOUDY
                else -> null
            }
            2 -> when {
                cloud != null && cloud >= 80 -> WeatherVariant.VEILED
                tod == TimeOfDay.DAY && (cloud == null || cloud in 35..75) -> WeatherVariant.SUNNY_BREAKS
                else -> WeatherVariant.PARTLY_CLOUDY
            }
            3 -> when {
                rh != null && rh >= 88 && temp < 18.0 -> WeatherVariant.GREY
                cloud != null && cloud in 68..88 -> WeatherVariant.VEILED
                else -> WeatherVariant.OVERCAST
            }
            else -> null
        }
    }

    private fun selectPhenomena(input: VariantInput, variant: WeatherVariant?): Set<ScenePhenomenon> {
        val result = mutableSetOf<ScenePhenomenon>()
        val cloud = input.cloudCoverPercent
        val rh = input.relativeHumidity
        val dew = input.dewPointC
        val spread = if (dew != null) input.temperatureC - dew else null
        val prevPrecip = input.previousHourPrecipitationMm ?: 0.0
        val currentPrecip = input.precipitationMm ?: 0.0

        // Arc-en-ciel après averse avec soleil bas
        val lowSun = input.sunProgress != null &&
            (input.sunProgress in 0.02f..0.28f || input.sunProgress in 0.72f..0.98f)
        if (input.timeOfDay != TimeOfDay.NIGHT && lowSun && prevPrecip >= 0.4 && currentPrecip <= 0.3 &&
            (cloud == null || cloud < 90)
        ) {
            result.add(ScenePhenomenon.RAINBOW)
        }

        // Halo solaire ou lunaire par voile de cirrus
        if (variant == WeatherVariant.VEILED) {
            result.add(ScenePhenomenon.SOLAR_HALO)
        }

        // Aurores boréales uniquement aux hautes latitudes par nuit claire ET indice Kp réel >= 5
        val highLat = input.latitude != null && abs(input.latitude) >= 58.0
        val veryClearNight = input.timeOfDay == TimeOfDay.NIGHT && input.weatherCode <= 1 && (cloud == null || cloud <= 15)
        if (highLat && veryClearNight && input.auroraKp != null && input.auroraKp >= 5.0f) {
            result.add(ScenePhenomenon.AURORA)
        }

        // Étoiles filantes occasionnelles par nuit très claire
        if (input.timeOfDay == TimeOfDay.NIGHT && input.weatherCode == 0 && (cloud == null || cloud <= 10)) {
            result.add(ScenePhenomenon.SHOOTING_STARS)
        }

        // Rosée matinale par temps calme et humide au petit matin
        if (input.timeOfDay == TimeOfDay.DAWN && input.temperatureC > 1.5 && input.windSpeedKmh < 12.0 &&
            ((rh != null && rh >= 88) || (spread != null && spread <= 2.0)) &&
            currentPrecip <= 0.05
        ) {
            result.add(ScenePhenomenon.MORNING_DEW)
        }

        // Fumée d'incendie lointain uniquement si une alerte incendie / qualité d'air est active
        if (input.hasWildfireOrSmokeAlert) {
            result.add(ScenePhenomenon.WILDFIRE_SMOKE)
        }

        return result
    }
}
