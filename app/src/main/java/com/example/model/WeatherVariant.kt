package com.example.model

/**
 * Familles de variantes météo utilisées pour organiser le sélecteur du mode démo.
 */
enum class VariantFamily(val labelFr: String) {
    SUNNY("Ensoleillé"),
    CLOUDY("Nuageux"),
    RAIN("Pluie"),
    THUNDERSTORM("Orages"),
    SNOW("Neige"),
    ICE("Grésil & verglas"),
    FOG("Brume & brouillard"),
    WIND("Vent"),
    STORM("Tempêtes"),
    TROPICAL("Tropical"),
    HOT("Chaud"),
    DRY("Sec"),
    COLD("Froid"),
    HUMID("Humide"),
    TORNADO("Tornade")
}

/**
 * Phénomènes atmosphériques secondaires activés uniquement si les données réelles
 * (ou le mode démo) le justifient.
 */
enum class ScenePhenomenon(val labelFr: String) {
    RAINBOW("Arc-en-ciel"),
    SOLAR_HALO("Halo solaire/lunaire"),
    AURORA("Aurores boréales"),
    SHOOTING_STARS("Étoiles filantes"),
    MORNING_DEW("Rosée matinale"),
    WILDFIRE_SMOKE("Fumée d'incendie")
}

/**
 * Variantes fines de conditions météo calculées à partir des données Open-Meteo
 * (ou forcées via le mode démo local).
 *
 * Chaque variante pilote à la fois le libellé français affiché sous la température
 * et les réglages visuels (ciel, particules, voile, sol) dans le moteur unique partagé.
 */
enum class WeatherVariant(
    val family: VariantFamily,
    val labelFr: String,
    val baseKind: SceneKind,
    val preferredTimeOfDay: TimeOfDay? = null,
    val defaultIntensity: Int = 1,
    val defaultWindSpeedKmh: Double = 10.0,
    val defaultWindGustsKmh: Double = 16.0,
    val defaultWindDirectionDeg: Double = 240.0,
    val defaultCloudCoverage: Float = 0.25f
) {
    // Ensoleillé
    SUNNY_SLIGHT(VariantFamily.SUNNY, "Peu ensoleillé", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 8.0, 14.0, 220.0, 0.48f),
    SUNNY_BRIGHT(VariantFamily.SUNNY, "Très ensoleillé", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 0, 6.0, 10.0, 200.0, 0.04f),
    SUNNY_BREAKS(VariantFamily.SUNNY, "Éclaircies", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 14.0, 24.0, 250.0, 0.55f),

    // Nuageux
    PARTLY_CLOUDY(VariantFamily.CLOUDY, "Peu nuageux", SceneKind.CLOUDY, null, 1, 10.0, 18.0, 230.0, 0.34f),
    VEILED(VariantFamily.CLOUDY, "Voilé", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 10.0, 16.0, 240.0, 0.72f),
    OVERCAST(VariantFamily.CLOUDY, "Couvert", SceneKind.CLOUDY, null, 2, 14.0, 24.0, 250.0, 0.92f),
    GREY(VariantFamily.CLOUDY, "Gris", SceneKind.CLOUDY, TimeOfDay.DAY, 3, 12.0, 20.0, 260.0, 1.0f),

    // Pluie
    DRIZZLE(VariantFamily.RAIN, "Crachin", SceneKind.RAIN, null, 0, 10.0, 16.0, 260.0, 0.85f),
    LIGHT_RAIN(VariantFamily.RAIN, "Pluie fine", SceneKind.RAIN, null, 1, 14.0, 22.0, 250.0, 0.88f),
    MODERATE_RAIN(VariantFamily.RAIN, "Pluie modérée", SceneKind.RAIN, null, 2, 18.0, 30.0, 255.0, 0.92f),
    POURING_RAIN(VariantFamily.RAIN, "Pluie battante", SceneKind.HEAVY_SHOWERS, null, 3, 30.0, 52.0, 260.0, 1.0f),
    SHOWERS(VariantFamily.RAIN, "Averses", SceneKind.HEAVY_SHOWERS, null, 2, 24.0, 42.0, 250.0, 0.92f),
    SCATTERED_RAIN(VariantFamily.RAIN, "Pluies éparses", SceneKind.RAIN, null, 1, 16.0, 28.0, 245.0, 0.76f),

    // Orages
    ISOLATED_THUNDERSTORMS(VariantFamily.THUNDERSTORM, "Orages isolés", SceneKind.THUNDERSTORM, null, 1, 22.0, 42.0, 235.0, 0.78f),
    STORMY(VariantFamily.THUNDERSTORM, "Orageux", SceneKind.THUNDERSTORM, null, 2, 28.0, 52.0, 245.0, 0.96f),
    SEVERE_THUNDERSTORM(VariantFamily.THUNDERSTORM, "Orages violents", SceneKind.THUNDERSTORM, null, 3, 46.0, 86.0, 260.0, 1.0f),
    HAIL_STORM(VariantFamily.THUNDERSTORM, "Orage à grêle", SceneKind.HAIL, null, 3, 36.0, 68.0, 250.0, 1.0f),
    DRY_THUNDERSTORM(VariantFamily.THUNDERSTORM, "Orage sec", SceneKind.THUNDERSTORM, null, 2, 32.0, 58.0, 220.0, 0.88f),
    HEAVY_THUNDERSTORM(VariantFamily.THUNDERSTORM, "Orage lourd", SceneKind.THUNDERSTORM, null, 3, 24.0, 48.0, 240.0, 1.0f),

    // Neige
    LIGHT_SNOW(VariantFamily.SNOW, "Neige fine", SceneKind.SNOW, null, 1, 8.0, 14.0, 30.0, 0.82f),
    WET_SNOW(VariantFamily.SNOW, "Neige mouillée", SceneKind.SNOW, null, 2, 12.0, 20.0, 290.0, 0.90f),
    POWDER_SNOW(VariantFamily.SNOW, "Neige poudreuse", SceneKind.SNOW, null, 2, 24.0, 38.0, 20.0, 0.82f),
    SNOW_PELLETS(VariantFamily.SNOW, "Neige roulée", SceneKind.SNOW, null, 2, 18.0, 32.0, 310.0, 0.88f),
    SNOW_DRIFTS(VariantFamily.SNOW, "Congères", SceneKind.SNOW, null, 3, 40.0, 62.0, 35.0, 0.92f),

    // Grésil et verglas
    SLEET(VariantFamily.ICE, "Grésil", SceneKind.RAIN, null, 2, 20.0, 34.0, 280.0, 0.92f),
    FREEZING_SLEET(VariantFamily.ICE, "Grésil verglaçant", SceneKind.RAIN, null, 2, 18.0, 30.0, 290.0, 0.94f),
    FREEZING_RAIN(VariantFamily.ICE, "Verglas", SceneKind.RAIN, null, 2, 16.0, 26.0, 350.0, 0.94f),
    BLACK_ICE(VariantFamily.ICE, "Verglas noir", SceneKind.CLOUDY, TimeOfDay.NIGHT, 1, 8.0, 14.0, 10.0, 0.65f),

    // Brume et brouillard
    DRY_MIST(VariantFamily.FOG, "Brume sèche", SceneKind.FOG, TimeOfDay.DAY, 1, 6.0, 10.0, 140.0, 0.35f),
    HUMID_MIST(VariantFamily.FOG, "Brume humide", SceneKind.FOG, null, 1, 8.0, 12.0, 250.0, 0.65f),
    MORNING_FOG(VariantFamily.FOG, "Brouillard matinal", SceneKind.FOG, TimeOfDay.DAWN, 2, 5.0, 9.0, 210.0, 0.72f),
    DENSE_FOG(VariantFamily.FOG, "Brouillard dense", SceneKind.FOG, null, 3, 4.0, 8.0, 180.0, 1.0f),
    FREEZING_FOG(VariantFamily.FOG, "Brouillard givrant", SceneKind.FOG, null, 3, 6.0, 10.0, 20.0, 0.96f),
    FOG_BANKS(VariantFamily.FOG, "Bancs de brouillard", SceneKind.FOG, null, 2, 9.0, 15.0, 225.0, 0.58f),
    COASTAL_FOG(VariantFamily.FOG, "Brouillard côtier", SceneKind.FOG, TimeOfDay.DAY, 2, 16.0, 24.0, 270.0, 0.78f),

    // Vent
    LIGHT_WIND(VariantFamily.WIND, "Vent faible", SceneKind.CLEAR_DAY, null, 0, 10.0, 16.0, 220.0, 0.25f),
    MODERATE_WIND(VariantFamily.WIND, "Vent modéré", SceneKind.CLOUDY, null, 1, 26.0, 38.0, 240.0, 0.48f),
    STRONG_WIND(VariantFamily.WIND, "Vent fort", SceneKind.CLOUDY, null, 2, 46.0, 68.0, 265.0, 0.68f),
    VIOLENT_WIND(VariantFamily.WIND, "Vent violent", SceneKind.CLOUDY, null, 3, 72.0, 102.0, 275.0, 0.85f),
    GALE(VariantFamily.WIND, "Coup de vent", SceneKind.CLOUDY, null, 3, 58.0, 88.0, 260.0, 0.82f),
    GUSTY(VariantFamily.WIND, "Rafales", SceneKind.CLOUDY, null, 2, 34.0, 66.0, 255.0, 0.62f),
    LAND_WIND(VariantFamily.WIND, "Vent de terre", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 2, 32.0, 48.0, 95.0, 0.22f),
    WEST_WIND(VariantFamily.WIND, "Vent d'ouest", SceneKind.CLOUDY, null, 2, 34.0, 52.0, 270.0, 0.64f),

    // Tempêtes
    TEMPEST(VariantFamily.STORM, "Tempête", SceneKind.HEAVY_SHOWERS, null, 3, 86.0, 122.0, 265.0, 1.0f),
    WINTER_STORM(VariantFamily.STORM, "Tempête hivernale", SceneKind.SNOW, null, 3, 60.0, 88.0, 330.0, 1.0f),
    BLIZZARD(VariantFamily.STORM, "Tempête de neige", SceneKind.SNOW, null, 3, 74.0, 108.0, 345.0, 1.0f),
    SANDSTORM(VariantFamily.STORM, "Tempête de sable", SceneKind.FOG, TimeOfDay.DAY, 3, 62.0, 92.0, 130.0, 0.90f),
    HABOOB(VariantFamily.STORM, "Haboob", SceneKind.FOG, TimeOfDay.DAY, 3, 72.0, 110.0, 120.0, 0.96f),
    SAND_HAZE(VariantFamily.STORM, "Brume de sable", SceneKind.FOG, TimeOfDay.DAY, 1, 22.0, 34.0, 145.0, 0.68f),
    DUST_CLOUD(VariantFamily.STORM, "Nuage de poussière", SceneKind.FOG, TimeOfDay.DAY, 2, 36.0, 56.0, 135.0, 0.78f),

    // Tropical
    TROPICAL_DEPRESSION(VariantFamily.TROPICAL, "Dépression tropicale", SceneKind.RAIN, null, 2, 52.0, 74.0, 100.0, 0.96f),
    TROPICAL_STORM(VariantFamily.TROPICAL, "Tempête tropicale", SceneKind.HEAVY_SHOWERS, null, 3, 82.0, 110.0, 110.0, 1.0f),
    CYCLONE(VariantFamily.TROPICAL, "Cyclone", SceneKind.HEAVY_SHOWERS, null, 3, 125.0, 165.0, 115.0, 1.0f),
    TYPHOON(VariantFamily.TROPICAL, "Typhon", SceneKind.HEAVY_SHOWERS, null, 3, 145.0, 190.0, 120.0, 1.0f),
    HURRICANE_1(VariantFamily.TROPICAL, "Ouragan cat. 1", SceneKind.HEAVY_SHOWERS, null, 3, 130.0, 165.0, 110.0, 1.0f),
    HURRICANE_2(VariantFamily.TROPICAL, "Ouragan cat. 2", SceneKind.HEAVY_SHOWERS, null, 3, 160.0, 200.0, 112.0, 1.0f),
    HURRICANE_3(VariantFamily.TROPICAL, "Ouragan cat. 3", SceneKind.HEAVY_SHOWERS, null, 3, 190.0, 235.0, 115.0, 1.0f),
    HURRICANE_4(VariantFamily.TROPICAL, "Ouragan cat. 4", SceneKind.HEAVY_SHOWERS, null, 3, 225.0, 275.0, 118.0, 1.0f),
    HURRICANE_5(VariantFamily.TROPICAL, "Ouragan cat. 5", SceneKind.HEAVY_SHOWERS, null, 3, 265.0, 320.0, 120.0, 1.0f),

    // Chaud
    MILD(VariantFamily.HOT, "Doux", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 0, 8.0, 14.0, 210.0, 0.22f),
    WARM(VariantFamily.HOT, "Tiède", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 0, 10.0, 16.0, 200.0, 0.14f),
    HEAT(VariantFamily.HOT, "Chaleur", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 1, 10.0, 18.0, 180.0, 0.08f),
    SWELTERING_HEAT(VariantFamily.HOT, "Chaleur étouffante", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 2, 7.0, 12.0, 175.0, 0.18f),
    HEAT_WAVE(VariantFamily.HOT, "Canicule", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 3, 9.0, 16.0, 160.0, 0.06f),
    TORRID(VariantFamily.HOT, "Torride", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 3, 14.0, 24.0, 150.0, 0.02f),

    // Sec
    DROUGHT(VariantFamily.DRY, "Sécheresse", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 3, 12.0, 20.0, 130.0, 0.05f),
    ARID(VariantFamily.DRY, "Aridité", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 2, 16.0, 26.0, 120.0, 0.08f),

    // Froid
    COOL(VariantFamily.COLD, "Frais", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 12.0, 20.0, 320.0, 0.36f),
    CHILLY(VariantFamily.COLD, "Frisquet", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 18.0, 28.0, 340.0, 0.42f),
    FREEZING_COLD(VariantFamily.COLD, "Glacial", SceneKind.CLEAR_DAY, TimeOfDay.DAY, 2, 24.0, 38.0, 15.0, 0.25f),
    FROST(VariantFamily.COLD, "Gel", SceneKind.CLEAR_DAY, TimeOfDay.DAWN, 2, 6.0, 10.0, 10.0, 0.12f),
    HOAR_FROST(VariantFamily.COLD, "Gelée blanche", SceneKind.CLEAR_DAWN_DUSK, TimeOfDay.DAWN, 2, 4.0, 7.0, 15.0, 0.15f),
    HARD_FROST(VariantFamily.COLD, "Gel fort", SceneKind.CLEAR_DAY, TimeOfDay.DAWN, 3, 10.0, 16.0, 20.0, 0.18f),
    COLD_WAVE(VariantFamily.COLD, "Vague de froid", SceneKind.CLOUDY, TimeOfDay.DAY, 3, 28.0, 44.0, 25.0, 0.52f),

    // Humide
    MUGGY(VariantFamily.HUMID, "Moite", SceneKind.CLOUDY, TimeOfDay.DAY, 1, 7.0, 12.0, 210.0, 0.65f),
    STIFLING(VariantFamily.HUMID, "Étouffant", SceneKind.CLOUDY, TimeOfDay.DAY, 2, 5.0, 9.0, 195.0, 0.72f),
    SATURATED(VariantFamily.HUMID, "Saturé", SceneKind.FOG, TimeOfDay.DAY, 3, 4.0, 8.0, 220.0, 0.88f),

    // Tornade
    FUNNEL_CLOUD(VariantFamily.TORNADO, "Tuba", SceneKind.THUNDERSTORM, TimeOfDay.DAY, 1, 38.0, 62.0, 235.0, 0.96f),
    WATERSPOUT(VariantFamily.TORNADO, "Trombe", SceneKind.THUNDERSTORM, TimeOfDay.DAY, 2, 52.0, 82.0, 250.0, 0.92f),
    WEAK_TORNADO(VariantFamily.TORNADO, "Tornade faible", SceneKind.THUNDERSTORM, TimeOfDay.DAY, 2, 76.0, 110.0, 240.0, 1.0f),
    VIOLENT_TORNADO(VariantFamily.TORNADO, "Tornade violente", SceneKind.THUNDERSTORM, TimeOfDay.DAY, 3, 128.0, 175.0, 245.0, 1.0f),
    MULTIPLE_TORNADOES(VariantFamily.TORNADO, "Tornades multiples", SceneKind.THUNDERSTORM, TimeOfDay.DAY, 3, 115.0, 160.0, 242.0, 1.0f);

    /** Catégorie Saffir-Simpson (1..5) pour les ouragans, sinon 0. */
    val hurricaneCategory: Int
        get() = when (this) {
            HURRICANE_1 -> 1
            HURRICANE_2 -> 2
            HURRICANE_3 -> 3
            HURRICANE_4 -> 4
            HURRICANE_5 -> 5
            else -> 0
        }

    /** Construit une scène démo cohérente pour prévisualiser immédiatement cette variante. */
    fun toDemoScene(
        fallbackTimeOfDay: TimeOfDay = TimeOfDay.DAY,
        extraPhenomena: Set<ScenePhenomenon> = emptySet()
    ): WeatherScene {
        val resolvedTime = preferredTimeOfDay ?: fallbackTimeOfDay
        val resolvedKind = when (baseKind) {
            SceneKind.CLEAR_DAY -> when (resolvedTime) {
                TimeOfDay.NIGHT -> SceneKind.CLEAR_NIGHT
                TimeOfDay.DAWN, TimeOfDay.DUSK -> SceneKind.CLEAR_DAWN_DUSK
                TimeOfDay.DAY -> SceneKind.CLEAR_DAY
            }
            else -> baseKind
        }
        val dryIntensity = when (this) {
            DROUGHT -> 0.85f
            ARID -> 0.55f
            else -> 0f
        }
        val inferredPhenomena = buildSet {
            addAll(extraPhenomena)
            if (this@WeatherVariant == VEILED) add(ScenePhenomenon.SOLAR_HALO)
        }
        return WeatherScene(
            kind = resolvedKind,
            timeOfDay = resolvedTime,
            intensity = defaultIntensity,
            windSpeedKmh = defaultWindSpeedKmh,
            windDirectionDeg = defaultWindDirectionDeg,
            cloudCoverage = defaultCloudCoverage,
            variant = this,
            windGustsKmh = defaultWindGustsKmh,
            dryIntensity = dryIntensity,
            phenomena = inferredPhenomena
        )
    }

    companion object {
        fun byFamily(family: VariantFamily): List<WeatherVariant> =
            entries.filter { it.family == family }
    }
}
