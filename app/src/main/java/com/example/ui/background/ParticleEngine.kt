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

    // Poussière / sable / gouttelettes en suspension (borné)
    val dustParticles = Array(MAX_DUST) {
        DustParticle(
            x = random.nextFloat(),
            y = random.nextFloat(),
            size = 1.2f + random.nextFloat() * 2.8f,
            speed = 0.08f + random.nextFloat() * 0.24f,
            swayFreq = 0.9f + random.nextFloat() * 1.6f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            alpha = 0.22f + random.nextFloat() * 0.45f
        )
    }

    // Feuilles / brins légers portés par le vent fort (borné)
    val debrisParticles = Array(MAX_DEBRIS) { i ->
        DebrisParticle(
            x = random.nextFloat(),
            y = 0.18f + random.nextFloat() * 0.78f,
            size = 3.2f + random.nextFloat() * 4.2f,
            speed = 0.18f + random.nextFloat() * 0.26f,
            swayFreq = 1.1f + random.nextFloat() * 1.5f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            spinSpeed = 1.4f + random.nextFloat() * 2.6f,
            angle = random.nextFloat() * 360f,
            tintIndex = i % 3,
            alpha = 0.34f + random.nextFloat() * 0.36f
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

    // État d'étoile filante occasionnelle (nuit très claire)
    var shootingStarProgress: Float = -1f
        private set
    var shootingStarStartX: Float = 0.2f
        private set
    var shootingStarStartY: Float = 0.14f
        private set
    private var nextShootingStarInSec: Float = 5.5f

    // Direction et rafales courantes (synchronisées avec la scène)
    var windDirX: Float = 1f
        private set
    var gustFactor: Float = 0f
        private set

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
    fun step(
        dtSeconds: Float,
        windSpeedKmh: Double,
        windDirectionDeg: Double = 270.0,
        windGustsKmh: Double = windSpeedKmh,
        lightningFrequencyBoost: Float = 1.0f
    ) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        elapsedSeconds += dt

        // Direction météorologique : le vent d'ouest (270°) souffle vers l'est (+1), vent d'est (90°) vers l'ouest (-1)
        val rawDirX = -kotlin.math.sin(Math.toRadians(windDirectionDeg)).toFloat()
        windDirX = if (kotlin.math.abs(rawDirX) < 0.22f) {
            if (rawDirX >= 0f) 0.22f else -0.22f
        } else {
            rawDirX
        }

        // Onde de rafales visible lorsque windGustsKmh > windSpeedKmh
        val gustSpread = (windGustsKmh - windSpeedKmh).coerceAtLeast(0.0).toFloat()
        val rawGust = (gustSpread / 35f).coerceIn(0f, 1f)
        val gustPulse = ((sin(elapsedSeconds * 0.9f) * 0.6f + sin(elapsedSeconds * 2.15f + 0.8f) * 0.4f) + 1f) * 0.5f
        gustFactor = rawGust * gustPulse * gustPulse

        val effectiveWindKmh = windSpeedKmh + gustSpread * gustPulse * 0.85f
        val windFactor = (effectiveWindKmh / 25.0).toFloat().coerceIn(0.15f, 4.2f)
        val cloudSpeedBoost = 0.55f + windFactor * 0.95f
        val windDrift = (0.04f + windFactor * 0.17f) * windDirX

        // Nuages
        for (cloud in clouds) {
            cloud.x += cloud.speed * cloudSpeedBoost * windDirX * dt
            if (!cloud.x.isFinite() || cloud.x > 1.38f) cloud.x = -0.38f
            else if (cloud.x < -0.38f) cloud.x = 1.38f
        }

        // Brouillard
        for (band in fogBands) {
            val signedSpeed = band.speed * (0.7f + windFactor * 0.5f)
            band.x += signedSpeed * (if (kotlin.math.abs(rawDirX) > 0.45f) kotlin.math.sign(windDirX) else 1f) * dt
            if (!band.x.isFinite() || band.x > 1.25f) band.x = -0.45f
            else if (band.x < -0.55f) band.x = 1.18f
        }

        // Pluie fine et régulière (vitesse apaisée pour éviter l'effet mitraillette)
        for (drop in rainDrops) {
            drop.y += drop.speed * 0.86f * dt
            drop.x += drop.speed * windDrift * 0.82f * dt
            if (!drop.y.isFinite() || drop.y > 1.06f) {
                drop.y = -0.06f
                drop.x = random.nextFloat() * 1.1f - 0.05f
            } else if (drop.y < -0.15f) {
                drop.y = -0.06f
            }
            if (!drop.x.isFinite()) drop.x = random.nextFloat()
            else if (drop.x > 1.12f) drop.x -= 1.2f
            else if (drop.x < -0.12f) drop.x += 1.2f
        }

        // Neige douce qui tourbillonne (double harmonique organique)
        for (flake in snowFlakes) {
            flake.y += flake.speed * (0.90f + 0.14f * sin(elapsedSeconds * flake.swayFreq * 0.7f + flake.phase)) * dt
            val swirl = (sin(elapsedSeconds * flake.swayFreq + flake.phase) * 0.72f +
                sin(elapsedSeconds * flake.swayFreq * 1.9f + flake.phase * 0.6f) * 0.28f) * flake.swayAmp
            flake.x += swirl * dt * 2.4f + windDrift * 0.26f * dt
            if (!flake.y.isFinite() || flake.y > 1.05f) {
                flake.y = -0.04f
                flake.x = random.nextFloat()
            }
            if (!flake.x.isFinite()) flake.x = random.nextFloat()
            else if (flake.x > 1.05f) flake.x -= 1.1f
            else if (flake.x < -0.05f) flake.x += 1.1f
        }

        // Grêle
        for (hail in hailStones) {
            hail.y += hail.speed * dt
            hail.x += hail.speed * windDrift * 0.7f * dt
            if (!hail.y.isFinite() || hail.y > 1.05f) {
                hail.y = -0.05f
                hail.x = random.nextFloat()
            }
            if (!hail.x.isFinite()) hail.x = random.nextFloat()
            else if (hail.x > 1.08f) hail.x -= 1.15f
            else if (hail.x < -0.08f) hail.x += 1.15f
        }

        // Poussière / sable / gouttelettes en suspension
        for (d in dustParticles) {
            d.x += d.speed * (0.6f + windFactor * 0.9f) * windDirX * dt
            d.y += sin(elapsedSeconds * d.swayFreq + d.phase) * 0.025f * dt
            if (!d.x.isFinite() || d.x > 1.08f) {
                d.x = -0.08f
                d.y = random.nextFloat()
            } else if (d.x < -0.08f) {
                d.x = 1.08f
                d.y = random.nextFloat()
            }
            if (!d.y.isFinite() || d.y > 1.04f) d.y = 0.04f
            else if (d.y < -0.04f) d.y = 0.96f
        }

        // Feuilles / débris portés par le vent fort
        for (leaf in debrisParticles) {
            val gustBoost = 0.75f + windFactor * 0.55f + gustFactor * 0.65f
            leaf.x += leaf.speed * gustBoost * windDirX * dt
            leaf.y += sin(elapsedSeconds * leaf.swayFreq + leaf.phase) * 0.06f * dt
            leaf.angle = (leaf.angle + leaf.spinSpeed * gustBoost * 42f * dt) % 360f
            if (!leaf.x.isFinite() || leaf.x > 1.12f) {
                leaf.x = -0.10f
                leaf.y = 0.22f + random.nextFloat() * 0.72f
            } else if (leaf.x < -0.12f) {
                leaf.x = 1.10f
                leaf.y = 0.22f + random.nextFloat() * 0.72f
            }
            if (!leaf.y.isFinite() || leaf.y > 1.02f) leaf.y = 0.26f
            else if (leaf.y < 0.08f) leaf.y = 0.88f
        }

        // Éclairs occasionnels brefs et aléatoires (fréquence modulée par le type d'orage)
        if (lightningAlpha > 0f) {
            lightningAlpha = (lightningAlpha - dt * 2.6f).coerceAtLeast(0f)
        }
        nextLightningInSec -= dt * lightningFrequencyBoost.coerceIn(0.4f, 3.0f)
        if (nextLightningInSec <= 0f) {
            lightningAlpha = 0.55f + random.nextFloat() * 0.35f
            lightningBoltX = 0.16f + random.nextFloat() * 0.68f
            lightningBoltSeed = random.nextInt(1, 9999)
            nextLightningInSec = 2.8f + random.nextFloat() * 6.5f
        }

        // Étoile filante occasionnelle (1 à la fois)
        if (shootingStarProgress >= 0f) {
            shootingStarProgress += dt * 1.15f
            if (shootingStarProgress > 1f) {
                shootingStarProgress = -1f
                nextShootingStarInSec = 6.0f + random.nextFloat() * 8.0f
            }
        } else {
            nextShootingStarInSec -= dt
            if (nextShootingStarInSec <= 0f) {
                shootingStarProgress = 0f
                shootingStarStartX = 0.12f + random.nextFloat() * 0.62f
                shootingStarStartY = 0.08f + random.nextFloat() * 0.24f
            }
        }

        // Braises / cendres légères montant doucement depuis l'horizon
        for (ember in embers) {
            ember.y -= ember.speed * dt
            ember.x += windDrift * 0.08f * dt
            if (!ember.y.isFinite() || ember.y < 0.44f) {
                ember.y = 0.96f + random.nextFloat() * 0.06f
                ember.x = random.nextFloat()
            }
            if (!ember.x.isFinite()) ember.x = random.nextFloat()
            else if (ember.x > 1.05f) ember.x -= 1.1f
            else if (ember.x < -0.05f) ember.x += 1.1f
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

    data class DustParticle(
        var x: Float,
        var y: Float,
        val size: Float,
        val speed: Float,
        val swayFreq: Float,
        val phase: Float,
        val alpha: Float
    )

    data class DebrisParticle(
        var x: Float,
        var y: Float,
        val size: Float,
        val speed: Float,
        val swayFreq: Float,
        val phase: Float,
        val spinSpeed: Float,
        var angle: Float,
        val tintIndex: Int,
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
        const val MAX_DUST = 48
        const val MAX_DEBRIS = 22
        private const val TREMOR_DURATION_SEC = 0.38f
    }
}
