package com.example.model

import kotlin.math.roundToInt

/**
 * Catégories météo simplifiées dérivées des codes WMO pour piloter les icônes et les fonds animés.
 */
enum class WeatherCategory {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    FREEZING_DRIZZLE,
    RAIN,
    FREEZING_RAIN,
    SHOWERS,
    SNOW,
    SNOW_GRAINS,
    SNOW_SHOWERS,
    THUNDERSTORM,
    THUNDERSTORM_HAIL
}

/**
 * Description complète en français d'un code météo WMO.
 */
data class WmoWeatherInfo(
    val code: Int,
    val labelFr: String,
    val category: WeatherCategory,
    val intensity: Int // 0 = calme, 1 = léger, 2 = modéré, 3 = fort
)

/**
 * Table officielle et traduction française des codes météo WMO utilisés par Open-Meteo.
 */
object WmoWeather {

    fun fromCode(code: Int): WmoWeatherInfo = when (code) {
        0 -> WmoWeatherInfo(0, "Ciel dégagé", WeatherCategory.CLEAR, 0)
        1 -> WmoWeatherInfo(1, "Peu nuageux", WeatherCategory.PARTLY_CLOUDY, 1)
        2 -> WmoWeatherInfo(2, "Partiellement nuageux", WeatherCategory.PARTLY_CLOUDY, 2)
        3 -> WmoWeatherInfo(3, "Couvert", WeatherCategory.CLOUDY, 3)
        45 -> WmoWeatherInfo(45, "Brouillard", WeatherCategory.FOG, 2)
        48 -> WmoWeatherInfo(48, "Brouillard givrant", WeatherCategory.FOG, 3)
        51 -> WmoWeatherInfo(51, "Bruine légère", WeatherCategory.DRIZZLE, 1)
        53 -> WmoWeatherInfo(53, "Bruine modérée", WeatherCategory.DRIZZLE, 2)
        55 -> WmoWeatherInfo(55, "Bruine dense", WeatherCategory.DRIZZLE, 3)
        56 -> WmoWeatherInfo(56, "Bruine verglaçante légère", WeatherCategory.FREEZING_DRIZZLE, 1)
        57 -> WmoWeatherInfo(57, "Bruine verglaçante dense", WeatherCategory.FREEZING_DRIZZLE, 3)
        61 -> WmoWeatherInfo(61, "Pluie légère", WeatherCategory.RAIN, 1)
        63 -> WmoWeatherInfo(63, "Pluie modérée", WeatherCategory.RAIN, 2)
        65 -> WmoWeatherInfo(65, "Pluie forte", WeatherCategory.RAIN, 3)
        66 -> WmoWeatherInfo(66, "Pluie verglaçante légère", WeatherCategory.FREEZING_RAIN, 1)
        67 -> WmoWeatherInfo(67, "Pluie verglaçante forte", WeatherCategory.FREEZING_RAIN, 3)
        71 -> WmoWeatherInfo(71, "Neige légère", WeatherCategory.SNOW, 1)
        73 -> WmoWeatherInfo(73, "Neige modérée", WeatherCategory.SNOW, 2)
        75 -> WmoWeatherInfo(75, "Neige forte", WeatherCategory.SNOW, 3)
        77 -> WmoWeatherInfo(77, "Grains de neige", WeatherCategory.SNOW_GRAINS, 2)
        80 -> WmoWeatherInfo(80, "Averses légères", WeatherCategory.SHOWERS, 1)
        81 -> WmoWeatherInfo(81, "Averses modérées", WeatherCategory.SHOWERS, 2)
        82 -> WmoWeatherInfo(82, "Averses fortes", WeatherCategory.SHOWERS, 3)
        85 -> WmoWeatherInfo(85, "Averses de neige légères", WeatherCategory.SNOW_SHOWERS, 1)
        86 -> WmoWeatherInfo(86, "Averses de neige fortes", WeatherCategory.SNOW_SHOWERS, 3)
        95 -> WmoWeatherInfo(95, "Orage", WeatherCategory.THUNDERSTORM, 2)
        96 -> WmoWeatherInfo(96, "Orage avec grêle légère", WeatherCategory.THUNDERSTORM_HAIL, 2)
        99 -> WmoWeatherInfo(99, "Orage avec grêle forte", WeatherCategory.THUNDERSTORM_HAIL, 3)
        else -> WmoWeatherInfo(code, "Conditions variables", WeatherCategory.CLOUDY, 1)
    }

    /** Convertit un cap de vent en degrés (0-360) en direction cardinale française (d'où vient le vent). */
    fun windDirectionLabel(degrees: Double): String {
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val index = ((normalized + 22.5) / 45.0).toInt() % 8
        return listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")[index]
    }

    /** Direction cardinale vers laquelle souffle le vent (opposée à la provenance météorologique). */
    fun windToDirectionLabel(degrees: Double): String = windDirectionLabel(degrees + 180.0)

    /** Libellé d'indice UV selon l'échelle OMS. */
    fun uvLevelLabel(uvIndex: Double): String {
        val rounded = uvIndex.roundToInt()
        return when {
            rounded <= 2 -> "Faible"
            rounded <= 5 -> "Modéré"
            rounded <= 7 -> "Élevé"
            rounded <= 10 -> "Très élevé"
            else -> "Extrême"
        }
    }

    /** Libellé simple de confort lié à l'humidité relative. */
    fun humidityComfortLabel(humidity: Int): String = when {
        humidity < 30 -> "Air sec"
        humidity <= 60 -> "Confortable"
        humidity <= 80 -> "Humide"
        else -> "Très humide"
    }

    /** Libellé synthétique de pression atmosphérique (hPa). */
    fun pressureLabel(pressureHpa: Double): String = when {
        pressureHpa < 1005.0 -> "Dépression"
        pressureHpa <= 1020.0 -> "Normale"
        else -> "Anticyclone"
    }
}
