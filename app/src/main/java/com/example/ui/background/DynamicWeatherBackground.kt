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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.WeatherScene

/**
 * Fond d'écran dynamique plein écran en Compose Canvas.
 * Réutilise directement [ParticleEngine] et [NativeSceneRenderer] (moteur unique partagé
 * avec le fond d'écran animé système [com.example.wallpaper.MeteoWallpaperService]).
 */
@Composable
fun DynamicWeatherBackground(
    scene: WeatherScene,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember { ParticleEngine(seed = 2026) }
    val renderer = remember { NativeSceneRenderer() }
    var frameTickNanos by remember { mutableLongStateOf(0L) }

    var previousScene by remember { mutableStateOf<WeatherScene?>(null) }
    var activeScene by remember { mutableStateOf(scene) }
    val transitionProgress = remember { Animatable(1f) }

    // Fondu enchaîné fluide (1,5 s) à chaque changement de scène
    LaunchedEffect(scene.transitionKey) {
        if (scene.transitionKey != activeScene.transitionKey) {
            previousScene = activeScene
            activeScene = scene
            if (animationsEnabled) {
                transitionProgress.snapTo(0f)
                transitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
                )
            } else {
                transitionProgress.snapTo(1f)
            }
            previousScene = null
        } else {
            activeScene = scene
        }
    }

    // Boucle de simulation à 60 fps bornée au cycle de vie STARTED
    LaunchedEffect(lifecycleOwner, animationsEnabled, activeScene.windSpeedKmh) {
        if (!animationsEnabled) {
            engine.step(0.016f, activeScene.windSpeedKmh)
            frameTickNanos = System.nanoTime()
            return@LaunchedEffect
        }

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    engine.step(dt, activeScene.windSpeedKmh)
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
                renderer.renderFrame(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    activeScene = activeScene,
                    previousScene = previousScene,
                    transitionProgress = transitionProgress.value,
                    engine = engine,
                    particleScale = 1f,
                    forWallpaper = false
                )
            }
        }
    }
}
