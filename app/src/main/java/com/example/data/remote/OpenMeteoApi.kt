package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = CURRENT_FIELDS,
        @Query("hourly") hourly: String = HOURLY_FIELDS,
        @Query("daily") daily: String = DAILY_FIELDS,
        @Query("forecast_days") forecastDays: Int = 10,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoForecastDto

    companion object {
        const val CURRENT_FIELDS =
            "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code," +
                "wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,is_day," +
                "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high," +
                "precipitation,rain,showers,snowfall,dew_point_2m,visibility,cape," +
                "shortwave_radiation,direct_radiation,diffuse_radiation"

        const val HOURLY_FIELDS =
            "temperature_2m,weather_code,precipitation_probability,precipitation,is_day," +
                "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high," +
                "dew_point_2m,visibility,cape,rain,snowfall," +
                "relative_humidity_2m,wind_speed_10m,wind_gusts_10m,wind_direction_10m," +
                "wind_speed_850hPa,wind_direction_850hPa," +
                "wind_speed_700hPa,wind_direction_700hPa," +
                "wind_speed_300hPa,wind_direction_300hPa," +
                "pressure_msl,uv_index," +
                "shortwave_radiation,direct_radiation,diffuse_radiation"

        const val DAILY_FIELDS =
            "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
                "uv_index_max,precipitation_probability_max,wind_speed_10m_max,precipitation_sum"
    }
}

interface OpenMeteoGeocodingApi {
    @GET("v1/search")
    suspend fun searchCities(
        @Query("name") query: String,
        @Query("count") count: Int = 10,
        @Query("language") language: String = "fr",
        @Query("format") format: String = "json"
    ): GeocodingResponseDto
}

/**
 * API publique Open-Meteo Air Quality (sans clé API) pour détecter poussières sahariennes,
 * brumes de sable, nuages de poussière, tempêtes de sable et haboobs sur de vraies mesures.
 */
interface OpenMeteoAirQualityApi {
    @GET("v1/air-quality")
    suspend fun getAirQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = CURRENT_FIELDS,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoAirQualityDto

    companion object {
        const val CURRENT_FIELDS = "dust,pm10,pm2_5"
    }
}
