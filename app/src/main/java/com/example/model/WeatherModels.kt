package com.example.model

import com.squareup.moshi.JsonClass

/**
 * Snapshot météo complet d'une ville, sérialisable pour le cache local hors ligne.
 */
@JsonClass(generateAdapter = false)
enum class AirQualityStatus {
    OK,
    UNREACHABLE
}

@JsonClass(generateAdapter = true)
data class WeatherSnapshot(
    val cityId: String,
    val timezone: String,
    val utcOffsetSeconds: Int? = null,
    val fetchedAtEpochMillis: Long,
    val current: CurrentWeather,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    val airQualityStatus: AirQualityStatus? = null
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

    fun moonInfo(
        nowEpochMillis: Long = System.currentTimeMillis(),
        latitude: Double = 43.3,
        demoMoonPhase: MoonPhase? = null,
        longitude: Double = -0.37
    ): MoonInfo {
        val zone = SunCalculator.resolveZoneId(timezone, utcOffsetSeconds)
        return MoonCalculator.resolve(
            demoPhase = demoMoonPhase,
            epochMillis = nowEpochMillis,
            latitude = latitude,
            zoneId = zone,
            longitude = longitude
        )
    }

    fun currentScene(
        nowEpochMillis: Long = System.currentTimeMillis(),
        latitude: Double? = null,
        longitude: Double? = null,
        hasWildfireOrSmokeAlert: Boolean = false,
        activeAlerts: List<WeatherAlert> = emptyList(),
        demoMoonPhase: MoonPhase? = null,
        demoPrecipitationMmH: Double? = null
    ): WeatherScene {
        val status = sunStatus(nowEpochMillis)
        val timeOfDay = status.timeOfDay
        val baseScene = WeatherSceneSelector.selectScene(
            weatherCode = current.weatherCode,
            timeOfDay = timeOfDay,
            windSpeedKmh = current.windSpeedKmh,
            windDirectionDeg = current.windDirectionDeg
        )
        val currentHour = hourly.firstOrNull()
        val prevHour = current.previousHourPrecipitationMm ?: resolvePreviousHourPrecipitation()
        val dryDays = computeConsecutiveDryDays()
        val resolvedVisibility = current.visibilityMeters ?: currentHour?.visibilityMeters
        val realPrecipRate = current.precipitationMm
            ?: current.rainMm
            ?: currentHour?.precipitationMm
        val realSnowRate = current.snowfallCm ?: currentHour?.snowfallCm
        val effectivePrecipRate = demoPrecipitationMmH ?: realPrecipRate
        val effectiveSnowRate = if (demoPrecipitationMmH != null) {
            PrecipitationScale.demoSnowfallFromMmH(demoPrecipitationMmH)
        } else {
            realSnowRate
        }
        val resolvedSunPosition = if (latitude != null && longitude != null) {
            SunCalculator.computeSolarPosition(nowEpochMillis, latitude, longitude)
        } else {
            null
        }
        val resolvedCloudLayers = CloudLayers.resolve(
            lowPercent = current.cloudCoverLowPercent ?: currentHour?.cloudCoverLowPercent,
            midPercent = current.cloudCoverMidPercent ?: currentHour?.cloudCoverMidPercent,
            highPercent = current.cloudCoverHighPercent ?: currentHour?.cloudCoverHighPercent,
            totalPercent = current.cloudCoverPercent ?: currentHour?.cloudCoverPercent,
            weatherCode = current.weatherCode,
            windLowKmh = current.windSpeedLowKmh ?: currentHour?.windSpeedLowKmh,
            windLowDirDeg = current.windDirectionLowDeg ?: currentHour?.windDirectionLowDeg,
            windMidKmh = current.windSpeedMidKmh ?: currentHour?.windSpeedMidKmh,
            windMidDirDeg = current.windDirectionMidDeg ?: currentHour?.windDirectionMidDeg,
            windHighKmh = current.windSpeedHighKmh ?: currentHour?.windSpeedHighKmh,
            windHighDirDeg = current.windDirectionHighDeg ?: currentHour?.windDirectionHighDeg
        )
        val localDate = status.cityLocalNow.toLocalDate()
        val resolvedSeasonVisuals = SeasonResolver.resolve(
            localDate = localDate,
            latitudeDeg = latitude,
            temperatureC = current.temperatureC
        )
        val resolvedRadiation = current.shortwaveRadiationWm2 ?: currentHour?.shortwaveRadiationWm2
        val resolvedGroundPhysics = GroundPhysicsResolver.resolve(
            currentTempC = current.temperatureC,
            recentSnowfallCm = current.recentSnowfallCm,
            currentSnowfallCm = effectiveSnowRate,
            hoursSinceRain = current.hoursSinceRain,
            shortwaveRadiationWm2 = resolvedRadiation,
            sunAltitudeDeg = resolvedSunPosition?.altitudeDeg,
            relativeHumidity = current.relativeHumidity,
            dewPointC = current.dewPointC ?: currentHour?.dewPointC,
            weatherCode = current.weatherCode
        )
        val resolvedMeteorShower = NightSkyResolver.activeMeteorShower(localDate)
        val isLakeside = WaterBodyHelper.isLikelyLakeside(latitude, longitude)
        val hasWaterBody = WaterBodyHelper.hasNearbyWater(latitude, longitude)

        val selection = WeatherVariantSelector.select(
            VariantInput(
                weatherCode = current.weatherCode,
                timeOfDay = timeOfDay,
                temperatureC = current.temperatureC,
                apparentTemperatureC = current.apparentTemperatureC,
                relativeHumidity = current.relativeHumidity,
                windSpeedKmh = current.windSpeedKmh,
                windGustsKmh = current.windGustsKmh,
                windDirectionDeg = current.windDirectionDeg,
                cloudCoverPercent = current.cloudCoverPercent ?: currentHour?.cloudCoverPercent,
                precipitationMm = effectivePrecipRate,
                rainMm = current.rainMm ?: currentHour?.rainMm,
                showersMm = current.showersMm,
                snowfallCm = effectiveSnowRate,
                precipitationProbability = currentHour?.precipitationProbability,
                previousHourPrecipitationMm = prevHour,
                dewPointC = current.dewPointC ?: currentHour?.dewPointC,
                visibilityMeters = resolvedVisibility,
                capeJkg = current.capeJkg ?: currentHour?.capeJkg,
                sunProgress = status.progress,
                sunAltitudeDeg = resolvedSunPosition?.altitudeDeg,
                cloudLayers = resolvedCloudLayers,
                dryDaysCount = dryDays,
                latitude = latitude,
                longitude = longitude,
                hasWildfireOrSmokeAlert = hasWildfireOrSmokeAlert,
                dustUgM3 = current.dustUgM3,
                pm10UgM3 = current.pm10UgM3,
                pm25UgM3 = current.pm25UgM3,
                activeAlerts = activeAlerts
            )
        )
        val variantCloudCoverage = current.cloudCoverPercent?.let { (it / 100f).coerceIn(0f, 1f) }
            ?: baseScene.cloudCoverage
        val baseKind = selection.variant?.let { v ->
            when {
                v == WeatherVariant.HAIL_STORM -> SceneKind.HAIL
                v.baseKind == SceneKind.HEAVY_SHOWERS -> SceneKind.HEAVY_SHOWERS
                v.baseKind == SceneKind.THUNDERSTORM -> SceneKind.THUNDERSTORM
                v.baseKind == SceneKind.SNOW -> SceneKind.SNOW
                v.baseKind == SceneKind.FOG -> SceneKind.FOG
                v.baseKind == SceneKind.RAIN -> SceneKind.RAIN
                else -> baseScene.kind
            }
        } ?: baseScene.kind

        val resolvedKind = if (demoPrecipitationMmH != null && demoPrecipitationMmH > 0.0) {
            when (baseKind) {
                SceneKind.SNOW, SceneKind.HAIL, SceneKind.THUNDERSTORM -> baseKind
                else -> if (demoPrecipitationMmH >= 5.0) SceneKind.HEAVY_SHOWERS else SceneKind.RAIN
            }
        } else {
            baseKind
        }

        val resolvedMoon = moonInfo(
            nowEpochMillis = nowEpochMillis,
            latitude = latitude ?: 43.3,
            demoMoonPhase = demoMoonPhase,
            longitude = longitude ?: -0.37
        )
        val resolvedCloudForScene = if (demoPrecipitationMmH != null && demoPrecipitationMmH > 0.0) {
            maxOf(variantCloudCoverage, 0.85f)
        } else {
            variantCloudCoverage
        }
        val showBirds = LivingDetailsResolver.shouldShowBirds(
            timeOfDay = timeOfDay,
            sunAltitudeDeg = resolvedSunPosition?.altitudeDeg,
            sceneKind = resolvedKind,
            precipitationRateMmH = effectivePrecipRate,
            windSpeedKmh = current.windSpeedKmh,
            cloudCoverage = resolvedCloudForScene
        )

        return baseScene.copy(
            kind = resolvedKind,
            windGustsKmh = current.windGustsKmh,
            cloudCoverage = resolvedCloudForScene,
            variant = selection.variant,
            dryIntensity = selection.dryIntensity,
            phenomena = selection.phenomena,
            relativeHumidity = current.relativeHumidity,
            visibilityMeters = resolvedVisibility,
            moonInfo = resolvedMoon,
            sunProgress = status.progress,
            sunPosition = resolvedSunPosition,
            cloudLayers = resolvedCloudLayers,
            seasonVisuals = resolvedSeasonVisuals,
            groundPhysics = resolvedGroundPhysics,
            meteorShower = resolvedMeteorShower,
            hasWaterBody = hasWaterBody,
            isLakeside = isLakeside,
            showBirds = showBirds,
            precipitationRateMmH = effectivePrecipRate,
            snowfallRateCmH = effectiveSnowRate,
            isPrecipitationDemo = demoPrecipitationMmH != null,
            reliefType = ReliefResolver.resolve(latitude, longitude),
            shortwaveRadiationWm2 = resolvedRadiation,
            directRadiationWm2 = current.directRadiationWm2 ?: currentHour?.directRadiationWm2,
            diffuseRadiationWm2 = current.diffuseRadiationWm2 ?: currentHour?.diffuseRadiationWm2
        )
    }

    private fun resolvePreviousHourPrecipitation(): Double? {
        val currentDt = WeatherSceneSelector.parseIsoLocal(current.timeIso) ?: return null
        val prevHour = currentDt.minusHours(1).withMinute(0).withSecond(0).withNano(0)
        return hourly.firstOrNull { entry ->
            val dt = WeatherSceneSelector.parseIsoLocal(entry.timeIso)
            dt != null && dt.withMinute(0).withSecond(0).withNano(0) == prevHour
        }?.precipitationMm
    }

    private fun computeConsecutiveDryDays(): Int? {
        if (daily.isEmpty() || daily.all { it.precipitationSumMm == null }) return null
        var count = 0
        for (day in daily) {
            val sum = day.precipitationSumMm ?: break
            if (sum < 0.2) count++ else break
        }
        return count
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
    val isDay: Boolean,
    val cloudCoverPercent: Int? = null,
    val cloudCoverLowPercent: Int? = null,
    val cloudCoverMidPercent: Int? = null,
    val cloudCoverHighPercent: Int? = null,
    val windSpeedLowKmh: Double? = null,
    val windDirectionLowDeg: Double? = null,
    val windSpeedMidKmh: Double? = null,
    val windDirectionMidDeg: Double? = null,
    val windSpeedHighKmh: Double? = null,
    val windDirectionHighDeg: Double? = null,
    val precipitationMm: Double? = null,
    val rainMm: Double? = null,
    val showersMm: Double? = null,
    val snowfallCm: Double? = null,
    val recentSnowfallCm: Double? = null,
    val previousHourPrecipitationMm: Double? = null,
    val hoursSinceRain: Int? = null,
    val dewPointC: Double? = null,
    val visibilityMeters: Double? = null,
    val capeJkg: Double? = null,
    val dustUgM3: Double? = null,
    val pm10UgM3: Double? = null,
    val pm25UgM3: Double? = null,
    val shortwaveRadiationWm2: Double? = null,
    val directRadiationWm2: Double? = null,
    val diffuseRadiationWm2: Double? = null
)

@JsonClass(generateAdapter = true)
data class HourlyForecast(
    val timeIso: String,
    val temperatureC: Double,
    val weatherCode: Int,
    val precipitationProbability: Int,
    val precipitationMm: Double,
    val isDay: Boolean,
    val cloudCoverPercent: Int? = null,
    val cloudCoverLowPercent: Int? = null,
    val cloudCoverMidPercent: Int? = null,
    val cloudCoverHighPercent: Int? = null,
    val dewPointC: Double? = null,
    val visibilityMeters: Double? = null,
    val capeJkg: Double? = null,
    val rainMm: Double? = null,
    val snowfallCm: Double? = null,
    val relativeHumidity: Int? = null,
    val windSpeedKmh: Double? = null,
    val windGustsKmh: Double? = null,
    val windDirectionDeg: Double? = null,
    val windSpeedLowKmh: Double? = null,
    val windDirectionLowDeg: Double? = null,
    val windSpeedMidKmh: Double? = null,
    val windDirectionMidDeg: Double? = null,
    val windSpeedHighKmh: Double? = null,
    val windDirectionHighDeg: Double? = null,
    val pressureHpa: Double? = null,
    val uvIndex: Double? = null,
    val shortwaveRadiationWm2: Double? = null,
    val directRadiationWm2: Double? = null,
    val diffuseRadiationWm2: Double? = null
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
    val windSpeedMaxKmh: Double,
    val precipitationSumMm: Double? = null
)
