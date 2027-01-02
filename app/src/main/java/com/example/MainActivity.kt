package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.WeatherViewModel
import com.example.ui.components.AlertDetailSheet
import com.example.ui.components.MetricDetailSheet
import com.example.ui.screens.CitySearchSheet
import com.example.ui.screens.FavoritesSheet
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.WeatherDashboardScreen
import android.content.Intent
import com.example.ui.theme.MeteoTheme
import com.example.widget.MeteoWidgetRenderer

class MainActivity : ComponentActivity() {

    private val viewModel: WeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWidgetCityIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            MeteoTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                // Re-vérifie le mode économie d'énergie et rafraîchit météo + alertes si périmées au retour au premier plan
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshPowerSaveState()
                    viewModel.refreshIfStale()
                }

                // Demande de permission de géolocalisation uniquement sur action explicite de l'utilisateur
                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    if (granted) {
                        viewModel.fetchCurrentLocation()
                    } else {
                        viewModel.onLocationPermissionDenied()
                    }
                }

                // Assure une mise à jour propre à l'ouverture si aucun état GPS n'est demandé
                LaunchedEffect(Unit) {
                    viewModel.refreshPowerSaveState()
                }

                WeatherDashboardScreen(
                    uiState = uiState,
                    onPageSelected = viewModel::onPageSelected,
                    onRefresh = viewModel::refreshActiveCity,
                    onRetryCity = viewModel::retryCity,
                    onLocateClick = {
                        if (viewModel.hasLocationPermission()) {
                            viewModel.fetchCurrentLocation()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onSearchClick = viewModel::openSearchSheet,
                    onFavoritesClick = viewModel::openFavoritesSheet,
                    onSettingsClick = viewModel::openSettingsSheet,
                    onDismissBanner = viewModel::dismissBanner,
                    onAlertClick = viewModel::openAlertDetail,
                    onMetricClick = viewModel::openMetricDetail,
                    onDisableDemo = viewModel::disableDemoDisaster,
                    onResetAllDemo = viewModel::clearAllDemoOverrides,
                    onDismissUnreachableSources = viewModel::dismissUnreachableSources,
                    onClosePreviewCity = viewModel::closeTransientPreview,
                    onSavePreviewCity = viewModel::saveTransientPreviewToFavorites
                )

                if (uiState.isSearchSheetOpen) {
                    CitySearchSheet(
                        searchState = uiState.searchState,
                        existingCityIds = uiState.cities.map { it.id }.toSet(),
                        onQueryChange = viewModel::onSearchQueryChanged,
                        onPreviewCity = viewModel::previewCityWithoutSaving,
                        onAddFavoriteCity = viewModel::addAndSelectCity,
                        onDismiss = viewModel::closeSearchSheet
                    )
                }

                if (uiState.isFavoritesSheetOpen) {
                    FavoritesSheet(
                        cities = uiState.cities,
                        weatherByCityId = uiState.weatherByCityId,
                        activeCityId = uiState.activeCity.id,
                        defaultCityId = uiState.preferences.defaultCityId,
                        tempUnit = uiState.preferences.temperatureUnit,
                        onSelectCity = viewModel::selectFavoriteCity,
                        onRemoveCity = viewModel::removeCity,
                        onOpenSearch = viewModel::openSearchSheet,
                        onDismiss = viewModel::closeFavoritesSheet
                    )
                }

                if (uiState.isSettingsSheetOpen) {
                    val activeWeather = uiState.activeWeather
                    SettingsSheet(
                        preferences = uiState.preferences,
                        wallpaperPreferences = uiState.wallpaperPreferences,
                        cities = uiState.cities,
                        previewCity = uiState.activeCity,
                        previewSnapshot = activeWeather.snapshot,
                        previewAlertsCache = activeWeather.alertsCache,
                        isPowerSaveMode = uiState.isPowerSaveMode,
                        onTempUnitChange = viewModel::setTemperatureUnit,
                        onWindUnitChange = viewModel::setWindSpeedUnit,
                        onDefaultCityChange = viewModel::setDefaultCity,
                        onAnimationsEnabledChange = viewModel::setAnimationsEnabled,
                        onDisasterEffectsEnabledChange = viewModel::setDisasterEffectsEnabled,
                        onWallpaperPreferencesChange = viewModel::updateWallpaperPreferences,
                        onDemoDisasterChange = viewModel::setDemoDisaster,
                        onDemoVariantChange = viewModel::setDemoWeatherVariant,
                        onToggleDemoPhenomenon = viewModel::toggleDemoPhenomenon,
                        onClearDemoPhenomena = viewModel::clearDemoPhenomena,
                        onDemoMoonPhaseChange = viewModel::setDemoMoonPhase,
                        onDemoForceNightChange = viewModel::setDemoForceNight,
                        onDemoPrecipitationChange = viewModel::setDemoPrecipitationMmH,
                        onDemoFestiveEventChange = viewModel::setDemoFestiveEvent,
                        onResetAllDemo = viewModel::clearAllDemoOverrides,
                        onOpenSearch = viewModel::openSearchSheet,
                        onOpenFavorites = viewModel::openFavoritesSheet,
                        onDismiss = viewModel::closeSettingsSheet
                    )
                }

                uiState.selectedAlertForDetail?.let { alert ->
                    val snapshot = uiState.activeWeather.snapshot
                    AlertDetailSheet(
                        alert = alert,
                        alertsCache = uiState.activeWeather.alertsCache,
                        timezoneId = snapshot?.timezone,
                        utcOffsetSeconds = snapshot?.utcOffsetSeconds,
                        onDisableDemo = viewModel::disableDemoDisaster,
                        onDismiss = viewModel::closeAlertDetail
                    )
                }

                val selectedMetric = uiState.selectedMetricDetail
                val activeSnapshot = uiState.activeWeather.snapshot
                if (selectedMetric != null && activeSnapshot != null) {
                    val now = System.currentTimeMillis()
                    val moon = activeSnapshot.moonInfo(
                        nowEpochMillis = now,
                        latitude = uiState.activeCity.latitude,
                        demoMoonPhase = uiState.preferences.demoMoonPhase,
                        longitude = uiState.activeCity.longitude
                    )
                    MetricDetailSheet(
                        metric = selectedMetric,
                        snapshot = activeSnapshot,
                        tempUnit = uiState.preferences.temperatureUnit,
                        windUnit = uiState.preferences.windSpeedUnit,
                        moonInfo = moon,
                        nowEpochMillis = now,
                        onDismiss = viewModel::closeMetricDetail
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetCityIntent(intent)
    }

    private fun handleWidgetCityIntent(intent: Intent?) {
        val cityId = intent?.getStringExtra(MeteoWidgetRenderer.EXTRA_CITY_ID) ?: return
        viewModel.selectCityById(cityId)
    }
}
