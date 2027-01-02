package com.example.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveEvent
import com.example.model.MoonPhase
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.WallpaperPreferences
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.example.ui.screens.settings.UnifiedSettingsContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: AppPreferences,
    wallpaperPreferences: WallpaperPreferences,
    cities: List<City>,
    previewCity: City,
    previewSnapshot: WeatherSnapshot?,
    previewAlertsCache: CityAlertsCache?,
    isPowerSaveMode: Boolean,
    onTempUnitChange: (TemperatureUnit) -> Unit,
    onWindUnitChange: (WindSpeedUnit) -> Unit,
    onDefaultCityChange: (String) -> Unit,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    onDisasterEffectsEnabledChange: (Boolean) -> Unit,
    onWallpaperPreferencesChange: (WallpaperPreferences) -> Unit,
    onDemoDisasterChange: (DemoDisasterConfig?) -> Unit = {},
    onDemoVariantChange: (WeatherVariant?) -> Unit = {},
    onToggleDemoPhenomenon: (ScenePhenomenon) -> Unit = {},
    onClearDemoPhenomena: () -> Unit = {},
    onDemoMoonPhaseChange: (MoonPhase?) -> Unit = {},
    onDemoForceNightChange: (Boolean) -> Unit = {},
    onDemoPrecipitationChange: (Double?) -> Unit = {},
    onDemoFestiveEventChange: (FestiveEvent?) -> Unit = {},
    onResetAllDemo: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141C2B),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        contentColor = Color.White
    ) {
        UnifiedSettingsContent(
            appPreferences = preferences,
            wallpaperPreferences = wallpaperPreferences,
            cities = cities,
            previewCity = previewCity,
            previewSnapshot = previewSnapshot,
            previewAlertsCache = previewAlertsCache,
            isPowerSaveMode = isPowerSaveMode,
            initialCategory = null,
            onTempUnitChange = onTempUnitChange,
            onWindUnitChange = onWindUnitChange,
            onDefaultCityChange = onDefaultCityChange,
            onAnimationsEnabledChange = onAnimationsEnabledChange,
            onDisasterEffectsEnabledChange = onDisasterEffectsEnabledChange,
            onWallpaperPreferencesChange = onWallpaperPreferencesChange,
            onDemoDisasterChange = onDemoDisasterChange,
            onDemoVariantChange = onDemoVariantChange,
            onToggleDemoPhenomenon = onToggleDemoPhenomenon,
            onClearDemoPhenomena = onClearDemoPhenomena,
            onDemoMoonPhaseChange = onDemoMoonPhaseChange,
            onDemoForceNightChange = onDemoForceNightChange,
            onDemoPrecipitationChange = onDemoPrecipitationChange,
            onDemoFestiveEventChange = onDemoFestiveEventChange,
            onResetAllDemo = onResetAllDemo,
            onOpenSearch = {
                onDismiss()
                onOpenSearch()
            },
            onOpenFavorites = {
                onDismiss()
                onOpenFavorites()
            },
            onClose = onDismiss
        )
    }
}
