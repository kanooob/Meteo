package com.example.wallpaper

import android.app.NotificationManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.OpenMeteoClient
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
import com.example.model.DisasterOverlay
import com.example.model.FestiveEvent
import com.example.model.HolidayCalendar
import com.example.model.MoonCalculator
import com.example.model.MoonPhase
import com.example.model.NightHoldResolver
import com.example.model.PrecipitationScale
import com.example.model.ResolvedScenePalette
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.SceneWindResolver
import com.example.model.TemperatureUnit
import com.example.model.TimeOfDay
import com.example.model.WallpaperOverlayMode
import com.example.model.WallpaperPreferences
import com.example.model.WeatherFormatter
import com.example.model.WeatherScene
import com.example.model.WeatherSnapshot
import com.example.model.WeatherVariant
import com.example.model.WindTarget
import com.example.model.WmoWeather
import com.example.ui.background.AlertBadgeSpec
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Fond d'écran animé système Android réutilisant directement le moteur unique
 * [ParticleEngine] + [NativeSceneRenderer] de l'application Météo.
 *
 * - Pause complète de l'animation lorsque le fond n'est pas visible (écran éteint ou app devant).
 * - Respect automatique du mode économie d'énergie Android et des réglages dédiés.
 * - Crossfade fluide (1,5 s) lorsque la condition météo, l'heure solaire ou la ville change.
 */
class MeteoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = MeteoWallpaperEngine()

    private data class ResolvedWallpaperConfig(
        val city: City,
        val wpPrefs: WallpaperPreferences,
        val tempUnit: TemperatureUnit,
        val demoDisaster: DemoDisasterConfig?,
        val demoWeatherVariant: WeatherVariant?,
        val demoPhenomena: Set<ScenePhenomenon>,
        val demoMoonPhase: MoonPhase?,
        val demoPrecipitationMmH: Double?,
        val demoForceNight: Boolean
    )

    private data class WallpaperRenderState(
        val city: City,
        val snapshot: WeatherSnapshot?,
        val alertsCache: CityAlertsCache?,
        val wallpaperPrefs: WallpaperPreferences,
        val tempUnit: TemperatureUnit,
        val demoDisaster: DemoDisasterConfig?,
        val demoWeatherVariant: WeatherVariant?,
        val demoPhenomena: Set<ScenePhenomenon>,
        val demoMoonPhase: MoonPhase?,
        val demoPrecipitationMmH: Double?,
        val demoForceNight: Boolean
    )

    private inner class MeteoWallpaperEngine : Engine(), Choreographer.FrameCallback {

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val choreographer = Choreographer.getInstance()
        private val particleEngine = ParticleEngine(seed = 2026)
        private val sceneRenderer = NativeSceneRenderer()
        private val client = OpenMeteoClient()
        private val store = LocalMeteoStore(this@MeteoWallpaperService, client.moshi)
        private val powerManager = getSystemService(PowerManager::class.java)

        private var isVisible = false
        private var isPowerSaveMode = false
        private var surfaceReady = false
        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var lastFrameNanos = 0L
        private var isFrameLoopActive = false

        // État courant & fondu enchaîné (1,5 s)
        private var activeScene = defaultScene()
        private var previousScene: WeatherScene? = null
        private var transitionProgress = 1f
        private var activeDisaster: DisasterOverlay? = null
        private var previousDisaster: DisasterOverlay? = null
        private var disasterTransitionProgress = 1f
        private var activeWindAlertFloor: WindTarget? = null
        private var activeCityName = City.DEFAULT_PAU.name
        private var activeCityCountry: String? = City.DEFAULT_PAU.country
        private var activeSnapshot: WeatherSnapshot? = null
        private var activeAlertsCache: CityAlertsCache? = null
        private var activeCityLatitude = City.DEFAULT_PAU.latitude
        private var activeCityLongitude = City.DEFAULT_PAU.longitude
        private var tempUnit = TemperatureUnit.CELSIUS
        private var wallpaperPrefs = WallpaperPreferences()
        private var activeDemoDisaster: DemoDisasterConfig? = null
        private var activeDemoWeatherVariant: WeatherVariant? = null
        private var activeDemoPhenomena: Set<ScenePhenomenon> = emptySet()
        private var activeDemoMoonPhase: MoonPhase? = null
        private var activeDemoPrecipitationMmH: Double? = null
        private var activeDemoForceNight: Boolean = false
        private var isQuietModeActive = false
        private var quietModeWasActive: Boolean? = null
        private var quietModeChangedAtEpochMillis: Long? = null
        private var isNightTransitioning = false
        private var hasReceivedInitialState = false
        private var visibilityTickerJob: Job? = null
        private var activePalette: ResolvedScenePalette? = null
        private var activeFestiveEvent: FestiveEvent? = null
        private var lastNotifiedColorsKey: Int = 0
        private var lastColorsNotifyMs: Long = 0L

        private val systemModeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val now = System.currentTimeMillis()
                when (intent?.action) {
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        isPowerSaveMode = powerManager?.isPowerSaveMode == true
                        updateAnimationLoop()
                        drawSingleFrame()
                    }
                    NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                        updateQuietModeState(now)
                        if (hasReceivedInitialState) {
                            recomputeSceneAndDisaster(now = now, allowCrossfade = true)
                            updateAnimationLoop()
                            drawSingleFrame()
                        }
                    }
                }
            }
        }

        private fun updateQuietModeState(now: Long) {
            val current = SystemQuietModeDetector.isQuietModeActive(this@MeteoWallpaperService, wallpaperPrefs)
            if (quietModeWasActive == null) {
                quietModeWasActive = current
                isQuietModeActive = current
            } else if (current != isQuietModeActive) {
                quietModeWasActive = isQuietModeActive
                isQuietModeActive = current
                quietModeChangedAtEpochMillis = now
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            isPowerSaveMode = powerManager?.isPowerSaveMode == true
            updateQuietModeState(System.currentTimeMillis())

            val filter = IntentFilter().apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                this@MeteoWallpaperService,
                systemModeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            // Planifie la tâche WorkManager uniquement si c'est le vrai fond d'écran (pas un simple aperçu)
            if (!isPreview) {
                WallpaperWeatherWorker.schedule(this@MeteoWallpaperService)
            }

            observeWeatherState()
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun observeWeatherState() {
            val resolvedCityFlow = combine(
                store.wallpaperPreferencesFlow,
                store.preferencesFlow,
                store.citiesFlow
            ) { wpPrefs, appPrefs, cities ->
                val targetId = wpPrefs.cityIdOverride ?: appPrefs.defaultCityId
                val city = cities.firstOrNull { it.id == targetId }
                    ?: cities.firstOrNull { it.id == appPrefs.defaultCityId }
                    ?: cities.firstOrNull()
                    ?: City.DEFAULT_PAU
                ResolvedWallpaperConfig(
                    city = city,
                    wpPrefs = wpPrefs,
                    tempUnit = appPrefs.temperatureUnit,
                    demoDisaster = appPrefs.demoDisaster,
                    demoWeatherVariant = appPrefs.demoWeatherVariant,
                    demoPhenomena = appPrefs.demoPhenomena,
                    demoMoonPhase = appPrefs.demoMoonPhase,
                    demoPrecipitationMmH = appPrefs.demoPrecipitationMmH,
                    demoForceNight = appPrefs.demoForceNight
                )
            }.distinctUntilChanged()

            engineScope.launch {
                resolvedCityFlow
                    .flatMapLatest { config ->
                        combine(
                            store.snapshotFlow(config.city.id),
                            store.alertsCacheFlow(config.city.id)
                        ) { snapshot, alertsCache ->
                            WallpaperRenderState(
                                city = config.city,
                                snapshot = snapshot,
                                alertsCache = alertsCache,
                                wallpaperPrefs = config.wpPrefs,
                                tempUnit = config.tempUnit,
                                demoDisaster = config.demoDisaster,
                                demoWeatherVariant = config.demoWeatherVariant,
                                demoPhenomena = config.demoPhenomena,
                                demoMoonPhase = config.demoMoonPhase,
                                demoPrecipitationMmH = config.demoPrecipitationMmH,
                                demoForceNight = config.demoForceNight
                            )
                        }
                    }
                    .collect { state ->
                        activeCityName = state.city.name
                        activeCityCountry = state.city.country
                        activeCityLatitude = state.city.latitude
                        activeCityLongitude = state.city.longitude
                        activeSnapshot = state.snapshot
                        activeAlertsCache = state.alertsCache
                        wallpaperPrefs = state.wallpaperPrefs
                        tempUnit = state.tempUnit
                        activeDemoDisaster = state.demoDisaster
                        activeDemoWeatherVariant = state.demoWeatherVariant
                        activeDemoPhenomena = state.demoPhenomena
                        activeDemoMoonPhase = state.demoMoonPhase
                        activeDemoPrecipitationMmH = state.demoPrecipitationMmH
                        activeDemoForceNight = state.demoForceNight

                        val now = System.currentTimeMillis()
                        updateQuietModeState(now)
                        recomputeSceneAndDisaster(now = now, allowCrossfade = true)
                        hasReceivedInitialState = true

                        // Si aucun cache ou cache météo/alertes périmé (> 20 min), rafraîchit via WorkManager
                        checkStalenessAndRefresh(now)

                        updateAnimationLoop()
                        drawSingleFrame()
                    }
            }
        }

        private fun recomputeSceneAndDisaster(now: Long, allowCrossfade: Boolean) {
            val realAlertsNow = activeAlertsCache?.activeAlerts(now).orEmpty()
            val demoAlertNow = activeDemoDisaster?.let {
                DemoAlertFactory.build(it, activeCityName, now)
            }
            val effectiveAlertsNow = AlertUtils.mergeWithDemo(realAlertsNow, demoAlertNow)
            val hasWildfireOrSmoke = effectiveAlertsNow.any {
                it.phenomenon == AlertPhenomenon.WILDFIRE || it.phenomenon == AlertPhenomenon.AIR_QUALITY
            }
            val realTimeOfDay = activeSnapshot?.currentTimeOfDay(now) ?: TimeOfDay.DAY
            val demoVariant = activeDemoWeatherVariant
            val snap = activeSnapshot
            val cityZone = snap?.let {
                com.example.model.SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds)
            } ?: java.time.ZoneId.systemDefault()
            val resolvedMoon = MoonCalculator.resolve(
                demoPhase = activeDemoMoonPhase,
                epochMillis = now,
                latitude = activeCityLatitude,
                longitude = activeCityLongitude,
                zoneId = cityZone
            )
            val demoMm = activeDemoPrecipitationMmH
            val rawScene = when {
                demoVariant != null -> com.example.model.SkyRealismEnricher.enrichFallback(
                    scene = demoVariant.toDemoScene(
                        fallbackTimeOfDay = realTimeOfDay,
                        extraPhenomena = activeDemoPhenomena
                    ).copy(
                        moonInfo = resolvedMoon,
                        precipitationRateMmH = demoMm,
                        snowfallRateCmH = PrecipitationScale.demoSnowfallFromMmH(demoMm),
                        isPrecipitationDemo = demoMm != null
                    ),
                    epochMillis = now,
                    latitude = activeCityLatitude,
                    longitude = activeCityLongitude,
                    zoneId = cityZone
                )
                snap != null -> {
                    val base = snap.currentScene(
                        nowEpochMillis = now,
                        latitude = activeCityLatitude,
                        longitude = activeCityLongitude,
                        hasWildfireOrSmokeAlert = hasWildfireOrSmoke,
                        activeAlerts = realAlertsNow,
                        demoMoonPhase = activeDemoMoonPhase,
                        demoPrecipitationMmH = demoMm
                    )
                    if (activeDemoPhenomena.isNotEmpty()) {
                        base.copy(phenomena = base.phenomena + activeDemoPhenomena)
                    } else {
                        base
                    }
                }
                else -> com.example.model.SkyRealismEnricher.enrichFallback(
                    scene = defaultScene().copy(
                        phenomena = activeDemoPhenomena,
                        moonInfo = resolvedMoon,
                        precipitationRateMmH = demoMm,
                        snowfallRateCmH = PrecipitationScale.demoSnowfallFromMmH(demoMm),
                        isPrecipitationDemo = demoMm != null
                    ),
                    epochMillis = now,
                    latitude = activeCityLatitude,
                    longitude = activeCityLongitude,
                    zoneId = cityZone
                )
            }
            val realScene = if (activeDemoForceNight) {
                NightHoldResolver.applyForcedNightStyle(rawScene, wallpaperPrefs.forcedNightStyle)
            } else {
                rawScene
            }

            // Maintien en scène de nuit (heure de lever et/ou mode Sommeil / Ne pas déranger).
            // Les alertes graves (rouge / violette) ne sont JAMAIS masquées.
            val nightHold = NightHoldResolver.resolve(
                realScene = realScene,
                prefs = wallpaperPrefs,
                epochMillis = now,
                zoneId = cityZone,
                activeAlerts = effectiveAlertsNow,
                isQuietModeActive = isQuietModeActive,
                quietModeChangedAtEpochMillis = quietModeChangedAtEpochMillis,
                quietModeWasActive = quietModeWasActive
            )
            isNightTransitioning = nightHold.isTransitioning
            val newScene = when {
                nightHold.isHeldInNight && nightHold.isTransitioning && nightHold.celestialTransition != null ->
                    NightHoldResolver.applyForcedNightStyle(
                        realScene = realScene,
                        style = wallpaperPrefs.forcedNightStyle,
                        transition = nightHold.celestialTransition
                    )
                nightHold.isHeldInNight && nightHold.nightScene != null && nightHold.fadeToRealProgress <= 0.005f ->
                    nightHold.nightScene.copy(celestialTransition = null)
                else -> realScene.copy(celestialTransition = null)
            }

            val canCrossfade = hasReceivedInitialState && allowCrossfade && isVisible && shouldAnimate()
            if (nightHold.isHeldInNight && nightHold.isTransitioning) {
                previousScene = null
                transitionProgress = 1f
            } else if (newScene.transitionKey != activeScene.transitionKey) {
                if (canCrossfade) {
                    previousScene = activeScene
                    transitionProgress = 0f
                } else {
                    previousScene = null
                    transitionProgress = 1f
                }
            }
            activeScene = newScene

            val hasSevereAlert = effectiveAlertsNow.any {
                it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET
            }
            val newDisaster = DisasterOverlay.fromAlerts(
                activeAlerts = effectiveAlertsNow,
                enabled = wallpaperPrefs.showDisasterEffects || hasSevereAlert
            )
            if (newDisaster?.transitionKey != activeDisaster?.transitionKey) {
                if (canCrossfade) {
                    previousDisaster = activeDisaster
                    disasterTransitionProgress = 0f
                } else {
                    previousDisaster = null
                    disasterTransitionProgress = 1f
                }
            }
            activeDisaster = newDisaster
            activeWindAlertFloor = SceneWindResolver.floorFromAlerts(effectiveAlertsNow)

            // Palette Material You / scène transmise au système et au moteur de rendu.
            val computedPalette = SystemPaletteExtractor.resolveForScene(
                context = this@MeteoWallpaperService,
                prefs = wallpaperPrefs,
                scene = newScene,
                hasSevereAlert = hasSevereAlert
            )
            activePalette = computedPalette

            // Événement festif / astronomique (100 % local, coupé pendant les alertes graves).
            val isNightForEvents = newScene.timeOfDay == TimeOfDay.NIGHT || newScene.forcedNightStyle != null
            activeFestiveEvent = HolidayCalendar.resolveActiveEvent(
                epochMillis = now,
                zoneId = cityZone,
                cityCountry = activeCityCountry,
                cityLatitude = activeCityLatitude,
                cityLongitude = activeCityLongitude,
                isNight = isNightForEvents,
                prefs = wallpaperPrefs,
                hasSevereAlert = hasSevereAlert
            )

            maybeNotifyWallpaperColorsChanged(resolveSystemWallpaperColorsPalette(computedPalette), now)
        }

        private fun resolveSystemWallpaperColorsPalette(scenePalette: ResolvedScenePalette): ResolvedScenePalette {
            val prefs = wallpaperPrefs
            if (prefs.colorSource == com.example.model.WallpaperColorSource.WEATHER_DEFAULT) {
                val chosenStatic = com.example.model.AppIconPalette.fromNameOrDefault(prefs.staticIconPaletteId)
                if (chosenStatic != com.example.model.AppIconPalette.OCEAN) {
                    return scenePalette.copy(
                        primaryArgb = chosenStatic.bgTopArgb,
                        secondaryArgb = chosenStatic.bgBottomArgb,
                        tertiaryArgb = chosenStatic.sunArgb,
                        isDarkScene = chosenStatic == com.example.model.AppIconPalette.MIDNIGHT || scenePalette.isDarkScene
                    )
                }
            }
            return scenePalette
        }

        private fun maybeNotifyWallpaperColorsChanged(palette: ResolvedScenePalette, nowMs: Long) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
            val key = ((palette.primaryArgb * 31 + palette.secondaryArgb) * 31 + palette.tertiaryArgb) * 31 +
                (if (palette.isDarkScene) 1 else 0)
            if (key == lastNotifiedColorsKey) return
            if (lastColorsNotifyMs != 0L && nowMs - lastColorsNotifyMs < 2_000L) return
            lastNotifiedColorsKey = key
            lastColorsNotifyMs = nowMs
            runCatching { notifyColorsChanged() }
        }

        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
            val basePalette = activePalette ?: SystemPaletteExtractor.resolveForScene(
                context = this@MeteoWallpaperService,
                prefs = wallpaperPrefs,
                scene = activeScene,
                hasSevereAlert = false
            )
            val palette = resolveSystemWallpaperColorsPalette(basePalette)
            val primary = AndroidColor.valueOf(palette.primaryArgb or 0xFF000000.toInt())
            val secondary = AndroidColor.valueOf(palette.secondaryArgb or 0xFF000000.toInt())
            val tertiary = AndroidColor.valueOf(palette.tertiaryArgb or 0xFF000000.toInt())
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val hints = if (palette.isDarkScene) WallpaperColors.HINT_SUPPORTS_DARK_THEME else 0
                WallpaperColors(primary, secondary, tertiary, hints)
            } else {
                WallpaperColors(primary, secondary, tertiary)
            }
        }

        private fun checkStalenessAndRefresh(now: Long) {
            if (isPreview) return
            val snapshotAge = activeSnapshot?.let { now - it.fetchedAtEpochMillis } ?: Long.MAX_VALUE
            val alertsAge = activeAlertsCache?.let { now - it.fetchedAtEpochMillis } ?: Long.MAX_VALUE
            if (snapshotAge > WallpaperWeatherWorker.FRESH_CACHE_MAX_AGE_MS ||
                alertsAge > WallpaperWeatherWorker.FRESH_CACHE_MAX_AGE_MS
            ) {
                WallpaperWeatherWorker.triggerImmediateIfStale(this@MeteoWallpaperService)
            }
        }

        private fun startVisibilityTicker() {
            visibilityTickerJob?.cancel()
            visibilityTickerJob = engineScope.launch {
                while (isActive && isVisible) {
                    delay(if (isNightTransitioning) TRANSITION_TICK_MS else VISIBILITY_TICK_MS)
                    if (!isVisible) break
                    val now = System.currentTimeMillis()
                    if (hasReceivedInitialState) {
                        updateQuietModeState(now)
                        recomputeSceneAndDisaster(now = now, allowCrossfade = true)
                        checkStalenessAndRefresh(now)
                        updateAnimationLoop()
                        drawSingleFrame()
                    }
                }
            }
        }

        private fun stopVisibilityTicker() {
            visibilityTickerJob?.cancel()
            visibilityTickerJob = null
        }

        private fun snapPendingTransitions() {
            previousScene = null
            transitionProgress = 1f
            previousDisaster = null
            disasterTransitionProgress = 1f
        }

        override fun onSurfaceCreated(holder: SurfaceHolder?) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            drawSingleFrame()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
            surfaceReady = width > 0 && height > 0
            drawSingleFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isVisible = visible
            if (visible) {
                isPowerSaveMode = powerManager?.isPowerSaveMode == true
                lastFrameNanos = 0L
                val now = System.currentTimeMillis()
                updateQuietModeState(now)
                if (hasReceivedInitialState) {
                    // Réévalue immédiatement les alertes expirées / phases solaires au déverrouillage
                    recomputeSceneAndDisaster(now = now, allowCrossfade = true)
                    // Si périmé (> 20 min), rafraîchit en arrière-plan tout en gardant la scène affichée
                    checkStalenessAndRefresh(now)
                }
                startVisibilityTicker()
                drawSingleFrame()
            } else {
                stopVisibilityTicker()
                snapPendingTransitions()
            }
            updateAnimationLoop()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder?) {
            super.onSurfaceDestroyed(holder)
            surfaceReady = false
            stopVisibilityTicker()
            stopFrameLoop()
        }

        override fun onDestroy() {
            stopVisibilityTicker()
            stopFrameLoop()
            runCatching { unregisterReceiver(systemModeReceiver) }
            engineScope.cancel()
            super.onDestroy()
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!isVisible || !surfaceReady || !shouldAnimate()) {
                stopFrameLoop()
                return
            }

            if (lastFrameNanos != 0L) {
                val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                val lightningBoost = when (activeScene.variant) {
                    WeatherVariant.HEAVY_THUNDERSTORM, WeatherVariant.SEVERE_THUNDERSTORM -> 2.1f
                    WeatherVariant.ISOLATED_THUNDERSTORMS -> 0.65f
                    else -> 1.0f
                }
                particleEngine.step(
                    dtSeconds = dt,
                    windSpeedKmh = activeScene.windSpeedKmh,
                    windDirectionDeg = activeScene.windDirectionDeg,
                    windGustsKmh = activeScene.windGustsKmh,
                    lightningFrequencyBoost = lightningBoost,
                    variant = activeScene.variant,
                    windFloor = activeWindAlertFloor,
                    scene = activeScene,
                    disaster = activeDisaster
                )
                if (transitionProgress < 1f) {
                    transitionProgress = (transitionProgress + dt / CROSSFADE_DURATION_SECONDS).coerceAtMost(1f)
                    if (transitionProgress >= 1f) {
                        previousScene = null
                    }
                }
                if (disasterTransitionProgress < 1f) {
                    disasterTransitionProgress = (disasterTransitionProgress + dt / CROSSFADE_DURATION_SECONDS).coerceAtMost(1f)
                    if (disasterTransitionProgress >= 1f) {
                        previousDisaster = null
                    }
                }
            }
            lastFrameNanos = frameTimeNanos
            drawSingleFrame()

            if (isVisible && shouldAnimate()) {
                choreographer.postFrameCallback(this)
            } else {
                isFrameLoopActive = false
            }
        }

        private fun shouldAnimate(): Boolean =
            wallpaperPrefs.animationsEnabled && !isPowerSaveMode

        private fun updateAnimationLoop() {
            if (isVisible && surfaceReady && shouldAnimate()) {
                if (!isFrameLoopActive) {
                    isFrameLoopActive = true
                    lastFrameNanos = 0L
                    choreographer.postFrameCallback(this)
                }
            } else {
                stopFrameLoop()
            }
        }

        private fun stopFrameLoop() {
            if (isFrameLoopActive) {
                choreographer.removeFrameCallback(this)
                isFrameLoopActive = false
            }
            lastFrameNanos = 0L
        }

        private fun drawSingleFrame() {
            if (!surfaceReady) return
            val holder = surfaceHolder ?: return
            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    holder.lockHardwareCanvas()
                } else {
                    holder.lockCanvas()
                }
                if (canvas != null) {
                    val w = if (surfaceWidth > 0) surfaceWidth.toFloat() else canvas.width.toFloat()
                    val h = if (surfaceHeight > 0) surfaceHeight.toFloat() else canvas.height.toFloat()

                    // Dessine la scène combinée (météo + catastrophe) via le moteur partagé unique
                    sceneRenderer.renderFrame(
                        canvas = canvas,
                        width = w,
                        height = h,
                        activeScene = activeScene,
                        previousScene = previousScene,
                        transitionProgress = transitionProgress,
                        engine = particleEngine,
                        particleScale = wallpaperPrefs.particleIntensity.scale,
                        forWallpaper = true,
                        activeDisaster = activeDisaster,
                        previousDisaster = previousDisaster,
                        disasterTransitionProgress = disasterTransitionProgress,
                        activePalette = activePalette,
                        activeFestiveEvent = activeFestiveEvent
                    )

                    val overlayMode = wallpaperPrefs.overlayMode
                    val drawDiscreetInfo = overlayMode == WallpaperOverlayMode.DEFAULT && wallpaperPrefs.showDiscreetInfo

                    // Infos discrètes optionnelles (température + condition)
                    if (drawDiscreetInfo) {
                        val snap = activeSnapshot
                        if (snap != null) {
                            val tempLabel = WeatherFormatter.formatTemp(snap.current.temperatureC, tempUnit)
                            val condLabel = activeScene.displayLabelFr(snap.current.weatherCode)
                            sceneRenderer.drawDiscreetWeatherOverlay(
                                canvas = canvas,
                                width = w,
                                height = h,
                                temperatureText = tempLabel,
                                conditionText = condLabel,
                                cityText = activeCityName
                            )
                        }
                    }

                    // Indicateur discret d'alertes météo actives (toutes les alertes sont listées sans masquage)
                    val now = System.currentTimeMillis()
                    val realAlerts = activeAlertsCache?.activeAlerts(now).orEmpty()
                    val demoAlert = activeDemoDisaster?.let {
                        DemoAlertFactory.build(it, activeCityName, now)
                    }
                    val effectiveAlerts = AlertUtils.mergeWithDemo(realAlerts, demoAlert)
                    val hasSevere = effectiveAlerts.any { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
                    if (hasSevere || (overlayMode != WallpaperOverlayMode.NONE && (wallpaperPrefs.showAlerts || overlayMode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY))) {
                        val visibleAlerts = if (overlayMode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY ||
                            (overlayMode == WallpaperOverlayMode.NONE && hasSevere)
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
                            sceneRenderer.drawDiscreetAlertBadges(
                                canvas = canvas,
                                width = w,
                                height = h,
                                badges = specs,
                                belowDiscreetInfo = drawDiscreetInfo && activeSnapshot != null
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore les erreurs transitoires de surface lors de la mise en veille
            } finally {
                if (canvas != null) {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }
        }

        private fun defaultScene(): WeatherScene = WeatherScene(
            kind = SceneKind.CLEAR_DAY,
            timeOfDay = TimeOfDay.DAY,
            intensity = 0,
            windSpeedKmh = 8.0,
            windDirectionDeg = 0.0,
            cloudCoverage = 0.1f
        )
    }

    companion object {
        private const val CROSSFADE_DURATION_SECONDS = 2.2f
        private const val VISIBILITY_TICK_MS = 60_000L
        private const val TRANSITION_TICK_MS = 250L
    }
}
