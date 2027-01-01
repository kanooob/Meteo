package com.example.wallpaper

import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.OpenMeteoClient
import android.app.TimePickerDialog
import com.example.model.AlertSeverity
import com.example.model.AlertUtils
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
import com.example.model.DisasterOverlay
import com.example.model.HolidayCalendar
import com.example.model.NightHoldResolver
import com.example.model.ParticleIntensity
import com.example.model.PrecipitationScale
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.WallpaperOverlayMode
import com.example.model.WallpaperPreferences
import com.example.model.WeatherFormatter
import com.example.model.WeatherScene
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.model.WmoWeather
import com.example.ui.background.AlertBadgeSpec
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import com.example.ui.theme.GlassWhiteBorder
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.MeteoSurfaceDark
import com.example.ui.theme.MeteoTheme
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Écran dédié aux réglages du fond d'écran animé système, accessible depuis :
 * - le sélecteur de fonds d'écran Android (`android:settingsActivity`)
 * - les réglages internes de l'application Météo.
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

                WallpaperSettingsContent(
                    appPreferences = appPrefs,
                    wallpaperPreferences = wpPrefs,
                    cities = cities,
                    previewCity = previewTriple.first,
                    previewSnapshot = previewTriple.second,
                    previewAlertsCache = previewTriple.third,
                    isPowerSaveMode = isPowerSave,
                    onUpdatePreferences = { updated ->
                        scope.launch {
                            store.saveWallpaperPreferences(updated)
                            WallpaperWeatherWorker.triggerImmediateIfStale(context)
                            if (com.example.widget.MeteoWidgetUpdater.hasAnyWidget(context)) {
                                runCatching { com.example.widget.MeteoWidgetUpdater.updateAll(context) }
                            }
                        }
                    },
                    onApplyWallpaper = { WallpaperLauncher.openLiveWallpaperChooser(context) },
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun WallpaperSettingsContent(
    appPreferences: AppPreferences,
    wallpaperPreferences: WallpaperPreferences,
    cities: List<City>,
    previewCity: City,
    previewSnapshot: WeatherSnapshot?,
    previewAlertsCache: CityAlertsCache?,
    isPowerSaveMode: Boolean,
    onUpdatePreferences: (WallpaperPreferences) -> Unit,
    onApplyWallpaper: () -> Unit,
    onBack: () -> Unit
) {
    val defaultCityName = cities.firstOrNull { it.id == appPreferences.defaultCityId }?.name
        ?: City.DEFAULT_PAU.name
    var previewTransitionActive by remember { mutableStateOf(false) }
    var previewTransitionProgress by remember { mutableFloatStateOf(0.45f) }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(MeteoSurfaceDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Barre supérieure
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("wp_settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.wallpaper_settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val settingsContext = LocalContext.current
            val previewBaseScene = remember(
                previewSnapshot,
                previewCity.latitude,
                previewCity.longitude,
                previewAlertsCache,
                appPreferences.demoWeatherVariant,
                appPreferences.demoPhenomena,
                appPreferences.demoMoonPhase,
                appPreferences.demoPrecipitationMmH,
                appPreferences.demoForceNight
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
                settingsContext,
                wallpaperPreferences.colorSource,
                wallpaperPreferences.manualPalettePreset,
                wallpaperPreferences.paletteIntensity,
                previewBaseScene
            ) {
                SystemPaletteExtractor.resolveForScene(
                    context = settingsContext,
                    prefs = wallpaperPreferences,
                    scene = previewBaseScene,
                    hasSevereAlert = false
                )
            }

            // Aperçu en temps réel utilisant le même moteur unique NativeSceneRenderer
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
                previewTransitionProgress = if (previewTransitionActive) previewTransitionProgress else null,
                wallpaperPrefs = wallpaperPreferences,
                tempUnit = appPreferences.temperatureUnit,
                isPowerSaveMode = isPowerSaveMode
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = onApplyWallpaper,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeteoPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_live_wallpaper_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.action_apply_wallpaper),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Animations du fond d'écran
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wallpaper_setting_animations),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (isPowerSaveMode) {
                            "Pause automatique active (économie d'énergie)"
                        } else {
                            "S'arrête automatiquement écran éteint ou app ouverte"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isPowerSaveMode) Color(0xFFFFD86B) else TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.animationsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(wallpaperPreferences.copy(animationsEnabled = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_animations_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Infos discrètes optionnelles
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wallpaper_setting_info),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Température et condition affichées discrètement en haut",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.showDiscreetInfo,
                    onCheckedChange = { show ->
                        onUpdatePreferences(wallpaperPreferences.copy(showDiscreetInfo = show))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_info_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Indicateur d'alerte météo discret (activé par défaut)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wallpaper_setting_alerts),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Pastille colorée discrète lorsqu'une vigilance ou alerte est active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.showAlerts,
                    onCheckedChange = { show ->
                        onUpdatePreferences(wallpaperPreferences.copy(showAlerts = show))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_alerts_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Effets catastrophe combinés dans la scène (la pastille reste affichée si désactivé)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.setting_disaster_effects),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.wallpaper_setting_disaster_effects_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.showDisasterEffects,
                    onCheckedChange = { show ->
                        onUpdatePreferences(wallpaperPreferences.copy(showDisasterEffects = show))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_disaster_effects_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // LOT 5 : Mode d'affichage des éléments superposés (scène pure / alertes graves / par défaut)
            Text(
                text = "Affichage sur le fond d'écran",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = wallpaperPreferences.overlayMode.descFr,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiaryWhite
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WallpaperOverlayMode.entries.forEach { mode ->
                    FilterChip(
                        selected = wallpaperPreferences.overlayMode == mode,
                        onClick = {
                            onUpdatePreferences(wallpaperPreferences.copy(overlayMode = mode))
                        },
                        label = { Text(mode.labelFr, maxLines = 1) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MeteoPrimary,
                            selectedLabelColor = Color.White,
                            labelColor = TextSecondaryWhite
                        ),
                        modifier = Modifier.testTag("wp_overlay_mode_${mode.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // v0.13.0 : Couleurs Material You / Palette depuis la scène
            WallpaperColorPaletteSection(
                prefs = wallpaperPreferences,
                resolvedPalette = previewPalette,
                onUpdate = onUpdatePreferences
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // LOT 4 : Fond d'écran qui reste dans la nuit jusqu'à l'heure de lever
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rester en nuit jusqu'au lever",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Garde une scène nocturne apaisante jusqu'à votre réveil. Les alertes graves restent immédiatement visibles.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.holdNightUntilWake,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(wallpaperPreferences.copy(holdNightUntilWake = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_night_hold_toggle")
                )
            }

            if (wallpaperPreferences.holdNightUntilWake) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable {
                            TimePickerDialog(
                                settingsContext,
                                { _, h, m ->
                                    onUpdatePreferences(
                                        wallpaperPreferences.copy(wakeHourWeekday = h, wakeMinuteWeekday = m)
                                    )
                                },
                                wallpaperPreferences.wakeHourWeekday,
                                wallpaperPreferences.wakeMinuteWeekday,
                                true
                            ).show()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("wp_wake_weekday_picker")
                ) {
                    Text(
                        text = if (wallpaperPreferences.wakeDifferentWeekend) "Lever en semaine" else "Heure de lever",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = WallpaperPreferences.formatTime(
                            wallpaperPreferences.wakeHourWeekday,
                            wallpaperPreferences.wakeMinuteWeekday
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = RainAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Horaire différent le week-end",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Switch(
                        checked = wallpaperPreferences.wakeDifferentWeekend,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences(wallpaperPreferences.copy(wakeDifferentWeekend = enabled))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MeteoPrimary
                        ),
                        modifier = Modifier.testTag("wp_wake_weekend_toggle")
                    )
                }

                if (wallpaperPreferences.wakeDifferentWeekend) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable {
                                TimePickerDialog(
                                    settingsContext,
                                    { _, h, m ->
                                        onUpdatePreferences(
                                            wallpaperPreferences.copy(wakeHourWeekend = h, wakeMinuteWeekend = m)
                                        )
                                    },
                                    wallpaperPreferences.wakeHourWeekend,
                                    wallpaperPreferences.wakeMinuteWeekend,
                                    true
                                ).show()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("wp_wake_weekend_picker")
                    ) {
                        Text(
                            text = "Lever le week-end",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                        Text(
                            text = WallpaperPreferences.formatTime(
                                wallpaperPreferences.wakeHourWeekend,
                                wallpaperPreferences.wakeMinuteWeekend
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = RainAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Appliquer aussi dans l'application",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Désactivé par défaut : seul le fond d'écran est concerné",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiaryWhite
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = wallpaperPreferences.applyNightHoldToApp,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences(wallpaperPreferences.copy(applyNightHoldToApp = enabled))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MeteoPrimary
                        ),
                        modifier = Modifier.testTag("wp_night_hold_app_toggle")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            val dndActiveNow = remember(settingsContext) { SystemQuietModeDetector.isDndActive(settingsContext) }
            val silentActiveNow = remember(settingsContext) { SystemQuietModeDetector.isSilentActive(settingsContext) }
            Text(
                text = "Déclencheurs de nuit forcée",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = "Cochez individuellement les états qui basculent la scène en nuit douce. Les alertes graves restent immédiatement visibles.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 1. Ne pas déranger
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ne pas déranger",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = if (dndActiveNow) "Actif actuellement sur l'appareil" else "Filtre d'interruption Android activé",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (dndActiveNow) RainAccent else TextTertiaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.forceNightOnDnd,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(wallpaperPreferences.copy(forceNightOnDnd = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_force_night_dnd_toggle")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Mode silencieux
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mode silencieux",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = if (silentActiveNow) "Actif actuellement sur l'appareil" else "Sonnerie coupée (hors vibreur seul)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (silentActiveNow) RainAccent else TextTertiaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.forceNightOnSilent,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(wallpaperPreferences.copy(forceNightOnSilent = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_force_night_silent_toggle")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Mode Sommeil
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mode Sommeil",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Détecté via le filtre d'interruption système activé par Bien-être numérique / Sommeil",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = wallpaperPreferences.forceNightOnBedtime,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(wallpaperPreferences.copy(forceNightOnBedtime = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_force_night_bedtime_toggle")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aperçu transition lever (10 min)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Simule dans l'aperçu le coucher de lune, l'aube et le lever du soleil derrière la crête.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = previewTransitionActive,
                    onCheckedChange = { previewTransitionActive = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("wp_preview_transition_toggle")
                )
            }
            if (previewTransitionActive) {
                Spacer(modifier = Modifier.height(4.dp))
                val minutesLabel = (previewTransitionProgress * NightHoldResolver.FADE_DURATION_MINUTES)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nuit",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiaryWhite
                    )
                    Text(
                        text = String.format(java.util.Locale.FRANCE, "+%.1f min / 10 min", minutesLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = RainAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Jour",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiaryWhite
                    )
                }
                Slider(
                    value = previewTransitionProgress,
                    onValueChange = { previewTransitionProgress = it },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = RainAccent,
                        activeTrackColor = RainAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wp_preview_transition_slider")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            ForcedNightStyleSection(
                baseScene = previewBaseScene,
                selectedStyle = wallpaperPreferences.forcedNightStyle,
                palette = previewPalette,
                onSelectStyle = { style ->
                    onUpdatePreferences(wallpaperPreferences.copy(forcedNightStyle = style))
                }
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // v0.13.0 : Animations discrètes de fêtes et événements astronomiques (mode démo inclus)
            FestiveAnimationsSection(
                prefs = wallpaperPreferences,
                cityCountry = previewCity.country,
                onUpdate = onUpdatePreferences
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Intensité des particules
            Text(
                text = stringResource(R.string.wallpaper_setting_intensity),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ParticleIntensity.entries.forEach { level ->
                    FilterChip(
                        selected = wallpaperPreferences.particleIntensity == level,
                        onClick = {
                            onUpdatePreferences(wallpaperPreferences.copy(particleIntensity = level))
                        },
                        label = { Text(level.labelFr) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MeteoPrimary,
                            selectedLabelColor = Color.White,
                            labelColor = TextSecondaryWhite
                        ),
                        modifier = Modifier.testTag("wp_intensity_${level.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Ville affichée par le fond d'écran
            Text(
                text = stringResource(R.string.wallpaper_setting_city),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Option 1 : suivre automatiquement la ville par défaut de l'app
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onUpdatePreferences(wallpaperPreferences.copy(cityIdOverride = null))
                    }
                    .padding(vertical = 6.dp)
            ) {
                RadioButton(
                    selected = wallpaperPreferences.cityIdOverride == null,
                    onClick = {
                        onUpdatePreferences(wallpaperPreferences.copy(cityIdOverride = null))
                    },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = RainAccent,
                        unselectedColor = TextTertiaryWhite
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "Suivre la ville par défaut ($defaultCityName)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Recommandé : reste synchronisé avec l'application",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiaryWhite
                    )
                }
            }

            cities.forEach { city ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onUpdatePreferences(wallpaperPreferences.copy(cityIdOverride = city.id))
                        }
                        .padding(vertical = 6.dp)
                ) {
                    RadioButton(
                        selected = wallpaperPreferences.cityIdOverride == city.id,
                        onClick = {
                            onUpdatePreferences(wallpaperPreferences.copy(cityIdOverride = city.id))
                        },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = RainAccent,
                            unselectedColor = TextTertiaryWhite
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = city.name + if (city.isCurrentLocation) " (Position GPS)" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Actualisation météo et alertes en arrière-plan toutes les 30 minutes (WorkManager) et au déverrouillage si les données ont plus de 20 minutes.",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun WallpaperLivePreviewCard(
    cityName: String,
    cityCountry: String?,
    cityLatitude: Double,
    cityLongitude: Double,
    snapshot: WeatherSnapshot?,
    alertsCache: CityAlertsCache?,
    demoDisaster: DemoDisasterConfig?,
    demoWeatherVariant: WeatherVariant?,
    demoPhenomena: Set<ScenePhenomenon>,
    demoMoonPhase: com.example.model.MoonPhase?,
    demoPrecipitationMmH: Double?,
    demoForceNight: Boolean,
    previewTransitionProgress: Float?,
    wallpaperPrefs: WallpaperPreferences,
    tempUnit: com.example.model.TemperatureUnit,
    isPowerSaveMode: Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember { ParticleEngine(seed = 2026) }
    val renderer = remember { NativeSceneRenderer() }
    var tick by remember { mutableLongStateOf(0L) }

    val scene = remember(
        snapshot,
        cityLatitude,
        cityLongitude,
        alertsCache,
        demoWeatherVariant,
        demoPhenomena,
        demoMoonPhase,
        demoPrecipitationMmH,
        demoForceNight,
        wallpaperPrefs.forcedNightStyle
    ) {
        buildPreviewScene(
            snapshot = snapshot,
            cityLatitude = cityLatitude,
            cityLongitude = cityLongitude,
            alertsCache = alertsCache,
            demoWeatherVariant = demoWeatherVariant,
            demoPhenomena = demoPhenomena,
            demoMoonPhase = demoMoonPhase,
            demoPrecipitationMmH = demoPrecipitationMmH,
            demoForceNight = demoForceNight,
            forcedNightStyle = wallpaperPrefs.forcedNightStyle
        )
    }
    val previewNow = remember(alertsCache, demoDisaster, snapshot) { System.currentTimeMillis() }
    val effectiveAlerts = remember(alertsCache, demoDisaster, cityName, previewNow) {
        val realAlerts = alertsCache?.activeAlerts(previewNow).orEmpty()
        val demoAlert = demoDisaster?.let { DemoAlertFactory.build(it, cityName, previewNow) }
        AlertUtils.mergeWithDemo(realAlerts, demoAlert)
    }
    val previewZone = remember(snapshot) {
        snapshot?.let {
            com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
        } ?: java.time.ZoneId.systemDefault()
    }
    val isQuietNow = remember(context, wallpaperPrefs, previewNow) {
        SystemQuietModeDetector.isQuietModeActive(context, wallpaperPrefs)
    }
    val nightHold = remember(scene, wallpaperPrefs, previewNow, previewZone, effectiveAlerts, isQuietNow) {
        NightHoldResolver.resolve(
            realScene = scene,
            prefs = wallpaperPrefs,
            epochMillis = previewNow,
            zoneId = previewZone,
            activeAlerts = effectiveAlerts,
            isQuietModeActive = isQuietNow
        )
    }
    val displayedScene = when {
        previewTransitionProgress != null ->
            NightHoldResolver.applyForcedNightStyle(
                realScene = scene,
                style = wallpaperPrefs.forcedNightStyle,
                transition = NightHoldResolver.previewTransition(
                    progress = previewTransitionProgress,
                    isRisingToDay = true
                )
            )
        nightHold.isHeldInNight && nightHold.isTransitioning && nightHold.celestialTransition != null ->
            NightHoldResolver.applyForcedNightStyle(
                realScene = scene,
                style = wallpaperPrefs.forcedNightStyle,
                transition = nightHold.celestialTransition
            )
        nightHold.isHeldInNight && nightHold.nightScene != null && nightHold.fadeToRealProgress <= 0.005f ->
            nightHold.nightScene.copy(celestialTransition = null)
        else -> scene.copy(celestialTransition = null)
    }
    val displayedPreviousScene: WeatherScene? = null
    val displayedProgress = 1f
    val hasSevereAlert = effectiveAlerts.any { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
    val previewPalette = remember(
        context,
        wallpaperPrefs.colorSource,
        wallpaperPrefs.manualPalettePreset,
        wallpaperPrefs.paletteIntensity,
        displayedScene,
        hasSevereAlert
    ) {
        SystemPaletteExtractor.resolveForScene(
            context = context,
            prefs = wallpaperPrefs,
            scene = displayedScene,
            hasSevereAlert = hasSevereAlert
        )
    }
    val previewFestiveEvent = remember(
        previewNow,
        previewZone,
        cityCountry,
        cityLatitude,
        cityLongitude,
        displayedScene.timeOfDay,
        displayedScene.forcedNightStyle,
        wallpaperPrefs.festiveEnabled,
        wallpaperPrefs.enabledFestiveCategories,
        wallpaperPrefs.birthdayMonth,
        wallpaperPrefs.birthdayDay,
        wallpaperPrefs.demoFestiveEvent,
        hasSevereAlert
    ) {
        HolidayCalendar.resolveActiveEvent(
            epochMillis = previewNow,
            zoneId = previewZone,
            cityCountry = cityCountry,
            cityLatitude = cityLatitude,
            cityLongitude = cityLongitude,
            isNight = displayedScene.timeOfDay == TimeOfDay.NIGHT || displayedScene.forcedNightStyle != null,
            prefs = wallpaperPrefs,
            hasSevereAlert = hasSevereAlert
        )
    }
    val disasterOverlay = remember(effectiveAlerts, wallpaperPrefs.showDisasterEffects, hasSevereAlert) {
        DisasterOverlay.fromAlerts(
            activeAlerts = effectiveAlerts,
            enabled = wallpaperPrefs.showDisasterEffects || hasSevereAlert
        )
    }
    val windAlertFloor = remember(effectiveAlerts) {
        com.example.model.SceneWindResolver.floorFromAlerts(effectiveAlerts)
    }
    val animate = wallpaperPrefs.animationsEnabled && !isPowerSaveMode
    val latestScene by androidx.compose.runtime.rememberUpdatedState(displayedScene)
    val latestDisaster by androidx.compose.runtime.rememberUpdatedState(disasterOverlay)
    val latestWindFloor by androidx.compose.runtime.rememberUpdatedState(windAlertFloor)

    LaunchedEffect(
        lifecycleOwner,
        animate,
        if (!animate) displayedScene.windSpeedKmh else 0.0,
        if (!animate) displayedScene.windDirectionDeg else 0.0,
        if (!animate) displayedScene.windGustsKmh else 0.0,
        if (!animate) displayedScene.variant else null,
        if (!animate) windAlertFloor else null
    ) {
        fun boostFor(s: WeatherScene) = when (s.variant) {
            WeatherVariant.HEAVY_THUNDERSTORM, WeatherVariant.SEVERE_THUNDERSTORM -> 2.1f
            WeatherVariant.ISOLATED_THUNDERSTORMS -> 0.65f
            else -> 1.0f
        }
        if (!animate) {
            val s = latestScene
            engine.step(0.016f, s.windSpeedKmh, s.windDirectionDeg, s.windGustsKmh, boostFor(s), s.variant, latestWindFloor, s, latestDisaster)
            tick = System.nanoTime()
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) {
                val now = withFrameNanos { it }
                if (last != 0L) {
                    val s = latestScene
                    engine.step((now - last) / 1_000_000_000f, s.windSpeedKmh, s.windDirectionDeg, s.windGustsKmh, boostFor(s), s.variant, latestWindFloor, s, latestDisaster)
                    tick = now
                }
                last = now
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, GlassWhiteBorder, RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val unused = tick
            if (unused >= 0L) {
                drawIntoCanvas { canvas ->
                    renderer.renderFrame(
                        canvas = canvas.nativeCanvas,
                        width = size.width,
                        height = size.height,
                        activeScene = displayedScene,
                        previousScene = displayedPreviousScene,
                        transitionProgress = displayedProgress,
                        engine = engine,
                        particleScale = wallpaperPrefs.particleIntensity.scale,
                        forWallpaper = true,
                        activeDisaster = disasterOverlay,
                        activePalette = previewPalette,
                        activeFestiveEvent = previewFestiveEvent
                    )
                    val mode = wallpaperPrefs.overlayMode
                    val drawInfo = mode == WallpaperOverlayMode.DEFAULT && wallpaperPrefs.showDiscreetInfo && snapshot != null
                    if (drawInfo && snapshot != null) {
                        renderer.drawDiscreetWeatherOverlay(
                            canvas = canvas.nativeCanvas,
                            width = size.width,
                            height = size.height,
                            temperatureText = WeatherFormatter.formatTemp(snapshot.current.temperatureC, tempUnit),
                            conditionText = scene.displayLabelFr(snapshot.current.weatherCode),
                            cityText = cityName
                        )
                    }
                    if (hasSevereAlert || (mode != WallpaperOverlayMode.NONE && (wallpaperPrefs.showAlerts || mode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY))) {
                        val visibleAlerts = if (mode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY ||
                            (mode == WallpaperOverlayMode.NONE && hasSevereAlert)
                        ) {
                            effectiveAlerts.filter { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
                        } else {
                            effectiveAlerts
                        }
                        if (visibleAlerts.isNotEmpty()) {
                            val specs = visibleAlerts.map { alert ->
                                val demoPrefix = if (alert.isDemo) "Démo • " else ""
                                AlertBadgeSpec(
                                    severityColorArgb = alert.severity.accentColorArgb.toInt(),
                                    labelText = "$demoPrefix${alert.severity.labelFr} • ${alert.phenomenon.shortLabelFr}"
                                )
                            }
                            renderer.drawDiscreetAlertBadges(
                                canvas = canvas.nativeCanvas,
                                width = size.width,
                                height = size.height,
                                badges = specs,
                                belowDiscreetInfo = drawInfo
                            )
                        }
                    }
                }
            }
        }

        // Simulation discrète de lisibilité d'icônes en bas de l'aperçu
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.34f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            val festiveSuffix = previewFestiveEvent?.let { " • ${it.labelFr}" } ?: ""
            Text(
                text = "Aperçu • $cityName$festiveSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

private fun buildPreviewScene(
    snapshot: WeatherSnapshot?,
    cityLatitude: Double,
    cityLongitude: Double,
    alertsCache: CityAlertsCache?,
    demoWeatherVariant: WeatherVariant?,
    demoPhenomena: Set<ScenePhenomenon>,
    demoMoonPhase: com.example.model.MoonPhase?,
    demoPrecipitationMmH: Double?,
    demoForceNight: Boolean,
    forcedNightStyle: com.example.model.ForcedNightStyle
): WeatherScene {
    val now = System.currentTimeMillis()
    val realAlerts = alertsCache?.activeAlerts(now).orEmpty()
    val hasWildfire = realAlerts.any {
        it.phenomenon == com.example.model.AlertPhenomenon.WILDFIRE ||
            it.phenomenon == com.example.model.AlertPhenomenon.AIR_QUALITY
    }
    val tod = snapshot?.currentTimeOfDay(now) ?: TimeOfDay.DAY
    val zone = snapshot?.let {
        com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
    } ?: java.time.ZoneId.systemDefault()
    val moon = com.example.model.MoonCalculator.resolve(demoMoonPhase, now, cityLatitude, zone)
    val raw = when {
        demoWeatherVariant != null -> demoWeatherVariant.toDemoScene(tod, demoPhenomena).copy(
            moonInfo = moon,
            precipitationRateMmH = demoPrecipitationMmH,
            snowfallRateCmH = PrecipitationScale.demoSnowfallFromMmH(demoPrecipitationMmH),
            isPrecipitationDemo = demoPrecipitationMmH != null
        )
        snapshot != null -> {
            val real = snapshot.currentScene(
                nowEpochMillis = now,
                latitude = cityLatitude,
                longitude = cityLongitude,
                hasWildfireOrSmokeAlert = hasWildfire,
                activeAlerts = realAlerts,
                demoMoonPhase = demoMoonPhase,
                demoPrecipitationMmH = demoPrecipitationMmH
            )
            if (demoPhenomena.isNotEmpty()) real.copy(phenomena = real.phenomena + demoPhenomena) else real
        }
        else -> WeatherScene(
            kind = SceneKind.CLEAR_DAY,
            timeOfDay = TimeOfDay.DAY,
            intensity = 0,
            windSpeedKmh = 10.0,
            windDirectionDeg = 0.0,
            cloudCoverage = 0.2f,
            phenomena = demoPhenomena,
            moonInfo = moon,
            precipitationRateMmH = demoPrecipitationMmH,
            snowfallRateCmH = PrecipitationScale.demoSnowfallFromMmH(demoPrecipitationMmH),
            isPrecipitationDemo = demoPrecipitationMmH != null
        )
    }
    return if (demoForceNight) {
        NightHoldResolver.applyForcedNightStyle(raw, forcedNightStyle)
    } else {
        raw
    }
}
