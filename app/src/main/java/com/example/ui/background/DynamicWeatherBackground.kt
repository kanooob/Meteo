package com.example.ui.background

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.DisasterOverlay
import com.example.model.FestiveEvent
import com.example.model.ResolvedScenePalette
import com.example.model.SceneWindResolver
import com.example.model.WeatherScene
import com.example.model.WindTarget

/**
 * Fond d'écran dynamique plein écran en Compose Canvas.
 * Réutilise directement [ParticleEngine] et [NativeSceneRenderer] (moteur unique partagé
 * avec le fond d'écran animé système [com.example.wallpaper.MeteoWallpaperService]).
 */
@Composable
fun DynamicWeatherBackground(
    scene: WeatherScene,
    animationsEnabled: Boolean,
    disasterOverlay: DisasterOverlay? = null,
    windAlertFloor: WindTarget? = null,
    blendPreviousScene: WeatherScene? = null,
    blendProgress: Float? = null,
    activePalette: ResolvedScenePalette? = null,
    activeFestiveEvent: FestiveEvent? = null,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember { ParticleEngine(seed = 2026) }
    val renderer = remember { NativeSceneRenderer() }
    var frameTickNanos by remember { mutableLongStateOf(0L) }

    var previousScene by remember { mutableStateOf<WeatherScene?>(null) }
    var activeScene by remember { mutableStateOf(scene) }
    val transitionProgress = remember { Animatable(1f) }

    // Transition indépendante pour la couche catastrophe (apparition, changement de niveau, disparition)
    var previousDisaster by remember { mutableStateOf<DisasterOverlay?>(null) }
    var activeDisaster by remember { mutableStateOf(disasterOverlay) }
    val disasterTransitionProgress = remember { Animatable(if (disasterOverlay != null) 1f else 0f) }

    // Fondu enchaîné fluide (2,2 s) à chaque changement de scène météo
    LaunchedEffect(scene.transitionKey) {
        if (scene.transitionKey != activeScene.transitionKey) {
            previousScene = activeScene
            activeScene = scene
            if (animationsEnabled) {
                transitionProgress.snapTo(0f)
                transitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
                )
            } else {
                transitionProgress.snapTo(1f)
            }
            previousScene = null
        } else {
            activeScene = scene
        }
    }

    // Fondu enchaîné fluide (2,2 s) quand une alerte apparaît, change de niveau ou disparaît
    LaunchedEffect(disasterOverlay?.transitionKey) {
        if (disasterOverlay?.transitionKey != activeDisaster?.transitionKey) {
            previousDisaster = activeDisaster
            activeDisaster = disasterOverlay
            if (animationsEnabled) {
                disasterTransitionProgress.snapTo(0f)
                disasterTransitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
                )
            } else {
                disasterTransitionProgress.snapTo(1f)
            }
            previousDisaster = null
        } else {
            activeDisaster = disasterOverlay
        }
    }

    // Boucle de simulation à 60 fps continue (zéro coupure lors d'un fondu d'alerte ou variante)
    val latestScene by rememberUpdatedState(activeScene)
    val latestDisaster by rememberUpdatedState(activeDisaster)
    val latestWindFloor by rememberUpdatedState(windAlertFloor)

    LaunchedEffect(
        lifecycleOwner,
        animationsEnabled,
        if (!animationsEnabled) activeScene.windSpeedKmh else 0.0,
        if (!animationsEnabled) activeScene.windDirectionDeg else 0.0,
        if (!animationsEnabled) activeScene.windGustsKmh else 0.0,
        if (!animationsEnabled) activeScene.variant else null,
        if (!animationsEnabled) windAlertFloor else null
    ) {
        fun resolveLightningBoost(s: WeatherScene): Float = when (s.variant) {
            com.example.model.WeatherVariant.HEAVY_THUNDERSTORM,
            com.example.model.WeatherVariant.SEVERE_THUNDERSTORM -> 2.1f
            com.example.model.WeatherVariant.ISOLATED_THUNDERSTORMS -> 0.65f
            else -> 1.0f
        }
        fun resolveEffectiveFloor(d: DisasterOverlay?, explicit: WindTarget?): WindTarget? =
            explicit ?: d?.let { SceneWindResolver.floorForAlert(it.phenomenon, it.severity) }

        if (!animationsEnabled) {
            val s = latestScene
            engine.step(
                dtSeconds = 0.016f,
                windSpeedKmh = s.windSpeedKmh,
                windDirectionDeg = s.windDirectionDeg,
                windGustsKmh = s.windGustsKmh,
                lightningFrequencyBoost = resolveLightningBoost(s),
                variant = s.variant,
                windFloor = resolveEffectiveFloor(latestDisaster, latestWindFloor),
                scene = s,
                disaster = latestDisaster
            )
            frameTickNanos = System.nanoTime()
            return@LaunchedEffect
        }

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    val s = latestScene
                    engine.step(
                        dtSeconds = dt,
                        windSpeedKmh = s.windSpeedKmh,
                        windDirectionDeg = s.windDirectionDeg,
                        windGustsKmh = s.windGustsKmh,
                        lightningFrequencyBoost = resolveLightningBoost(s),
                        variant = s.variant,
                        windFloor = resolveEffectiveFloor(latestDisaster, latestWindFloor),
                        scene = s,
                        disaster = latestDisaster
                    )
                    frameTickNanos = frameNanos
                }
                lastNanos = frameNanos
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val unusedTick = frameTickNanos
        if (unusedTick >= 0L) {
            drawIntoCanvas { canvas ->
                val effectivePrev = blendPreviousScene ?: previousScene
                val effectiveProgress = blendProgress ?: transitionProgress.value
                renderer.renderFrame(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    activeScene = activeScene,
                    previousScene = effectivePrev,
                    transitionProgress = effectiveProgress,
                    engine = engine,
                    particleScale = 1f,
                    forWallpaper = false,
                    activeDisaster = activeDisaster,
                    previousDisaster = previousDisaster,
                    disasterTransitionProgress = disasterTransitionProgress.value,
                    activePalette = activePalette,
                    activeFestiveEvent = activeFestiveEvent
                )
            }
        }
    }
}
