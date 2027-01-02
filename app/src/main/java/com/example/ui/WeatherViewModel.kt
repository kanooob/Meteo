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
import com.example.model.AlertSource
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.CityWeatherState
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveEvent
import com.example.model.MetricDetailType
import com.example.model.MoonPhase
import com.example.model.SearchUiState
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.WallpaperPreferences
import com.example.model.WeatherAlert
import com.example.model.WeatherUiState
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.example.wallpaper.WallpaperWeatherWorker
import com.example.widget.MeteoWidgetUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    private var isBootstrapped = false
    private var pendingWidgetCityId: String? = null
    private val inFlightCityIds = mutableSetOf<String>()

    init {
        refreshPowerSaveState()
        bootstrap()
        observeWallpaperPreferences()
    }

    private fun observeWallpaperPreferences() {
        viewModelScope.launch {
            store.wallpaperPreferencesFlow.collect { wpPrefs ->
                _uiState.update { it.copy(wallpaperPreferences = wpPrefs) }
            }
        }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            val savedCities = repository.citiesFlow.first()
            val dismissedSources = store.dismissedUnreachableSourcesFlow.first()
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

            val initialIdx = pendingWidgetCityId?.let { targetId ->
                savedCities.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }
            } ?: defaultIdx
            pendingWidgetCityId = null

            _uiState.update {
                it.copy(
                    cities = savedCities,
                    selectedCityIndex = initialIdx,
                    preferences = prefs,
                    weatherByCityId = cachedStates,
                    dismissedUnreachableSources = dismissedSources
                )
            }
            isBootstrapped = true

            // Rafraîchit la ville active en priorité puis les autres favorites en arrière-plan.
            val active = savedCities.getOrNull(initialIdx)
            if (active != null) {
                launch { fetchCityWeather(active, isPullRefresh = false) }
            }
            savedCities.forEachIndexed { idx, city ->
                if (idx != initialIdx) {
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

    /**
     * Vérifie au retour au premier plan si la météo ou les alertes de la ville active sont périmées
     * (> 20 min) et lance un rafraîchissement silencieux en arrière-plan sans bloquer l'interface.
     */
    fun refreshIfStale() {
        if (!isBootstrapped) return
        val city = _uiState.value.activeCity
        val state = _uiState.value.weatherByCityId[city.id]
        val now = System.currentTimeMillis()
        if (isCityDataStale(state, now) && city.id !in inFlightCityIds) {
            viewModelScope.launch {
                fetchCityWeather(city, isPullRefresh = state?.snapshot != null)
            }
        }
    }

    private fun isCityDataStale(state: CityWeatherState?, nowEpochMillis: Long): Boolean {
        val snapshot = state?.snapshot ?: return true
        val alerts = state.alertsCache ?: return true
        val weatherAge = nowEpochMillis - snapshot.fetchedAtEpochMillis
        val alertsAge = nowEpochMillis - alerts.fetchedAtEpochMillis
        return weatherAge > AUTO_REFRESH_MAX_AGE_MS || alertsAge > AUTO_REFRESH_MAX_AGE_MS
    }

    fun hasLocationPermission(): Boolean = locationHelper.hasLocationPermission()

    fun onPageSelected(index: Int) {
        val stateBefore = _uiState.value
        val cities = stateBefore.cities
        if (index !in cities.indices) return
        val cityChanged = isBootstrapped && (index != stateBefore.selectedCityIndex || stateBefore.transientPreviewCity != null)
        _uiState.update { it.copy(selectedCityIndex = index, transientPreviewCity = null) }
        if (cityChanged) clearDemoOverridesIfActive()
        val city = cities[index]
        val state = _uiState.value.weatherByCityId[city.id]
        val now = System.currentTimeMillis()
        if (isCityDataStale(state, now) && state?.isLoading != true && city.id !in inFlightCityIds) {
            viewModelScope.launch {
                fetchCityWeather(city, isPullRefresh = state?.snapshot != null)
            }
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
        if (!inFlightCityIds.add(city.id)) return
        try {
            _uiState.update { state ->
                val currentEntry = state.weatherByCityId[city.id] ?: CityWeatherState(city = city)
                state.copy(
                    weatherByCityId = state.weatherByCityId + (city.id to currentEntry.copy(
                        city = currentEntry.city,
                        isLoading = !isPullRefresh && currentEntry.snapshot == null,
                        errorMessage = null
                    ))
                )
            }

            coroutineScope {
                val alertsDeferred = async {
                    val resolvedCity = if (city.admin2.isNullOrBlank() && !city.isCurrentLocation) {
                        val enriched = repository.enrichCityAdminIfMissing(city)
                        if (enriched != city) {
                            val updatedList = _uiState.value.cities.map { if (it.id == enriched.id) enriched else it }
                            repository.saveCities(updatedList)
                            _uiState.update { state ->
                                val entry = state.weatherByCityId[enriched.id] ?: CityWeatherState(city = enriched)
                                state.copy(
                                    cities = updatedList,
                                    weatherByCityId = state.weatherByCityId + (enriched.id to entry.copy(city = enriched))
                                )
                            }
                        }
                        enriched
                    } else {
                        city
                    }
                    val alertsCache = repository.fetchAlerts(resolvedCity)
                    _uiState.update { state ->
                        val entry = state.weatherByCityId[resolvedCity.id] ?: CityWeatherState(city = resolvedCity)
                        state.copy(
                            weatherByCityId = state.weatherByCityId + (resolvedCity.id to entry.copy(
                                city = resolvedCity,
                                alertsCache = alertsCache
                            ))
                        )
                    }
                    resolvedCity to alertsCache
                }

                val weatherDeferred = async {
                    repository.fetchWeather(city)
                }

                val result = weatherDeferred.await()
                val updatedEntry = when (result) {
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
                    val currentEntry = state.weatherByCityId[city.id]
                    val latestAlerts: CityAlertsCache? = currentEntry?.alertsCache ?: updatedEntry.alertsCache
                    val latestCity = currentEntry?.city ?: city
                    state.copy(
                        weatherByCityId = state.weatherByCityId + (city.id to updatedEntry.copy(
                            city = latestCity,
                            alertsCache = latestAlerts
                        ))
                    )
                }

                alertsDeferred.await()
                if (MeteoWidgetUpdater.hasAnyWidget(getApplication())) {
                    runCatching { MeteoWidgetUpdater.updateAll(getApplication()) }
                }
            }
        } finally {
            inFlightCityIds.remove(city.id)
        }
    }

    fun selectCityById(cityId: String) {
        if (!isBootstrapped) {
            pendingWidgetCityId = cityId
            return
        }
        val idx = _uiState.value.cities.indexOfFirst { it.id == cityId }
        if (idx >= 0) {
            onPageSelected(idx)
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

            val previousCityId = _uiState.value.activeCity.id
            val cached = repository.loadCachedWeather(gpsCity.id)
            _uiState.update { state ->
                state.copy(
                    cities = updatedCities,
                    selectedCityIndex = 0,
                    transientPreviewCity = null,
                    isLocating = false,
                    weatherByCityId = state.weatherByCityId + (gpsCity.id to CityWeatherState(
                        city = gpsCity,
                        snapshot = cached,
                        isLoading = cached == null,
                        isOfflineCached = cached != null
                    ))
                )
            }
            if (gpsCity.id != previousCityId) clearDemoOverridesIfActive()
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
            val activeCity = _uiState.value.activeCity
            val result = repository.searchCities(
                query = query,
                referenceLat = activeCity.latitude,
                referenceLon = activeCity.longitude,
                referenceCountry = activeCity.country
            )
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
            val resolvedCity: City
            if (existingIdx >= 0) {
                val existing = currentList[existingIdx]
                // Migration douce : enrichit admin2/admin3 d'une ville déjà sauvegardée si la recherche les fournit
                val merged = existing.copy(
                    region = existing.region?.takeIf { it.isNotBlank() } ?: city.region,
                    admin2 = existing.admin2?.takeIf { it.isNotBlank() } ?: city.admin2,
                    admin3 = existing.admin3?.takeIf { it.isNotBlank() } ?: city.admin3
                )
                resolvedCity = merged
                newList = if (merged != existing) {
                    currentList.toMutableList().apply { this[existingIdx] = merged }.also {
                        repository.saveCities(it)
                    }
                } else {
                    currentList
                }
                targetIdx = existingIdx
            } else {
                resolvedCity = city
                newList = currentList + city
                targetIdx = newList.lastIndex
                repository.saveCities(newList)
            }

            val previousCityId = _uiState.value.activeCity.id
            _uiState.update {
                it.copy(
                    cities = newList,
                    selectedCityIndex = targetIdx,
                    transientPreviewCity = null,
                    isSearchSheetOpen = false
                )
            }
            if (resolvedCity.id != previousCityId) clearDemoOverridesIfActive()
            fetchCityWeather(resolvedCity, isPullRefresh = false)
        }
    }

    /** Consulte la météo d'une ville cherchée sans jamais l'ajouter silencieusement aux favoris. */
    fun previewCityWithoutSaving(city: City) {
        viewModelScope.launch {
            val previousCityId = _uiState.value.activeCity.id
            val existingIdx = _uiState.value.cities.indexOfFirst { it.id == city.id }
            if (existingIdx >= 0) {
                val existing = _uiState.value.cities[existingIdx]
                _uiState.update {
                    it.copy(
                        selectedCityIndex = existingIdx,
                        transientPreviewCity = null,
                        isSearchSheetOpen = false
                    )
                }
                if (existing.id != previousCityId) clearDemoOverridesIfActive()
                if (isCityDataStale(_uiState.value.weatherByCityId[existing.id], System.currentTimeMillis())) {
                    fetchCityWeather(existing, isPullRefresh = false)
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    transientPreviewCity = city,
                    isSearchSheetOpen = false
                )
            }
            if (city.id != previousCityId) clearDemoOverridesIfActive()
            fetchCityWeather(city, isPullRefresh = false)
        }
    }

    fun closeTransientPreview() {
        val preview = _uiState.value.transientPreviewCity ?: return
        _uiState.update { state ->
            state.copy(
                transientPreviewCity = null,
                weatherByCityId = state.weatherByCityId - preview.id
            )
        }
        clearDemoOverridesIfActive()
    }

    fun saveTransientPreviewToFavorites() {
        val preview = _uiState.value.transientPreviewCity ?: return
        addAndSelectCity(preview)
    }

    // --- Favoris ---
    fun openFavoritesSheet() {
        _uiState.update { it.copy(isFavoritesSheetOpen = true) }
    }

    fun closeFavoritesSheet() {
        _uiState.update { it.copy(isFavoritesSheetOpen = false) }
    }

    fun selectFavoriteCity(city: City) {
        val stateBefore = _uiState.value
        val idx = stateBefore.cities.indexOfFirst { it.id == city.id }
        if (idx >= 0) {
            val cityChanged = idx != stateBefore.selectedCityIndex || stateBefore.transientPreviewCity != null
            _uiState.update {
                it.copy(
                    selectedCityIndex = idx,
                    transientPreviewCity = null,
                    isFavoritesSheetOpen = false
                )
            }
            if (cityChanged) clearDemoOverridesIfActive()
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

            val previousActiveCityId = _uiState.value.activeCity.id
            _uiState.update { state ->
                state.copy(
                    cities = newList,
                    selectedCityIndex = newIndex,
                    preferences = prefs,
                    weatherByCityId = state.weatherByCityId - city.id
                )
            }
            if (city.id == previousActiveCityId) {
                clearDemoOverridesIfActive()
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
        val state = _uiState.value.weatherByCityId[cityId]
        val city = _uiState.value.cities.firstOrNull { it.id == cityId }
        val now = System.currentTimeMillis()
        if (isCityDataStale(state, now)) {
            if (city != null && city.id !in inFlightCityIds) {
                viewModelScope.launch {
                    fetchCityWeather(city, isPullRefresh = state?.snapshot != null)
                }
            }
            WallpaperWeatherWorker.triggerImmediateIfStale(getApplication())
        }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        updatePreferences { it.copy(animationsEnabled = enabled) }
    }

    fun setDisasterEffectsEnabled(enabled: Boolean) {
        updatePreferences { it.copy(disasterEffectsEnabled = enabled) }
    }

    fun setDemoDisaster(config: DemoDisasterConfig?) {
        updatePreferences { it.copy(demoDisaster = config) }
        if (config == null && _uiState.value.selectedAlertForDetail?.isDemo == true) {
            _uiState.update { it.copy(selectedAlertForDetail = null) }
        }
    }

    fun disableDemoDisaster() {
        setDemoDisaster(null)
    }

    fun setDemoWeatherVariant(variant: WeatherVariant?) {
        updatePreferences { it.copy(demoWeatherVariant = variant) }
    }

    fun toggleDemoPhenomenon(phenomenon: ScenePhenomenon) {
        updatePreferences { prefs ->
            val updated = if (phenomenon in prefs.demoPhenomena) {
                prefs.demoPhenomena - phenomenon
            } else {
                prefs.demoPhenomena + phenomenon
            }
            prefs.copy(demoPhenomena = updated)
        }
    }

    fun clearDemoPhenomena() {
        updatePreferences { it.copy(demoPhenomena = emptySet()) }
    }

    fun setDemoMoonPhase(phase: MoonPhase?) {
        updatePreferences { it.copy(demoMoonPhase = phase) }
    }

    fun setDemoPrecipitationMmH(mmH: Double?) {
        val sanitized = mmH?.coerceIn(0.0, 40.0)
        updatePreferences { it.copy(demoPrecipitationMmH = sanitized) }
    }

    fun setDemoForceNight(enabled: Boolean) {
        updatePreferences { it.copy(demoForceNight = enabled) }
    }

    fun updateWallpaperPreferences(updated: WallpaperPreferences) {
        viewModelScope.launch {
            _uiState.update { it.copy(wallpaperPreferences = updated) }
            store.saveWallpaperPreferences(updated)
            WallpaperWeatherWorker.triggerImmediateIfStale(getApplication())
            if (MeteoWidgetUpdater.hasAnyWidget(getApplication())) {
                runCatching { MeteoWidgetUpdater.updateAll(getApplication()) }
            }
        }
    }

    fun setDemoFestiveEvent(event: FestiveEvent?) {
        val updated = _uiState.value.wallpaperPreferences.copy(demoFestiveEvent = event)
        updateWallpaperPreferences(updated)
    }

    fun clearAllDemoVariants() {
        updatePreferences {
            it.copy(
                demoWeatherVariant = null,
                demoPhenomena = emptySet()
            )
        }
    }

    private fun hasActiveDemoOverrides(): Boolean {
        val prefs = _uiState.value.preferences
        val wp = _uiState.value.wallpaperPreferences
        return prefs.demoDisaster != null ||
            prefs.demoWeatherVariant != null ||
            prefs.demoPhenomena.isNotEmpty() ||
            prefs.demoMoonPhase != null ||
            prefs.demoForceNight ||
            prefs.demoPrecipitationMmH != null ||
            wp.demoFestiveEvent != null
    }

    private fun clearDemoOverridesIfActive() {
        if (hasActiveDemoOverrides()) {
            clearAllDemoOverrides()
        }
    }

    /** Réinitialise toutes les simulations de la catégorie Démo pour revenir à la météo réelle. */
    fun clearAllDemoOverrides() {
        updatePreferences {
            it.copy(
                demoDisaster = null,
                demoWeatherVariant = null,
                demoPhenomena = emptySet(),
                demoMoonPhase = null,
                demoForceNight = false,
                demoPrecipitationMmH = null
            )
        }
        val updatedWp = _uiState.value.wallpaperPreferences.copy(demoFestiveEvent = null)
        updateWallpaperPreferences(updatedWp)
        if (_uiState.value.selectedAlertForDetail?.isDemo == true) {
            _uiState.update { it.copy(selectedAlertForDetail = null) }
        }
    }

    fun dismissUnreachableSources(sources: Collection<AlertSource>) {
        val updated = _uiState.value.dismissedUnreachableSources + sources
        _uiState.update { state ->
            state.copy(dismissedUnreachableSources = updated)
        }
        viewModelScope.launch {
            store.saveDismissedUnreachableSources(updated)
        }
    }

    fun openAlertDetail(alert: WeatherAlert) {
        _uiState.update { it.copy(selectedAlertForDetail = alert) }
    }

    fun closeAlertDetail() {
        _uiState.update { it.copy(selectedAlertForDetail = null) }
    }

    fun openMetricDetail(metric: MetricDetailType) {
        _uiState.update { it.copy(selectedMetricDetail = metric) }
    }

    fun closeMetricDetail() {
        _uiState.update { it.copy(selectedMetricDetail = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch {
            val updated = transform(_uiState.value.preferences)
            _uiState.update { it.copy(preferences = updated) }
            repository.savePreferences(updated)
            if (MeteoWidgetUpdater.hasAnyWidget(getApplication())) {
                runCatching { MeteoWidgetUpdater.updateAll(getApplication()) }
            }
        }
    }

    companion object {
        const val AUTO_REFRESH_MAX_AGE_MS = WallpaperWeatherWorker.FRESH_CACHE_MAX_AGE_MS
    }
}
