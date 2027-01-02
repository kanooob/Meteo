package com.example.model

import java.time.Duration
import java.time.LocalDateTime

/**
 * Moment de la journée calculé depuis le lever et le coucher du soleil locaux de la ville.
 */
enum class TimeOfDay {
    NIGHT,
    DAWN,
    DAY,
    DUSK
}

/**
 * Types de scènes animées rendues en Compose Canvas.
 */
enum class SceneKind {
    CLEAR_DAY,
    CLEAR_NIGHT,
    CLEAR_DAWN_DUSK,
    CLOUDY,
    FOG,
    RAIN,
    HEAVY_SHOWERS,
    SNOW,
    THUNDERSTORM,
    HAIL
}

/**
 * Chorégraphie continue entre la nuit forcée/naturelle et le jour :
 * coucher de lune derrière la crête avec halo pendant que le soleil monte de l'autre côté,
 * ou l'inverse (coucher de soleil et lever de lune) au démarrage de la nuit forcée.
 */
data class CelestialTransition(
    /** 0f = entièrement nuit, 1f = entièrement lumière réelle/jour. */
    val progress: Float,
    /** Vrai pour une sortie de nuit vers l'aube/jour, faux pour une entrée vers la nuit. */
    val isRisingToDay: Boolean,
    /** Vrai si déclenché par le mode Sommeil / Ne pas déranger. */
    val isForcedQuietMode: Boolean = false
) {
    /** Visibilité des étoiles : fondu progressif pendant les premiers 65% vers le jour. */
    val starVisibility: Float
        get() = (1f - (progress.coerceIn(0f, 1f) / 0.65f)).coerceIn(0f, 1f)

    /** Altitude relative de la lune (1f = haute, 0f = couchée derrière la crête). */
    val moonElevation: Float
        get() = (1f - progress.coerceIn(0f, 1f) * 1.16f).coerceIn(0f, 1f)

    /** Altitude relative du soleil (0f = sous l'horizon, 1f = altitude du jour). */
    val sunElevation: Float
        get() = ((progress.coerceIn(0f, 1f) - 0.10f) / 0.90f).coerceIn(0f, 1f)

    /** Intensité maximale des teintes d'aube ou de crépuscule au milieu de la transition. */
    val twilightGlow: Float
        get() {
            val x = progress.coerceIn(0f, 1f)
            return (4f * x * (1f - x)).coerceIn(0f, 1f)
        }
}

/**
 * Description immuable d'une scène dynamique complète.
 */
data class WeatherScene(
    val kind: SceneKind,
    val timeOfDay: TimeOfDay,
    val intensity: Int, // 0..3
    val windSpeedKmh: Double,
    val windDirectionDeg: Double,
    val cloudCoverage: Float, // 0f..1f
    val variant: WeatherVariant? = null,
    val windGustsKmh: Double = windSpeedKmh,
    val dryIntensity: Float = 0f,
    val phenomena: Set<ScenePhenomenon> = emptySet(),
    val relativeHumidity: Int? = null,
    val visibilityMeters: Double? = null,
    val moonInfo: MoonInfo? = null,
    val sunProgress: Float? = null,
    /** Précipitations horaires réelles Open-Meteo (mm/h) ou null si indisponible. */
    val precipitationRateMmH: Double? = null,
    /** Chute de neige horaire réelle Open-Meteo (cm/h) ou null si indisponible. */
    val snowfallRateCmH: Double? = null,
    /** Vrai si la quantité de précipitation est forcée par le mode démo. */
    val isPrecipitationDemo: Boolean = false,
    /** Transition chorégraphiée lune ↔ soleil active pendant un fondu de nuit forcée/réveil. */
    val celestialTransition: CelestialTransition? = null,
    /** Relief paysager adapté à la ville (collines, montagnes enneigées, littoral marin). */
    val reliefType: ReliefType = ReliefType.HILLS,
    /** Style visuel appliqué lorsque la nuit est forcée (null = éclairage naturel normal). */
    val forcedNightStyle: ForcedNightStyle? = null,
    /** Rayonnement solaire global instantané Open-Meteo (W/m²) ou null si indisponible. */
    val shortwaveRadiationWm2: Double? = null,
    /** Rayonnement solaire direct Open-Meteo (W/m²) ou null si indisponible. */
    val directRadiationWm2: Double? = null,
    /** Rayonnement solaire diffus Open-Meteo (W/m²) ou null si indisponible. */
    val diffuseRadiationWm2: Double? = null,
    /** Position astronomique locale du soleil (hauteur, azimut, présence au-dessus de l'horizon). */
    val sunPosition: SolarPosition? = null,
    /** Couches de nuages Open-Meteo (bas, moyens, hauts) et vents par niveau si disponibles. */
    val cloudLayers: CloudLayers? = null,
    /** Teintes saisonnières des collines et du feuillage selon la date et la latitude. */
    val seasonVisuals: SeasonVisuals? = null,
    /** État physique du sol : fonte de la neige, séchage des flaques, brouillard matinal. */
    val groundPhysics: GroundPhysics? = null,
    /** Pluie de météores annuelle active à cette date ou null hors période connue. */
    val meteorShower: MeteorShowerInfo? = null,
    /** Vrai si la ville est côtière ou lacustre (plan d'eau et reflets soleil/lune). */
    val hasWaterBody: Boolean = false,
    /** Vrai si la ville est située au bord d'un lac majeur (vs côte marine). */
    val isLakeside: Boolean = false,
    /** Vrai si des oiseaux doivent traverser la scène (matin/crépuscule par beau temps). */
    val showBirds: Boolean = false
) {
    /** Clé utilisée pour déclencher un fondu enchaîné lorsque la scène ou sa variante change. */
    val transitionKey: String
        get() {
            val phenoKey = if (phenomena.isEmpty()) "" else "_" + phenomena.sortedBy { it.name }.joinToString(",") { it.name }
            val moonKey = if (moonInfo?.isDemo == true) "_MD${moonInfo.phase.name}" else ""
            val nightStyleKey = if (forcedNightStyle != null) "_NS${forcedNightStyle.name}" else ""
            return "${kind.name}_${timeOfDay.name}_${intensity}_${variant?.name ?: "BASE"}$phenoKey$moonKey$nightStyleKey"
        }

    /** Libellé français affiché sous la température : variante fine si justifiée, sinon libellé WMO. */
    fun displayLabelFr(fallbackWeatherCode: Int): String {
        return variant?.labelFr ?: WmoWeather.fromCode(fallbackWeatherCode).labelFr
    }
}

/** Type de relief de fond adapté simplement à la localisation de la ville. */
enum class ReliefType {
    HILLS,
    MOUNTAIN,
    COASTAL
}

/**
 * Heuristique légère de sélection du relief (aucun appel réseau) :
 * - Littoraux connus via [CoastalZoneHelper] -> horizon marin ([ReliefType.COASTAL]).
 * - Grands massifs montagneux (Alpes, Pyrénées, Massif central, Jura, Vosges, Rocheuses, Andes, Himalaya)
 *   -> sommets alpins escarpés ([ReliefType.MOUNTAIN]).
 * - Sinon -> collines douces ([ReliefType.HILLS]).
 */
object ReliefResolver {
    private data class Box(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)

    private val MOUNTAIN_BOXES = listOf(
        Box(44.2, 47.9, 5.7, 16.5),      // Alpes (FR/CH/IT/AT/SI)
        Box(42.2, 43.35, -1.3, 3.2),     // Pyrénées (incl. Pau au pied des Pyrénées -> vue montagne)
        Box(44.1, 46.2, 2.0, 4.7),       // Massif central
        Box(46.2, 48.7, 5.8, 7.6),       // Jura & Vosges
        Box(37.0, 48.0, -116.0, -104.0), // Rocheuses
        Box(-45.0, 5.0, -76.0, -66.0),   // Andes
        Box(27.0, 36.5, 72.0, 98.0),     // Himalaya
        Box(35.0, 37.8, 136.5, 140.0)    // Alpes japonaises / Mont Fuji
    )

    fun resolve(latitude: Double?, longitude: Double?): ReliefType {
        if (latitude == null || longitude == null) return ReliefType.HILLS
        if (CoastalZoneHelper.isLikelyCoastal(latitude, longitude)) return ReliefType.COASTAL
        if (MOUNTAIN_BOXES.any { latitude in it.minLat..it.maxLat && longitude in it.minLon..it.maxLon }) {
            return ReliefType.MOUNTAIN
        }
        return ReliefType.HILLS
    }
}

/**
 * Couche visuelle de catastrophe/vigilance combinée à la scène météo courante.
 * Permet des fondus indépendants lorsque l'alerte apparaît, change de niveau ou disparaît.
 */
data class DisasterOverlay(
    val phenomenon: AlertPhenomenon,
    val severity: AlertSeverity
) {
    /** Intensité visuelle proportionnelle à la gravité (0.45 -> 1.0), toujours lisible et mesurée. */
    val intensityFactor: Float
        get() = when (severity) {
            AlertSeverity.YELLOW -> 0.45f
            AlertSeverity.ORANGE -> 0.70f
            AlertSeverity.RED -> 0.90f
            AlertSeverity.VIOLET -> 1.0f
        }

    val transitionKey: String
        get() = "${phenomenon.name}_${severity.name}"

    companion object {
        private val SUPPORTED_PHENOMENA: Set<AlertPhenomenon> = setOf(
            AlertPhenomenon.FLOOD,
            AlertPhenomenon.FLASH_FLOOD,
            AlertPhenomenon.COASTAL_FLOOD,
            AlertPhenomenon.TSUNAMI,
            AlertPhenomenon.TORNADO,
            AlertPhenomenon.EARTHQUAKE,
            AlertPhenomenon.WILDFIRE,
            AlertPhenomenon.TROPICAL_CYCLONE,
            AlertPhenomenon.VOLCANO,
            AlertPhenomenon.SNOW,
            AlertPhenomenon.ICE,
            AlertPhenomenon.EXTREME_COLD,
            AlertPhenomenon.HEAT_WAVE,
            AlertPhenomenon.DROUGHT,
            AlertPhenomenon.AVALANCHE,
            AlertPhenomenon.HIGH_WIND,
            AlertPhenomenon.STORM,
            AlertPhenomenon.SEVERE_THUNDERSTORM,
            AlertPhenomenon.HAIL,
            AlertPhenomenon.DENSE_FOG,
            AlertPhenomenon.AIR_QUALITY
        )

        /**
         * Sélectionne l'effet catastrophe à afficher à partir des alertes actives triées par gravité.
         * Retourne null si l'option est désactivée ou si aucune alerte active n'a de rendu visuel.
         */
        fun fromAlerts(
            activeAlerts: List<WeatherAlert>,
            enabled: Boolean
        ): DisasterOverlay? {
            if (!enabled || activeAlerts.isEmpty()) return null
            val selected = activeAlerts.firstOrNull { it.phenomenon in SUPPORTED_PHENOMENA }
                ?: return null
            return DisasterOverlay(
                phenomenon = selected.phenomenon,
                severity = selected.severity
            )
        }
    }
}

/**
 * Cible de vent effectif (vitesse moyenne et rafales en km/h) utilisée par le moteur
 * d'animation partagé pour synchroniser toute la scène.
 */
data class WindTarget(
    val speedKmh: Double,
    val gustsKmh: Double = speedKmh
)

/**
 * Calcule le vent effectif de la scène (testable en JUnit) à partir du vent mesuré,
 * des rafales, de la variante météo active et des vigilances vent/tempête actives.
 * Ne ralentit jamais un vent mesuré plus fort et ne modifie pas les valeurs affichées.
 */
object SceneWindResolver {

    fun floorForAlert(phenomenon: AlertPhenomenon, severity: AlertSeverity): WindTarget? = when (phenomenon) {
        AlertPhenomenon.HIGH_WIND -> when (severity) {
            AlertSeverity.YELLOW -> WindTarget(52.0, 78.0)
            AlertSeverity.ORANGE -> WindTarget(76.0, 112.0)
            AlertSeverity.RED -> WindTarget(102.0, 148.0)
            AlertSeverity.VIOLET -> WindTarget(130.0, 185.0)
        }
        AlertPhenomenon.STORM -> when (severity) {
            AlertSeverity.YELLOW -> WindTarget(58.0, 86.0)
            AlertSeverity.ORANGE -> WindTarget(84.0, 122.0)
            AlertSeverity.RED -> WindTarget(110.0, 158.0)
            AlertSeverity.VIOLET -> WindTarget(140.0, 195.0)
        }
        AlertPhenomenon.TROPICAL_CYCLONE -> when (severity) {
            AlertSeverity.YELLOW -> WindTarget(72.0, 102.0)
            AlertSeverity.ORANGE -> WindTarget(105.0, 145.0)
            AlertSeverity.RED -> WindTarget(135.0, 185.0)
            AlertSeverity.VIOLET -> WindTarget(165.0, 220.0)
        }
        AlertPhenomenon.TORNADO -> when (severity) {
            AlertSeverity.YELLOW -> WindTarget(62.0, 92.0)
            AlertSeverity.ORANGE -> WindTarget(88.0, 130.0)
            AlertSeverity.RED -> WindTarget(120.0, 170.0)
            AlertSeverity.VIOLET -> WindTarget(150.0, 210.0)
        }
        AlertPhenomenon.SEVERE_THUNDERSTORM -> when (severity) {
            AlertSeverity.YELLOW -> WindTarget(42.0, 68.0)
            AlertSeverity.ORANGE -> WindTarget(62.0, 98.0)
            AlertSeverity.RED -> WindTarget(86.0, 130.0)
            AlertSeverity.VIOLET -> WindTarget(108.0, 160.0)
        }
        else -> null
    }

    fun floorForVariant(variant: WeatherVariant?): WindTarget? = when (variant) {
        WeatherVariant.MODERATE_WIND -> WindTarget(26.0, 38.0)
        WeatherVariant.LAND_WIND -> WindTarget(32.0, 48.0)
        WeatherVariant.WEST_WIND -> WindTarget(34.0, 52.0)
        WeatherVariant.GUSTY -> WindTarget(36.0, 74.0)
        WeatherVariant.STRONG_WIND -> WindTarget(50.0, 76.0)
        WeatherVariant.GALE -> WindTarget(64.0, 96.0)
        WeatherVariant.VIOLENT_WIND -> WindTarget(78.0, 114.0)
        WeatherVariant.TEMPEST -> WindTarget(92.0, 134.0)
        WeatherVariant.WINTER_STORM -> WindTarget(62.0, 90.0)
        WeatherVariant.BLIZZARD -> WindTarget(78.0, 114.0)
        WeatherVariant.SANDSTORM -> WindTarget(64.0, 96.0)
        WeatherVariant.HABOOB -> WindTarget(76.0, 116.0)
        WeatherVariant.TROPICAL_DEPRESSION -> WindTarget(52.0, 74.0)
        WeatherVariant.TROPICAL_STORM -> WindTarget(82.0, 112.0)
        WeatherVariant.CYCLONE -> WindTarget(125.0, 165.0)
        WeatherVariant.TYPHOON -> WindTarget(145.0, 190.0)
        WeatherVariant.HURRICANE_1 -> WindTarget(130.0, 165.0)
        WeatherVariant.HURRICANE_2 -> WindTarget(160.0, 200.0)
        WeatherVariant.HURRICANE_3 -> WindTarget(190.0, 235.0)
        WeatherVariant.HURRICANE_4 -> WindTarget(225.0, 275.0)
        WeatherVariant.HURRICANE_5 -> WindTarget(265.0, 320.0)
        WeatherVariant.WEAK_TORNADO -> WindTarget(76.0, 110.0)
        WeatherVariant.VIOLENT_TORNADO -> WindTarget(128.0, 175.0)
        WeatherVariant.MULTIPLE_TORNADOES -> WindTarget(115.0, 160.0)
        else -> null
    }

    /** Retourne le plancher de vent le plus élevé parmi les alertes actives (réelles ou démo). */
    fun floorFromAlerts(alerts: List<WeatherAlert>): WindTarget? {
        var maxSpeed = -1.0
        var maxGust = -1.0
        for (alert in alerts) {
            val floor = floorForAlert(alert.phenomenon, alert.severity) ?: continue
            val sustained = alert.sustainedWindKmh ?: 0.0
            val candidateSpeed = maxOf(floor.speedKmh, sustained)
            val candidateGust = maxOf(floor.gustsKmh, sustained * 1.25)
            if (candidateSpeed > maxSpeed) maxSpeed = candidateSpeed
            if (candidateGust > maxGust) maxGust = candidateGust
        }
        return if (maxSpeed >= 0.0) WindTarget(maxSpeed, maxOf(maxSpeed, maxGust)) else null
    }

    /** Fusionne vent mesuré, plancher de variante et plancher d'alerte vent/tempête. */
    fun resolveTarget(
        measuredSpeedKmh: Double,
        measuredGustsKmh: Double,
        variant: WeatherVariant? = null,
        alertFloor: WindTarget? = null
    ): WindTarget {
        val baseSpeed = measuredSpeedKmh.coerceAtLeast(0.0)
        val baseGusts = maxOf(measuredGustsKmh, baseSpeed)
        val variantFloor = floorForVariant(variant)
        val speed = maxOf(baseSpeed, variantFloor?.speedKmh ?: 0.0, alertFloor?.speedKmh ?: 0.0)
        val gusts = maxOf(baseGusts, variantFloor?.gustsKmh ?: 0.0, alertFloor?.gustsKmh ?: 0.0, speed)
        return WindTarget(speedKmh = speed, gustsKmh = gusts)
    }
}

/**
 * Calcul pur (testable en JUnit) du moment de la journée et du choix de la scène animée.
 */
object WeatherSceneSelector {

    private const val TWILIGHT_MINUTES_BEFORE = 45L
    private const val TWILIGHT_MINUTES_AFTER = 45L

    /**
     * Détermine [TimeOfDay] à partir de l'heure locale courante et des heures locales
     * de lever/coucher du soleil renvoyées par Open-Meteo (format ISO `yyyy-MM-dd'T'HH:mm`).
     */
    fun computeTimeOfDay(
        currentIso: String,
        sunriseIso: String?,
        sunsetIso: String?,
        fallbackIsDay: Boolean
    ): TimeOfDay {
        val current = parseIsoLocal(currentIso) ?: return if (fallbackIsDay) TimeOfDay.DAY else TimeOfDay.NIGHT
        val sunrise = sunriseIso?.let(::parseIsoLocal)
        val sunset = sunsetIso?.let(::parseIsoLocal)
        if (sunrise == null || sunset == null || !sunset.isAfter(sunrise)) {
            return if (fallbackIsDay) TimeOfDay.DAY else TimeOfDay.NIGHT
        }

        val dawnStart = sunrise.minusMinutes(TWILIGHT_MINUTES_BEFORE)
        val dawnEnd = sunrise.plusMinutes(TWILIGHT_MINUTES_AFTER)
        val duskStart = sunset.minusMinutes(TWILIGHT_MINUTES_BEFORE)
        val duskEnd = sunset.plusMinutes(TWILIGHT_MINUTES_AFTER)

        return when {
            !current.isBefore(dawnStart) && !current.isAfter(dawnEnd) -> TimeOfDay.DAWN
            !current.isBefore(duskStart) && !current.isAfter(duskEnd) -> TimeOfDay.DUSK
            current.isAfter(dawnEnd) && current.isBefore(duskStart) -> TimeOfDay.DAY
            else -> TimeOfDay.NIGHT
        }
    }

    /**
     * Calcule la progression du soleil entre lever (0f) et coucher (1f).
     */
    fun computeSunProgress(
        currentIso: String,
        sunriseIso: String?,
        sunsetIso: String?
    ): Float {
        val current = parseIsoLocal(currentIso) ?: return 0.5f
        val sunrise = sunriseIso?.let(::parseIsoLocal) ?: return 0.5f
        val sunset = sunsetIso?.let(::parseIsoLocal) ?: return 0.5f
        if (!sunset.isAfter(sunrise)) return 0.5f
        val totalSeconds = Duration.between(sunrise, sunset).seconds.coerceAtLeast(1L).toFloat()
        val elapsedSeconds = Duration.between(sunrise, current).seconds.toFloat()
        return (elapsedSeconds / totalSeconds).coerceIn(0f, 1f)
    }

    fun selectScene(
        weatherCode: Int,
        timeOfDay: TimeOfDay,
        windSpeedKmh: Double = 10.0,
        windDirectionDeg: Double = 0.0
    ): WeatherScene {
        val info = WmoWeather.fromCode(weatherCode)
        val kind = when (info.category) {
            WeatherCategory.CLEAR -> when (timeOfDay) {
                TimeOfDay.NIGHT -> SceneKind.CLEAR_NIGHT
                TimeOfDay.DAWN, TimeOfDay.DUSK -> SceneKind.CLEAR_DAWN_DUSK
                TimeOfDay.DAY -> SceneKind.CLEAR_DAY
            }
            WeatherCategory.PARTLY_CLOUDY -> when (timeOfDay) {
                TimeOfDay.DAWN, TimeOfDay.DUSK -> SceneKind.CLEAR_DAWN_DUSK
                TimeOfDay.NIGHT -> SceneKind.CLEAR_NIGHT
                TimeOfDay.DAY -> SceneKind.CLOUDY
            }
            WeatherCategory.CLOUDY -> SceneKind.CLOUDY
            WeatherCategory.FOG -> SceneKind.FOG
            WeatherCategory.DRIZZLE,
            WeatherCategory.FREEZING_DRIZZLE,
            WeatherCategory.RAIN,
            WeatherCategory.FREEZING_RAIN -> SceneKind.RAIN
            WeatherCategory.SHOWERS -> if (info.intensity >= 3) SceneKind.HEAVY_SHOWERS else SceneKind.RAIN
            WeatherCategory.SNOW,
            WeatherCategory.SNOW_GRAINS,
            WeatherCategory.SNOW_SHOWERS -> SceneKind.SNOW
            WeatherCategory.THUNDERSTORM -> SceneKind.THUNDERSTORM
            WeatherCategory.THUNDERSTORM_HAIL -> SceneKind.HAIL
        }

        val cloudCoverage = when (info.category) {
            WeatherCategory.CLEAR -> 0f
            WeatherCategory.PARTLY_CLOUDY -> if (info.intensity <= 1) 0.35f else 0.62f
            WeatherCategory.CLOUDY -> 0.92f
            WeatherCategory.FOG -> 0.85f
            WeatherCategory.DRIZZLE, WeatherCategory.FREEZING_DRIZZLE -> 0.78f
            WeatherCategory.RAIN, WeatherCategory.FREEZING_RAIN -> 0.88f
            WeatherCategory.SHOWERS -> 0.95f
            WeatherCategory.SNOW, WeatherCategory.SNOW_GRAINS, WeatherCategory.SNOW_SHOWERS -> 0.82f
            WeatherCategory.THUNDERSTORM, WeatherCategory.THUNDERSTORM_HAIL -> 1.0f
        }

        return WeatherScene(
            kind = kind,
            timeOfDay = timeOfDay,
            intensity = info.intensity.coerceIn(0, 3),
            windSpeedKmh = windSpeedKmh.coerceAtLeast(0.0),
            windDirectionDeg = windDirectionDeg,
            cloudCoverage = cloudCoverage
        )
    }

    fun parseIsoLocal(iso: String): LocalDateTime? = SunCalculator.parseLocalDateTime(iso)
}

/**
 * Résultat du calcul de luminosité ambiante réelle d'une scène météo.
 */
data class SceneBrightness(
    /** 0f = nuit noire, ~0.35f = crépuscule doux, ~0.62f..0.78f = pluie/couvert diffus de jour, 1f = plein soleil de midi. */
    val ambient: Float,
    /** Proportion de lumière diffuse (0f = soleil direct, 1f = lumière grise diffuse à travers les nuages). */
    val diffuseRatio: Float,
    /** Vrai si la valeur provient des champs de rayonnement Open-Meteo (faux si repli sur heure + couverture nuageuse). */
    val fromRadiationData: Boolean
)

/**
 * Pilote la luminosité réaliste de la scène (ciel, nuages et paysage) à partir du rayonnement solaire
 * Open-Meteo (`shortwave_radiation`, `direct_radiation`, `diffuse_radiation`) et de `cloud_cover`,
 * avec un repli propre lorsque ces champs manquent (cache ancien ou variantes démo).
 *
 * Garantit qu'une journée pluvieuse reste en lumière diffuse grise claire (jamais de quasi-nuit),
 * et que seules la nuit réelle ou un orage très chargé assombrissent franchement la scène.
 */
object SceneBrightnessResolver {

    fun resolve(scene: WeatherScene): SceneBrightness {
        val isForcedNight = scene.forcedNightStyle != null
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT || isForcedNight
        val isTwilight = scene.timeOfDay == TimeOfDay.DAWN || scene.timeOfDay == TimeOfDay.DUSK
        val cloud = scene.cloudCoverage.coerceIn(0f, 1f)

        if (isNight) {
            val moonLift = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f) * 0.08f
            val baseNight = if (scene.forcedNightStyle == ForcedNightStyle.DEEP_DARK) 0.02f else 0.06f + moonLift
            return SceneBrightness(
                ambient = baseNight.coerceIn(0.02f, 0.16f),
                diffuseRatio = 0.85f,
                fromRadiationData = false
            )
        }

        val sw = scene.shortwaveRadiationWm2?.takeIf { it.isFinite() && it >= 0.0 }
        val direct = scene.directRadiationWm2?.takeIf { it.isFinite() && it >= 0.0 }
        val diffuse = scene.diffuseRadiationWm2?.takeIf { it.isFinite() && it >= 0.0 }

        val diffuseRatio = if (direct != null && diffuse != null && (direct + diffuse) > 1.0) {
            (diffuse / (direct + diffuse)).toFloat().coerceIn(0f, 1f)
        } else {
            when (scene.kind) {
                SceneKind.FOG, SceneKind.RAIN, SceneKind.HEAVY_SHOWERS,
                SceneKind.SNOW, SceneKind.THUNDERSTORM, SceneKind.HAIL -> (0.72f + cloud * 0.28f).coerceIn(0f, 1f)
                SceneKind.CLOUDY -> (0.40f + cloud * 0.50f).coerceIn(0f, 1f)
                else -> (cloud * 0.70f).coerceIn(0f, 1f)
            }
        }

        // Courbe perceptive de l'élévation solaire pendant la journée (0f à l'horizon -> 1f au midi solaire)
        val sunArc = scene.sunProgress?.let { p ->
            kotlin.math.sin(p.coerceIn(0f, 1f) * Math.PI).toFloat().coerceIn(0f, 1f)
        } ?: when {
            isTwilight -> 0.22f
            else -> 0.78f
        }

        val hasUsableRadiation = sw != null
        val rawAmbient = if (sw != null) {
            // Courbe logarithmique/puissance proche de l'adaptation visuelle humaine :
            // 0 W/m² -> 0.18 | 100 W/m² -> 0.55 | 250 W/m² -> 0.71 | 500 W/m² -> 0.85 | 800+ W/m² -> 1.0
            val perceptual = (sw / 780.0).coerceIn(0.0, 1.0)
            val curved = Math.pow(perceptual, 0.38).toFloat()
            val blended = if (isTwilight) {
                0.24f + curved * 0.38f
            } else {
                0.22f + curved * 0.78f
            }
            blended.coerceIn(0.18f, 1.0f)
        } else {
            // Repli propre basé sur l'heure solaire et la couverture nuageuse réelle
            when {
                isTwilight -> (0.34f - cloud * 0.08f).coerceIn(0.24f, 0.42f)
                else -> {
                    val elevationLift = 0.72f + sunArc * 0.28f
                    val cloudAttenuation = 1f - cloud * 0.26f
                    (elevationLift * cloudAttenuation).coerceIn(0.56f, 1.0f)
                }
            }
        }

        val isSevereStorm = scene.variant == WeatherVariant.HEAVY_THUNDERSTORM ||
            scene.variant == WeatherVariant.SEVERE_THUNDERSTORM ||
            scene.variant == WeatherVariant.VIOLENT_TORNADO ||
            scene.variant == WeatherVariant.MULTIPLE_TORNADOES

        val clamped = when {
            isSevereStorm -> rawAmbient.coerceIn(0.24f, 0.42f)
            scene.kind == SceneKind.THUNDERSTORM || scene.kind == SceneKind.HAIL ->
                rawAmbient.coerceIn(0.32f, 0.50f)
            isTwilight -> when (scene.kind) {
                SceneKind.RAIN, SceneKind.CLOUDY, SceneKind.FOG, SceneKind.SNOW ->
                    rawAmbient.coerceIn(0.28f, 0.48f)
                SceneKind.HEAVY_SHOWERS -> rawAmbient.coerceIn(0.24f, 0.42f)
                else -> rawAmbient.coerceIn(0.28f, 0.52f)
            }
            // Journée : planchers réalistes (jamais de quasi-nuit sous la pluie, le brouillard, la neige ou le couvert)
            scene.kind == SceneKind.HEAVY_SHOWERS -> {
                val floor = 0.48f + sunArc * 0.10f
                rawAmbient.coerceIn(floor, 0.68f)
            }
            scene.kind == SceneKind.RAIN -> {
                val floor = 0.58f + sunArc * 0.10f
                rawAmbient.coerceIn(floor, 0.78f)
            }
            scene.kind == SceneKind.FOG -> {
                val floor = 0.70f + sunArc * 0.08f
                rawAmbient.coerceIn(floor, 0.88f)
            }
            scene.kind == SceneKind.SNOW -> {
                val floor = 0.74f + sunArc * 0.08f
                rawAmbient.coerceIn(floor, 0.94f)
            }
            scene.kind == SceneKind.CLOUDY -> {
                val floor = 0.64f + sunArc * 0.10f
                rawAmbient.coerceIn(floor, 0.90f)
            }
            else -> {
                val floor = 0.74f + sunArc * 0.14f
                rawAmbient.coerceIn(floor, 1.0f)
            }
        }

        return SceneBrightness(
            ambient = clamped,
            diffuseRatio = diffuseRatio,
            fromRadiationData = hasUsableRadiation
        )
    }

    /** Vrai si la scène rendue est suffisamment claire pour nécessiter un voile de lisibilité renforcé. */
    fun isVisuallyBright(scene: WeatherScene): Boolean {
        val isBrightFullMoon = scene.timeOfDay == TimeOfDay.NIGHT &&
            (scene.moonInfo?.illuminationFraction ?: 0f) >= 0.82f &&
            scene.cloudCoverage < 0.55f
        if (isBrightFullMoon) return true
        val brightness = resolve(scene)
        return brightness.ambient >= 0.56f
    }
}

