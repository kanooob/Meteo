package com.example.wallpaper

import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.OpenMeteoClient
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.WallpaperPreferences
import com.example.ui.screens.settings.SettingsCategory
import com.example.ui.screens.settings.UnifiedSettingsContent
import com.example.ui.theme.MeteoSurfaceDark
import com.example.ui.theme.MeteoTheme
import com.example.widget.MeteoWidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * Activité ouverte par le sélecteur de fond d'écran animé Android (`android:settingsActivity`).
 * Réutilise strictement l'arbre unifié [UnifiedSettingsContent] ouvert sur « Fond d'écran animé ».
 */
class WallpaperSettingsActivity : ComponentActivity() {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val client = OpenMeteoClient()
        val store = LocalMeteoStore(applicationContext, client.moshi)
        val isPowerSave = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

        setContent {
            MeteoTheme {
                val appPrefs by store.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
                val wpPrefs by store.wallpaperPreferencesFlow.collectAsStateWithLifecycle(initialValue = WallpaperPreferences())
                val cities by store.citiesFlow.collectAsStateWithLifecycle(initialValue = listOf(City.DEFAULT_PAU))

                val previewStateFlow = remember {
                    combine(
                        store.wallpaperPreferencesFlow,
                        store.preferencesFlow,
                        store.citiesFlow
                    ) { wp, ap, list ->
                        val targetId = wp.cityIdOverride ?: ap.defaultCityId
                        list.firstOrNull { it.id == targetId }
                            ?: list.firstOrNull { it.id == ap.defaultCityId }
                            ?: list.firstOrNull()
                            ?: City.DEFAULT_PAU
                    }.flatMapLatest { city ->
                        combine(
                            store.snapshotFlow(city.id),
                            store.alertsCacheFlow(city.id)
                        ) { snap, alerts -> Triple(city, snap, alerts) }
                    }
                }
                val previewTriple by previewStateFlow.collectAsStateWithLifecycle(
                    initialValue = Triple(City.DEFAULT_PAU, null, null)
                )

                val scope = rememberCoroutineScope()
                val context = LocalContext.current

                fun saveAppPrefs(updated: AppPreferences) {
                    scope.launch {
                        store.savePreferences(updated)
                        if (MeteoWidgetUpdater.hasAnyWidget(context)) {
                            runCatching { MeteoWidgetUpdater.updateAll(context) }
                        }
                    }
                }

                fun saveWpPrefs(updated: WallpaperPreferences) {
                    scope.launch {
                        store.saveWallpaperPreferences(updated)
                        WallpaperWeatherWorker.triggerImmediateIfStale(context)
                        if (MeteoWidgetUpdater.hasAnyWidget(context)) {
                            runCatching { MeteoWidgetUpdater.updateAll(context) }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MeteoSurfaceDark)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    UnifiedSettingsContent(
                        appPreferences = appPrefs,
                        wallpaperPreferences = wpPrefs,
                        cities = cities,
                        previewCity = previewTriple.first,
                        previewSnapshot = previewTriple.second,
                        previewAlertsCache = previewTriple.third,
                        isPowerSaveMode = isPowerSave,
                        initialCategory = SettingsCategory.WALLPAPER,
                        onTempUnitChange = { saveAppPrefs(appPrefs.copy(temperatureUnit = it)) },
                        onWindUnitChange = { saveAppPrefs(appPrefs.copy(windSpeedUnit = it)) },
                        onDefaultCityChange = { cityId ->
                            saveAppPrefs(appPrefs.copy(defaultCityId = cityId))
                            WallpaperWeatherWorker.triggerImmediateIfStale(context)
                        },
                        onAnimationsEnabledChange = { saveAppPrefs(appPrefs.copy(animationsEnabled = it)) },
                        onDisasterEffectsEnabledChange = { saveAppPrefs(appPrefs.copy(disasterEffectsEnabled = it)) },
                        onWallpaperPreferencesChange = { saveWpPrefs(it) },
                        onDemoDisasterChange = { saveAppPrefs(appPrefs.copy(demoDisaster = it)) },
                        onDemoVariantChange = { saveAppPrefs(appPrefs.copy(demoWeatherVariant = it)) },
                        onToggleDemoPhenomenon = { phen ->
                            val updated = if (phen in appPrefs.demoPhenomena) {
                                appPrefs.demoPhenomena - phen
                            } else {
                                appPrefs.demoPhenomena + phen
                            }
                            saveAppPrefs(appPrefs.copy(demoPhenomena = updated))
                        },
                        onClearDemoPhenomena = { saveAppPrefs(appPrefs.copy(demoPhenomena = emptySet())) },
                        onDemoMoonPhaseChange = { saveAppPrefs(appPrefs.copy(demoMoonPhase = it)) },
                        onDemoForceNightChange = { saveAppPrefs(appPrefs.copy(demoForceNight = it)) },
                        onDemoPrecipitationChange = { saveAppPrefs(appPrefs.copy(demoPrecipitationMmH = it?.coerceIn(0.0, 40.0))) },
                        onDemoFestiveEventChange = { saveWpPrefs(wpPrefs.copy(demoFestiveEvent = it)) },
                        onResetAllDemo = {
                            saveAppPrefs(
                                appPrefs.copy(
                                    demoDisaster = null,
                                    demoWeatherVariant = null,
                                    demoPhenomena = emptySet(),
                                    demoMoonPhase = null,
                                    demoForceNight = false,
                                    demoPrecipitationMmH = null
                                )
                            )
                            saveWpPrefs(wpPrefs.copy(demoFestiveEvent = null))
                        },
                        onClose = { finish() },
                        modifier = Modifier
                            .widthIn(max = 620.dp)
                            .padding(top = 8.dp)
                    )
                }
            }
        }
    }
}
