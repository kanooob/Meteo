package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AirQualityStatus
import com.example.model.AlertPhenomenon
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.CityWeatherState
import com.example.model.DemoAlertFactory
import com.example.model.DisasterOverlay
import com.example.model.MetricDetailType
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.TimeOfDay
import com.example.model.WeatherAlert
import com.example.model.WeatherFormatter
import com.example.model.WeatherScene
import com.example.model.WeatherSnapshot
import com.example.model.WeatherUiState
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.example.model.WmoWeather
import com.example.ui.background.DynamicWeatherBackground
import com.example.ui.components.AlertBannerStack
import com.example.ui.components.DailyForecastCard
import com.example.ui.components.GlassCard
import com.example.ui.components.HourlyForecastCard
import com.example.ui.components.WeatherDetailGrid
import com.example.ui.components.WeatherVectorIcon
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.example.model.AlertSeverity
import com.example.model.HolidayCalendar
import com.example.model.NightHoldResolver
import com.example.model.WallpaperColorSource
import com.example.ui.components.LocalMeteoCardPalette
import com.example.ui.screens.settings.countActiveDemoOverrides
import com.example.wallpaper.SystemPaletteExtractor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherDashboardScreen(
    uiState: WeatherUiState,
    onPageSelected: (Int) -> Unit,
    onRefresh: () -> Unit,
    onRetryCity: (City) -> Unit,
    onLocateClick: () -> Unit,
    onSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismissBanner: () -> Unit,
    onAlertClick: (WeatherAlert) -> Unit,
    onMetricClick: (MetricDetailType) -> Unit = {},
    onDisableDemo: () -> Unit = {},
    onResetAllDemo: () -> Unit = {},
    onDismissUnreachableSources: (Collection<com.example.model.AlertSource>) -> Unit = {},
    onClosePreviewCity: () -> Unit = {},
    onSavePreviewCity: () -> Unit = {}
) {
    // Horloge légère (1 tick/min, ou 1 s pendant la transition de lever) pour expirer les alertes et synchroniser lever/coucher
    val context = androidx.compose.ui.platform.LocalContext.current
    var nowEpochMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        nowEpochMillis = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowEpochMillis = System.currentTimeMillis()
        }
    }

    val activeSnapshot = uiState.activeWeather.snapshot
    val realAlerts = remember(uiState.activeWeather.alertsCache, nowEpochMillis) {
        uiState.activeWeather.alertsCache?.activeAlerts(nowEpochMillis).orEmpty()
    }
    val demoAlert = remember(uiState.preferences.demoDisaster, uiState.activeCity.name, nowEpochMillis / 60_000L) {
        uiState.preferences.demoDisaster?.let { config ->
            DemoAlertFactory.build(config, uiState.activeCity.name, nowEpochMillis)
        }
    }
    val activeAlerts = remember(realAlerts, demoAlert) {
        AlertUtils.mergeWithDemo(realAlerts, demoAlert)
    }
    val hasWildfireOrSmoke = remember(activeAlerts) {
        activeAlerts.any { it.phenomenon == AlertPhenomenon.WILDFIRE || it.phenomenon == AlertPhenomenon.AIR_QUALITY }
    }
    val activeScene = remember(
        activeSnapshot,
        uiState.activeCity.latitude,
        uiState.activeCity.longitude,
        hasWildfireOrSmoke,
        realAlerts,
        uiState.preferences.demoWeatherVariant,
        uiState.preferences.demoPhenomena,
        uiState.preferences.demoMoonPhase,
        uiState.preferences.demoPrecipitationMmH,
        uiState.preferences.demoForceNight,
        nowEpochMillis / 60_000L
    ) {
        val realTimeOfDay = activeSnapshot?.currentTimeOfDay(nowEpochMillis) ?: TimeOfDay.DAY
        val zone = activeSnapshot?.let {
            com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
        } ?: java.time.ZoneId.systemDefault()
        val resolvedMoon = com.example.model.MoonCalculator.resolve(
            demoPhase = uiState.preferences.demoMoonPhase,
            epochMillis = nowEpochMillis,
            latitude = uiState.activeCity.latitude,
            longitude = uiState.activeCity.longitude,
            zoneId = zone
        )
        val demoVariant = uiState.preferences.demoWeatherVariant
        val demoMm = uiState.preferences.demoPrecipitationMmH
        val baseScene = when {
            demoVariant != null -> com.example.model.SkyRealismEnricher.enrichFallback(
                scene = demoVariant.toDemoScene(
                    fallbackTimeOfDay = realTimeOfDay,
                    extraPhenomena = uiState.preferences.demoPhenomena
                ).copy(
                    moonInfo = resolvedMoon,
                    precipitationRateMmH = demoMm,
                    snowfallRateCmH = com.example.model.PrecipitationScale.demoSnowfallFromMmH(demoMm),
                    isPrecipitationDemo = demoMm != null
                ),
                epochMillis = nowEpochMillis,
                latitude = uiState.activeCity.latitude,
                longitude = uiState.activeCity.longitude,
                zoneId = zone
            )
            activeSnapshot != null -> {
                val realScene = activeSnapshot.currentScene(
                    nowEpochMillis = nowEpochMillis,
                    latitude = uiState.activeCity.latitude,
                    longitude = uiState.activeCity.longitude,
                    hasWildfireOrSmokeAlert = hasWildfireOrSmoke,
                    activeAlerts = realAlerts,
                    demoMoonPhase = uiState.preferences.demoMoonPhase,
                    demoPrecipitationMmH = demoMm
                )
                if (uiState.preferences.demoPhenomena.isNotEmpty()) {
                    realScene.copy(phenomena = realScene.phenomena + uiState.preferences.demoPhenomena)
                } else {
                    realScene
                }
            }
            else -> com.example.model.SkyRealismEnricher.enrichFallback(
                scene = WeatherScene(
                    kind = SceneKind.CLEAR_DAY,
                    timeOfDay = TimeOfDay.DAY,
                    intensity = 0,
                    windSpeedKmh = 8.0,
                    windDirectionDeg = 0.0,
                    cloudCoverage = 0.1f,
                    phenomena = uiState.preferences.demoPhenomena,
                    moonInfo = resolvedMoon,
                    precipitationRateMmH = demoMm,
                    snowfallRateCmH = com.example.model.PrecipitationScale.demoSnowfallFromMmH(demoMm),
                    isPrecipitationDemo = demoMm != null
                ),
                epochMillis = nowEpochMillis,
                latitude = uiState.activeCity.latitude,
                longitude = uiState.activeCity.longitude,
                zoneId = zone
            )
        }
        if (uiState.preferences.demoForceNight) {
            NightHoldResolver.applyForcedNightStyle(baseScene, uiState.wallpaperPreferences.forcedNightStyle)
        } else {
            baseScene
        }
    }
    val activeDisaster = remember(activeAlerts, uiState.preferences.disasterEffectsEnabled) {
        DisasterOverlay.fromAlerts(activeAlerts, uiState.preferences.disasterEffectsEnabled)
    }
    val windAlertFloor = remember(activeAlerts) {
        com.example.model.SceneWindResolver.floorFromAlerts(activeAlerts)
    }
    val isQuietNow = remember(context, uiState.wallpaperPreferences, nowEpochMillis / 15_000L) {
        com.example.wallpaper.SystemQuietModeDetector.isQuietModeActive(context, uiState.wallpaperPreferences)
    }
    val nightHoldResult = remember(
        activeScene,
        uiState.wallpaperPreferences,
        activeSnapshot,
        activeAlerts,
        isQuietNow,
        nowEpochMillis / 1_000L
    ) {
        if (!uiState.wallpaperPreferences.applyNightHoldToApp) {
            null
        } else {
            val zone = activeSnapshot?.let {
                com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
            } ?: java.time.ZoneId.systemDefault()
            com.example.model.NightHoldResolver.resolve(
                realScene = activeScene,
                prefs = uiState.wallpaperPreferences,
                epochMillis = nowEpochMillis,
                zoneId = zone,
                activeAlerts = activeAlerts,
                isQuietModeActive = isQuietNow
            )
        }
    }
    LaunchedEffect(nightHoldResult?.isTransitioning) {
        if (nightHoldResult?.isTransitioning == true) {
            while (true) {
                delay(1_000L)
                nowEpochMillis = System.currentTimeMillis()
            }
        }
    }
    val backgroundScene = when {
        nightHoldResult?.isHeldInNight == true && nightHoldResult.isTransitioning && nightHoldResult.celestialTransition != null ->
            NightHoldResolver.applyForcedNightStyle(
                realScene = activeScene,
                style = uiState.wallpaperPreferences.forcedNightStyle,
                transition = nightHoldResult.celestialTransition
            )
        nightHoldResult?.isHeldInNight == true && nightHoldResult.fadeToRealProgress <= 0.005f ->
            (nightHoldResult.nightScene ?: activeScene).copy(celestialTransition = null)
        else -> activeScene.copy(celestialTransition = null)
    }
    val hasSevereAlert = remember(activeAlerts) {
        activeAlerts.any { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
    }
    val activeZone = remember(activeSnapshot) {
        activeSnapshot?.let {
            com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
        } ?: java.time.ZoneId.systemDefault()
    }
    val activePalette = remember(
        context,
        uiState.wallpaperPreferences.colorSource,
        uiState.wallpaperPreferences.manualPalettePreset,
        uiState.wallpaperPreferences.customPrimaryArgb,
        uiState.wallpaperPreferences.customSecondaryArgb,
        uiState.wallpaperPreferences.customTertiaryArgb,
        uiState.wallpaperPreferences.paletteIntensity,
        backgroundScene,
        hasSevereAlert
    ) {
        SystemPaletteExtractor.resolveForScene(
            context = context,
            prefs = uiState.wallpaperPreferences,
            scene = backgroundScene,
            hasSevereAlert = hasSevereAlert
        )
    }
    val appCardPalette = if (uiState.wallpaperPreferences.applyPaletteToApp &&
        uiState.wallpaperPreferences.colorSource != WallpaperColorSource.WEATHER_DEFAULT
    ) {
        activePalette
    } else {
        null
    }
    val activeFestiveEvent = remember(
        nowEpochMillis / 60_000L,
        activeZone,
        uiState.activeCity.country,
        uiState.activeCity.latitude,
        uiState.activeCity.longitude,
        backgroundScene.timeOfDay,
        backgroundScene.forcedNightStyle,
        uiState.wallpaperPreferences.festiveEnabled,
        uiState.wallpaperPreferences.enabledFestiveCategories,
        uiState.wallpaperPreferences.birthdayMonth,
        uiState.wallpaperPreferences.birthdayDay,
        uiState.wallpaperPreferences.demoFestiveEvent,
        hasSevereAlert
    ) {
        HolidayCalendar.resolveActiveEvent(
            epochMillis = nowEpochMillis,
            zoneId = activeZone,
            cityCountry = uiState.activeCity.country,
            cityLatitude = uiState.activeCity.latitude,
            cityLongitude = uiState.activeCity.longitude,
            isNight = backgroundScene.timeOfDay == TimeOfDay.NIGHT || backgroundScene.forcedNightStyle != null,
            prefs = uiState.wallpaperPreferences,
            hasSevereAlert = hasSevereAlert
        )
    }
    val blendPrevScene: WeatherScene? = null
    val blendProgress: Float? = null

    val pagerState = rememberPagerState(
        initialPage = uiState.selectedCityIndex.coerceIn(0, (uiState.cities.size - 1).coerceAtLeast(0)),
        pageCount = { uiState.cities.size }
    )

    // Synchronise ViewModel -> Pager (ex. ajout de ville, GPS, sélection dans les favoris)
    LaunchedEffect(uiState.selectedCityIndex, uiState.cities.size) {
        val target = uiState.selectedCityIndex.coerceIn(0, (uiState.cities.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Synchronise Pager -> ViewModel (balayage horizontal)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page -> onPageSelected(page) }
    }

    CompositionLocalProvider(LocalMeteoCardPalette provides appCardPalette) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Fond dynamique animé plein écran derrière tout le contenu (scène combinée météo + catastrophe + fête)
        DynamicWeatherBackground(
            scene = backgroundScene,
            animationsEnabled = uiState.effectiveAnimationsEnabled,
            disasterOverlay = activeDisaster,
            windAlertFloor = windAlertFloor,
            blendPreviousScene = blendPrevScene,
            blendProgress = blendProgress,
            activePalette = if (uiState.wallpaperPreferences.applyPaletteToApp) activePalette else null,
            activeFestiveEvent = activeFestiveEvent
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Barre d'actions épurée en haut
            TopWeatherBar(
                cityCount = uiState.cities.size,
                activeIndex = uiState.selectedCityIndex,
                isLocating = uiState.isLocating,
                onFavoritesClick = onFavoritesClick,
                onLocateClick = onLocateClick,
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick
            )

            // Bandeau DÉMO toujours visible tant qu'une simulation est active, avec retour au réel en un appui
            val activeDemoCount = remember(uiState.preferences, uiState.wallpaperPreferences) {
                countActiveDemoOverrides(uiState.preferences, uiState.wallpaperPreferences)
            }
            AnimatedVisibility(
                visible = activeDemoCount > 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val demoDetails = remember(
                    uiState.preferences.demoDisaster,
                    uiState.preferences.demoWeatherVariant,
                    uiState.preferences.demoPrecipitationMmH,
                    uiState.preferences.demoForceNight,
                    uiState.preferences.demoMoonPhase,
                    uiState.preferences.demoPhenomena,
                    uiState.wallpaperPreferences.demoFestiveEvent
                ) {
                    buildList {
                        uiState.preferences.demoDisaster?.let { add(it.phenomenon.shortLabelFr) }
                        uiState.preferences.demoWeatherVariant?.let { add(it.labelFr) }
                        uiState.preferences.demoPrecipitationMmH?.let { mm ->
                            add(String.format(java.util.Locale.FRANCE, "%.1f mm/h", mm))
                        }
                        if (uiState.preferences.demoForceNight) add("Nuit")
                        uiState.preferences.demoMoonPhase?.let { add(it.labelFr) }
                        if (uiState.preferences.demoPhenomena.isNotEmpty()) {
                            add("${uiState.preferences.demoPhenomena.size} effet${if (uiState.preferences.demoPhenomena.size > 1) "s" else ""}")
                        }
                        uiState.wallpaperPreferences.demoFestiveEvent?.let { add(it.labelFr) }
                    }.joinToString(" · ")
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF3E2D12).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color(0xFFFFD86B).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("active_demo_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = "Mode démo actif",
                            tint = Color(0xFFFFD86B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DÉMO active · aperçu local",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE59E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (demoDetails.isNotEmpty()) {
                                Text(
                                    text = demoDetails,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = onResetAllDemo,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFD86B),
                                contentColor = Color(0xFF1F1606)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dashboard_exit_demo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Réel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Bannière informative (GPS refusé, erreur réseau discrète, etc.)
            AnimatedVisibility(
                visible = uiState.bannerMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.bannerMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.36f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissBanner) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = TextSecondaryWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Barre de consultation temporaire (ville recherchée jamais ajoutée silencieusement aux favoris)
            AnimatedVisibility(visible = uiState.transientPreviewCity != null) {
                uiState.transientPreviewCity?.let { preview ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E223D).copy(alpha = 0.86f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, RainAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("transient_preview_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = "Consultation : ${preview.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onSavePreviewCity,
                                colors = ButtonDefaults.buttonColors(containerColor = MeteoPrimary, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("save_preview_city_button")
                            ) {
                                Text("Ajouter", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = onClosePreviewCity,
                                modifier = Modifier.testTag("close_preview_city_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Quitter la consultation",
                                    tint = TextSecondaryWhite
                                )
                            }
                        }
                    }
                }
            }

            // Carrousel horizontal des villes favorites (ou ville consultée temporairement) avec pull-to-refresh
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                val preview = uiState.transientPreviewCity
                if (preview != null) {
                    CityWeatherPage(
                        cityState = uiState.weatherByCityId[preview.id] ?: CityWeatherState(city = preview),
                        alerts = activeAlerts,
                        tempUnit = uiState.preferences.temperatureUnit,
                        windUnit = uiState.preferences.windSpeedUnit,
                        nowEpochMillis = nowEpochMillis,
                        demoVariant = uiState.preferences.demoWeatherVariant,
                        demoMoonPhase = uiState.preferences.demoMoonPhase,
                        demoForceNight = uiState.preferences.demoForceNight,
                        hasAnyDemoActive = activeDemoCount > 0,
                        dismissedUnreachableSources = uiState.dismissedUnreachableSources,
                        onDismissUnreachableSources = onDismissUnreachableSources,
                        onAlertClick = onAlertClick,
                        onDisableDemo = onDisableDemo,
                        onRetry = { onRetryCity(preview) },
                        onMetricClick = onMetricClick
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        val city = uiState.cities.getOrNull(pageIndex) ?: uiState.activeCity
                        val cityState = uiState.weatherByCityId[city.id] ?: CityWeatherState(city = city)
                        val pageAlerts = if (pageIndex == uiState.selectedCityIndex) activeAlerts else {
                            cityState.alertsCache?.activeAlerts(nowEpochMillis).orEmpty()
                        }
                        CityWeatherPage(
                            cityState = cityState,
                            alerts = pageAlerts,
                            tempUnit = uiState.preferences.temperatureUnit,
                            windUnit = uiState.preferences.windSpeedUnit,
                            nowEpochMillis = nowEpochMillis,
                            demoVariant = uiState.preferences.demoWeatherVariant,
                            demoMoonPhase = uiState.preferences.demoMoonPhase,
                            demoForceNight = uiState.preferences.demoForceNight,
                            hasAnyDemoActive = activeDemoCount > 0,
                            dismissedUnreachableSources = uiState.dismissedUnreachableSources,
                            onDismissUnreachableSources = onDismissUnreachableSources,
                            onAlertClick = onAlertClick,
                            onDisableDemo = onDisableDemo,
                            onRetry = { onRetryCity(city) },
                            onMetricClick = onMetricClick
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun TopWeatherBar(
    cityCount: Int,
    activeIndex: Int,
    isLocating: Boolean,
    onFavoritesClick: () -> Unit,
    onLocateClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        IconButton(
            onClick = onFavoritesClick,
            modifier = Modifier.testTag("favorites_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.action_favorites),
                tint = Color.White
            )
        }

        // Indicateurs de pages si plusieurs villes
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f)
        ) {
            if (cityCount > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(cityCount) { idx ->
                        val active = idx == activeIndex
                        Box(
                            modifier = Modifier
                                .size(width = if (active) 16.dp else 6.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.42f)
                                )
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onLocateClick,
            enabled = !isLocating,
            modifier = Modifier.testTag("my_location_button")
        ) {
            if (isLocating) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.action_my_location),
                    tint = Color.White
                )
            }
        }

        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.testTag("search_city_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(R.string.action_search_city),
                tint = Color.White
            )
        }

        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.action_settings),
                tint = Color.White
            )
        }
    }
}

@Composable
private fun CityWeatherPage(
    cityState: CityWeatherState,
    alerts: List<WeatherAlert>,
    tempUnit: TemperatureUnit,
    windUnit: WindSpeedUnit,
    nowEpochMillis: Long,
    demoVariant: WeatherVariant?,
    demoMoonPhase: com.example.model.MoonPhase?,
    demoForceNight: Boolean,
    hasAnyDemoActive: Boolean,
    dismissedUnreachableSources: Set<com.example.model.AlertSource>,
    onDismissUnreachableSources: (Collection<com.example.model.AlertSource>) -> Unit,
    onAlertClick: (WeatherAlert) -> Unit,
    onDisableDemo: () -> Unit,
    onRetry: () -> Unit,
    onMetricClick: (MetricDetailType) -> Unit
) {
    val snapshot = cityState.snapshot
    val allUnreachable = cityState.alertsCache?.allApplicableSourcesUnreachable == true
    val visibleUnreachableEnum = remember(cityState.alertsCache, dismissedUnreachableSources, allUnreachable) {
        val raw = cityState.alertsCache?.unreachableSources.orEmpty()
        if (allUnreachable) raw else raw.filterNot { it in dismissedUnreachableSources }
    }
    // Signalement sobre une seule fois pour les sources secondaires (ex. ReliefWeb) ;
    // l'état détaillé reste visible dans Réglages > Alertes.
    LaunchedEffect(visibleUnreachableEnum, allUnreachable) {
        if (!allUnreachable && visibleUnreachableEnum.isNotEmpty()) {
            delay(7_000L)
            onDismissUnreachableSources(visibleUnreachableEnum)
        }
    }
    val unreachableSources = remember(visibleUnreachableEnum, snapshot, allUnreachable) {
        buildList {
            visibleUnreachableEnum.forEach { add(it.shortName) }
            if (snapshot?.airQualityStatus == AirQualityStatus.UNREACHABLE &&
                (allUnreachable || visibleUnreachableEnum.isNotEmpty() || cityState.alertsCache == null)
            ) {
                add("Qualité de l'air")
            }
        }
    }
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            // Section héros en haut (nom de ville, heure, grande température, condition, ressenti, max/min)
            item(key = "hero_${cityState.city.id}") {
                HeroHeader(
                    city = cityState.city,
                    snapshot = snapshot,
                    alertsCache = cityState.alertsCache,
                    isOfflineCached = cityState.isOfflineCached,
                    tempUnit = tempUnit,
                    nowEpochMillis = nowEpochMillis,
                    demoVariant = demoVariant,
                    demoForceNight = demoForceNight,
                    hasAnyDemoActive = hasAnyDemoActive,
                    onClick = if (snapshot != null) {
                        { onMetricClick(MetricDetailType.TEMPERATURE) }
                    } else {
                        null
                    }
                )
            }

            // Alertes défilables avec la page pour ne jamais masquer la ville ni recouvrir les tuiles
            if (alerts.isNotEmpty()) {
                item(key = "alerts_${cityState.city.id}") {
                    AlertBannerStack(
                        alerts = alerts,
                        timezoneId = snapshot?.timezone,
                        utcOffsetSeconds = snapshot?.utcOffsetSeconds,
                        onAlertClick = onAlertClick,
                        onDisableDemo = onDisableDemo
                    )
                }
            }

            // Notice sobre et refermable une fois pour les sources secondaires injoignables (ex. ReliefWeb)
            if (unreachableSources.isNotEmpty()) {
                item(key = "unreachable_sources_${cityState.city.id}") {
                    val isSingle = unreachableSources.size == 1
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1A1812).copy(alpha = 0.62f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Color(0xFFFFD86B).copy(alpha = if (allUnreachable) 0.58f else 0.30f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unreachable_sources_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = if (isSingle) "Source injoignable" else "Sources injoignables",
                                tint = Color(0xFFFFD86B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSingle) {
                                    "${unreachableSources.first()} est actuellement injoignable. État détaillé dans Réglages > Alertes."
                                } else {
                                    "Sources injoignables : ${unreachableSources.joinToString(", ")}."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.weight(1f)
                            )
                            if (!allUnreachable && visibleUnreachableEnum.isNotEmpty()) {
                                IconButton(
                                    onClick = { onDismissUnreachableSources(visibleUnreachableEnum) },
                                    modifier = Modifier.testTag("dismiss_unreachable_sources_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Masquer cette notice",
                                        tint = TextSecondaryWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when {
                snapshot != null -> {
                    item(key = "hourly_${cityState.city.id}") {
                        HourlyForecastCard(
                            hourly = snapshot.hourly,
                            tempUnit = tempUnit,
                            timezoneId = snapshot.timezone,
                            utcOffsetSeconds = snapshot.utcOffsetSeconds,
                            onCardClick = { onMetricClick(MetricDetailType.HOURLY) }
                        )
                    }
                    item(key = "daily_${cityState.city.id}") {
                        DailyForecastCard(
                            daily = snapshot.daily,
                            currentTempC = snapshot.current.temperatureC,
                            tempUnit = tempUnit,
                            onCardClick = { onMetricClick(MetricDetailType.DAILY) }
                        )
                    }
                    item(key = "details_${cityState.city.id}") {
                        val moon = remember(snapshot, cityState.city.latitude, cityState.city.longitude, demoMoonPhase, nowEpochMillis / 60_000L) {
                            snapshot.moonInfo(
                                nowEpochMillis = nowEpochMillis,
                                latitude = cityState.city.latitude,
                                longitude = cityState.city.longitude,
                                demoMoonPhase = demoMoonPhase
                            )
                        }
                        WeatherDetailGrid(
                            snapshot = snapshot,
                            windUnit = windUnit,
                            nowEpochMillis = nowEpochMillis,
                            moonInfo = moon,
                            onTileClick = onMetricClick
                        )
                    }
                    item(key = "attribution_${cityState.city.id}") {
                        Text(
                            text = "Météo : Open-Meteo • Alertes : MeteoAlarm, NWS, GDACS, ReliefWeb, USGS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiaryWhite,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 12.dp)
                                .navigationBarsPadding()
                        )
                    }
                }

                cityState.isLoading -> {
                    item(key = "loading_${cityState.city.id}") {
                        GlassCard {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Chargement de la météo…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                else -> {
                    item(key = "error_${cityState.city.id}") {
                        GlassCard {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp, horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = cityState.errorMessage ?: stringResource(R.string.error_no_network),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MeteoPrimary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("retry_weather_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroHeader(
    city: City,
    snapshot: WeatherSnapshot?,
    alertsCache: com.example.model.CityAlertsCache?,
    isOfflineCached: Boolean,
    tempUnit: TemperatureUnit,
    nowEpochMillis: Long,
    demoVariant: WeatherVariant?,
    demoForceNight: Boolean,
    hasAnyDemoActive: Boolean,
    onClick: (() -> Unit)? = null
) {
    val textShadow = Shadow(
        color = Color.Black.copy(alpha = 0.52f),
        offset = Offset(0f, 3f),
        blurRadius = 14f
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .let { mod ->
                if (onClick != null) mod.clickable(onClick = onClick).testTag("hero_temperature_button") else mod
            }
            .padding(top = 12.dp, bottom = 18.dp)
    ) {
        // Nom de la ville + icône position si GPS
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (city.isCurrentLocation) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = "Ma position",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = city.name,
                style = MaterialTheme.typography.displayMedium.copy(shadow = textShadow),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Heure de mise à jour (avec pastille hors ligne si cache, alignée sur le fuseau de la ville)
        if (snapshot != null) {
            val formattedTime = WeatherFormatter.formatTimestamp(
                snapshot.fetchedAtEpochMillis,
                snapshot.timezone,
                snapshot.utcOffsetSeconds
            )
            val statusLabel = if (isOfflineCached) {
                stringResource(R.string.label_offline_cached, formattedTime)
            } else {
                stringResource(R.string.label_updated_at, formattedTime)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isOfflineCached) Color.Black.copy(alpha = 0.30f) else Color.Transparent
                    )
                    .padding(horizontal = if (isOfflineCached) 10.dp else 0.dp, vertical = 2.dp)
            ) {
                if (isOfflineCached) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = RainAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                    color = if (isOfflineCached) Color.White else TextSecondaryWhite
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (snapshot != null) {
            val current = snapshot.current
            val today = snapshot.daily.firstOrNull()
            val pageRealAlerts = remember(alertsCache, nowEpochMillis / 60_000L) {
                alertsCache?.activeAlerts(nowEpochMillis).orEmpty()
            }
            val pageHasWildfire = remember(pageRealAlerts) {
                pageRealAlerts.any { it.phenomenon == AlertPhenomenon.WILDFIRE || it.phenomenon == AlertPhenomenon.AIR_QUALITY }
            }
            val conditionLabel = remember(
                demoVariant,
                snapshot,
                city.latitude,
                city.longitude,
                pageRealAlerts,
                pageHasWildfire,
                nowEpochMillis / 60_000L
            ) {
                demoVariant?.labelFr ?: snapshot.currentScene(
                    nowEpochMillis = nowEpochMillis,
                    latitude = city.latitude,
                    longitude = city.longitude,
                    hasWildfireOrSmokeAlert = pageHasWildfire,
                    activeAlerts = pageRealAlerts
                ).displayLabelFr(current.weatherCode)
            }

            // Température monumentale (88 sp, fine, style Samsung)
            Text(
                text = WeatherFormatter.formatTemp(current.temperatureC, tempUnit),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 94.sp,
                    fontWeight = FontWeight.Light,
                    shadow = textShadow
                ),
                color = Color.White
            )

            // Condition météo avec icône vectorielle fine (cohérente avec la variante démo et la nuit forcée)
            val heroIsDay = if (demoForceNight) false else snapshot.sunStatus(nowEpochMillis).isDaylightNow
            val heroIconCode = demoVariant?.let { v ->
                when (v.baseKind) {
                    SceneKind.CLEAR_DAY, SceneKind.CLEAR_DAWN_DUSK -> 0
                    SceneKind.CLEAR_NIGHT -> 0
                    SceneKind.CLOUDY -> if (v.defaultCloudCoverage < 0.65f) 2 else 3
                    SceneKind.FOG -> 45
                    SceneKind.RAIN -> if (v.defaultIntensity <= 1) 61 else 63
                    SceneKind.HEAVY_SHOWERS -> 82
                    SceneKind.SNOW -> 73
                    SceneKind.THUNDERSTORM -> 95
                    SceneKind.HAIL -> 96
                }
            } ?: current.weatherCode
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                WeatherVectorIcon(
                    weatherCode = heroIconCode,
                    isDay = heroIsDay,
                    size = 26.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = conditionLabel,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = textShadow
                    ),
                    color = Color.White
                )
                if (demoVariant != null || hasAnyDemoActive) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.demo_badge_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFD86B),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Ressenti et Max / Min du jour
            val feelsLike = stringResource(
                R.string.label_feels_like,
                WeatherFormatter.formatTemp(current.apparentTemperatureC, tempUnit)
            )
            val highLow = if (today != null) {
                "  •  Max ${WeatherFormatter.formatTemp(today.tempMaxC, tempUnit)}  Min ${WeatherFormatter.formatTemp(today.tempMinC, tempUnit)}"
            } else {
                ""
            }
            Text(
                text = "$feelsLike$highLow",
                style = MaterialTheme.typography.bodyLarge.copy(shadow = textShadow),
                color = TextSecondaryWhite
            )
        } else {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "--°",
                style = MaterialTheme.typography.displayLarge.copy(shadow = textShadow),
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}
