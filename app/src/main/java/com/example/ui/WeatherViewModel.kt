package com.example.ui

import android.app.Application
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalMeteoStore
import com.example.data.local.LocationHelper
import com.example.data.remote.OpenMeteoClient
import com.example.data.repository.WeatherLoadResult
import com.example.data.repository.WeatherRepository
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.CityWeatherState
import com.example.model.SearchUiState
import com.example.model.TemperatureUnit
import com.example.model.WeatherAlert
import com.example.model.WeatherUiState
import com.example.model.WindSpeedUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel principal exposant un état unique [WeatherUiState].
 * Toute la logique réseau, cache, géolocalisation et préférences reste hors des composables.
 */
class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val client = OpenMeteoClient()
    private val store = LocalMeteoStore(application, client.moshi)
    private val repository = WeatherRepository(client, store)
    private val locationHelper = LocationHelper(application)

    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        refreshPowerSaveState()
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            val savedCities = repository.citiesFlow.first()
            val defaultIdx = savedCities.indexOfFirst { it.id == prefs.defaultCityId }.coerceAtLeast(0)

            // Précharge immédiatement le cache local de chaque ville pour éviter tout écran vide.
            val cachedStates = savedCities.associate { city ->
                val cached = repository.loadCachedWeather(city.id)
                val cachedAlerts = repository.loadCachedAlerts(city.id)
                city.id to CityWeatherState(
                    city = city,
                    snapshot = cached,
                    alertsCache = cachedAlerts,
                    isLoading = cached == null,
                    isOfflineCached = cached != null
                )
            }

            _uiState.update {
                it.copy(
                    cities = savedCities,
                    selectedCityIndex = defaultIdx,
                    preferences = prefs,
                    weatherByCityId = cachedStates
                )
            }

            // Rafraîchit la ville active en priorité puis les autres favorites en arrière-plan.
            val active = savedCities.getOrNull(defaultIdx)
            if (active != null) {
                fetchCityWeather(active, isPullRefresh = false)
            }
            savedCities.forEachIndexed { idx, city ->
                if (idx != defaultIdx) {
                    launch { fetchCityWeather(city, isPullRefresh = false) }
                }
            }
        }
    }

    fun refreshPowerSaveState() {
        val powerManager = getApplication<Application>().getSystemService(PowerManager::class.java)
        val powerSave = powerManager?.isPowerSaveMode == true
        _uiState.update { it.copy(isPowerSaveMode = powerSave) }
    }

    fun hasLocationPermission(): Boolean = locationHelper.hasLocationPermission()

    fun onPageSelected(index: Int) {
        val cities = _uiState.value.cities
        if (index !in cities.indices) return
        _uiState.update { it.copy(selectedCityIndex = index) }
        val city = cities[index]
        val state = _uiState.value.weatherByCityId[city.id]
        if (state?.snapshot == null && state?.isLoading != true) {
            viewModelScope.launch { fetchCityWeather(city, isPullRefresh = false) }
        }
    }

    fun refreshActiveCity() {
        val city = _uiState.value.activeCity
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, bannerMessage = null) }
            fetchCityWeather(city, isPullRefresh = true)
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    fun retryCity(city: City) {
        viewModelScope.launch {
            fetchCityWeather(city, isPullRefresh = false)
        }
    }

    private suspend fun fetchCityWeather(city: City, isPullRefresh: Boolean) {
        // Lance la récupération des alertes en parallèle sans retarder l'affichage météo
        viewModelScope.launch {
            val alertsCache = repository.fetchAlerts(city)
            _uiState.update { state ->
                val entry = state.weatherByCityId[city.id] ?: CityWeatherState(city = city)
                state.copy(
                    weatherByCityId = state.weatherByCityId + (city.id to entry.copy(alertsCache = alertsCache))
                )
            }
        }

        _uiState.update { state ->
            val currentEntry = state.weatherByCityId[city.id] ?: CityWeatherState(city = city)
            state.copy(
                weatherByCityId = state.weatherByCityId + (city.id to currentEntry.copy(
                    city = city,
                    isLoading = !isPullRefresh && currentEntry.snapshot == null,
                    errorMessage = null
                ))
            )
        }

        val updatedEntry = when (val result = repository.fetchWeather(city)) {
            is WeatherLoadResult.Fresh -> CityWeatherState(
                city = city,
                snapshot = result.snapshot,
                alertsCache = _uiState.value.weatherByCityId[city.id]?.alertsCache,
                isLoading = false,
                isOfflineCached = false,
                errorMessage = null
            )

            is WeatherLoadResult.CachedFallback -> CityWeatherState(
                city = city,
                snapshot = result.snapshot,
                alertsCache = _uiState.value.weatherByCityId[city.id]?.alertsCache,
                isLoading = false,
                isOfflineCached = true,
                errorMessage = result.errorMessage
            )

            is WeatherLoadResult.Failure -> CityWeatherState(
                city = city,
                snapshot = null,
                alertsCache = _uiState.value.weatherByCityId[city.id]?.alertsCache,
                isLoading = false,
                isOfflineCached = false,
                errorMessage = result.errorMessage
            )
        }

        _uiState.update { state ->
            val latestAlerts: CityAlertsCache? = state.weatherByCityId[city.id]?.alertsCache ?: updatedEntry.alertsCache
            state.copy(
                weatherByCityId = state.weatherByCityId + (city.id to updatedEntry.copy(alertsCache = latestAlerts))
            )
        }
    }

    fun onLocationPermissionDenied() {
        _uiState.update {
            it.copy(
                isLocating = false,
                bannerMessage = "Accès à la position refusé. Affichage de ${it.activeCity.name}."
            )
        }
    }

    fun fetchCurrentLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, bannerMessage = null) }
            val gpsCity = locationHelper.fetchFreshLocationCity()
            if (gpsCity == null) {
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        bannerMessage = "Position actuelle introuvable. Réessayez plus tard."
                    )
                }
                return@launch
            }

            val updatedCities = buildList {
                add(gpsCity)
                addAll(_uiState.value.cities.filterNot { it.isCurrentLocation || it.id == gpsCity.id })
            }
            repository.saveCities(updatedCities)

            val cached = repository.loadCachedWeather(gpsCity.id)
            _uiState.update { state ->
                state.copy(
                    cities = updatedCities,
                    selectedCityIndex = 0,
                    isLocating = false,
                    weatherByCityId = state.weatherByCityId + (gpsCity.id to CityWeatherState(
                        city = gpsCity,
                        snapshot = cached,
                        isLoading = cached == null,
                        isOfflineCached = cached != null
                    ))
                )
            }
            fetchCityWeather(gpsCity, isPullRefresh = false)
        }
    }

    // --- Recherche de ville ---
    fun openSearchSheet() {
        _uiState.update {
            it.copy(
                isSearchSheetOpen = true,
                searchState = SearchUiState()
            )
        }
    }

    fun closeSearchSheet() {
        searchJob?.cancel()
        _uiState.update { it.copy(isSearchSheetOpen = false) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchState = it.searchState.copy(query = query, errorMessage = null)) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update {
                it.copy(searchState = it.searchState.copy(results = emptyList(), isSearching = false))
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(320L)
            _uiState.update { it.copy(searchState = it.searchState.copy(isSearching = true)) }
            val result = repository.searchCities(query)
            result.fold(
                onSuccess = { cities ->
                    _uiState.update {
                        it.copy(
                            searchState = it.searchState.copy(
                                results = cities,
                                isSearching = false,
                                errorMessage = if (cities.isEmpty()) "Aucune ville trouvée pour « $query »." else null
                            )
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            searchState = it.searchState.copy(
                                isSearching = false,
                                errorMessage = error.message ?: "Erreur lors de la recherche."
                            )
                        )
                    }
                }
            )
        }
    }

    fun addAndSelectCity(city: City) {
        viewModelScope.launch {
            val currentList = _uiState.value.cities
            val existingIdx = currentList.indexOfFirst { it.id == city.id }
            val newList: List<City>
            val targetIdx: Int
            if (existingIdx >= 0) {
                newList = currentList
                targetIdx = existingIdx
            } else {
                newList = currentList + city
                targetIdx = newList.lastIndex
                repository.saveCities(newList)
            }

            _uiState.update {
                it.copy(
                    cities = newList,
                    selectedCityIndex = targetIdx,
                    isSearchSheetOpen = false
                )
            }
            fetchCityWeather(city, isPullRefresh = false)
        }
    }

    // --- Favoris ---
    fun openFavoritesSheet() {
        _uiState.update { it.copy(isFavoritesSheetOpen = true) }
    }

    fun closeFavoritesSheet() {
        _uiState.update { it.copy(isFavoritesSheetOpen = false) }
    }

    fun selectFavoriteCity(city: City) {
        val idx = _uiState.value.cities.indexOfFirst { it.id == city.id }
        if (idx >= 0) {
            _uiState.update {
                it.copy(
                    selectedCityIndex = idx,
                    isFavoritesSheetOpen = false
                )
            }
        }
    }

    fun removeCity(city: City) {
        viewModelScope.launch {
            val currentList = _uiState.value.cities
            if (currentList.size <= 1) return@launch
            val newList = currentList.filterNot { it.id == city.id }
            val newIndex = _uiState.value.selectedCityIndex.coerceIn(0, newList.lastIndex)
            var prefs = _uiState.value.preferences
            if (prefs.defaultCityId == city.id) {
                prefs = prefs.copy(defaultCityId = newList.first().id)
                repository.savePreferences(prefs)
            }
            repository.saveCities(newList)
            repository.removeCityCache(city.id)

            _uiState.update { state ->
                state.copy(
                    cities = newList,
                    selectedCityIndex = newIndex,
                    preferences = prefs,
                    weatherByCityId = state.weatherByCityId - city.id
                )
            }
        }
    }

    // --- Réglages ---
    fun openSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = true) }
    }

    fun closeSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = false) }
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        updatePreferences { it.copy(temperatureUnit = unit) }
    }

    fun setWindSpeedUnit(unit: WindSpeedUnit) {
        updatePreferences { it.copy(windSpeedUnit = unit) }
    }

    fun setDefaultCity(cityId: String) {
        updatePreferences { it.copy(defaultCityId = cityId) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        updatePreferences { it.copy(animationsEnabled = enabled) }
    }

    fun setDisasterEffectsEnabled(enabled: Boolean) {
        updatePreferences { it.copy(disasterEffectsEnabled = enabled) }
    }

    fun openAlertDetail(alert: WeatherAlert) {
        _uiState.update { it.copy(selectedAlertForDetail = alert) }
    }

    fun closeAlertDetail() {
        _uiState.update { it.copy(selectedAlertForDetail = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch {
            val updated = transform(_uiState.value.preferences)
            _uiState.update { it.copy(preferences = updated) }
            repository.savePreferences(updated)
        }
    }
}
