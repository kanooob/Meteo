package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OpenMeteoForecastDto(
    @Json(name = "latitude") val latitude: Double,
    @Json(name = "longitude") val longitude: Double,
    @Json(name = "timezone") val timezone: String = "auto",
    @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int? = null,
    @Json(name = "current") val current: CurrentDto,
    @Json(name = "hourly") val hourly: HourlyDto,
    @Json(name = "daily") val daily: DailyDto
)

@JsonClass(generateAdapter = true)
data class CurrentDto(
    @Json(name = "time") val time: String,
    @Json(name = "temperature_2m") val temperature2m: Double,
    @Json(name = "apparent_temperature") val apparentTemperature: Double,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int,
    @Json(name = "weather_code") val weatherCode: Int,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double,
    @Json(name = "wind_direction_10m") val windDirection10m: Double,
    @Json(name = "wind_gusts_10m") val windGusts10m: Double,
    @Json(name = "pressure_msl") val pressureMsl: Double,
    @Json(name = "is_day") val isDay: Int,
    @Json(name = "cloud_cover") val cloudCover: Int? = null,
    @Json(name = "cloud_cover_low") val cloudCoverLow: Int? = null,
    @Json(name = "cloud_cover_mid") val cloudCoverMid: Int? = null,
    @Json(name = "cloud_cover_high") val cloudCoverHigh: Int? = null,
    @Json(name = "precipitation") val precipitation: Double? = null,
    @Json(name = "rain") val rain: Double? = null,
    @Json(name = "showers") val showers: Double? = null,
    @Json(name = "snowfall") val snowfall: Double? = null,
    @Json(name = "dew_point_2m") val dewPoint2m: Double? = null,
    @Json(name = "visibility") val visibility: Double? = null,
    @Json(name = "cape") val cape: Double? = null,
    @Json(name = "shortwave_radiation") val shortwaveRadiation: Double? = null,
    @Json(name = "direct_radiation") val directRadiation: Double? = null,
    @Json(name = "diffuse_radiation") val diffuseRadiation: Double? = null
)

@JsonClass(generateAdapter = true)
data class HourlyDto(
    @Json(name = "time") val time: List<String> = emptyList(),
    @Json(name = "temperature_2m") val temperature2m: List<Double> = emptyList(),
    @Json(name = "weather_code") val weatherCode: List<Int> = emptyList(),
    @Json(name = "precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
    @Json(name = "precipitation") val precipitation: List<Double?> = emptyList(),
    @Json(name = "is_day") val isDay: List<Int?> = emptyList(),
    @Json(name = "cloud_cover") val cloudCover: List<Int?> = emptyList(),
    @Json(name = "cloud_cover_low") val cloudCoverLow: List<Int?> = emptyList(),
    @Json(name = "cloud_cover_mid") val cloudCoverMid: List<Int?> = emptyList(),
    @Json(name = "cloud_cover_high") val cloudCoverHigh: List<Int?> = emptyList(),
    @Json(name = "dew_point_2m") val dewPoint2m: List<Double?> = emptyList(),
    @Json(name = "visibility") val visibility: List<Double?> = emptyList(),
    @Json(name = "cape") val cape: List<Double?> = emptyList(),
    @Json(name = "rain") val rain: List<Double?> = emptyList(),
    @Json(name = "snowfall") val snowfall: List<Double?> = emptyList(),
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: List<Int?> = emptyList(),
    @Json(name = "wind_speed_10m") val windSpeed10m: List<Double?> = emptyList(),
    @Json(name = "wind_gusts_10m") val windGusts10m: List<Double?> = emptyList(),
    @Json(name = "wind_direction_10m") val windDirection10m: List<Double?> = emptyList(),
    @Json(name = "wind_speed_850hPa") val windSpeed850hPa: List<Double?> = emptyList(),
    @Json(name = "wind_direction_850hPa") val windDirection850hPa: List<Double?> = emptyList(),
    @Json(name = "wind_speed_700hPa") val windSpeed700hPa: List<Double?> = emptyList(),
    @Json(name = "wind_direction_700hPa") val windDirection700hPa: List<Double?> = emptyList(),
    @Json(name = "wind_speed_300hPa") val windSpeed300hPa: List<Double?> = emptyList(),
    @Json(name = "wind_direction_300hPa") val windDirection300hPa: List<Double?> = emptyList(),
    @Json(name = "pressure_msl") val pressureMsl: List<Double?> = emptyList(),
    @Json(name = "uv_index") val uvIndex: List<Double?> = emptyList(),
    @Json(name = "shortwave_radiation") val shortwaveRadiation: List<Double?> = emptyList(),
    @Json(name = "direct_radiation") val directRadiation: List<Double?> = emptyList(),
    @Json(name = "diffuse_radiation") val diffuseRadiation: List<Double?> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DailyDto(
    @Json(name = "time") val time: List<String> = emptyList(),
    @Json(name = "weather_code") val weatherCode: List<Int> = emptyList(),
    @Json(name = "temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
    @Json(name = "temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
    @Json(name = "sunrise") val sunrise: List<String?> = emptyList(),
    @Json(name = "sunset") val sunset: List<String?> = emptyList(),
    @Json(name = "uv_index_max") val uvIndexMax: List<Double?> = emptyList(),
    @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int?> = emptyList(),
    @Json(name = "wind_speed_10m_max") val windSpeed10mMax: List<Double?> = emptyList(),
    @Json(name = "precipitation_sum") val precipitationSum: List<Double?> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GeocodingResponseDto(
    @Json(name = "results") val results: List<GeocodingResultDto>? = null
)

@JsonClass(generateAdapter = true)
data class GeocodingResultDto(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "name") val name: String,
    @Json(name = "admin1") val admin1: String? = null,
    @Json(name = "admin2") val admin2: String? = null,
    @Json(name = "admin3") val admin3: String? = null,
    @Json(name = "country") val country: String? = null,
    @Json(name = "latitude") val latitude: Double,
    @Json(name = "longitude") val longitude: Double
)

@JsonClass(generateAdapter = true)
data class OpenMeteoAirQualityDto(
    @Json(name = "latitude") val latitude: Double? = null,
    @Json(name = "longitude") val longitude: Double? = null,
    @Json(name = "current") val current: AirQualityCurrentDto? = null
)

@JsonClass(generateAdapter = true)
data class AirQualityCurrentDto(
    @Json(name = "dust") val dust: Double? = null,
    @Json(name = "pm10") val pm10: Double? = null,
    @Json(name = "pm2_5") val pm25: Double? = null
)
