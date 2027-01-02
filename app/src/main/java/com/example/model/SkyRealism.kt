package com.example.model

import java.time.LocalDate
import java.time.MonthDay
import kotlin.math.abs

/**
 * Couches de nuages réelles issues d'Open-Meteo (`cloud_cover_low`, `cloud_cover_mid`, `cloud_cover_high`)
 * avec vents par niveau (`850 hPa`, `700 hPa`, `300 hPa`) si disponibles, sinon repli propre.
 */
data class CloudLayers(
    /** Nuages bas 0..1f (stratus, cumulus, brouillard bas). */
    val low: Float,
    /** Nuages moyens 0..1f (altocumulus, altostratus). */
    val mid: Float,
    /** Nuages hauts 0..1f (cirrus, cirrostratus). */
    val high: Float,
    /** Vrai si les valeurs proviennent réellement des champs par étage Open-Meteo. */
    val fromLayerData: Boolean,
    val windLowKmh: Double? = null,
    val windLowDirDeg: Double? = null,
    val windMidKmh: Double? = null,
    val windMidDirDeg: Double? = null,
    val windHighKmh: Double? = null,
    val windHighDirDeg: Double? = null
) {
    /** Ciel couvert uniforme gris uniquement lorsque les trois couches sont très chargées. */
    val isUniformOvercast: Boolean
        get() = low >= 0.72f && mid >= 0.68f && high >= 0.60f

    /** Couverture globale pondérée pour l'atténuation des étoiles / de la lune / de l'arc-en-ciel. */
    val effectiveOpacity: Float
        get() = (low * 0.88f + mid * 0.52f + high * 0.24f).coerceIn(0f, 1f)

    companion object {
        /**
         * Construit les couches de nuages depuis Open-Meteo avec repli propre sur
         * `cloudCoverPercent` et le code WMO si les couches détaillées manquent.
         */
        fun resolve(
            lowPercent: Int?,
            midPercent: Int?,
            highPercent: Int?,
            totalPercent: Int?,
            weatherCode: Int,
            windLowKmh: Double? = null,
            windLowDirDeg: Double? = null,
            windMidKmh: Double? = null,
            windMidDirDeg: Double? = null,
            windHighKmh: Double? = null,
            windHighDirDeg: Double? = null
        ): CloudLayers {
            if (lowPercent != null || midPercent != null || highPercent != null) {
                val fallbackTotal = (totalPercent ?: 0) / 100f
                val l = (lowPercent?.div(100f) ?: fallbackTotal * 0.5f).coerceIn(0f, 1f)
                val m = (midPercent?.div(100f) ?: fallbackTotal * 0.4f).coerceIn(0f, 1f)
                val h = (highPercent?.div(100f) ?: fallbackTotal * 0.3f).coerceIn(0f, 1f)
                return CloudLayers(
                    low = l,
                    mid = m,
                    high = h,
                    fromLayerData = true,
                    windLowKmh = windLowKmh,
                    windLowDirDeg = windLowDirDeg,
                    windMidKmh = windMidKmh,
                    windMidDirDeg = windMidDirDeg,
                    windHighKmh = windHighKmh,
                    windHighDirDeg = windHighDirDeg
                )
            }

            // Repli propre sans inventer de fausse uniformité
            val t = (totalPercent?.div(100f) ?: when (weatherCode) {
                0 -> 0f
                1 -> 0.22f
                2 -> 0.50f
                3 -> 0.90f
                45, 48 -> 0.78f
                51, 53, 55, 61, 63, 65, 80, 81, 82 -> 0.85f
                71, 73, 75, 77, 85, 86 -> 0.80f
                95, 96, 99 -> 0.98f
                else -> 0.30f
            }).coerceIn(0f, 1f)

            val isHeavyPrecip = weatherCode in setOf(63, 65, 75, 81, 82, 95, 96, 99)
            return CloudLayers(
                low = if (isHeavyPrecip) (t * 0.95f).coerceIn(0f, 1f) else (t * 0.65f).coerceIn(0f, 1f),
                mid = if (isHeavyPrecip) (t * 0.88f).coerceIn(0f, 1f) else (t * 0.58f).coerceIn(0f, 1f),
                high = if (t > 0.75f && isHeavyPrecip) (t * 0.75f).coerceIn(0f, 1f) else (t * 0.45f).coerceIn(0f, 1f),
                fromLayerData = false,
                windLowKmh = windLowKmh,
                windLowDirDeg = windLowDirDeg,
                windMidKmh = windMidKmh,
                windMidDirDeg = windMidDirDeg,
                windHighKmh = windHighKmh,
                windHighDirDeg = windHighDirDeg
            )
        }
    }
}

/** Saison météorologique locale (inversée dans l'hémisphère sud). */
enum class Season(val labelFr: String) {
    SPRING("Printemps"),
    SUMMER("Été"),
    AUTUMN("Automne"),
    WINTER("Hiver")
}

/** Zone climatique simplifiée dérivée de la latitude réelle. */
enum class ClimateZone {
    TROPICAL,
    SUBTROPICAL,
    TEMPERATE,
    BOREAL
}

/** Teintes saisonnières des collines et du feuillage (calculées localement depuis date + latitude). */
data class SeasonVisuals(
    val season: Season,
    val climateZone: ClimateZone,
    val hillTintArgb: Int,
    /** Intensité de la teinte saisonnière sur les versants [0f..0.48f]. */
    val hillTintStrength: Float,
    /** Couleur du feuillage des feuillus (vert printemps, sec été, orange automne). */
    val foliageColorArgb: Int,
    /** Proportion de branches nues sur les arbres feuillus [0f..1f]. */
    val bareBranchesFactor: Float,
    /** Proportion d'assèchement estival naturel des collines [0f..1f]. */
    val summerDryFactor: Float
)

object SeasonResolver {

    fun resolve(
        localDate: LocalDate?,
        latitudeDeg: Double?,
        temperatureC: Double? = null
    ): SeasonVisuals {
        val date = localDate ?: LocalDate.now()
        val lat = latitudeDeg ?: 45.0
        val absLat = abs(lat)
        val isSouthern = lat < 0.0

        val climateZone = when {
            absLat < 23.5 -> ClimateZone.TROPICAL
            absLat < 38.0 -> ClimateZone.SUBTROPICAL
            absLat < 60.0 -> ClimateZone.TEMPERATE
            else -> ClimateZone.BOREAL
        }

        // Jour de l'année normalisé [0..1], décalé d'une demi-année dans l'hémisphère sud
        val dayOfYear = date.dayOfYear.toFloat()
        val totalDays = date.lengthOfYear().toFloat()
        val adjustedDay = if (isSouthern) {
            ((dayOfYear + totalDays * 0.5f - 1f) % totalDays) + 1f
        } else {
            dayOfYear
        }

        val season = when {
            adjustedDay in 79f..171f -> Season.SPRING
            adjustedDay in 172f..265f -> Season.SUMMER
            adjustedDay in 266f..354f -> Season.AUTUMN
            else -> Season.WINTER
        }

        return when (climateZone) {
            ClimateZone.TROPICAL -> SeasonVisuals(
                season = season,
                climateZone = climateZone,
                hillTintArgb = 0xFF2D6B3C.toInt(),
                hillTintStrength = 0.28f,
                foliageColorArgb = 0xFF2E7D32.toInt(),
                bareBranchesFactor = 0f,
                summerDryFactor = 0f
            )
            ClimateZone.SUBTROPICAL -> when (season) {
                Season.SPRING -> SeasonVisuals(season, climateZone, 0xFF477A3E.toInt(), 0.28f, 0xFF4E8C42.toInt(), 0f, 0f)
                Season.SUMMER -> SeasonVisuals(season, climateZone, 0xFF9E8A4A.toInt(), 0.34f, 0xFF6B803C.toInt(), 0.05f, 0.45f)
                Season.AUTUMN -> SeasonVisuals(season, climateZone, 0xFF8C7242.toInt(), 0.24f, 0xFF9E7B3A.toInt(), 0.20f, 0.20f)
                Season.WINTER -> SeasonVisuals(season, climateZone, 0xFF4B6644.toInt(), 0.16f, 0xFF566B4B.toInt(), 0.15f, 0f)
            }
            ClimateZone.TEMPERATE -> {
                val warmSnap = temperatureC != null && temperatureC >= 28.0 && season == Season.SUMMER
                when (season) {
                    Season.SPRING -> SeasonVisuals(season, climateZone, 0xFF3E7D44.toInt(), 0.30f, 0xFF529E4B.toInt(), 0f, 0f)
                    Season.SUMMER -> SeasonVisuals(
                        season, climateZone,
                        hillTintArgb = if (warmSnap) 0xFF9B8648.toInt() else 0xFF6E8242.toInt(),
                        hillTintStrength = if (warmSnap) 0.34f else 0.22f,
                        foliageColorArgb = if (warmSnap) 0xFF7D8C3F.toInt() else 0xFF3F7D3B.toInt(),
                        bareBranchesFactor = 0f,
                        summerDryFactor = if (warmSnap) 0.48f else 0.22f
                    )
                    Season.AUTUMN -> SeasonVisuals(season, climateZone, 0xFF9C5D2D.toInt(), 0.34f, 0xFFC46B2B.toInt(), 0.38f, 0.15f)
                    Season.WINTER -> SeasonVisuals(season, climateZone, 0xFF4F463D.toInt(), 0.24f, 0xFF4B423A.toInt(), 1.0f, 0f)
                }
            }
            ClimateZone.BOREAL -> when (season) {
                Season.SPRING -> SeasonVisuals(season, climateZone, 0xFF4E6E46.toInt(), 0.22f, 0xFF5C824C.toInt(), 0.35f, 0f)
                Season.SUMMER -> SeasonVisuals(season, climateZone, 0xFF3F6E42.toInt(), 0.28f, 0xFF447840.toInt(), 0f, 0f)
                Season.AUTUMN -> SeasonVisuals(season, climateZone, 0xFF8C642F.toInt(), 0.32f, 0xFFB07A2E.toInt(), 0.60f, 0f)
                Season.WINTER -> SeasonVisuals(season, climateZone, 0xFF3E4C5E.toInt(), 0.22f, 0xFF3B434E.toInt(), 1.0f, 0f)
            }
        }
    }
}

/**
 * État physique du sol calculé depuis les données météo réelles (fonte de la neige,
 * séchage des flaques après la pluie, brouillard matinal se levant avec le soleil).
 */
data class GroundPhysics(
    /** Neige résiduelle au sol `[0f..1f]` tenant compte de la fonte selon la température. */
    val snowGroundTarget: Float,
    /** Humidité / flaques résiduelles au sol `[0f..1f]` séchant après l'averse selon T° et soleil. */
    val puddleResidualTarget: Float,
    /** Brouillard matinal `[0f..1f]` se dissipant progressivement quand le soleil monte (`0°..15°`). */
    val morningFogLiftFactor: Float
)

object GroundPhysicsResolver {

    fun resolve(
        currentTempC: Double?,
        recentSnowfallCm: Double?,
        currentSnowfallCm: Double?,
        hoursSinceRain: Int?,
        shortwaveRadiationWm2: Double?,
        sunAltitudeDeg: Double?,
        relativeHumidity: Int?,
        dewPointC: Double?,
        weatherCode: Int
    ): GroundPhysics {
        // 1. Neige au sol qui fond progressivement selon la température
        val temp = currentTempC ?: 5.0
        val activeSnow = (currentSnowfallCm ?: 0.0).coerceAtLeast(0.0)
        val pastSnow = (recentSnowfallCm ?: 0.0).coerceAtLeast(0.0)
        val snowTarget = when {
            activeSnow > 0.0 -> (0.45f + (activeSnow / 2.5).toFloat() * 0.55f).coerceIn(0.45f, 1f)
            pastSnow > 0.05 -> {
                val baseDepth = (pastSnow / 5.0).toFloat().coerceIn(0.18f, 0.92f)
                val meltRetention = when {
                    temp <= 0.0 -> 1.0f
                    temp < 2.0 -> 0.80f
                    temp < 5.0 -> 0.50f
                    temp < 9.0 -> 0.24f
                    else -> 0.05f
                }
                (baseDepth * meltRetention).coerceIn(0f, 1f)
            }
            else -> 0f
        }

        // 2. Flaques qui sèchent après la pluie selon durée écoulée, température et rayonnement
        val radiation = (shortwaveRadiationWm2 ?: 0.0).coerceAtLeast(0.0)
        val puddleResidual = if (hoursSinceRain != null && hoursSinceRain in 1..6) {
            val drySpeed = (0.18 + ((temp.coerceAtLeast(0.0)) / 30.0) * 0.30 + (radiation / 700.0) * 0.42).toFloat()
            val remaining = (1f - hoursSinceRain * drySpeed * 0.55f).coerceIn(0f, 0.72f)
            if (remaining < 0.06f) 0f else remaining
        } else {
            0f
        }

        // 3. Brouillard du matin qui se lève progressivement avec le soleil
        val alt = sunAltitudeDeg
        val isFogCode = weatherCode == 45 || weatherCode == 48
        val spread = if (currentTempC != null && dewPointC != null) currentTempC - dewPointC else null
        val humidMorning = (relativeHumidity ?: 0) >= 88 && (spread == null || spread <= 2.2)
        val fogLift = if (alt != null && alt in -4.0..18.0 && (isFogCode || humidMorning)) {
            val elevProgress = ((alt + 2.0) / 16.0).coerceIn(0.0, 1.0).toFloat()
            val radClear = (radiation / 320.0).coerceIn(0.0, 1.0).toFloat()
            val remaining = (1f - maxOf(elevProgress, radClear * 0.85f)).coerceIn(0f, 1f)
            if (isFogCode) maxOf(remaining, 0.25f) else remaining * 0.65f
        } else if (isFogCode) {
            0.85f
        } else {
            0f
        }

        return GroundPhysics(
            snowGroundTarget = snowTarget,
            puddleResidualTarget = puddleResidual,
            morningFogLiftFactor = fogLift
        )
    }
}

/**
 * Pluie de météores annuelle connue (données astronomiques réelles, pas de date inventée).
 */
data class MeteorShowerInfo(
    val nameFr: String,
    val rateMultiplier: Float
)

object NightSkyResolver {

    private data class ShowerWindow(
        val nameFr: String,
        val start: MonthDay,
        val end: MonthDay,
        val peakStart: MonthDay,
        val peakEnd: MonthDay,
        val peakMultiplier: Float,
        val flankMultiplier: Float
    )

    private val KNOWN_SHOWERS = listOf(
        ShowerWindow("Quadrantides", MonthDay.of(1, 1), MonthDay.of(1, 6), MonthDay.of(1, 3), MonthDay.of(1, 4), 4.0f, 2.0f),
        ShowerWindow("Lyrides", MonthDay.of(4, 19), MonthDay.of(4, 25), MonthDay.of(4, 21), MonthDay.of(4, 23), 2.5f, 1.6f),
        ShowerWindow("Êta Aquarides", MonthDay.of(5, 3), MonthDay.of(5, 10), MonthDay.of(5, 5), MonthDay.of(5, 7), 2.8f, 1.6f),
        ShowerWindow("Perséides", MonthDay.of(7, 25), MonthDay.of(8, 20), MonthDay.of(8, 11), MonthDay.of(8, 14), 4.2f, 2.1f),
        ShowerWindow("Orionides", MonthDay.of(10, 18), MonthDay.of(10, 25), MonthDay.of(10, 20), MonthDay.of(10, 22), 2.4f, 1.5f),
        ShowerWindow("Léonides", MonthDay.of(11, 14), MonthDay.of(11, 21), MonthDay.of(11, 17), MonthDay.of(11, 18), 2.5f, 1.5f),
        ShowerWindow("Géminides", MonthDay.of(12, 4), MonthDay.of(12, 17), MonthDay.of(12, 12), MonthDay.of(12, 15), 4.5f, 2.2f),
        ShowerWindow("Ursides", MonthDay.of(12, 20), MonthDay.of(12, 24), MonthDay.of(12, 21), MonthDay.of(12, 22), 2.0f, 1.4f)
    )

    fun activeMeteorShower(localDate: LocalDate?): MeteorShowerInfo? {
        val date = localDate ?: return null
        val md = MonthDay.from(date)
        for (s in KNOWN_SHOWERS) {
            if (!md.isBefore(s.start) && !md.isAfter(s.end)) {
                val isPeak = !md.isBefore(s.peakStart) && !md.isAfter(s.peakEnd)
                return MeteorShowerInfo(
                    nameFr = s.nameFr,
                    rateMultiplier = if (isPeak) s.peakMultiplier else s.flankMultiplier
                )
            }
        }
        return null
    }

    /** Visibilité des étoiles atténuée par la pleine lune (uniquement si levée) et la couverture nuageuse. */
    fun starVisibility(
        moonIllumination: Float,
        moonAboveHorizon: Boolean,
        effectiveCloudOpacity: Float
    ): Float {
        val cloudBlock = (1f - effectiveCloudOpacity * 1.15f).coerceIn(0f, 1f)
        val moonGlare = if (moonAboveHorizon) moonIllumination.coerceIn(0f, 1f) * 0.62f else 0f
        return ((1.10f - moonGlare) * cloudBlock).coerceIn(0f, 1.10f)
    }

    /** Voie lactée visible UNIQUEMENT par nuit claire et sans lune lumineuse au-dessus de l'horizon. */
    fun milkyWayVisibility(
        moonIllumination: Float,
        moonAboveHorizon: Boolean,
        effectiveCloudOpacity: Float
    ): Float {
        if (effectiveCloudOpacity > 0.24f) return 0f
        if (moonAboveHorizon && moonIllumination > 0.28f) return 0f
        val cloudFactor = (1f - effectiveCloudOpacity / 0.24f).coerceIn(0f, 1f)
        val moonFactor = if (moonAboveHorizon) (1f - moonIllumination / 0.28f).coerceIn(0f, 1f) else 1f
        return (cloudFactor * moonFactor).coerceIn(0f, 1f)
    }

    /** Intensité de la lumière cendrée (reflet Terre) maximale sur le fin croissant lunaire. */
    fun earthshineIntensity(moonIllumination: Float): Float {
        val illum = moonIllumination.coerceIn(0f, 1f)
        return when {
            illum < 0.02f -> 0.22f
            illum <= 0.36f -> (0.28f * (1f - (illum - 0.02f) / 0.34f) + 0.08f).coerceIn(0.08f, 0.32f)
            else -> 0.06f * (1f - illum)
        }
    }
}

/**
 * Détection pure des villes lacustres ou côtières majeures (aucun appel réseau)
 * afin d'afficher un plan d'eau et les reflets réels du soleil/de la lune.
 */
object WaterBodyHelper {
    private data class WaterBox(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)

    private val LAKE_BOXES = listOf(
        // Europe
        WaterBox(46.15, 46.55, 6.08, 6.96),   // Lac Léman (Genève, Lausanne, Évian, Montreux)
        WaterBox(45.78, 45.93, 6.08, 6.26),   // Lac d'Annecy
        WaterBox(45.64, 45.82, 5.83, 5.93),   // Lac du Bourget (Aix-les-Bains)
        WaterBox(47.48, 47.82, 8.85, 9.78),   // Lac de Constance
        WaterBox(45.78, 46.22, 9.05, 9.48),   // Lac de Côme
        WaterBox(45.70, 46.18, 8.45, 8.88),   // Lac Majeur
        WaterBox(45.42, 45.92, 10.50, 10.92), // Lac de Garde
        WaterBox(46.70, 47.06, 17.20, 18.20), // Lac Balaton
        // Amérique du Nord (Grands Lacs, Tahoe)
        WaterBox(41.3, 49.0, -92.2, -76.0),
        WaterBox(38.9, 39.3, -120.2, -119.9),
        // Afrique / Asie
        WaterBox(-3.0, 0.5, 31.5, 34.8),      // Lac Victoria
        WaterBox(51.4, 55.8, 103.5, 109.9)    // Lac Baïkal
    )

    fun isLikelyLakeside(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        return LAKE_BOXES.any { latitude in it.minLat..it.maxLat && longitude in it.minLon..it.maxLon }
    }

    fun hasNearbyWater(latitude: Double?, longitude: Double?): Boolean {
        return CoastalZoneHelper.isLikelyCoastal(latitude, longitude) || isLikelyLakeside(latitude, longitude)
    }
}

/**
 * Règles pures pour les détails vivants (oiseaux matin/crépuscule par beau temps).
 */
object LivingDetailsResolver {

    /**
     * Retourne true uniquement si des oiseaux peuvent voler dans la scène :
     * matin ou crépuscule par beau temps / temps calme (jamais sous pluie battante, orage, neige ou vent fort).
     */
    fun shouldShowBirds(
        timeOfDay: TimeOfDay,
        sunAltitudeDeg: Double?,
        sceneKind: SceneKind,
        precipitationRateMmH: Double?,
        windSpeedKmh: Double,
        cloudCoverage: Float
    ): Boolean {
        val isGoldenWindow = if (sunAltitudeDeg != null) {
            sunAltitudeDeg in -3.5..24.0
        } else {
            timeOfDay == TimeOfDay.DAWN || timeOfDay == TimeOfDay.DUSK
        }
        if (!isGoldenWindow) return false
        if (sceneKind == SceneKind.RAIN ||
            sceneKind == SceneKind.HEAVY_SHOWERS ||
            sceneKind == SceneKind.THUNDERSTORM ||
            sceneKind == SceneKind.HAIL ||
            sceneKind == SceneKind.SNOW ||
            sceneKind == SceneKind.FOG
        ) {
            return false
        }
        if ((precipitationRateMmH ?: 0.0) > 0.1) return false
        if (windSpeedKmh >= 34.0) return false
        if (cloudCoverage >= 0.88f) return false
        return true
    }
}

/**
 * Complète une scène démo ou de repli avec les éléments astronomiques/géographiques réels
 * de la ville active (saison, lac/mer, relief, pluie de météores, oiseaux).
 */
object SkyRealismEnricher {
    fun enrichFallback(
        scene: WeatherScene,
        epochMillis: Long,
        latitude: Double?,
        longitude: Double?,
        zoneId: java.time.ZoneId
    ): WeatherScene {
        val localDate = java.time.Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        val seasonVisuals = SeasonResolver.resolve(localDate = localDate, latitudeDeg = latitude)
        val meteorShower = NightSkyResolver.activeMeteorShower(localDate)
        val isLakeside = WaterBodyHelper.isLikelyLakeside(latitude, longitude)
        val hasWaterBody = WaterBodyHelper.hasNearbyWater(latitude, longitude)
        val relief = ReliefResolver.resolve(latitude, longitude)
        val showBirds = LivingDetailsResolver.shouldShowBirds(
            timeOfDay = scene.timeOfDay,
            sunAltitudeDeg = scene.sunPosition?.altitudeDeg,
            sceneKind = scene.kind,
            precipitationRateMmH = scene.precipitationRateMmH,
            windSpeedKmh = scene.windSpeedKmh,
            cloudCoverage = scene.cloudCoverage
        )
        return scene.copy(
            seasonVisuals = scene.seasonVisuals ?: seasonVisuals,
            meteorShower = scene.meteorShower ?: meteorShower,
            hasWaterBody = scene.hasWaterBody || hasWaterBody,
            isLakeside = scene.isLakeside || isLakeside,
            reliefType = relief,
            showBirds = showBirds
        )
    }
}

