package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveCategory
import com.example.model.FestiveEvent
import com.example.model.ForcedNightStyle
import com.example.model.ManualPalettePreset
import com.example.model.MoonPhase
import com.example.model.ParticleIntensity
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperOverlayMode
import com.example.model.WallpaperPreferences
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.meteoDataStore: DataStore<Preferences> by preferencesDataStore(name = "meteo_local_store")

/**
 * Stockage local strictement privé à l'appareil :
 * - préférences (°C/°F, km/h ou m/s, ville par défaut, animations)
 * - préférences du fond d'écran animé système
 * - liste des villes favorites
 * - dernier cache météo réussi par ville (pour affichage hors ligne et fond d'écran)
 */
class LocalMeteoStore(
    private val context: Context,
    private val moshi: Moshi
) {
    private val tempUnitKey = stringPreferencesKey("pref_temp_unit")
    private val windUnitKey = stringPreferencesKey("pref_wind_unit")
    private val defaultCityIdKey = stringPreferencesKey("pref_default_city_id")
    private val animationsEnabledKey = booleanPreferencesKey("pref_animations_enabled")
    private val disasterEffectsEnabledKey = booleanPreferencesKey("pref_disaster_effects_enabled")
    private val demoDisasterEnabledKey = booleanPreferencesKey("pref_demo_disaster_enabled")
    private val demoDisasterPhenomenonKey = stringPreferencesKey("pref_demo_disaster_phenomenon")
    private val demoDisasterSeverityKey = stringPreferencesKey("pref_demo_disaster_severity")
    private val demoVariantNameKey = stringPreferencesKey("pref_demo_weather_variant")
    private val demoPhenomenaKey = stringPreferencesKey("pref_demo_phenomena")
    private val demoMoonPhaseKey = stringPreferencesKey("pref_demo_moon_phase")
    private val demoPrecipitationMmHKey = doublePreferencesKey("pref_demo_precipitation_mmh")
    private val demoForceNightKey = booleanPreferencesKey("pref_demo_force_night")
    private val citiesJsonKey = stringPreferencesKey("saved_cities_json")

    // Clés dédiées au fond d'écran animé (Live Wallpaper)
    private val wpCityOverrideKey = stringPreferencesKey("wp_city_override")
    private val wpAnimationsEnabledKey = booleanPreferencesKey("wp_animations_enabled")
    private val wpShowInfoKey = booleanPreferencesKey("wp_show_discreet_info")
    private val wpShowAlertsKey = booleanPreferencesKey("wp_show_alerts")
    private val wpShowDisasterEffectsKey = booleanPreferencesKey("wp_show_disaster_effects")
    private val wpParticleIntensityKey = stringPreferencesKey("wp_particle_intensity")
    private val wpHoldNightUntilWakeKey = booleanPreferencesKey("wp_hold_night_until_wake")
    private val wpWakeHourWeekdayKey = intPreferencesKey("wp_wake_hour_weekday")
    private val wpWakeMinuteWeekdayKey = intPreferencesKey("wp_wake_minute_weekday")
    private val wpWakeDifferentWeekendKey = booleanPreferencesKey("wp_wake_different_weekend")
    private val wpWakeHourWeekendKey = intPreferencesKey("wp_wake_hour_weekend")
    private val wpWakeMinuteWeekendKey = intPreferencesKey("wp_wake_minute_weekend")
    private val wpApplyNightHoldToAppKey = booleanPreferencesKey("wp_apply_night_hold_to_app")
    private val wpForceNightOnDndKey = booleanPreferencesKey("wp_force_night_on_dnd")
    private val wpForceNightOnSilentKey = booleanPreferencesKey("wp_force_night_on_silent")
    private val wpForceNightOnBedtimeKey = booleanPreferencesKey("wp_force_night_on_bedtime")
    private val wpOverlayModeKey = stringPreferencesKey("wp_overlay_mode")
    private val wpColorSourceKey = stringPreferencesKey("wp_color_source")
    private val wpManualPaletteKey = stringPreferencesKey("wp_manual_palette")
    private val wpPaletteIntensityKey = floatPreferencesKey("wp_palette_intensity")
    private val wpApplyPaletteToAppKey = booleanPreferencesKey("wp_apply_palette_to_app")
    private val wpApplyPaletteToWidgetKey = booleanPreferencesKey("wp_apply_palette_to_widget")
    private val wpForcedNightStyleKey = stringPreferencesKey("wp_forced_night_style")
    private val wpFestiveEnabledKey = booleanPreferencesKey("wp_festive_enabled")
    private val wpFestiveCategoriesKey = stringPreferencesKey("wp_festive_categories")
    private val wpBirthdayMonthKey = intPreferencesKey("wp_birthday_month")
    private val wpBirthdayDayKey = intPreferencesKey("wp_birthday_day")
    private val wpDemoFestiveEventKey = stringPreferencesKey("wp_demo_festive_event")
    private val wpCustomPrimaryKey = intPreferencesKey("wp_custom_primary_argb")
    private val wpCustomSecondaryKey = intPreferencesKey("wp_custom_secondary_argb")
    private val wpCustomTertiaryKey = intPreferencesKey("wp_custom_tertiary_argb")
    private val wpStaticIconPaletteKey = stringPreferencesKey("wp_static_icon_palette")
    private val dismissedUnreachableSourcesKey = stringPreferencesKey("pref_dismissed_unreachable_sources")

    private val cachePrefix = "weather_cache_"
    private val alertsCachePrefix = "alerts_cache_"

    private val citiesListType = Types.newParameterizedType(List::class.java, City::class.java)
    private val citiesAdapter = moshi.adapter<List<City>>(citiesListType)
    private val snapshotAdapter = moshi.adapter(WeatherSnapshot::class.java)
    private val alertsCacheAdapter = moshi.adapter(CityAlertsCache::class.java)

    val preferencesFlow: Flow<AppPreferences> = context.meteoDataStore.data.map { prefs ->
        val tempUnit = prefs[tempUnitKey]?.let {
            runCatching { TemperatureUnit.valueOf(it) }.getOrNull()
        } ?: TemperatureUnit.CELSIUS

        val windUnit = prefs[windUnitKey]?.let {
            runCatching { WindSpeedUnit.valueOf(it) }.getOrNull()
        } ?: WindSpeedUnit.KMH

        val demoEnabled = prefs[demoDisasterEnabledKey] ?: false
        val demoDisaster = if (demoEnabled) {
            val phenomenon = prefs[demoDisasterPhenomenonKey]?.let {
                runCatching { AlertPhenomenon.valueOf(it) }.getOrNull()
            } ?: AlertPhenomenon.FLOOD
            val severity = prefs[demoDisasterSeverityKey]?.let {
                runCatching { AlertSeverity.valueOf(it) }.getOrNull()
            } ?: AlertSeverity.ORANGE
            DemoDisasterConfig(phenomenon = phenomenon, severity = severity)
        } else {
            null
        }

        val demoVariant = prefs[demoVariantNameKey]?.takeIf { it.isNotBlank() }?.let {
            runCatching { WeatherVariant.valueOf(it) }.getOrNull()
        }
        val demoPhenomena = prefs[demoPhenomenaKey]
            ?.split(",")
            ?.mapNotNull { token ->
                val clean = token.trim()
                if (clean.isEmpty()) null else runCatching { ScenePhenomenon.valueOf(clean) }.getOrNull()
            }
            ?.toSet()
            ?: emptySet()

        val demoMoonPhase = prefs[demoMoonPhaseKey]?.takeIf { it.isNotBlank() }?.let {
            runCatching { MoonPhase.valueOf(it) }.getOrNull()
        }

        AppPreferences(
            temperatureUnit = tempUnit,
            windSpeedUnit = windUnit,
            defaultCityId = prefs[defaultCityIdKey] ?: City.PAU_ID,
            animationsEnabled = prefs[animationsEnabledKey] ?: true,
            disasterEffectsEnabled = prefs[disasterEffectsEnabledKey] ?: true,
            demoDisaster = demoDisaster,
            demoWeatherVariant = demoVariant,
            demoPhenomena = demoPhenomena,
            demoMoonPhase = demoMoonPhase,
            demoPrecipitationMmH = prefs[demoPrecipitationMmHKey],
            demoForceNight = prefs[demoForceNightKey] ?: false
        )
    }

    val wallpaperPreferencesFlow: Flow<WallpaperPreferences> = context.meteoDataStore.data.map { prefs ->
        val intensity = prefs[wpParticleIntensityKey]?.let {
            runCatching { ParticleIntensity.valueOf(it) }.getOrNull()
        } ?: ParticleIntensity.NORMAL
        val overlayMode = prefs[wpOverlayModeKey]?.let {
            runCatching { WallpaperOverlayMode.valueOf(it) }.getOrNull()
        } ?: WallpaperOverlayMode.DEFAULT
        val colorSource = prefs[wpColorSourceKey]?.let {
            runCatching { WallpaperColorSource.valueOf(it) }.getOrNull()
        } ?: WallpaperColorSource.WEATHER_DEFAULT
        val manualPalette = prefs[wpManualPaletteKey]?.let {
            runCatching { ManualPalettePreset.valueOf(it) }.getOrNull()
        } ?: ManualPalettePreset.OCEAN
        val forcedNightStyle = prefs[wpForcedNightStyleKey]?.let {
            runCatching { ForcedNightStyle.valueOf(it) }.getOrNull()
        } ?: ForcedNightStyle.WEATHER_NIGHT
        val festiveCatsRaw = prefs[wpFestiveCategoriesKey]
        val enabledFestiveCats = if (festiveCatsRaw == null) {
            FestiveCategory.entries.toSet()
        } else if (festiveCatsRaw.isBlank()) {
            emptySet()
        } else {
            festiveCatsRaw.split(",").mapNotNull { token ->
                runCatching { FestiveCategory.valueOf(token.trim()) }.getOrNull()
            }.toSet()
        }
        val demoFestive = prefs[wpDemoFestiveEventKey]?.takeIf { it.isNotBlank() }?.let {
            runCatching { FestiveEvent.valueOf(it) }.getOrNull()
        }
        val legacyQuiet = prefs[wpForceNightOnDndKey] ?: false

        WallpaperPreferences(
            cityIdOverride = prefs[wpCityOverrideKey]?.takeIf { it.isNotBlank() },
            animationsEnabled = prefs[wpAnimationsEnabledKey] ?: true,
            showDiscreetInfo = prefs[wpShowInfoKey] ?: false,
            showAlerts = prefs[wpShowAlertsKey] ?: true,
            showDisasterEffects = prefs[wpShowDisasterEffectsKey] ?: true,
            particleIntensity = intensity,
            holdNightUntilWake = prefs[wpHoldNightUntilWakeKey] ?: false,
            wakeHourWeekday = (prefs[wpWakeHourWeekdayKey] ?: 7).coerceIn(0, 23),
            wakeMinuteWeekday = (prefs[wpWakeMinuteWeekdayKey] ?: 0).coerceIn(0, 59),
            wakeDifferentWeekend = prefs[wpWakeDifferentWeekendKey] ?: false,
            wakeHourWeekend = (prefs[wpWakeHourWeekendKey] ?: 9).coerceIn(0, 23),
            wakeMinuteWeekend = (prefs[wpWakeMinuteWeekendKey] ?: 0).coerceIn(0, 59),
            applyNightHoldToApp = prefs[wpApplyNightHoldToAppKey] ?: false,
            forceNightOnDnd = legacyQuiet,
            forceNightOnSilent = prefs[wpForceNightOnSilentKey] ?: legacyQuiet,
            forceNightOnBedtime = prefs[wpForceNightOnBedtimeKey] ?: legacyQuiet,
            overlayMode = overlayMode,
            colorSource = colorSource,
            manualPalettePreset = manualPalette,
            paletteIntensity = (prefs[wpPaletteIntensityKey] ?: 0.45f).coerceIn(0f, 1f),
            applyPaletteToApp = prefs[wpApplyPaletteToAppKey] ?: true,
            applyPaletteToWidget = prefs[wpApplyPaletteToWidgetKey] ?: true,
            customPrimaryArgb = prefs[wpCustomPrimaryKey] ?: ManualPalettePreset.OCEAN.primaryArgb,
            customSecondaryArgb = prefs[wpCustomSecondaryKey] ?: ManualPalettePreset.OCEAN.secondaryArgb,
            customTertiaryArgb = prefs[wpCustomTertiaryKey] ?: ManualPalettePreset.OCEAN.tertiaryArgb,
            staticIconPaletteId = prefs[wpStaticIconPaletteKey] ?: com.example.model.AppIconPalette.OCEAN.name,
            forcedNightStyle = forcedNightStyle,
            festiveEnabled = prefs[wpFestiveEnabledKey] ?: true,
            enabledFestiveCategories = enabledFestiveCats,
            birthdayMonth = prefs[wpBirthdayMonthKey]?.takeIf { it in 1..12 },
            birthdayDay = prefs[wpBirthdayDayKey]?.takeIf { it in 1..31 },
            demoFestiveEvent = demoFestive
        )
    }

    val citiesFlow: Flow<List<City>> = context.meteoDataStore.data.map { prefs ->
        val raw = prefs[citiesJsonKey]
        val parsed = if (raw.isNullOrBlank()) null else runCatching { citiesAdapter.fromJson(raw) }.getOrNull()
        if (parsed.isNullOrEmpty()) listOf(City.DEFAULT_PAU) else parsed
    }

    val dismissedUnreachableSourcesFlow: Flow<Set<AlertSource>> = context.meteoDataStore.data.map { prefs ->
        val raw = prefs[dismissedUnreachableSourcesKey] ?: return@map emptySet()
        raw.split(",").mapNotNull { token ->
            val clean = token.trim()
            if (clean.isEmpty()) null else runCatching { AlertSource.valueOf(clean) }.getOrNull()
        }.toSet()
    }

    suspend fun saveDismissedUnreachableSources(sources: Set<AlertSource>) {
        context.meteoDataStore.edit { prefs ->
            if (sources.isEmpty()) {
                prefs.remove(dismissedUnreachableSourcesKey)
            } else {
                prefs[dismissedUnreachableSourcesKey] = sources.joinToString(",") { it.name }
            }
        }
    }

    suspend fun savePreferences(preferences: AppPreferences) {
        context.meteoDataStore.edit { prefs ->
            prefs[tempUnitKey] = preferences.temperatureUnit.name
            prefs[windUnitKey] = preferences.windSpeedUnit.name
            prefs[defaultCityIdKey] = preferences.defaultCityId
            prefs[animationsEnabledKey] = preferences.animationsEnabled
            prefs[disasterEffectsEnabledKey] = preferences.disasterEffectsEnabled
            val demo = preferences.demoDisaster
            if (demo == null) {
                prefs[demoDisasterEnabledKey] = false
            } else {
                prefs[demoDisasterEnabledKey] = true
                prefs[demoDisasterPhenomenonKey] = demo.phenomenon.name
                prefs[demoDisasterSeverityKey] = demo.severity.name
            }
            val variant = preferences.demoWeatherVariant
            if (variant == null) {
                prefs.remove(demoVariantNameKey)
            } else {
                prefs[demoVariantNameKey] = variant.name
            }
            if (preferences.demoPhenomena.isEmpty()) {
                prefs.remove(demoPhenomenaKey)
            } else {
                prefs[demoPhenomenaKey] = preferences.demoPhenomena.joinToString(",") { it.name }
            }
            val moonPhase = preferences.demoMoonPhase
            if (moonPhase == null) {
                prefs.remove(demoMoonPhaseKey)
            } else {
                prefs[demoMoonPhaseKey] = moonPhase.name
            }
            val demoPrecip = preferences.demoPrecipitationMmH
            if (demoPrecip == null) {
                prefs.remove(demoPrecipitationMmHKey)
            } else {
                prefs[demoPrecipitationMmHKey] = demoPrecip.coerceAtLeast(0.0)
            }
            prefs[demoForceNightKey] = preferences.demoForceNight
        }
    }

    suspend fun saveWallpaperPreferences(preferences: WallpaperPreferences) {
        context.meteoDataStore.edit { prefs ->
            if (preferences.cityIdOverride.isNullOrBlank()) {
                prefs.remove(wpCityOverrideKey)
            } else {
                prefs[wpCityOverrideKey] = preferences.cityIdOverride
            }
            prefs[wpAnimationsEnabledKey] = preferences.animationsEnabled
            prefs[wpShowInfoKey] = preferences.showDiscreetInfo
            prefs[wpShowAlertsKey] = preferences.showAlerts
            prefs[wpShowDisasterEffectsKey] = preferences.showDisasterEffects
            prefs[wpParticleIntensityKey] = preferences.particleIntensity.name
            prefs[wpHoldNightUntilWakeKey] = preferences.holdNightUntilWake
            prefs[wpWakeHourWeekdayKey] = preferences.wakeHourWeekday.coerceIn(0, 23)
            prefs[wpWakeMinuteWeekdayKey] = preferences.wakeMinuteWeekday.coerceIn(0, 59)
            prefs[wpWakeDifferentWeekendKey] = preferences.wakeDifferentWeekend
            prefs[wpWakeHourWeekendKey] = preferences.wakeHourWeekend.coerceIn(0, 23)
            prefs[wpWakeMinuteWeekendKey] = preferences.wakeMinuteWeekend.coerceIn(0, 59)
            prefs[wpApplyNightHoldToAppKey] = preferences.applyNightHoldToApp
            prefs[wpForceNightOnDndKey] = preferences.forceNightOnDnd
            prefs[wpForceNightOnSilentKey] = preferences.forceNightOnSilent
            prefs[wpForceNightOnBedtimeKey] = preferences.forceNightOnBedtime
            prefs[wpOverlayModeKey] = preferences.overlayMode.name
            prefs[wpColorSourceKey] = preferences.colorSource.name
            prefs[wpManualPaletteKey] = preferences.manualPalettePreset.name
            prefs[wpPaletteIntensityKey] = preferences.paletteIntensity.coerceIn(0f, 1f)
            prefs[wpApplyPaletteToAppKey] = preferences.applyPaletteToApp
            prefs[wpApplyPaletteToWidgetKey] = preferences.applyPaletteToWidget
            prefs[wpCustomPrimaryKey] = preferences.customPrimaryArgb
            prefs[wpCustomSecondaryKey] = preferences.customSecondaryArgb
            prefs[wpCustomTertiaryKey] = preferences.customTertiaryArgb
            prefs[wpStaticIconPaletteKey] = preferences.staticIconPaletteId
            prefs[wpForcedNightStyleKey] = preferences.forcedNightStyle.name
            prefs[wpFestiveEnabledKey] = preferences.festiveEnabled
            prefs[wpFestiveCategoriesKey] = preferences.enabledFestiveCategories.joinToString(",") { it.name }
            if (preferences.birthdayMonth != null && preferences.birthdayDay != null) {
                prefs[wpBirthdayMonthKey] = preferences.birthdayMonth.coerceIn(1, 12)
                prefs[wpBirthdayDayKey] = preferences.birthdayDay.coerceIn(1, 31)
            } else {
                prefs.remove(wpBirthdayMonthKey)
                prefs.remove(wpBirthdayDayKey)
            }
            val demoFestive = preferences.demoFestiveEvent
            if (demoFestive == null) {
                prefs.remove(wpDemoFestiveEventKey)
            } else {
                prefs[wpDemoFestiveEventKey] = demoFestive.name
            }
        }
    }

    suspend fun saveCities(cities: List<City>) {
        val safeList = if (cities.isEmpty()) listOf(City.DEFAULT_PAU) else cities
        context.meteoDataStore.edit { prefs ->
            prefs[citiesJsonKey] = citiesAdapter.toJson(safeList)
        }
    }

    suspend fun saveSnapshot(snapshot: WeatherSnapshot) {
        val key = stringPreferencesKey("$cachePrefix${snapshot.cityId}")
        context.meteoDataStore.edit { prefs ->
            prefs[key] = snapshotAdapter.toJson(snapshot)
        }
    }

    suspend fun readSnapshot(cityId: String): WeatherSnapshot? {
        val key = stringPreferencesKey("$cachePrefix$cityId")
        val raw = context.meteoDataStore.data.first()[key] ?: return null
        return runCatching { snapshotAdapter.fromJson(raw) }.getOrNull()
    }

    /** Flux réactif du dernier snapshot météo enregistré pour [cityId]. */
    fun snapshotFlow(cityId: String): Flow<WeatherSnapshot?> {
        val key = stringPreferencesKey("$cachePrefix$cityId")
        return context.meteoDataStore.data.map { prefs ->
            val raw = prefs[key] ?: return@map null
            runCatching { snapshotAdapter.fromJson(raw) }.getOrNull()
        }
    }

    suspend fun saveAlertsCache(cache: CityAlertsCache) {
        val key = stringPreferencesKey("$alertsCachePrefix${cache.cityId}")
        context.meteoDataStore.edit { prefs ->
            prefs[key] = alertsCacheAdapter.toJson(cache)
        }
    }

    suspend fun readAlertsCache(cityId: String): CityAlertsCache? {
        val key = stringPreferencesKey("$alertsCachePrefix$cityId")
        val raw = context.meteoDataStore.data.first()[key] ?: return null
        return runCatching { alertsCacheAdapter.fromJson(raw) }.getOrNull()
    }

    /** Flux réactif des alertes en cache pour [cityId]. */
    fun alertsCacheFlow(cityId: String): Flow<CityAlertsCache?> {
        val key = stringPreferencesKey("$alertsCachePrefix$cityId")
        return context.meteoDataStore.data.map { prefs ->
            val raw = prefs[key] ?: return@map null
            runCatching { alertsCacheAdapter.fromJson(raw) }.getOrNull()
        }
    }

    suspend fun removeSnapshot(cityId: String) {
        val weatherKey = stringPreferencesKey("$cachePrefix$cityId")
        val alertsKey = stringPreferencesKey("$alertsCachePrefix$cityId")
        context.meteoDataStore.edit { prefs ->
            prefs.remove(weatherKey)
            prefs.remove(alertsKey)
        }
    }

    /** Retourne la ville effectivement suivie par le fond d'écran animé. */
    suspend fun resolveWallpaperCity(): City {
        val wpPrefs = wallpaperPreferencesFlow.first()
        val appPrefs = preferencesFlow.first()
        val cities = citiesFlow.first()
        val targetId = wpPrefs.cityIdOverride ?: appPrefs.defaultCityId
        return cities.firstOrNull { it.id == targetId }
            ?: cities.firstOrNull { it.id == appPrefs.defaultCityId }
            ?: cities.firstOrNull()
            ?: City.DEFAULT_PAU
    }
}
