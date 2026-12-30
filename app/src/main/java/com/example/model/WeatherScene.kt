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
    val visibilityMeters: Double? = null
) {
    /** Clé utilisée pour déclencher un fondu enchaîné lorsque la scène ou sa variante change. */
    val transitionKey: String
        get() {
            val phenoKey = if (phenomena.isEmpty()) "" else "_" + phenomena.sortedBy { it.name }.joinToString(",") { it.name }
            return "${kind.name}_${timeOfDay.name}_${intensity}_${variant?.name ?: "BASE"}$phenoKey"
        }

    /** Libellé français affiché sous la température : variante fine si justifiée, sinon libellé WMO. */
    fun displayLabelFr(fallbackWeatherCode: Int): String {
        return variant?.labelFr ?: WmoWeather.fromCode(fallbackWeatherCode).labelFr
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
