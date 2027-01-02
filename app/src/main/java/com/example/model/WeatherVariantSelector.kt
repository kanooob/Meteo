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
    val longitude: Double? = null,
    /** Indice Kp géomagnétique réel (optionnel, null si non disponible -> aucune aurore inventée). */
    val auroraKp: Float? = null,
    val hasWildfireOrSmokeAlert: Boolean = false,
    /** Mesures réelles Open-Meteo Air Quality (µg/m³), null si indisponibles. */
    val dustUgM3: Double? = null,
    val pm10UgM3: Double? = null,
    val pm25UgM3: Double? = null,
    /** Indique explicitement si la ville est côtière (sinon déduit via [CoastalZoneHelper]). */
    val isCoastalCity: Boolean? = null,
    /** Hauteur solaire réelle en degrés (calculée localement via [SunCalculator.computeSolarPosition]). */
    val sunAltitudeDeg: Double? = null,
    /** Couches de nuages réelles Open-Meteo (bas, moyens, hauts) si disponibles. */
    val cloudLayers: CloudLayers? = null,
    /** Alertes officielles actives (hors démo) permettant de déclencher tornades & cyclones tropicaux. */
    val activeAlerts: List<WeatherAlert> = emptyList()
)

data class VariantSelection(
    val variant: WeatherVariant?,
    val dryIntensity: Float = 0f,
    val phenomena: Set<ScenePhenomenon> = emptySet()
)

/**
 * Heuristique pure de détection côtière (sans appel réseau ni invention) basée sur les
 * grands littoraux connus. Permet d'identifier [WeatherVariant.COASTAL_FOG] tout en
 * laissant l'intérieur des terres (ex. Pau) sur un brouillard classique.
 */
object CoastalZoneHelper {
    private data class CoastalBox(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)

    private val COASTAL_BANDS = listOf(
        // France : Manche / Bretagne / Atlantique (étroite pour exclure Pau 43.29, -0.36)
        CoastalBox(48.0, 51.1, -5.2, 2.6),   // Bretagne Nord, Normandie, Hauts-de-France
        CoastalBox(46.0, 48.0, -4.6, -1.0),  // Bretagne Sud, Vendée, Charente-Maritime
        CoastalBox(43.25, 46.0, -1.9, -1.05), // Côte landaise & basque (Biarritz oui, Pau -0.36 non)
        // France : Méditerranée & Corse
        CoastalBox(42.4, 43.9, 2.9, 7.6),
        CoastalBox(41.3, 43.1, 8.5, 9.6),
        // Europe côtière majeure (mer du Nord, Lisbonne, Barcelone, Italie, etc.)
        CoastalBox(50.0, 55.8, -6.5, 9.5),   // Îles britanniques / Benelux / mer du Nord
        CoastalBox(36.0, 43.5, -9.8, -7.2),  // Portugal / Galice
        CoastalBox(36.0, 42.3, -1.2, 4.5),   // Côte méditerranéenne espagnole / Baléares
        // Amérique du Nord côtière majeure
        CoastalBox(32.5, 48.5, -125.0, -121.0), // Pacifique US (San Francisco, Seattle, LA)
        CoastalBox(24.5, 31.0, -83.0, -79.5),   // Floride / Miami
        CoastalBox(39.0, 43.0, -74.5, -70.0),   // Côte Est US (NYC, Boston)
        // Japon côtier
        CoastalBox(31.0, 44.0, 129.0, 145.5)
    )

    fun isLikelyCoastal(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        return COASTAL_BANDS.any { box ->
            latitude in box.minLat..box.maxLat && longitude in box.minLon..box.maxLon
        }
    }
}

/**
 * Sélecteur pur (testable en JUnit) qui affine un code WMO en [WeatherVariant] uniquement
 * lorsque les données météorologiques ou alertes officielles le justifient.
 * Sinon, retourne `variant = null` pour retomber sur la scène et le libellé WMO de base.
 *
 * **Ordre de priorité strict** (documenté aussi dans le README) :
 * 1. **Alertes / catastrophes officielles actives (hors démo)** :
 *    Tornades (`MULTIPLE_TORNADOES`, `WATERSPOUT`, `FUNNEL_CLOUD`, `VIOLENT_TORNADO`, `WEAK_TORNADO`),
 *    puis Cyclones tropicaux (`TROPICAL_DEPRESSION`, `TROPICAL_STORM`, `CYCLONE`, `TYPHOON`,
 *    `HURRICANE_1..5` selon l'échelle de Saffir-Simpson et le bassin).
 * 2. **Phénomènes météorologiques en cours** :
 *    Orages & grêle → Tempêtes de sable/poussière (`HABOOB`, `SANDSTORM`, `DUST_CLOUD`) →
 *    Bruine/pluie verglaçantes → Neige & blizzard → Bruine → Pluie & averses →
 *    Brouillard (`COASTAL_FOG` inclus) → Brume de sable (`SAND_HAZE`) →
 *    Verglas noir résiduel / Gelée blanche.
 * 3. **Vent fort / tempête sans précipitations** :
 *    `TEMPEST`, `VIOLENT_WIND`, `GALE`, `GUSTY`, `STRONG_WIND`.
 * 4. **Extrêmes thermiques, sécheresse & humidité lourde** :
 *    `TORRID`, `HEAT_WAVE`, `SWELTERING_HEAT`, `DROUGHT`, `ARID`, `HEAT`,
 *    `COLD_WAVE`, `HARD_FROST`, `FREEZING_COLD`, `FROST`, `SATURATED`, `STIFLING`, `MUGGY`.
 * 5. **Vent modéré, de terre, d'ouest ou faible (ciel calme 0..2)** :
 *    `WEST_WIND`, `LAND_WIND`, `MODERATE_WIND`, `LIGHT_WIND`.
 * 6. **Nuances de ciel (0..3) & confort thermique (repli)** :
 *    `OVERCAST`, `GREY`, `VEILED`, `SUNNY_SLIGHT`, `SUNNY_BREAKS`, `PARTLY_CLOUDY`,
 *    `SUNNY_BRIGHT`, `WARM`, `MILD`, `COOL`, `CHILLY`.
 *
 * **Seuils Open-Meteo Air Quality (µg/m³)** pour les poussières/sables (sans clé API) :
 * - `HABOOB` : `dust >= 1500` (ou `pm10 >= 1500`) ET (`vent >= 50 km/h` ou `rafales >= 72 km/h`)
 * - `SANDSTORM` : `dust >= 500` (ou `pm10 >= 600`) ET (`vent >= 35 km/h` ou `rafales >= 52 km/h`)
 * - `DUST_CLOUD` : `dust >= 250` (ou `pm10 >= 300`) ET `vent >= 22 km/h`
 * - `SAND_HAZE` : `dust >= 100` (ou `pm10 >= 150`)
 */
object WeatherVariantSelector {

    const val DUST_HAZE_THRESHOLD = 100.0
    const val PM10_HAZE_THRESHOLD = 150.0
    const val DUST_CLOUD_THRESHOLD = 250.0
    const val PM10_CLOUD_THRESHOLD = 300.0
    const val DUST_SANDSTORM_THRESHOLD = 500.0
    const val PM10_SANDSTORM_THRESHOLD = 600.0
    const val DUST_HABOOB_THRESHOLD = 1500.0
    const val PM10_HABOOB_THRESHOLD = 1500.0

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
        val dust = input.dustUgM3
        val pm10 = input.pm10UgM3

        // --- PRIORITÉ 1 : Alertes / catastrophes officielles actives (hors démo) ---
        val officialAlerts = input.activeAlerts.filter { !it.isDemo }
        if (officialAlerts.isNotEmpty()) {
            officialAlerts
                .filter { it.phenomenon == AlertPhenomenon.TORNADO }
                .maxByOrNull { it.severity.rank }
                ?.let { return selectTornadoVariant(it) }

            officialAlerts
                .filter { it.phenomenon == AlertPhenomenon.TROPICAL_CYCLONE }
                .maxByOrNull { it.severity.rank }
                ?.let {
                    return selectTropicalVariant(
                        alert = it,
                        fallbackWindKmh = maxOf(wind, gusts * 0.85),
                        latitude = input.latitude,
                        longitude = input.longitude
                    )
                }
        }

        // --- PRIORITÉ 2A : Orages & grêle (codes 95, 96, 99) ---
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

        // --- PRIORITÉ 2B : Tempêtes de sable / poussière sévères (Open-Meteo Air Quality) ---
        if (((dust != null && dust >= DUST_HABOOB_THRESHOLD) || (pm10 != null && pm10 >= PM10_HABOOB_THRESHOLD)) &&
            (wind >= 50.0 || gusts >= 72.0)
        ) {
            return WeatherVariant.HABOOB
        }
        if (((dust != null && dust >= DUST_SANDSTORM_THRESHOLD) || (pm10 != null && pm10 >= PM10_SANDSTORM_THRESHOLD)) &&
            (wind >= 35.0 || gusts >= 52.0)
        ) {
            return WeatherVariant.SANDSTORM
        }
        if (((dust != null && dust >= DUST_CLOUD_THRESHOLD) || (pm10 != null && pm10 >= PM10_CLOUD_THRESHOLD)) &&
            wind >= 22.0
        ) {
            return WeatherVariant.DUST_CLOUD
        }

        // --- PRIORITÉ 2C : Bruine & pluie verglaçantes (codes 56, 57, 66, 67) ---
        when (code) {
            56, 57 -> return if (temp <= -1.5) WeatherVariant.BLACK_ICE else WeatherVariant.FREEZING_SLEET
            66, 67 -> return WeatherVariant.FREEZING_RAIN
        }

        // --- PRIORITÉ 2D : Neige (codes 71, 73, 75, 77, 85, 86) ---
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

        // --- PRIORITÉ 2E : Bruine (codes 51, 53, 55) ---
        if (code in setOf(51, 53, 55)) {
            return WeatherVariant.DRIZZLE
        }

        // --- PRIORITÉ 2F : Pluie & averses (codes 61, 63, 65, 80, 81, 82) ---
        if (code in setOf(61, 63, 65, 80, 81, 82)) {
            if (temp <= -0.2) return WeatherVariant.FREEZING_RAIN
            if (temp <= 1.5 && input.snowfallCm != null && input.snowfallCm > 0.0) {
                return WeatherVariant.SLEET
            }
            if (gusts >= 92.0 || wind >= 72.0) {
                return WeatherVariant.TEMPEST
            }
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

        // --- PRIORITÉ 2G : Brouillard & brume (codes 45, 48) ---
        val isCoastal = input.isCoastalCity ?: CoastalZoneHelper.isLikelyCoastal(input.latitude, input.longitude)
        when (code) {
            48 -> return WeatherVariant.FREEZING_FOG
            45 -> {
                if (temp <= 0.0 && (rh == null || rh >= 88)) {
                    return WeatherVariant.FREEZING_FOG
                }
                if (vis != null && vis < 250.0) {
                    return WeatherVariant.DENSE_FOG
                }
                if (isCoastal && wind >= 10.0) {
                    return WeatherVariant.COASTAL_FOG
                }
                if (tod == TimeOfDay.DAWN) {
                    return WeatherVariant.MORNING_FOG
                }
                if (isCoastal && (rh == null || rh >= 82)) {
                    return WeatherVariant.COASTAL_FOG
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

        // --- PRIORITÉ 2H : Brume de sable (poussière modérée sans pluie ni brouillard) ---
        if ((dust != null && dust >= DUST_HAZE_THRESHOLD) || (pm10 != null && pm10 >= PM10_HAZE_THRESHOLD)) {
            return WeatherVariant.SAND_HAZE
        }

        // --- PRIORITÉ 2I : Verglas noir hors précipitations actives ---
        val recentWet = (input.previousHourPrecipitationMm ?: 0.0) >= 0.3
        if (temp <= 0.0 && (tod == TimeOfDay.NIGHT || tod == TimeOfDay.DAWN) && recentWet && (rh == null || rh >= 85)) {
            return WeatherVariant.BLACK_ICE
        }

        // --- PRIORITÉ 2J : Gelée blanche au petit matin ---
        if (tod == TimeOfDay.DAWN && temp in -5.0..1.5 && rh != null && rh >= 84 &&
            (spread == null || spread <= 2.2) && wind < 15.0
        ) {
            return WeatherVariant.HOAR_FROST
        }

        // --- PRIORITÉ 3 : Tempête / vent fort sans précipitations ---
        if (gusts >= 92.0 || wind >= 75.0) return WeatherVariant.TEMPEST
        if (wind >= 62.0) return WeatherVariant.VIOLENT_WIND
        if (wind >= 50.0 || gusts >= 75.0) return WeatherVariant.GALE
        if (gusts - wind >= 24.0 && gusts >= 45.0) return WeatherVariant.GUSTY
        if (wind >= 38.0) return WeatherVariant.STRONG_WIND

        // --- PRIORITÉ 4 : Extrêmes thermiques, sécheresse & humidité lourde ---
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

        if (temp >= 22.0 && rh != null && rh >= 88 && (dew == null || dew >= 20.0)) {
            return WeatherVariant.SATURATED
        }
        if (temp >= 25.0 && rh != null && rh >= 75 && (dew == null || dew >= 19.0)) {
            return WeatherVariant.STIFLING
        }
        if (temp >= 21.0 && rh != null && rh >= 78 && code in 1..3) {
            return WeatherVariant.MUGGY
        }

        // --- PRIORITÉ 5 : Vent modéré, de terre, d'ouest ou faible (si ciel calme) ---
        if (wind in 22.0..37.9 && code in 0..2) {
            return when {
                dir in 235.0..305.0 -> WeatherVariant.WEST_WIND
                dir in 45.0..145.0 && (tod == TimeOfDay.NIGHT || tod == TimeOfDay.DAWN || (rh != null && rh < 65)) ->
                    WeatherVariant.LAND_WIND
                else -> WeatherVariant.MODERATE_WIND
            }
        }
        if (wind in 12.0..21.9 && code in 0..2 && (cloud == null || cloud <= 45)) {
            return WeatherVariant.LIGHT_WIND
        }

        // --- PRIORITÉ 6 : Nuances de ciel (WMO 0..3) & confort thermique (repli) ---
        val skyVariant = when (code) {
            0 -> when {
                cloud != null && cloud >= 20 -> WeatherVariant.SUNNY_BREAKS
                tod == TimeOfDay.DAY && (cloud == null || cloud <= 10) -> when {
                    temp >= 25.0 || apparent >= 25.0 -> WeatherVariant.WARM
                    temp in 0.1..6.9 || apparent <= 5.0 -> WeatherVariant.CHILLY
                    temp in 7.0..13.9 || apparent <= 12.0 -> WeatherVariant.COOL
                    else -> WeatherVariant.SUNNY_BRIGHT
                }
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
        if (skyVariant != null) return skyVariant

        // Repli ultime de confort thermique pour les nuits/aubes/crépuscules calmes
        return when {
            temp >= 25.0 || apparent >= 25.0 -> WeatherVariant.WARM
            temp in 14.0..24.9 -> WeatherVariant.MILD
            temp in 7.0..13.9 || (temp <= 15.0 && apparent <= 12.0) -> WeatherVariant.COOL
            temp in 0.1..6.9 || (temp <= 9.0 && apparent <= 5.0) -> WeatherVariant.CHILLY
            else -> null
        }
    }

    /**
     * Classe une alerte officielle de tornade (NWS / MeteoAlarm) selon son texte et son niveau.
     */
    fun selectTornadoVariant(alert: WeatherAlert): WeatherVariant {
        val text = AlertUtils.normalizeText(
            listOfNotNull(alert.title, alert.summary, alert.officialDescription, alert.rawLevelLabel)
                .joinToString(" ")
        )
        return when {
            text.contains("multiple tornado") ||
                text.contains("tornades multiples") ||
                text.contains("several tornado") ||
                text.contains("tornado outbreak") ||
                text.contains("plusieurs tornades") -> WeatherVariant.MULTIPLE_TORNADOES
            text.contains("waterspout") ||
                text.contains("trombe marine") ||
                text.contains("trombe d eau") ||
                text.contains("trombe") -> WeatherVariant.WATERSPOUT
            text.contains("funnel cloud") ||
                text.contains("tuba") ||
                text.contains("cold air funnel") -> WeatherVariant.FUNNEL_CLOUD
            alert.severity.rank >= AlertSeverity.RED.rank ||
                text.contains("ef3") || text.contains("ef4") || text.contains("ef5") ||
                text.contains("f3") || text.contains("f4") || text.contains("f5") ||
                text.contains("tornado emergency") ||
                text.contains("violent") ||
                text.contains("violente") ||
                text.contains("large and destructive") ||
                text.contains("catastrophic") -> WeatherVariant.VIOLENT_TORNADO
            else -> WeatherVariant.WEAK_TORNADO
        }
    }

    /**
     * Classe une alerte officielle de cyclone tropical (GDACS / NWS) selon l'échelle de
     * Saffir-Simpson et le bassin océanique (mots-clés officiels puis coordonnées).
     */
    fun selectTropicalVariant(
        alert: WeatherAlert,
        fallbackWindKmh: Double,
        latitude: Double?,
        longitude: Double?
    ): WeatherVariant {
        val text = AlertUtils.normalizeText(
            listOfNotNull(alert.title, alert.summary, alert.officialDescription, alert.rawLevelLabel)
                .joinToString(" ")
        )
        val effectiveWind = alert.sustainedWindKmh ?: fallbackWindKmh.takeIf { it >= 35.0 }

        // Détection explicite de dépression / tempête tropicale quand la vitesse est absente
        val explicitDepression = text.contains("tropical depression") || text.contains("depression tropicale")
        val explicitTropicalStorm = text.contains("tropical storm") || text.contains("tempete tropicale")

        val basin = resolveTropicalBasin(text, alert.eventLat ?: latitude, alert.eventLon ?: longitude)

        // Si une vitesse soutenue réelle est connue (alerte ou Open-Meteo), appliquer Saffir-Simpson
        if (effectiveWind != null) {
            return when {
                effectiveWind < 63.0 -> WeatherVariant.TROPICAL_DEPRESSION
                effectiveWind < 119.0 -> WeatherVariant.TROPICAL_STORM
                basin == TropicalBasin.TYPHOON -> WeatherVariant.TYPHOON
                basin == TropicalBasin.CYCLONE -> WeatherVariant.CYCLONE
                effectiveWind < 154.0 -> WeatherVariant.HURRICANE_1
                effectiveWind < 178.0 -> WeatherVariant.HURRICANE_2
                effectiveWind < 209.0 -> WeatherVariant.HURRICANE_3
                effectiveWind < 252.0 -> WeatherVariant.HURRICANE_4
                else -> WeatherVariant.HURRICANE_5
            }
        }

        // Sans vitesse mesurée, déduire prudemment du libellé officiel et de la sévérité
        return when {
            explicitDepression -> WeatherVariant.TROPICAL_DEPRESSION
            explicitTropicalStorm -> WeatherVariant.TROPICAL_STORM
            basin == TropicalBasin.TYPHOON -> WeatherVariant.TYPHOON
            basin == TropicalBasin.CYCLONE -> WeatherVariant.CYCLONE
            alert.severity == AlertSeverity.VIOLET -> WeatherVariant.HURRICANE_5
            alert.severity == AlertSeverity.RED -> WeatherVariant.HURRICANE_3
            alert.severity == AlertSeverity.ORANGE -> WeatherVariant.HURRICANE_1
            else -> WeatherVariant.TROPICAL_STORM
        }
    }

    private enum class TropicalBasin { HURRICANE, TYPHOON, CYCLONE }

    private fun resolveTropicalBasin(normalizedText: String, lat: Double?, lon: Double?): TropicalBasin {
        // Retire le libellé générique composite de la catégorie d'alerte ("Cyclone / Ouragan / Typhon")
        val cleaned = normalizedText.replace("cyclone ouragan typhon", " ")
        if (cleaned.contains("typhoon") || cleaned.contains("typhon")) {
            return TropicalBasin.TYPHOON
        }
        if (cleaned.contains("hurricane") || cleaned.contains("ouragan")) {
            return TropicalBasin.HURRICANE
        }
        if (cleaned.contains("cyclone") && !cleaned.contains("tropical cyclone")) {
            return TropicalBasin.CYCLONE
        }
        if (lat != null && lon != null) {
            // Pacifique Nord-Ouest (Asie de l'Est, Philippines, Japon)
            if (lat >= 0.0 && lon in 100.0..180.0) return TropicalBasin.TYPHOON
            // Océan Indien, Pacifique Sud, Atlantique Sud
            if (lat < 0.0 || lon in 30.0..100.0) return TropicalBasin.CYCLONE
        }
        return TropicalBasin.HURRICANE
    }

    private fun selectPhenomena(input: VariantInput, variant: WeatherVariant?): Set<ScenePhenomenon> {
        val result = mutableSetOf<ScenePhenomenon>()
        val cloud = input.cloudCoverPercent
        val rh = input.relativeHumidity
        val dew = input.dewPointC
        val spread = if (dew != null) input.temperatureC - dew else null
        val prevPrecip = input.previousHourPrecipitationMm ?: 0.0
        val currentPrecip = input.precipitationMm ?: 0.0

        // Arc-en-ciel uniquement quand le soleil est bas au-dessus de l'horizon et que la pluie est active/toute récente face au soleil
        val lowSun = if (input.sunAltitudeDeg != null) {
            input.sunAltitudeDeg in 1.0..42.0
        } else {
            input.sunProgress != null &&
                (input.sunProgress in 0.02f..0.28f || input.sunProgress in 0.72f..0.98f)
        }
        val effectiveCloudOpacity = input.cloudLayers?.effectiveOpacity
            ?: (cloud?.div(100f) ?: 0.5f)
        val rainOpposite = (currentPrecip >= 0.2 || prevPrecip >= 0.3)
        val notSolidlyOvercast = input.cloudLayers?.isUniformOvercast != true && effectiveCloudOpacity < 0.88f
        if (input.timeOfDay != TimeOfDay.NIGHT && lowSun && rainOpposite && notSolidlyOvercast &&
            variant !in setOf(
                WeatherVariant.DENSE_FOG,
                WeatherVariant.FREEZING_FOG,
                WeatherVariant.SANDSTORM,
                WeatherVariant.HABOOB
            )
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

        // Étoiles filantes par nuit claire (plus fréquentes lors d'une pluie de météores connue)
        if (input.timeOfDay == TimeOfDay.NIGHT && input.weatherCode <= 1 && effectiveCloudOpacity <= 0.32f) {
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
