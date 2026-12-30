package com.example.ui.background

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Moteur de particules à taille bornée et sans allocation par image (60 fps visé).
 * Les coordonnées sont normalisées dans [0..1] pour s'adapter instantanément
 * à n'importe quelle taille d'écran ou orientation.
 */
class ParticleEngine(seed: Int = 42) {
    private val random = Random(seed)

    // Étoiles scintillantes (nuit)
    val stars = Array(MAX_STARS) {
        StarParticle(
            x = random.nextFloat(),
            y = random.nextFloat() * 0.62f,
            radius = 0.9f + random.nextFloat() * 2.1f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            speed = 0.7f + random.nextFloat() * 1.9f
        )
    }

    // Nuages multicouches en parallaxe (3 plans de profondeur)
    val clouds = Array(MAX_CLOUDS) { i ->
        val layer = i % 3
        CloudParticle(
            x = random.nextFloat() * 1.6f - 0.3f,
            y = when (layer) {
                0 -> 0.06f + random.nextFloat() * 0.22f
                1 -> 0.14f + random.nextFloat() * 0.28f
                else -> 0.24f + random.nextFloat() * 0.32f
            },
            scale = when (layer) {
                0 -> 0.68f + random.nextFloat() * 0.35f
                1 -> 0.95f + random.nextFloat() * 0.45f
                else -> 1.25f + random.nextFloat() * 0.50f
            },
            speed = when (layer) {
                0 -> 0.008f + random.nextFloat() * 0.006f
                1 -> 0.014f + random.nextFloat() * 0.009f
                else -> 0.022f + random.nextFloat() * 0.011f
            },
            layer = layer,
            alphaFactor = 0.65f + random.nextFloat() * 0.35f
        )
    }

    // Bandes de brouillard
    val fogBands = Array(MAX_FOG_BANDS) { i ->
        FogBandParticle(
            x = random.nextFloat() * 1.4f - 0.2f,
            y = 0.16f + i * 0.12f + random.nextFloat() * 0.05f,
            widthFraction = 0.65f + random.nextFloat() * 0.45f,
            heightFraction = 0.11f + random.nextFloat() * 0.07f,
            speed = (0.012f + random.nextFloat() * 0.014f) * if (i % 2 == 0) 1f else -0.8f,
            alpha = 0.16f + random.nextFloat() * 0.14f
        )
    }

    // Gouttes de pluie / averses / orage
    val rainDrops = Array(MAX_RAIN) {
        RainParticle(
            x = random.nextFloat(),
            y = random.nextFloat(),
            length = 0.026f + random.nextFloat() * 0.036f,
            speed = 0.72f + random.nextFloat() * 0.68f,
            thickness = 1.0f + random.nextFloat() * 1.4f,
            alpha = 0.24f + random.nextFloat() * 0.46f
        )
    }

    // Flocons de neige (3 plans de profondeur)
    val snowFlakes = Array(MAX_SNOW) { i ->
        val depth = (i % 3) + 1
        SnowParticle(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radius = 1.8f + depth * 1.55f + random.nextFloat() * 1.1f,
            speed = 0.045f + depth * 0.028f + random.nextFloat() * 0.02f,
            swayAmp = 0.012f + random.nextFloat() * 0.020f,
            swayFreq = 0.8f + random.nextFloat() * 1.4f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            alpha = 0.35f + depth * 0.18f
        )
    }

    // Grains de grêle rapides
    val hailStones = Array(MAX_HAIL) {
        HailParticle(
            x = random.nextFloat(),
            y = random.nextFloat(),
            size = 2.4f + random.nextFloat() * 2.8f,
            speed = 1.15f + random.nextFloat() * 0.65f,
            alpha = 0.55f + random.nextFloat() * 0.40f
        )
    }

    // Braises / cendres légères (incendie / volcan)
    val embers = Array(MAX_EMBERS) {
        EmberParticle(
            x = random.nextFloat(),
            y = 0.58f + random.nextFloat() * 0.42f,
            size = 1.6f + random.nextFloat() * 2.8f,
            speed = 0.045f + random.nextFloat() * 0.065f,
            swayFreq = 1.2f + random.nextFloat() * 1.8f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            alpha = 0.35f + random.nextFloat() * 0.50f
        )
    }

    // État des éclairs (orage)
    var lightningAlpha: Float = 0f
        private set
    var lightningBoltX: Float = 0.5f
        private set
    var lightningBoltSeed: Int = 1
        private set
    private var nextLightningInSec: Float = 3.2f

    // État de secousse sismique brève et occasionnelle (jamais permanente)
    var tremorOffsetX: Float = 0f
        private set
    var tremorOffsetY: Float = 0f
        private set
    private var tremorRemainingSec: Float = 0f
    private var nextTremorInSec: Float = 6.5f

    var elapsedSeconds: Float = 0f
        private set

    /**
     * Avance l'état de simulation de [dtSeconds] (borné pour éviter tout saut après une pause).
     */
    fun step(dtSeconds: Float, windSpeedKmh: Double) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        elapsedSeconds += dt

        val windFactor = (windSpeedKmh / 25.0).toFloat().coerceIn(0.15f, 3.0f)
        val cloudSpeedBoost = 0.55f + windFactor * 0.9f
        val windDrift = (0.04f + windFactor * 0.16f)

        // Nuages
        for (cloud in clouds) {
            cloud.x += cloud.speed * cloudSpeedBoost * dt
            if (cloud.x > 1.38f) {
                cloud.x = -0.38f
            }
        }

        // Brouillard
        for (band in fogBands) {
            band.x += band.speed * (0.7f + windFactor * 0.5f) * dt
            if (band.x > 1.25f) band.x = -0.45f
            if (band.x < -0.55f) band.x = 1.18f
        }

        // Pluie
        for (drop in rainDrops) {
            drop.y += drop.speed * dt
            drop.x += drop.speed * windDrift * dt
            if (drop.y > 1.06f) {
                drop.y = -0.06f
                drop.x = random.nextFloat() * 1.1f - 0.05f
            }
            if (drop.x > 1.12f) drop.x -= 1.2f
        }

        // Neige
        for (flake in snowFlakes) {
            flake.y += flake.speed * dt
            val sway = sin(elapsedSeconds * flake.swayFreq + flake.phase) * flake.swayAmp * dt * 2.2f
            flake.x += sway + windDrift * 0.25f * dt
            if (flake.y > 1.05f) {
                flake.y = -0.04f
                flake.x = random.nextFloat()
            }
            if (flake.x > 1.05f) flake.x -= 1.1f
            if (flake.x < -0.05f) flake.x += 1.1f
        }

        // Grêle
        for (hail in hailStones) {
            hail.y += hail.speed * dt
            hail.x += hail.speed * windDrift * 0.7f * dt
            if (hail.y > 1.05f) {
                hail.y = -0.05f
                hail.x = random.nextFloat()
            }
            if (hail.x > 1.08f) hail.x -= 1.15f
        }

        // Éclairs occasionnels brefs et aléatoires
        if (lightningAlpha > 0f) {
            lightningAlpha = (lightningAlpha - dt * 2.6f).coerceAtLeast(0f)
        }
        nextLightningInSec -= dt
        if (nextLightningInSec <= 0f) {
            lightningAlpha = 0.55f + random.nextFloat() * 0.35f
            lightningBoltX = 0.16f + random.nextFloat() * 0.68f
            lightningBoltSeed = random.nextInt(1, 9999)
            nextLightningInSec = 2.8f + random.nextFloat() * 6.5f
        }

        // Braises / cendres légères montant doucement depuis l'horizon
        for (ember in embers) {
            ember.y -= ember.speed * dt
            ember.x += windDrift * 0.08f * dt
            if (ember.y < 0.44f) {
                ember.y = 0.96f + random.nextFloat() * 0.06f
                ember.x = random.nextFloat()
            }
            if (ember.x > 1.05f) ember.x -= 1.1f
        }

        // Secousse sismique très brève (0,38 s) et espacée (8 à 13 s), jamais permanente
        if (tremorRemainingSec > 0f) {
            tremorRemainingSec = (tremorRemainingSec - dt).coerceAtLeast(0f)
            val decay = (tremorRemainingSec / TREMOR_DURATION_SEC).coerceIn(0f, 1f)
            tremorOffsetX = sin(elapsedSeconds * 58f) * decay
            tremorOffsetY = sin(elapsedSeconds * 44f + 1.3f) * decay * 0.65f
        } else {
            tremorOffsetX = 0f
            tremorOffsetY = 0f
            nextTremorInSec -= dt
            if (nextTremorInSec <= 0f) {
                tremorRemainingSec = TREMOR_DURATION_SEC
                nextTremorInSec = 8.5f + random.nextFloat() * 4.5f
            }
        }
    }

    data class StarParticle(
        val x: Float,
        val y: Float,
        val radius: Float,
        val phase: Float,
        val speed: Float
    )

    data class CloudParticle(
        var x: Float,
        val y: Float,
        val scale: Float,
        val speed: Float,
        val layer: Int,
        val alphaFactor: Float
    )

    data class FogBandParticle(
        var x: Float,
        val y: Float,
        val widthFraction: Float,
        val heightFraction: Float,
        val speed: Float,
        val alpha: Float
    )

    data class RainParticle(
        var x: Float,
        var y: Float,
        val length: Float,
        val speed: Float,
        val thickness: Float,
        val alpha: Float
    )

    data class SnowParticle(
        var x: Float,
        var y: Float,
        val radius: Float,
        val speed: Float,
        val swayAmp: Float,
        val swayFreq: Float,
        val phase: Float,
        val alpha: Float
    )

    data class HailParticle(
        var x: Float,
        var y: Float,
        val size: Float,
        val speed: Float,
        val alpha: Float
    )

    data class EmberParticle(
        var x: Float,
        var y: Float,
        val size: Float,
        val speed: Float,
        val swayFreq: Float,
        val phase: Float,
        val alpha: Float
    )

    companion object {
        const val MAX_STARS = 68
        const val MAX_CLOUDS = 12
        const val MAX_FOG_BANDS = 7
        const val MAX_RAIN = 120
        const val MAX_SNOW = 85
        const val MAX_HAIL = 56
        const val MAX_EMBERS = 24
        private const val TREMOR_DURATION_SEC = 0.38f
    }
}
