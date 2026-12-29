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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.WeatherScene
import com.example.ui.background.SceneRenderers.drawScene

/**
 * Fond d'écran dynamique plein écran en Compose Canvas.
 * - Crossfade fluide (1,5 s) entre l'ancienne et la nouvelle scène lors d'un changement
 *   de condition météo, de moment de la journée ou de ville.
 * - Pause automatique lorsque l'application passe en arrière-plan.
 * - Respect du réglage utilisateur et du mode économie d'énergie Android.
 */
@Composable
fun DynamicWeatherBackground(
    scene: WeatherScene,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember { ParticleEngine(seed = 2026) }
    var frameTickNanos by remember { mutableLongStateOf(0L) }

    var previousScene by remember { mutableStateOf<WeatherScene?>(null) }
    var activeScene by remember { mutableStateOf(scene) }
    val transitionProgress = remember { Animatable(1f) }

    // Déclenche le fondu enchaîné de 1,5 seconde à chaque changement de scène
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
            // Met à jour la vitesse du vent sans relancer un fondu
            activeScene = scene
        }
    }

    // Boucle de simulation à 60 fps bornée au cycle de vie STARTED
    LaunchedEffect(lifecycleOwner, animationsEnabled, activeScene.windSpeedKmh) {
        if (!animationsEnabled) {
            // Assure un affichage statique net et légèrement animé au repos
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
        // Lecture du tick pour redessiner à chaque frame sans allouer d'objets
        val unusedTick = frameTickNanos
        if (unusedTick >= 0L) {
            val progress = transitionProgress.value
            val prev = previousScene
            if (prev != null && progress < 1f) {
                drawScene(scene = prev, engine = engine, alpha = 1f - progress)
                drawScene(scene = activeScene, engine = engine, alpha = progress)
            } else {
                drawScene(scene = activeScene, engine = engine, alpha = 1f)
            }

            // Voile sombre léger en bas pour garantir la lisibilité du texte blanc sur les cartes
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.14f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.18f),
                        Color.Black.copy(alpha = 0.34f)
                    ),
                    startY = 0f,
                    endY = size.height
                )
            )
        }
    }
}
