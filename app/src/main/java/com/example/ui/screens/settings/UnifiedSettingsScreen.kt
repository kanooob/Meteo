package com.example.ui.screens.settings

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.model.AlertSourceOutcome
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveEvent
import com.example.model.MoonPhase
import com.example.model.NightHoldResolver
import com.example.model.ParticleIntensity
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.WallpaperOverlayMode
import com.example.model.WallpaperPreferences
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import com.example.wallpaper.AppIconManager
import com.example.wallpaper.FestiveAnimationsSection
import com.example.wallpaper.ForcedNightStyleSection
import com.example.wallpaper.SystemPaletteExtractor
import com.example.wallpaper.SystemQuietModeDetector
import com.example.wallpaper.WallpaperLauncher
import com.example.wallpaper.WallpaperLivePreviewCard
import com.example.wallpaper.buildPreviewScene
import java.util.Locale

/**
 * Arbre unique des réglages de Météo, réutilisé à l'identique dans :
 * - le panneau des réglages de l'application (`SettingsSheet`)
 * - l'écran dédié ouvert depuis le sélecteur de fond d'écran Android (`WallpaperSettingsActivity`).
 */
@Composable
fun UnifiedSettingsContent(
    appPreferences: AppPreferences,
    wallpaperPreferences: WallpaperPreferences,
    cities: List<City>,
    previewCity: City,
    previewSnapshot: WeatherSnapshot?,
    previewAlertsCache: CityAlertsCache?,
    isPowerSaveMode: Boolean,
    initialCategory: SettingsCategory? = null,
    onTempUnitChange: (TemperatureUnit) -> Unit,
    onWindUnitChange: (WindSpeedUnit) -> Unit,
    onDefaultCityChange: (String) -> Unit,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    onDisasterEffectsEnabledChange: (Boolean) -> Unit,
    onWallpaperPreferencesChange: (WallpaperPreferences) -> Unit,
    onDemoDisasterChange: (DemoDisasterConfig?) -> Unit,
    onDemoVariantChange: (WeatherVariant?) -> Unit,
    onToggleDemoPhenomenon: (ScenePhenomenon) -> Unit,
    onClearDemoPhenomena: () -> Unit = {},
    onDemoMoonPhaseChange: (MoonPhase?) -> Unit,
    onDemoForceNightChange: (Boolean) -> Unit,
    onDemoPrecipitationChange: (Double?) -> Unit,
    onDemoFestiveEventChange: (FestiveEvent?) -> Unit,
    onResetAllDemo: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
    onOpenFavorites: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchQuery by remember { mutableStateOf("") }
    var previewTransitionActive by remember { mutableStateOf(false) }
    var previewTransitionProgress by remember { mutableFloatStateOf(0.45f) }

    val isLiveWallpaperActive = remember(context, wallpaperPreferences) {
        AppIconManager.isLiveWallpaperActive(context)
    }
    val realAlerts = remember(previewAlertsCache) {
        previewAlertsCache?.activeAlerts(System.currentTimeMillis()).orEmpty()
    }
    val activeAlertsCount = realAlerts.size
    val hasActiveRealAlert = activeAlertsCount > 0
    val isNightForcedNow = remember(wallpaperPreferences, appPreferences.demoForceNight, context) {
        appPreferences.demoForceNight ||
            wallpaperPreferences.holdNightUntilWake ||
            SystemQuietModeDetector.isQuietModeActive(context, wallpaperPreferences)
    }

    val previewBaseScene = remember(
        previewSnapshot,
        previewCity.latitude,
        previewCity.longitude,
        previewAlertsCache,
        appPreferences.demoWeatherVariant,
        appPreferences.demoPhenomena,
        appPreferences.demoMoonPhase,
        appPreferences.demoPrecipitationMmH,
        appPreferences.demoForceNight,
        wallpaperPreferences.forcedNightStyle
    ) {
        buildPreviewScene(
            snapshot = previewSnapshot,
            cityLatitude = previewCity.latitude,
            cityLongitude = previewCity.longitude,
            alertsCache = previewAlertsCache,
            demoWeatherVariant = appPreferences.demoWeatherVariant,
            demoPhenomena = appPreferences.demoPhenomena,
            demoMoonPhase = appPreferences.demoMoonPhase,
            demoPrecipitationMmH = appPreferences.demoPrecipitationMmH,
            demoForceNight = appPreferences.demoForceNight,
            forcedNightStyle = wallpaperPreferences.forcedNightStyle
        )
    }
    val previewPalette = remember(
        context,
        wallpaperPreferences.colorSource,
        wallpaperPreferences.manualPalettePreset,
        wallpaperPreferences.customPrimaryArgb,
        wallpaperPreferences.customSecondaryArgb,
        wallpaperPreferences.customTertiaryArgb,
        wallpaperPreferences.paletteIntensity,
        previewBaseScene
    ) {
        SystemPaletteExtractor.resolveForScene(
            context = context,
            prefs = wallpaperPreferences,
            scene = previewBaseScene,
            hasSevereAlert = realAlerts.any {
                it.severity == com.example.model.AlertSeverity.RED ||
                    it.severity == com.example.model.AlertSeverity.VIOLET
            }
        )
    }

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp)
    ) {
        // En-tête commun (retour catégorie ou titre principal + fermer)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (selectedCategory != null) {
                    IconButton(
                        onClick = { selectedCategory = null },
                        modifier = Modifier.testTag("settings_back_to_root")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour aux catégories",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedCategory?.titleFr ?: stringResource(R.string.action_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selectedCategory == SettingsCategory.DEMO) {
                        Text(
                            text = "Isolée des réglages réels",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFD86B)
                        )
                    }
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = TextSecondaryWhite
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                (fadeIn(
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 140, delayMillis = 100)
                ) togetherWith fadeOut(
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 90)
                )) using androidx.compose.animation.SizeTransform(clip = true)
            },
            label = "settings_category_transition",
            modifier = Modifier.fillMaxWidth()
        ) { category ->
            if (category == null) {
                SettingsRootView(
                    appPreferences = appPreferences,
                    wallpaperPreferences = wallpaperPreferences,
                    cities = cities,
                    isLiveWallpaperActive = isLiveWallpaperActive,
                    isNightForcedNow = isNightForcedNow,
                    isPowerSaveMode = isPowerSaveMode,
                    activeAlertsCount = activeAlertsCount,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onSelectCategory = { selectedCategory = it },
                    onResetAllDemo = onResetAllDemo
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Aperçu en direct directement dans les catégories visuelles sans quitter l'écran
                    if (category == SettingsCategory.WALLPAPER ||
                        category == SettingsCategory.NIGHT ||
                        category == SettingsCategory.COLORS ||
                        category == SettingsCategory.FESTIVE ||
                        category == SettingsCategory.DEMO
                    ) {
                        WallpaperLivePreviewCard(
                            cityName = previewCity.name,
                            cityCountry = previewCity.country,
                            cityLatitude = previewCity.latitude,
                            cityLongitude = previewCity.longitude,
                            snapshot = previewSnapshot,
                            alertsCache = previewAlertsCache,
                            demoDisaster = appPreferences.demoDisaster,
                            demoWeatherVariant = appPreferences.demoWeatherVariant,
                            demoPhenomena = appPreferences.demoPhenomena,
                            demoMoonPhase = appPreferences.demoMoonPhase,
                            demoPrecipitationMmH = appPreferences.demoPrecipitationMmH,
                            demoForceNight = appPreferences.demoForceNight,
                            previewTransitionProgress = if (category == SettingsCategory.NIGHT && previewTransitionActive) {
                                previewTransitionProgress
                            } else {
                                null
                            },
                            wallpaperPrefs = wallpaperPreferences,
                            tempUnit = appPreferences.temperatureUnit,
                            isPowerSaveMode = isPowerSaveMode
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    when (category) {
                        SettingsCategory.DISPLAY -> DisplayAndUnitsSection(
                            preferences = appPreferences,
                            isPowerSaveMode = isPowerSaveMode,
                            onTempUnitChange = onTempUnitChange,
                            onWindUnitChange = onWindUnitChange,
                            onAnimationsEnabledChange = onAnimationsEnabledChange
                        )
                        SettingsCategory.WALLPAPER -> WallpaperGeneralSection(
                            prefs = wallpaperPreferences,
                            isLiveWallpaperActive = isLiveWallpaperActive,
                            isPowerSaveMode = isPowerSaveMode,
                            onApplyWallpaper = { WallpaperLauncher.openLiveWallpaperChooser(context) },
                            onUpdate = onWallpaperPreferencesChange
                        )
                        SettingsCategory.NIGHT -> NightAndWakeSection(
                            prefs = wallpaperPreferences,
                            baseScene = previewBaseScene,
                            previewPalette = previewPalette,
                            previewTransitionActive = previewTransitionActive,
                            previewTransitionProgress = previewTransitionProgress,
                            onPreviewTransitionActiveChange = { previewTransitionActive = it },
                            onPreviewTransitionProgressChange = { previewTransitionProgress = it },
                            onUpdate = onWallpaperPreferencesChange
                        )
                        SettingsCategory.COLORS -> ColorsAndIconSection(
                            prefs = wallpaperPreferences,
                            resolvedPalette = previewPalette,
                            onUpdate = onWallpaperPreferencesChange
                        )
                        SettingsCategory.FESTIVE -> FestiveAnimationsSection(
                            prefs = wallpaperPreferences,
                            cityCountry = previewCity.country,
                            onUpdate = onWallpaperPreferencesChange
                        )
                        SettingsCategory.ALERTS -> AlertsSettingsSection(
                            appPrefs = appPreferences,
                            wpPrefs = wallpaperPreferences,
                            alertsCache = previewAlertsCache,
                            onDisasterEffectsEnabledChange = onDisasterEffectsEnabledChange,
                            onWallpaperPrefsChange = onWallpaperPreferencesChange
                        )
                        SettingsCategory.CITIES -> CitiesSettingsSection(
                            appPrefs = appPreferences,
                            wpPrefs = wallpaperPreferences,
                            cities = cities,
                            onDefaultCityChange = onDefaultCityChange,
                            onWallpaperCityChange = { cityId ->
                                onWallpaperPreferencesChange(wallpaperPreferences.copy(cityIdOverride = cityId))
                            },
                            onOpenSearch = onOpenSearch,
                            onOpenFavorites = onOpenFavorites
                        )
                        SettingsCategory.DEMO -> DemoSettingsSection(
                            appPrefs = appPreferences,
                            wpPrefs = wallpaperPreferences,
                            hasActiveRealAlert = hasActiveRealAlert,
                            onDemoDisasterChange = onDemoDisasterChange,
                            onDemoVariantChange = onDemoVariantChange,
                            onToggleDemoPhenomenon = onToggleDemoPhenomenon,
                            onClearDemoPhenomena = onClearDemoPhenomena,
                            onDemoMoonPhaseChange = onDemoMoonPhaseChange,
                            onDemoForceNightChange = onDemoForceNightChange,
                            onDemoPrecipitationChange = onDemoPrecipitationChange,
                            onDemoFestiveEventChange = onDemoFestiveEventChange,
                            onResetAllDemo = onResetAllDemo
                        )
                        SettingsCategory.ABOUT -> AboutSettingsSection()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRootView(
    appPreferences: AppPreferences,
    wallpaperPreferences: WallpaperPreferences,
    cities: List<City>,
    isLiveWallpaperActive: Boolean,
    isNightForcedNow: Boolean,
    isPowerSaveMode: Boolean,
    activeAlertsCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (SettingsCategory) -> Unit,
    onResetAllDemo: () -> Unit
) {
    val defaultCityName = cities.firstOrNull { it.id == appPreferences.defaultCityId }?.name ?: City.DEFAULT_PAU.name
    val activeDemoCount = countActiveDemoOverrides(appPreferences, wallpaperPreferences)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Résumé d'état en haut des réglages
        SettingsStatusSummaryCard(
            defaultCityName = defaultCityName,
            isLiveWallpaperActive = isLiveWallpaperActive,
            isNightForced = isNightForcedNow,
            activeAlertsCount = activeAlertsCount,
            activeDemoCount = activeDemoCount,
            onResetAllDemo = onResetAllDemo
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Recherche dans les réglages
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Rechercher un réglage…", color = TextTertiaryWhite) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TextSecondaryWhite
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Effacer la recherche",
                            tint = TextSecondaryWhite
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = RainAccent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = RainAccent,
                focusedContainerColor = Color(0xFF1D273B),
                unfocusedContainerColor = Color(0xFF1A2233)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("settings_search_input")
        )

        Spacer(modifier = Modifier.height(16.dp))

        val filtered = remember(searchQuery) { SettingsCategory.filterByQuery(searchQuery) }
        if (filtered.isEmpty()) {
            Text(
                text = "Aucun réglage ne correspond à « $searchQuery ».",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryWhite,
                modifier = Modifier.padding(vertical = 20.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { category ->
                    if (category == SettingsCategory.DEMO && searchQuery.isBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    val summary = category.summaryFr(
                        appPrefs = appPreferences,
                        wpPrefs = wallpaperPreferences,
                        cities = cities,
                        isLiveWallpaperActive = isLiveWallpaperActive,
                        isPowerSaveMode = isPowerSaveMode,
                        activeAlertsCount = activeAlertsCount,
                        appVersion = BuildConfig.VERSION_NAME
                    )
                    val matchHint = category.matchingKeywordHint(searchQuery)
                    CategoryRowCard(
                        category = category,
                        summary = summary,
                        matchHint = matchHint,
                        isActiveDemo = category == SettingsCategory.DEMO && activeDemoCount > 0,
                        onClick = { onSelectCategory(category) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsStatusSummaryCard(
    defaultCityName: String,
    isLiveWallpaperActive: Boolean,
    isNightForced: Boolean,
    activeAlertsCount: Int,
    activeDemoCount: Int,
    onResetAllDemo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "État actuel",
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondaryWhite,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatusPill(
                icon = Icons.Rounded.LocationCity,
                label = "Ville",
                value = defaultCityName,
                accent = RainAccent,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Rounded.Wallpaper,
                label = "Fond animé",
                value = if (isLiveWallpaperActive) "Actif" else "Inactif",
                accent = if (isLiveWallpaperActive) Color(0xFF5CE08D) else TextTertiaryWhite,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatusPill(
                icon = Icons.Rounded.Bedtime,
                label = "Nuit forcée",
                value = if (isNightForced) "Active" else "Automatique",
                accent = if (isNightForced) Color(0xFFA8B8FF) else TextTertiaryWhite,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Rounded.WarningAmber,
                label = "Alertes",
                value = when (activeAlertsCount) {
                    0 -> "Aucune"
                    1 -> "1 active"
                    else -> "$activeAlertsCount actives"
                },
                accent = if (activeAlertsCount > 0) Color(0xFFFFB74D) else Color(0xFF5CE08D),
                modifier = Modifier.weight(1f)
            )
        }

        if (activeDemoCount > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onResetAllDemo,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_header_reset_demo")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = Color(0xFFFFD86B),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Démo active ($activeDemoCount) — revenir à la météo réelle",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFFFE59E),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryRowCard(
    category: SettingsCategory,
    summary: String,
    matchHint: String?,
    isActiveDemo: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        category.isIsolatedDemo && isActiveDemo -> Color(0xFF473314).copy(alpha = 0.72f)
        category.isIsolatedDemo -> Color(0xFF2B2418).copy(alpha = 0.65f)
        else -> Color.White.copy(alpha = 0.05f)
    }
    val borderColor = when {
        category.isIsolatedDemo -> Color(0xFFFFD86B).copy(alpha = if (isActiveDemo) 0.55f else 0.28f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val iconTint = if (category.isIsolatedDemo) Color(0xFFFFD86B) else RainAccent

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("settings_cat_${category.name}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = category.titleFr,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (category.isIsolatedDemo) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFFD86B).copy(alpha = 0.24f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "DÉMO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFE59E),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (matchHint != null) {
                Text(
                    text = "Inclut : $matchHint",
                    style = MaterialTheme.typography.labelSmall,
                    color = RainAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextTertiaryWhite
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayAndUnitsSection(
    preferences: AppPreferences,
    isPowerSaveMode: Boolean,
    onTempUnitChange: (TemperatureUnit) -> Unit,
    onWindUnitChange: (WindSpeedUnit) -> Unit,
    onAnimationsEnabledChange: (Boolean) -> Unit
) {
    Text(text = "Température", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TemperatureUnit.entries.forEach { unit ->
            FilterChip(
                selected = preferences.temperatureUnit == unit,
                onClick = { onTempUnitChange(unit) },
                label = { Text(unit.labelFr) },
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("unit_temp_${unit.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(text = "Vitesse du vent", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WindSpeedUnit.entries.forEach { unit ->
            FilterChip(
                selected = preferences.windSpeedUnit == unit,
                onClick = { onWindUnitChange(unit) },
                label = { Text(unit.symbol) },
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("unit_wind_${unit.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(14.dp))
    ToggleRow(
        title = "Animations dans l'application",
        description = if (isPowerSaveMode) {
            "Suspendues automatiquement pendant l'économie d'énergie."
        } else {
            "Pluie, neige, nuages et éclairages dynamiques sur l'écran principal."
        },
        descriptionColor = if (isPowerSaveMode) Color(0xFFFFD86B) else TextSecondaryWhite,
        checked = preferences.animationsEnabled,
        onCheckedChange = onAnimationsEnabledChange,
        testTag = "animations_toggle"
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WallpaperGeneralSection(
    prefs: WallpaperPreferences,
    isLiveWallpaperActive: Boolean,
    isPowerSaveMode: Boolean,
    onApplyWallpaper: () -> Unit,
    onUpdate: (WallpaperPreferences) -> Unit
) {
    Button(
        onClick = onApplyWallpaper,
        colors = ButtonDefaults.buttonColors(containerColor = MeteoPrimary, contentColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("apply_live_wallpaper_button")
    ) {
        Icon(imageVector = Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = if (isLiveWallpaperActive) {
                "Modifier le fond d'écran actif"
            } else {
                stringResource(R.string.action_apply_wallpaper)
            },
            fontWeight = FontWeight.SemiBold
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    ToggleRow(
        title = stringResource(R.string.wallpaper_setting_animations),
        description = if (isPowerSaveMode) {
            "Pause automatique active (économie d'énergie)."
        } else {
            "S'arrête automatiquement écran éteint ou application ouverte."
        },
        descriptionColor = if (isPowerSaveMode) Color(0xFFFFD86B) else TextSecondaryWhite,
        checked = prefs.animationsEnabled,
        onCheckedChange = { onUpdate(prefs.copy(animationsEnabled = it)) },
        testTag = "wp_animations_toggle"
    )

    Spacer(modifier = Modifier.height(12.dp))
    ToggleRow(
        title = stringResource(R.string.wallpaper_setting_info),
        description = "Température et condition affichées discrètement en haut.",
        checked = prefs.showDiscreetInfo,
        onCheckedChange = { onUpdate(prefs.copy(showDiscreetInfo = it)) },
        testTag = "wp_info_toggle"
    )

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(14.dp))

    Text(text = "Affichage des éléments superposés", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(4.dp))
    Text(text = prefs.overlayMode.descFr, style = MaterialTheme.typography.bodySmall, color = TextTertiaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WallpaperOverlayMode.entries.forEach { mode ->
            FilterChip(
                selected = prefs.overlayMode == mode,
                onClick = { onUpdate(prefs.copy(overlayMode = mode)) },
                label = { Text(mode.labelFr, maxLines = 1) },
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wp_overlay_mode_${mode.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(text = stringResource(R.string.wallpaper_setting_intensity), style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ParticleIntensity.entries.forEach { level ->
            FilterChip(
                selected = prefs.particleIntensity == level,
                onClick = { onUpdate(prefs.copy(particleIntensity = level)) },
                label = { Text(level.labelFr) },
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wp_intensity_${level.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "Actualisation en arrière-plan toutes les 30 minutes et au déverrouillage si les données ont plus de 20 minutes.",
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiaryWhite
    )
}

@Composable
private fun NightAndWakeSection(
    prefs: WallpaperPreferences,
    baseScene: com.example.model.WeatherScene,
    previewPalette: com.example.model.ResolvedScenePalette?,
    previewTransitionActive: Boolean,
    previewTransitionProgress: Float,
    onPreviewTransitionActiveChange: (Boolean) -> Unit,
    onPreviewTransitionProgressChange: (Float) -> Unit,
    onUpdate: (WallpaperPreferences) -> Unit
) {
    val context = LocalContext.current
    val dndActiveNow = remember(context) { SystemQuietModeDetector.isDndActive(context) }
    val silentActiveNow = remember(context) { SystemQuietModeDetector.isSilentActive(context) }

    ToggleRow(
        title = "Rester en nuit jusqu'au lever",
        description = "Garde une scène nocturne apaisante jusqu'à votre réveil. Les alertes graves restent visibles.",
        checked = prefs.holdNightUntilWake,
        onCheckedChange = { onUpdate(prefs.copy(holdNightUntilWake = it)) },
        testTag = "wp_night_hold_toggle"
    )

    if (prefs.holdNightUntilWake) {
        Spacer(modifier = Modifier.height(10.dp))
        TimePickerRow(
            label = if (prefs.wakeDifferentWeekend) "Lever en semaine" else "Heure de lever",
            value = WallpaperPreferences.formatTime(prefs.wakeHourWeekday, prefs.wakeMinuteWeekday),
            testTag = "wp_wake_weekday_picker",
            onClick = {
                TimePickerDialog(
                    context,
                    { _, h, m -> onUpdate(prefs.copy(wakeHourWeekday = h, wakeMinuteWeekday = m)) },
                    prefs.wakeHourWeekday,
                    prefs.wakeMinuteWeekday,
                    true
                ).show()
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        ToggleRow(
            title = "Horaire différent le week-end",
            checked = prefs.wakeDifferentWeekend,
            onCheckedChange = { onUpdate(prefs.copy(wakeDifferentWeekend = it)) },
            testTag = "wp_wake_weekend_toggle"
        )
        if (prefs.wakeDifferentWeekend) {
            Spacer(modifier = Modifier.height(6.dp))
            TimePickerRow(
                label = "Lever le week-end",
                value = WallpaperPreferences.formatTime(prefs.wakeHourWeekend, prefs.wakeMinuteWeekend),
                testTag = "wp_wake_weekend_picker",
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, h, m -> onUpdate(prefs.copy(wakeHourWeekend = h, wakeMinuteWeekend = m)) },
                        prefs.wakeHourWeekend,
                        prefs.wakeMinuteWeekend,
                        true
                    ).show()
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        ToggleRow(
            title = "Appliquer aussi dans l'application",
            description = "Désactivé par défaut : seul le fond d'écran est concerné.",
            checked = prefs.applyNightHoldToApp,
            onCheckedChange = { onUpdate(prefs.copy(applyNightHoldToApp = it)) },
            testTag = "wp_night_hold_app_toggle"
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(14.dp))

    Text(text = "Déclencheurs automatiques de nuit forcée", style = MaterialTheme.typography.titleMedium, color = Color.White)
    Spacer(modifier = Modifier.height(8.dp))
    ToggleRow(
        title = "Ne pas déranger",
        description = if (dndActiveNow) "Actif actuellement sur l'appareil." else "Filtre d'interruption Android activé.",
        descriptionColor = if (dndActiveNow) RainAccent else TextTertiaryWhite,
        checked = prefs.forceNightOnDnd,
        onCheckedChange = { onUpdate(prefs.copy(forceNightOnDnd = it)) },
        testTag = "wp_force_night_dnd_toggle"
    )
    Spacer(modifier = Modifier.height(8.dp))
    ToggleRow(
        title = "Mode silencieux",
        description = if (silentActiveNow) "Actif actuellement sur l'appareil." else "Sonnerie coupée (hors vibreur seul).",
        descriptionColor = if (silentActiveNow) RainAccent else TextTertiaryWhite,
        checked = prefs.forceNightOnSilent,
        onCheckedChange = { onUpdate(prefs.copy(forceNightOnSilent = it)) },
        testTag = "wp_force_night_silent_toggle"
    )
    Spacer(modifier = Modifier.height(8.dp))
    ToggleRow(
        title = "Mode Sommeil",
        description = "Détecté via Bien-être numérique ou le mode Sommeil système.",
        checked = prefs.forceNightOnBedtime,
        onCheckedChange = { onUpdate(prefs.copy(forceNightOnBedtime = it)) },
        testTag = "wp_force_night_bedtime_toggle"
    )

    Spacer(modifier = Modifier.height(14.dp))
    ToggleRow(
        title = "Aperçu de la transition du lever (10 minutes)",
        description = "Fait défiler dans l'aperçu ci-dessus le coucher de lune et le lever du soleil.",
        checked = previewTransitionActive,
        onCheckedChange = onPreviewTransitionActiveChange,
        testTag = "wp_preview_transition_toggle"
    )
    if (previewTransitionActive) {
        val minutesLabel = previewTransitionProgress * NightHoldResolver.FADE_DURATION_MINUTES
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Nuit", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            Text(
                text = String.format(Locale.FRANCE, "+%.1f min / 10 min", minutesLabel),
                style = MaterialTheme.typography.labelMedium,
                color = RainAccent,
                fontWeight = FontWeight.SemiBold
            )
            Text("Jour", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
        }
        Slider(
            value = previewTransitionProgress,
            onValueChange = onPreviewTransitionProgressChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = RainAccent, activeTrackColor = RainAccent),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wp_preview_transition_slider")
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    ForcedNightStyleSection(
        baseScene = baseScene,
        selectedStyle = prefs.forcedNightStyle,
        palette = previewPalette,
        onSelectStyle = { onUpdate(prefs.copy(forcedNightStyle = it)) }
    )
}

@Composable
private fun AlertsSettingsSection(
    appPrefs: AppPreferences,
    wpPrefs: WallpaperPreferences,
    alertsCache: CityAlertsCache?,
    onDisasterEffectsEnabledChange: (Boolean) -> Unit,
    onWallpaperPrefsChange: (WallpaperPreferences) -> Unit
) {
    ToggleRow(
        title = stringResource(R.string.wallpaper_setting_alerts),
        description = "Pastille colorée discrète lorsqu'une vigilance ou alerte est active.",
        checked = wpPrefs.showAlerts,
        onCheckedChange = { onWallpaperPrefsChange(wpPrefs.copy(showAlerts = it)) },
        testTag = "wp_alerts_toggle"
    )
    Spacer(modifier = Modifier.height(12.dp))
    ToggleRow(
        title = "Effets catastrophe dans l'application",
        description = stringResource(R.string.setting_disaster_effects_desc),
        checked = appPrefs.disasterEffectsEnabled,
        onCheckedChange = onDisasterEffectsEnabledChange,
        testTag = "disaster_effects_toggle"
    )
    Spacer(modifier = Modifier.height(12.dp))
    ToggleRow(
        title = "Effets catastrophe sur le fond d'écran",
        description = stringResource(R.string.wallpaper_setting_disaster_effects_desc),
        checked = wpPrefs.showDisasterEffects,
        onCheckedChange = { onWallpaperPrefsChange(wpPrefs.copy(showDisasterEffects = it)) },
        testTag = "wp_disaster_effects_toggle"
    )

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "État des sources d'alertes",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(8.dp))
    val statuses = alertsCache?.sourceStatuses.orEmpty()
    if (statuses.isEmpty()) {
        Text(
            text = "Aucune interrogation récente disponible pour cette ville.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryWhite
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            statuses.forEach { st ->
                val (label, color) = when (st.outcome) {
                    AlertSourceOutcome.OK -> "${st.count} alerte${if (st.count > 1) "s" else ""}" to Color(0xFF5CE08D)
                    AlertSourceOutcome.EMPTY -> "Disponible (aucune alerte)" to Color(0xFF5CE08D)
                    AlertSourceOutcome.SKIPPED_OUT_OF_AREA -> "Hors zone" to TextTertiaryWhite
                    AlertSourceOutcome.UNREACHABLE -> "Injoignable" to Color(0xFFFFD86B)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = st.source.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = color
                    )
                }
            }
        }
    }
}

@Composable
private fun CitiesSettingsSection(
    appPrefs: AppPreferences,
    wpPrefs: WallpaperPreferences,
    cities: List<City>,
    onDefaultCityChange: (String) -> Unit,
    onWallpaperCityChange: (String?) -> Unit,
    onOpenSearch: (() -> Unit)?,
    onOpenFavorites: (() -> Unit)?
) {
    val defaultCityName = cities.firstOrNull { it.id == appPrefs.defaultCityId }?.name ?: City.DEFAULT_PAU.name

    if (onOpenSearch != null || onOpenFavorites != null) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (onOpenSearch != null) {
                OutlinedButton(
                    onClick = onOpenSearch,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Rechercher", color = Color.White)
                }
            }
            if (onOpenFavorites != null) {
                OutlinedButton(
                    onClick = onOpenFavorites,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Gérer les favoris", color = Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    Text(text = "Ville par défaut au démarrage", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(6.dp))
    cities.forEach { city ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onDefaultCityChange(city.id) }
                .padding(vertical = 4.dp)
        ) {
            RadioButton(
                selected = appPrefs.defaultCityId == city.id,
                onClick = { onDefaultCityChange(city.id) },
                colors = RadioButtonDefaults.colors(selectedColor = RainAccent, unselectedColor = TextTertiaryWhite)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = city.name + if (city.isCurrentLocation) " (Position GPS)" else "",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(14.dp))

    Text(text = "Ville affichée par le fond d'écran", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onWallpaperCityChange(null) }
            .padding(vertical = 4.dp)
    ) {
        RadioButton(
            selected = wpPrefs.cityIdOverride == null,
            onClick = { onWallpaperCityChange(null) },
            colors = RadioButtonDefaults.colors(selectedColor = RainAccent, unselectedColor = TextTertiaryWhite)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(text = "Suivre la ville par défaut ($defaultCityName)", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(text = "Recommandé : reste synchronisé avec l'application.", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
        }
    }
    cities.forEach { city ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onWallpaperCityChange(city.id) }
                .padding(vertical = 4.dp)
        ) {
            RadioButton(
                selected = wpPrefs.cityIdOverride == city.id,
                onClick = { onWallpaperCityChange(city.id) },
                colors = RadioButtonDefaults.colors(selectedColor = RainAccent, unselectedColor = TextTertiaryWhite)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = city.name + if (city.isCurrentLocation) " (Position GPS)" else "",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
        }
    }
}

@Composable
private fun AboutSettingsSection() {
    Text(
        text = "${stringResource(R.string.app_name)} — version ${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.titleLarge,
        color = Color.White,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Sources météo et alertes : Open-Meteo, MeteoAlarm, NWS, GDACS, ReliefWeb et USGS.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Confidentialité : aucune clé API personnelle, aucune télémétrie, toutes vos préférences restent stockées localement sur votre appareil.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Icônes et Material You : les palettes d'icône adaptative s'appliquent sans réinstallation selon la prise en charge du lanceur (immédiat ou au prochain redémarrage du lanceur). Licence MIT.",
        style = MaterialTheme.typography.bodySmall,
        color = TextTertiaryWhite
    )
}

@Composable
private fun ToggleRow(
    title: String,
    description: String? = null,
    descriptionColor: Color = TextSecondaryWhite,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            if (!description.isNullOrBlank()) {
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = descriptionColor)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TimePickerRow(
    label: String,
    value: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = RainAccent, fontWeight = FontWeight.SemiBold)
    }
}
