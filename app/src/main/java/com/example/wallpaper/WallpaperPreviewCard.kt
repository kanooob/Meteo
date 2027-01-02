package com.example.wallpaper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertUtils
import com.example.model.CityAlertsCache
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
import com.example.model.DisasterOverlay
import com.example.model.ForcedNightStyle
import com.example.model.HolidayCalendar
import com.example.model.MoonCalculator
import com.example.model.MoonPhase
import com.example.model.NightHoldResolver
import com.example.model.PrecipitationScale
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.SceneWindResolver
import com.example.model.SunCalculator
import com.example.model.TemperatureUnit
import com.example.model.TimeOfDay
import com.example.model.WallpaperOverlayMode
import com.example.model.WallpaperPreferences
import com.example.model.WeatherFormatter
import com.example.model.WeatherScene
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.ui.background.AlertBadgeSpec
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import com.example.ui.theme.GlassWhiteBorder
import java.time.ZoneId

/**
 * Aperçu en direct partagé entre les réglages de l'application et l'activité
 * de réglage du fond d'écran système, basé sur le moteur unique [NativeSceneRenderer].
 */
@Composable
fun WallpaperLivePreviewCard(
    cityName: String,
    cityCountry: String?,
    cityLatitude: Double,
    cityLongitude: Double,
    snapshot: WeatherSnapshot?,
    alertsCache: CityAlertsCache?,
    demoDisaster: DemoDisasterConfig?,
    demoWeatherVariant: WeatherVariant?,
    demoPhenomena: Set<ScenePhenomenon>,
    demoMoonPhase: MoonPhase?,
    demoPrecipitationMmH: Double?,
    demoForceNight: Boolean,
    previewTransitionProgress: Float?,
    wallpaperPrefs: WallpaperPreferences,
    tempUnit: TemperatureUnit,
    isPowerSaveMode: Boolean,
    previewHeight: Dp = 188.dp,
    modifier: Modifier = Modifier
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
            SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
        } ?: ZoneId.systemDefault()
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
    val hasSevereAlert = effectiveAlerts.any { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
    val previewPalette = remember(
        context,
        wallpaperPrefs.colorSource,
        wallpaperPrefs.manualPalettePreset,
        wallpaperPrefs.customPrimaryArgb,
        wallpaperPrefs.customSecondaryArgb,
        wallpaperPrefs.customTertiaryArgb,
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
        SceneWindResolver.floorFromAlerts(effectiveAlerts)
    }
    val animate = wallpaperPrefs.animationsEnabled && !isPowerSaveMode
    val latestScene by rememberUpdatedState(displayedScene)
    val latestDisaster by rememberUpdatedState(disasterOverlay)
    val latestWindFloor by rememberUpdatedState(windAlertFloor)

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
        modifier = modifier
            .fillMaxWidth()
            .height(previewHeight)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, GlassWhiteBorder, RoundedCornerShape(22.dp))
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
                        previousScene = null,
                        transitionProgress = 1f,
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

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.44f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            val festiveSuffix = previewFestiveEvent?.let { " • ${it.labelFr}" } ?: ""
            val nightSuffix = if (demoForceNight || nightHold.isHeldInNight) " • ${wallpaperPrefs.forcedNightStyle.shortLabelFr}" else ""
            Text(
                text = "Aperçu • $cityName$nightSuffix$festiveSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

fun buildPreviewScene(
    snapshot: WeatherSnapshot?,
    cityLatitude: Double,
    cityLongitude: Double,
    alertsCache: CityAlertsCache?,
    demoWeatherVariant: WeatherVariant?,
    demoPhenomena: Set<ScenePhenomenon>,
    demoMoonPhase: MoonPhase?,
    demoPrecipitationMmH: Double?,
    demoForceNight: Boolean,
    forcedNightStyle: ForcedNightStyle
): WeatherScene {
    val now = System.currentTimeMillis()
    val realAlerts = alertsCache?.activeAlerts(now).orEmpty()
    val hasWildfire = realAlerts.any {
        it.phenomenon == AlertPhenomenon.WILDFIRE ||
            it.phenomenon == AlertPhenomenon.AIR_QUALITY
    }
    val tod = snapshot?.currentTimeOfDay(now) ?: TimeOfDay.DAY
    val zone = snapshot?.let {
        SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
    } ?: ZoneId.systemDefault()
    val moon = MoonCalculator.resolve(demoMoonPhase, now, cityLatitude, zone, cityLongitude)
    val raw = when {
        demoWeatherVariant != null -> com.example.model.SkyRealismEnricher.enrichFallback(
            scene = demoWeatherVariant.toDemoScene(tod, demoPhenomena).copy(
                moonInfo = moon,
                precipitationRateMmH = demoPrecipitationMmH,
                snowfallRateCmH = PrecipitationScale.demoSnowfallFromMmH(demoPrecipitationMmH),
                isPrecipitationDemo = demoPrecipitationMmH != null
            ),
            epochMillis = now,
            latitude = cityLatitude,
            longitude = cityLongitude,
            zoneId = zone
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
        else -> com.example.model.SkyRealismEnricher.enrichFallback(
            scene = WeatherScene(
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
            ),
            epochMillis = now,
            latitude = cityLatitude,
            longitude = cityLongitude,
            zoneId = zone
        )
    }
    return if (demoForceNight) {
        NightHoldResolver.applyForcedNightStyle(raw, forcedNightStyle)
    } else {
        raw
    }
}
