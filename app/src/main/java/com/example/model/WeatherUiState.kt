package com.example.model

/**
 * État météo d'une ville individuelle dans le carrousel principal.
 */
data class CityWeatherState(
    val city: City,
    val snapshot: WeatherSnapshot? = null,
    val alertsCache: CityAlertsCache? = null,
    val isLoading: Boolean = false,
    val isOfflineCached: Boolean = false,
    val errorMessage: String? = null
)

/**
 * État de recherche de villes via l'API geocoding Open-Meteo.
 */
data class SearchUiState(
    val query: String = "",
    val results: List<City> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null
)

enum class MetricDetailType(val labelFr: String) {
    TEMPERATURE("Température & ressenti"),
    WIND("Vent & rafales"),
    HUMIDITY("Humidité & point de rosée"),
    PRESSURE("Pression & tendance"),
    UV("Indice UV & conseils"),
    PRECIPITATION("Précipitations"),
    SUN_MOON("Soleil"),
    MOON("Lune"),
    AIR_QUALITY("Qualité de l'air"),
    HOURLY("Prévisions 48 h"),
    DAILY("Prévisions 10 jours")
}

/**
 * État unique de l'écran principal (Single Source of Truth).
 */
data class WeatherUiState(
    val cities: List<City> = listOf(City.DEFAULT_PAU),
    val selectedCityIndex: Int = 0,
    val weatherByCityId: Map<String, CityWeatherState> = emptyMap(),
    val preferences: AppPreferences = AppPreferences(),
    val wallpaperPreferences: WallpaperPreferences = WallpaperPreferences(),
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val bannerMessage: String? = null,
    val searchState: SearchUiState = SearchUiState(),
    val isSearchSheetOpen: Boolean = false,
    val isFavoritesSheetOpen: Boolean = false,
    val isSettingsSheetOpen: Boolean = false,
    val selectedAlertForDetail: WeatherAlert? = null,
    val selectedMetricDetail: MetricDetailType? = null,
    val dismissedUnreachableSources: Set<AlertSource> = emptySet(),
    val transientPreviewCity: City? = null
) {
    val activeCity: City
        get() = transientPreviewCity
            ?: cities.getOrNull(selectedCityIndex)
            ?: cities.firstOrNull()
            ?: City.DEFAULT_PAU

    val activeWeather: CityWeatherState
        get() = weatherByCityId[activeCity.id] ?: CityWeatherState(city = activeCity)

    val effectiveAnimationsEnabled: Boolean
        get() = preferences.animationsEnabled && !isPowerSaveMode
}
