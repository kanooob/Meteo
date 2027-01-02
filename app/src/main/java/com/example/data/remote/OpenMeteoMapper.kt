package com.example.data.remote

import com.example.model.AirQualityStatus
import com.example.model.City
import com.example.model.CurrentWeather
import com.example.model.DailyForecast
import com.example.model.HourlyForecast
import com.example.model.WeatherSceneSelector
import com.example.model.WeatherSnapshot

/**
 * Transforme les réponses brutes Open-Meteo en modèles métier propres.
 */
object OpenMeteoMapper {

    fun toSnapshot(
        cityId: String,
        dto: OpenMeteoForecastDto,
        fetchedAtEpochMillis: Long,
        airQuality: OpenMeteoAirQualityDto? = null
    ): WeatherSnapshot {
        val aqCurrent = airQuality?.current
        val currentDateTime = WeatherSceneSelector.parseIsoLocal(dto.current.time)
        val hourlyAll = dto.hourly.time.indices.mapNotNull { i ->
            val time = dto.hourly.time.getOrNull(i) ?: return@mapNotNull null
            val temp = dto.hourly.temperature2m.getOrNull(i) ?: return@mapNotNull null
            val code = dto.hourly.weatherCode.getOrNull(i) ?: dto.current.weatherCode
            val prob = dto.hourly.precipitationProbability.getOrNull(i) ?: 0
            val precip = dto.hourly.precipitation.getOrNull(i) ?: 0.0
            val isDayFlag = dto.hourly.isDay.getOrNull(i) ?: dto.current.isDay
            HourlyForecast(
                timeIso = time,
                temperatureC = temp,
                weatherCode = code,
                precipitationProbability = prob.coerceIn(0, 100),
                precipitationMm = precip.coerceAtLeast(0.0),
                isDay = isDayFlag == 1,
                cloudCoverPercent = dto.hourly.cloudCover.getOrNull(i)?.coerceIn(0, 100),
                cloudCoverLowPercent = dto.hourly.cloudCoverLow.getOrNull(i)?.coerceIn(0, 100),
                cloudCoverMidPercent = dto.hourly.cloudCoverMid.getOrNull(i)?.coerceIn(0, 100),
                cloudCoverHighPercent = dto.hourly.cloudCoverHigh.getOrNull(i)?.coerceIn(0, 100),
                dewPointC = dto.hourly.dewPoint2m.getOrNull(i),
                visibilityMeters = dto.hourly.visibility.getOrNull(i)?.coerceAtLeast(0.0),
                capeJkg = dto.hourly.cape.getOrNull(i)?.coerceAtLeast(0.0),
                rainMm = dto.hourly.rain.getOrNull(i)?.coerceAtLeast(0.0),
                snowfallCm = dto.hourly.snowfall.getOrNull(i)?.coerceAtLeast(0.0),
                relativeHumidity = dto.hourly.relativeHumidity2m.getOrNull(i)?.coerceIn(0, 100),
                windSpeedKmh = dto.hourly.windSpeed10m.getOrNull(i)?.coerceAtLeast(0.0),
                windGustsKmh = dto.hourly.windGusts10m.getOrNull(i)?.coerceAtLeast(0.0),
                windDirectionDeg = dto.hourly.windDirection10m.getOrNull(i),
                windSpeedLowKmh = dto.hourly.windSpeed850hPa.getOrNull(i)?.coerceAtLeast(0.0),
                windDirectionLowDeg = dto.hourly.windDirection850hPa.getOrNull(i),
                windSpeedMidKmh = dto.hourly.windSpeed700hPa.getOrNull(i)?.coerceAtLeast(0.0),
                windDirectionMidDeg = dto.hourly.windDirection700hPa.getOrNull(i),
                windSpeedHighKmh = dto.hourly.windSpeed300hPa.getOrNull(i)?.coerceAtLeast(0.0),
                windDirectionHighDeg = dto.hourly.windDirection300hPa.getOrNull(i),
                pressureHpa = dto.hourly.pressureMsl.getOrNull(i),
                uvIndex = dto.hourly.uvIndex.getOrNull(i)?.coerceAtLeast(0.0),
                shortwaveRadiationWm2 = dto.hourly.shortwaveRadiation.getOrNull(i)?.coerceAtLeast(0.0),
                directRadiationWm2 = dto.hourly.directRadiation.getOrNull(i)?.coerceAtLeast(0.0),
                diffuseRadiationWm2 = dto.hourly.diffuseRadiation.getOrNull(i)?.coerceAtLeast(0.0)
            )
        }

        // Conserve les 48 prochaines heures à partir de l'heure courante de la ville.
        val startIdx = if (currentDateTime != null) {
            val truncatedCurrent = currentDateTime.withMinute(0).withSecond(0).withNano(0)
            hourlyAll.indexOfFirst { entry ->
                val dt = WeatherSceneSelector.parseIsoLocal(entry.timeIso)
                dt != null && !dt.isBefore(truncatedCurrent)
            }.coerceAtLeast(0)
        } else {
            0
        }
        val currentHourly = hourlyAll.getOrNull(startIdx)
        val prevHourly = if (startIdx > 0) hourlyAll.getOrNull(startIdx - 1) else null
        val pastSlice = if (startIdx > 0) hourlyAll.subList(maxOf(0, startIdx - 12), startIdx) else emptyList()
        val recentSnowfallCm = pastSlice.mapNotNull { it.snowfallCm }.takeIf { it.isNotEmpty() }?.sum()
        val hoursSinceRain: Int? = if (pastSlice.isNotEmpty()) {
            val revIdx = pastSlice.asReversed().indexOfFirst { it.precipitationMm >= 0.2 || (it.rainMm ?: 0.0) >= 0.2 }
            if (revIdx >= 0) revIdx + 1 else null
        } else {
            null
        }
        val hourly48 = hourlyAll.drop(startIdx).take(48)

        val current = CurrentWeather(
            timeIso = dto.current.time,
            temperatureC = dto.current.temperature2m,
            apparentTemperatureC = dto.current.apparentTemperature,
            relativeHumidity = dto.current.relativeHumidity2m.coerceIn(0, 100),
            weatherCode = dto.current.weatherCode,
            windSpeedKmh = dto.current.windSpeed10m.coerceAtLeast(0.0),
            windDirectionDeg = dto.current.windDirection10m,
            windGustsKmh = dto.current.windGusts10m.coerceAtLeast(0.0),
            pressureHpa = dto.current.pressureMsl,
            isDay = dto.current.isDay == 1,
            cloudCoverPercent = dto.current.cloudCover?.coerceIn(0, 100),
            cloudCoverLowPercent = (dto.current.cloudCoverLow ?: currentHourly?.cloudCoverLowPercent)?.coerceIn(0, 100),
            cloudCoverMidPercent = (dto.current.cloudCoverMid ?: currentHourly?.cloudCoverMidPercent)?.coerceIn(0, 100),
            cloudCoverHighPercent = (dto.current.cloudCoverHigh ?: currentHourly?.cloudCoverHighPercent)?.coerceIn(0, 100),
            windSpeedLowKmh = currentHourly?.windSpeedLowKmh,
            windDirectionLowDeg = currentHourly?.windDirectionLowDeg,
            windSpeedMidKmh = currentHourly?.windSpeedMidKmh,
            windDirectionMidDeg = currentHourly?.windDirectionMidDeg,
            windSpeedHighKmh = currentHourly?.windSpeedHighKmh,
            windDirectionHighDeg = currentHourly?.windDirectionHighDeg,
            precipitationMm = dto.current.precipitation?.coerceAtLeast(0.0),
            rainMm = dto.current.rain?.coerceAtLeast(0.0),
            showersMm = dto.current.showers?.coerceAtLeast(0.0),
            snowfallCm = dto.current.snowfall?.coerceAtLeast(0.0),
            recentSnowfallCm = recentSnowfallCm,
            previousHourPrecipitationMm = prevHourly?.precipitationMm,
            hoursSinceRain = hoursSinceRain,
            dewPointC = dto.current.dewPoint2m,
            visibilityMeters = dto.current.visibility?.coerceAtLeast(0.0),
            capeJkg = dto.current.cape?.coerceAtLeast(0.0),
            dustUgM3 = aqCurrent?.dust?.coerceAtLeast(0.0),
            pm10UgM3 = aqCurrent?.pm10?.coerceAtLeast(0.0),
            pm25UgM3 = aqCurrent?.pm25?.coerceAtLeast(0.0),
            shortwaveRadiationWm2 = dto.current.shortwaveRadiation?.coerceAtLeast(0.0),
            directRadiationWm2 = dto.current.directRadiation?.coerceAtLeast(0.0),
            diffuseRadiationWm2 = dto.current.diffuseRadiation?.coerceAtLeast(0.0)
        )

        val daily10 = dto.daily.time.indices.take(10).mapNotNull { i ->
            val date = dto.daily.time.getOrNull(i) ?: return@mapNotNull null
            val max = dto.daily.temperature2mMax.getOrNull(i) ?: return@mapNotNull null
            val min = dto.daily.temperature2mMin.getOrNull(i) ?: return@mapNotNull null
            val code = dto.daily.weatherCode.getOrNull(i) ?: dto.current.weatherCode
            DailyForecast(
                dateIso = date,
                weatherCode = code,
                tempMaxC = max,
                tempMinC = min,
                sunriseIso = dto.daily.sunrise.getOrNull(i),
                sunsetIso = dto.daily.sunset.getOrNull(i),
                uvIndexMax = (dto.daily.uvIndexMax.getOrNull(i) ?: 0.0).coerceAtLeast(0.0),
                precipitationProbabilityMax = (dto.daily.precipitationProbabilityMax.getOrNull(i) ?: 0).coerceIn(0, 100),
                windSpeedMaxKmh = (dto.daily.windSpeed10mMax.getOrNull(i) ?: 0.0).coerceAtLeast(0.0),
                precipitationSumMm = dto.daily.precipitationSum.getOrNull(i)?.coerceAtLeast(0.0)
            )
        }

        return WeatherSnapshot(
            cityId = cityId,
            timezone = dto.timezone,
            utcOffsetSeconds = dto.utcOffsetSeconds,
            fetchedAtEpochMillis = fetchedAtEpochMillis,
            current = current,
            hourly = hourly48,
            daily = daily10,
            airQualityStatus = if (aqCurrent != null) AirQualityStatus.OK else AirQualityStatus.UNREACHABLE
        )
    }

    fun toCity(dto: GeocodingResultDto): City {
        return City(
            id = City.buildId(dto.latitude, dto.longitude),
            name = dto.name,
            region = dto.admin1?.takeIf { it.isNotBlank() },
            country = dto.country?.takeIf { it.isNotBlank() },
            latitude = dto.latitude,
            longitude = dto.longitude,
            isCurrentLocation = false,
            admin2 = dto.admin2?.takeIf { it.isNotBlank() },
            admin3 = dto.admin3?.takeIf { it.isNotBlank() }
        )
    }
}
