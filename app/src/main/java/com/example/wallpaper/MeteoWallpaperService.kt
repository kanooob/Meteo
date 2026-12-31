package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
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
import com.example.model.MoonCalculator
import com.example.model.MoonPhase
import com.example.model.NightHoldResolver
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
        val demoMoonPhase: MoonPhase?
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
        val demoMoonPhase: MoonPhase?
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
        private var hasReceivedInitialState = false
        private var visibilityTickerJob: Job? = null

        private val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    isPowerSaveMode = powerManager?.isPowerSaveMode == true
                    updateAnimationLoop()
                    drawSingleFrame()
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            isPowerSaveMode = powerManager?.isPowerSaveMode == true

            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            ContextCompat.registerReceiver(
                this@MeteoWallpaperService,
                powerSaveReceiver,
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
                    demoMoonPhase = appPrefs.demoMoonPhase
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
                                demoMoonPhase = config.demoMoonPhase
                            )
                        }
                    }
                    .collect { state ->
                        activeCityName = state.city.name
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

                        val now = System.currentTimeMillis()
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
                zoneId = cityZone
            )
            val realScene = when {
                demoVariant != null -> demoVariant.toDemoScene(
                    fallbackTimeOfDay = realTimeOfDay,
                    extraPhenomena = activeDemoPhenomena
                ).copy(moonInfo = resolvedMoon)
                snap != null -> {
                    val base = snap.currentScene(
                        nowEpochMillis = now,
                        latitude = activeCityLatitude,
                        longitude = activeCityLongitude,
                        hasWildfireOrSmokeAlert = hasWildfireOrSmoke,
                        activeAlerts = realAlertsNow,
                        demoMoonPhase = activeDemoMoonPhase
                    )
                    if (activeDemoPhenomena.isNotEmpty()) {
                        base.copy(phenomena = base.phenomena + activeDemoPhenomena)
                    } else {
                        base
                    }
                }
                else -> defaultScene().copy(phenomena = activeDemoPhenomena, moonInfo = resolvedMoon)
            }

            // LOT 4 : Maintien en scène de nuit jusqu'à l'heure de lever (jamais si alerte grave rouge/violette)
            val nightHold = NightHoldResolver.resolve(
                realScene = realScene,
                prefs = wallpaperPrefs,
                epochMillis = now,
                zoneId = cityZone,
                activeAlerts = effectiveAlertsNow
            )
            val newScene = if (nightHold.isHeldInNight && nightHold.nightScene != null && nightHold.fadeToRealProgress < 0.99f) {
                if (nightHold.fadeToRealProgress <= 0.01f) {
                    nightHold.nightScene
                } else {
                    realScene
                }
            } else {
                realScene
            }

            val canCrossfade = hasReceivedInitialState && allowCrossfade && isVisible && shouldAnimate()
            if (nightHold.isHeldInNight && nightHold.nightScene != null && nightHold.fadeToRealProgress in 0.01f..0.99f) {
                previousScene = nightHold.nightScene
                transitionProgress = nightHold.fadeToRealProgress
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
                    delay(VISIBILITY_TICK_MS)
                    if (!isVisible) break
                    val now = System.currentTimeMillis()
                    if (hasReceivedInitialState) {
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
            runCatching { unregisterReceiver(powerSaveReceiver) }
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
                        disasterTransitionProgress = disasterTransitionProgress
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

                    // Indicateur discret d'alerte météo active (LOT 5 : masqué en scène pure, ou réservé aux alertes graves)
                    if (overlayMode != WallpaperOverlayMode.NONE && (wallpaperPrefs.showAlerts || overlayMode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY)) {
                        val now = System.currentTimeMillis()
                        val realAlerts = activeAlertsCache?.activeAlerts(now).orEmpty()
                        val demoAlert = activeDemoDisaster?.let {
                            DemoAlertFactory.build(it, activeCityName, now)
                        }
                        val effectiveAlerts = AlertUtils.mergeWithDemo(realAlerts, demoAlert)
                        val visibleAlerts = if (overlayMode == WallpaperOverlayMode.SEVERE_ALERTS_ONLY) {
                            effectiveAlerts.filter { it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET }
                        } else {
                            effectiveAlerts
                        }
                        val topAlert = visibleAlerts.firstOrNull()
                        if (topAlert != null) {
                            val extra = if (visibleAlerts.size > 1) " (+${visibleAlerts.size - 1})" else ""
                            val demoPrefix = if (topAlert.isDemo) "Démo • " else ""
                            val label = "$demoPrefix${topAlert.severity.labelFr} • ${topAlert.phenomenon.shortLabelFr}$extra"
                            sceneRenderer.drawDiscreetAlertBadge(
                                canvas = canvas,
                                width = w,
                                height = h,
                                severityColorArgb = topAlert.severity.accentColorArgb.toInt(),
                                labelText = label,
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
    }
}
