package com.example.model

import com.squareup.moshi.JsonClass

/**
 * Snapshot météo complet d'une ville, sérialisable pour le cache local hors ligne.
 */
@JsonClass(generateAdapter = true)
data class WeatherSnapshot(
    val cityId: String,
    val timezone: String,
    val utcOffsetSeconds: Int? = null,
    val fetchedAtEpochMillis: Long,
    val current: CurrentWeather,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>
) {
    fun sunStatus(nowEpochMillis: Long = System.currentTimeMillis()): SunStatus {
        return SunCalculator.computeStatus(
            snapshot = this,
            nowEpochMillis = nowEpochMillis
        )
    }

    fun currentTimeOfDay(nowEpochMillis: Long = System.currentTimeMillis()): TimeOfDay {
        return sunStatus(nowEpochMillis).timeOfDay
    }

    fun currentScene(nowEpochMillis: Long = System.currentTimeMillis()): WeatherScene {
        return WeatherSceneSelector.selectScene(
            weatherCode = current.weatherCode,
            timeOfDay = currentTimeOfDay(nowEpochMillis),
            windSpeedKmh = current.windSpeedKmh,
            windDirectionDeg = current.windDirectionDeg
        )
    }

    fun sunProgress(nowEpochMillis: Long = System.currentTimeMillis()): Float {
        return sunStatus(nowEpochMillis).progress
    }
}

@JsonClass(generateAdapter = true)
data class CurrentWeather(
    val timeIso: String,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val relativeHumidity: Int,
    val weatherCode: Int,
    val windSpeedKmh: Double,
    val windDirectionDeg: Double,
    val windGustsKmh: Double,
    val pressureHpa: Double,
    val isDay: Boolean
)

@JsonClass(generateAdapter = true)
data class HourlyForecast(
    val timeIso: String,
    val temperatureC: Double,
    val weatherCode: Int,
    val precipitationProbability: Int,
    val precipitationMm: Double,
    val isDay: Boolean
)

@JsonClass(generateAdapter = true)
data class DailyForecast(
    val dateIso: String,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val sunriseIso: String?,
    val sunsetIso: String?,
    val uvIndexMax: Double,
    val precipitationProbabilityMax: Int,
    val windSpeedMaxKmh: Double
)
