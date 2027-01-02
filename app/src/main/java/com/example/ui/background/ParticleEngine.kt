package com.example.ui.background

import com.example.model.DisasterOverlay
import com.example.model.PrecipitationScale
import com.example.model.SceneWindResolver
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import com.example.model.WindTarget
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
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
    // speed = facteur de parallaxe relatif à la vitesse de vent unique de la scène
    val clouds = Array(MAX_CLOUDS) { i ->
        val layer = i % 3
        val jitter = 0.94f + random.nextFloat() * 0.12f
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
                0 -> PARALLAX_CLOUD_FAR * jitter
                1 -> PARALLAX_CLOUD_MID * jitter
                else -> PARALLAX_CLOUD_NEAR * jitter
            },
            layer = layer,
            alphaFactor = 0.65f + random.nextFloat() * 0.35f
        )
    }

    // Bandes de brouillard (toutes entraînées dans le sens commun du vent avec légère parallaxe)
    val fogBands = Array(MAX_FOG_BANDS) { i ->
        FogBandParticle(
            x = random.nextFloat() * 1.4f - 0.2f,
            y = 0.16f + i * 0.12f + random.nextFloat() * 0.05f,
            widthFraction = 0.65f + random.nextFloat() * 0.45f,
            heightFraction = 0.11f + random.nextFloat() * 0.07f,
            speed = PARALLAX_FOG_MIN + (i % 3) * 0.09f + random.nextFloat() * 0.06f,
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
    // speed = facteur de parallaxe autour de la vitesse de vent unique
    val dustParticles = Array(MAX_DUST) {
        DustParticle(
            x = random.nextFloat(),
            y = random.nextFloat(),
            size = 1.2f + random.nextFloat() * 2.8f,
            speed = 0.92f + random.nextFloat() * 0.44f,
            swayFreq = 0.9f + random.nextFloat() * 1.6f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            alpha = 0.22f + random.nextFloat() * 0.45f
        )
    }

    // Feuilles / brins légers portés par le vent fort (borné)
    // speed = facteur de parallaxe autour de la vitesse de vent unique
    val debrisParticles = Array(MAX_DEBRIS) { i ->
        val homeY = 0.18f + random.nextFloat() * 0.72f
        val phase = random.nextFloat() * (2f * PI.toFloat())
        val initialY = (homeY + sin(phase) * 0.035f).coerceIn(0.10f, 0.94f)
        DebrisParticle(
            x = random.nextFloat(),
            y = initialY,
            homeY = homeY,
            size = 3.2f + random.nextFloat() * 4.2f,
            speed = 1.05f + random.nextFloat() * 0.42f,
            swayFreq = 1.1f + random.nextFloat() * 1.5f,
            phase = phase,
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

    // État de vent unifié pour toute la scène (calculé une seule fois par frame dans step())
    private var windInitialized = false

    /** Direction horizontale lissée : vent d'ouest (270°) -> +1 (vers l'est), vent d'est (90°) -> -1. */
    var windDirX: Float = 1f
        private set

    /** Vent moyen lissé (km/h) avant l'onde de rafale courante. */
    var effectiveMeanWindKmh: Float = 0f
        private set

    /** Plafond de rafales lissé (km/h). */
    var effectiveGustKmh: Float = 0f
        private set

    /** Vent effectif instantané (km/h) intégrant alerte, variante et rafale synchrone. */
    var effectiveWindKmh: Float = 0f
        private set

    /** Onde de rafale normalisée [0..1] partagée par nuages, traits, pluie, neige et débris. */
    var gustPulse: Float = 0f
        private set

    /** Intensité instantanée des rafales [0..1] (amplitude * onde). */
    var gustFactor: Float = 0f
        private set

    /** Vitesse de base unique de la scène en largeurs d'écran par seconde (>= 0). */
    var baseWindSpeedNorm: Float = 0.02f
        private set

    /** Vitesse horizontale signée unique de la scène (largeurs d'écran / seconde). */
    var windVelocityX: Float = 0.02f
        private set

    /** Vitesses et directions horizontales par étage nuageux (bas / moyens / hauts cirrus). */
    var cloudVelLowX: Float = 0.022f
        private set
    var cloudVelMidX: Float = 0.017f
        private set
    var cloudVelHighX: Float = 0.010f
        private set
    var cloudDirXLow: Float = 1f
        private set
    var cloudDirXMid: Float = 1f
        private set
    var cloudDirXHigh: Float = 1f
        private set

    /** Facteur de déformation / étirement / effilochage des nuages [0..1]. */
    var windStretchFactor: Float = 0f
        private set

    // Phases intégrées et bornées (zéro perte de précision sur un Live Wallpaper long terme, zéro saut)
    var windStreakPhaseFar: Float = 0f
        private set
    var windStreakPhaseNear: Float = 0f
        private set
    var windCirrusPhase: Float = 0f
        private set
    var windShadowPhase: Float = 0f
        private set
    var windSmokePhase: Float = 0f
        private set

    // État de secousse sismique brève et occasionnelle (jamais permanente)
    var tremorOffsetX: Float = 0f
        private set
    var tremorOffsetY: Float = 0f
        private set
    private var tremorRemainingSec: Float = 0f
    private var nextTremorInSec: Float = 6.5f

    val landscape = LandscapeAnimator()

    var elapsedSeconds: Float = 0f
        private set

    /**
     * Avance l'état de simulation de [dtSeconds] (borné pour éviter tout saut après une pause).
     * Calcule une seule vitesse de vent effective (incluant rafales, direction, plancher de
     * variante et vigilance vent active en fondu) appliquée à l'ensemble des couches de la scène.
     */
    fun step(
        dtSeconds: Float,
        windSpeedKmh: Double,
        windDirectionDeg: Double = 270.0,
        windGustsKmh: Double = windSpeedKmh,
        lightningFrequencyBoost: Float = 1.0f,
        variant: WeatherVariant? = null,
        windFloor: WindTarget? = null,
        scene: WeatherScene? = null,
        disaster: DisasterOverlay? = null
    ) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        elapsedSeconds += dt

        // 1. Direction météorologique : ouest (270°) -> +1 (est), est (90°) -> -1 (ouest)
        val rawDirX = -sin(Math.toRadians(windDirectionDeg)).toFloat()
        val targetDirX = if (abs(rawDirX) < MIN_WIND_DIR_MAG) {
            if (rawDirX >= 0f) MIN_WIND_DIR_MAG else -MIN_WIND_DIR_MAG
        } else {
            rawDirX
        }

        // 2. Cible de vent unifiée (mesuré + plancher variante + plancher alerte vent/tempête)
        val target = SceneWindResolver.resolveTarget(
            measuredSpeedKmh = windSpeedKmh,
            measuredGustsKmh = windGustsKmh,
            variant = variant,
            alertFloor = windFloor
        )

        val justInitialized = !windInitialized
        if (!windInitialized) {
            effectiveMeanWindKmh = target.speedKmh.toFloat()
            effectiveGustKmh = target.gustsKmh.toFloat()
            windDirX = targetDirX
            cloudDirXLow = targetDirX
            cloudDirXMid = targetDirX
            cloudDirXHigh = targetDirX
            windInitialized = true
        } else {
            // Fondu exponentiel fluide lors de l'apparition/disparition d'alerte ou changement de variante
            val speedBlend = (1f - exp(-dt / WIND_SPEED_FADE_TAU_SEC)).coerceIn(0f, 1f)
            val dirBlend = (1f - exp(-dt / WIND_DIR_FADE_TAU_SEC)).coerceIn(0f, 1f)
            effectiveMeanWindKmh += (target.speedKmh.toFloat() - effectiveMeanWindKmh) * speedBlend
            effectiveGustKmh += (target.gustsKmh.toFloat() - effectiveGustKmh) * speedBlend
            windDirX += (targetDirX - windDirX) * dirBlend
            if (abs(windDirX) < 0.06f) {
                windDirX = if (targetDirX >= 0f) 0.06f else -0.06f
            }
        }

        // 3. Onde de rafale périodique synchronisée (nuages, traits, pluie, neige, débris ensemble)
        val gustSpread = (effectiveGustKmh - effectiveMeanWindKmh).coerceAtLeast(0f)
        val harmonic = sin(elapsedSeconds * 1.10f) * 0.62f + sin(elapsedSeconds * 2.35f + 0.9f) * 0.38f
        val normWave = ((harmonic + 1f) * 0.5f).coerceIn(0f, 1f)
        gustPulse = normWave * normWave
        gustFactor = (gustSpread / 35f).coerceIn(0f, 1f) * gustPulse

        effectiveWindKmh = (effectiveMeanWindKmh + gustSpread * gustPulse * 0.90f).coerceAtLeast(0f)

        // 4. Vitesse unique de la scène en largeurs d'écran / seconde
        baseWindSpeedNorm = windSpeedToBaseNorm(effectiveWindKmh)
        val dirSignScale = windDirX.coerceIn(-1f, 1f)
        windVelocityX = baseWindSpeedNorm * dirSignScale

        // Facteur de déformation des nuages (étirement + cisaillement + effilochage)
        val stretchBase = ((effectiveWindKmh - 16f) / 78f).coerceIn(0f, 1f)
        windStretchFactor = (stretchBase + gustFactor * 0.25f).coerceIn(0f, 1f)

        // 4b. Vents par étage nuageux (850 hPa bas, 700 hPa moyen, 300 hPa haut cirrus) avec perspective d'altitude
        val layers = scene?.cloudLayers
        val layerDirBlend = (1f - exp(-dt / WIND_DIR_FADE_TAU_SEC)).coerceIn(0f, 1f)
        val layerSpeedBlend = (1f - exp(-dt / WIND_SPEED_FADE_TAU_SEC)).coerceIn(0f, 1f)

        val targetDirLow = layers?.windLowDirDeg?.let(::metDirToScreenX) ?: windDirX
        val targetDirMid = layers?.windMidDirDeg?.let(::metDirToScreenX) ?: windDirX
        val targetDirHigh = layers?.windHighDirDeg?.let(::metDirToScreenX) ?: windDirX
        if (justInitialized) {
            cloudDirXLow = targetDirLow
            cloudDirXMid = targetDirMid
            cloudDirXHigh = targetDirHigh
        } else {
            cloudDirXLow += (targetDirLow - cloudDirXLow) * layerDirBlend
            cloudDirXMid += (targetDirMid - cloudDirXMid) * layerDirBlend
            cloudDirXHigh += (targetDirHigh - cloudDirXHigh) * layerDirBlend
        }

        val targetVelLow = if (layers?.windLowKmh != null) {
            windSpeedToBaseNorm((layers.windLowKmh.toFloat() * 0.78f).coerceAtLeast(effectiveWindKmh * 0.65f)) *
                cloudDirXLow.coerceIn(-1f, 1f) * PARALLAX_CLOUD_NEAR
        } else {
            windVelocityX * PARALLAX_CLOUD_NEAR
        }
        val targetVelMid = if (layers?.windMidKmh != null) {
            windSpeedToBaseNorm((layers.windMidKmh.toFloat() * 0.50f).coerceAtLeast(4f)) *
                cloudDirXMid.coerceIn(-1f, 1f) * PARALLAX_CLOUD_MID
        } else {
            windVelocityX * PARALLAX_CLOUD_MID
        }
        val targetVelHigh = if (layers?.windHighKmh != null) {
            windSpeedToBaseNorm((layers.windHighKmh.toFloat() * 0.24f).coerceAtLeast(2.5f)) *
                cloudDirXHigh.coerceIn(-1f, 1f) * 0.58f
        } else {
            windVelocityX * PARALLAX_CLOUD_FAR * 0.62f
        }
        cloudVelLowX = if (justInitialized || layers?.windLowKmh == null) targetVelLow else cloudVelLowX + (targetVelLow - cloudVelLowX) * layerSpeedBlend
        cloudVelMidX = if (justInitialized || layers?.windMidKmh == null) targetVelMid else cloudVelMidX + (targetVelMid - cloudVelMidX) * layerSpeedBlend
        cloudVelHighX = if (justInitialized || layers?.windHighKmh == null) targetVelHigh else cloudVelHighX + (targetVelHigh - cloudVelHighX) * layerSpeedBlend

        // 5. Intégration des phases bornées (aucun saut, aucune dérive de précision)
        windStreakPhaseFar = wrapPositive(windStreakPhaseFar + windVelocityX * PARALLAX_STREAK_FAR * dt, STREAK_WRAP_PERIOD)
        windStreakPhaseNear = wrapPositive(windStreakPhaseNear + windVelocityX * PARALLAX_STREAK_NEAR * dt, STREAK_WRAP_PERIOD)
        windCirrusPhase = wrapPositive(windCirrusPhase + cloudVelHighX * 0.90f * dt, CIRRUS_WRAP_PERIOD)
        windShadowPhase = wrapPositive(windShadowPhase + cloudVelLowX * 0.85f * dt, SHADOW_WRAP_PERIOD)
        windSmokePhase = wrapPositive(windSmokePhase + windVelocityX * PARALLAX_SMOKE * dt, 1f)

        // Nuages (3 plans indépendants : bas rapides, moyens intermédiaires, cirrus hauts lents)
        // Recyclage strictement hors écran selon la largeur réelle (étirement + cisaillement + volutes + marge de flou)
        for (cloud in clouds) {
            val jitter = (cloud.speed / when (cloud.layer) {
                0 -> PARALLAX_CLOUD_FAR
                1 -> PARALLAX_CLOUD_MID
                else -> PARALLAX_CLOUD_NEAR
            }).coerceIn(0.85f, 1.18f)
            val layerVel = when (cloud.layer) {
                0 -> cloudVelHighX
                1 -> cloudVelMidX
                else -> cloudVelLowX
            }
            cloud.x += layerVel * jitter * dt
            val halfW = cloudHalfWidthNorm(cloud, windStretchFactor, gustFactor)
            val minX = -halfW
            val maxX = 1f + halfW
            if (!cloud.x.isFinite()) {
                cloud.x = minX
            } else if (cloud.x > maxX) {
                val overshoot = (cloud.x - maxX).coerceIn(0f, 0.05f)
                cloud.x = minX + overshoot
            } else if (cloud.x < minX) {
                val overshoot = (minX - cloud.x).coerceIn(0f, 0.05f)
                cloud.x = maxX - overshoot
            }
        }

        // Brouillard (même sens commun que le vent, recyclage strictement hors écran)
        for (band in fogBands) {
            band.x += windVelocityX * band.speed * dt
            val halfW = fogHalfWidthNorm(band)
            val minX = -halfW
            val maxX = 1f + halfW
            if (!band.x.isFinite()) {
                band.x = minX
            } else if (band.x > maxX) {
                val overshoot = (band.x - maxX).coerceIn(0f, 0.05f)
                band.x = minX + overshoot
            } else if (band.x < minX) {
                val overshoot = (minX - band.x).coerceIn(0f, 0.05f)
                band.x = maxX - overshoot
            }
        }

        // Pluie inclinée et portée par le même vent (la chute verticale reste apaisée)
        for (drop in rainDrops) {
            drop.y += drop.speed * 0.86f * dt
            drop.x += windVelocityX * (0.76f + drop.speed * 0.22f) * dt
            if (!drop.y.isFinite() || drop.y > 1.08f) {
                drop.y = -0.10f
                drop.x = random.nextFloat() * 1.16f - 0.08f
            } else if (drop.y < -0.18f) {
                drop.y = -0.10f
            }
            if (!drop.x.isFinite()) drop.x = random.nextFloat()
            else if (drop.x > 1.12f) drop.x -= 1.24f
            else if (drop.x < -0.12f) drop.x += 1.24f
        }

        // Neige portée par le même vent avec tourbillon organique
        for (flake in snowFlakes) {
            flake.y += flake.speed * (0.90f + 0.14f * sin(elapsedSeconds * flake.swayFreq * 0.7f + flake.phase)) * dt
            val swirl = (sin(elapsedSeconds * flake.swayFreq + flake.phase) * 0.72f +
                sin(elapsedSeconds * flake.swayFreq * 1.9f + flake.phase * 0.6f) * 0.28f) * flake.swayAmp
            flake.x += swirl * dt * 2.2f + windVelocityX * PARALLAX_SNOW_DRIFT * dt
            if (!flake.y.isFinite() || flake.y > 1.06f) {
                flake.y = -0.06f
                flake.x = random.nextFloat()
            }
            if (!flake.x.isFinite()) flake.x = random.nextFloat()
            else if (flake.x > 1.08f) flake.x -= 1.16f
            else if (flake.x < -0.08f) flake.x += 1.16f
        }

        // Grêle portée dans la même direction
        for (hail in hailStones) {
            hail.y += hail.speed * dt
            hail.x += windVelocityX * PARALLAX_HAIL_DRIFT * dt
            if (!hail.y.isFinite() || hail.y > 1.06f) {
                hail.y = -0.06f
                hail.x = random.nextFloat()
            }
            if (!hail.x.isFinite()) hail.x = random.nextFloat()
            else if (hail.x > 1.08f) hail.x -= 1.16f
            else if (hail.x < -0.08f) hail.x += 1.16f
        }

        // Poussière / sable / gouttelettes en suspension (recyclage hors écran en X et Y)
        for (d in dustParticles) {
            d.x += windVelocityX * d.speed * dt
            d.y += sin(elapsedSeconds * d.swayFreq + d.phase) * 0.025f * dt
            if (!d.x.isFinite() || d.x > 1.08f) {
                d.x = -0.08f
                d.y = random.nextFloat()
            } else if (d.x < -0.08f) {
                d.x = 1.08f
                d.y = random.nextFloat()
            }
            if (!d.y.isFinite()) d.y = random.nextFloat()
            else if (d.y > 1.06f) d.y = -0.06f
            else if (d.y < -0.06f) d.y = 1.06f
        }

        // Feuilles / débris portés par le vent fort (oscillation verticale douce, zéro téléportation Y)
        for (leaf in debrisParticles) {
            leaf.x += windVelocityX * leaf.speed * dt
            if (!leaf.x.isFinite() || leaf.x > 1.10f) {
                leaf.x = -0.10f
                leaf.homeY = 0.18f + random.nextFloat() * 0.72f
            } else if (leaf.x < -0.10f) {
                leaf.x = 1.10f
                leaf.homeY = 0.18f + random.nextFloat() * 0.72f
            }
            val waveAmp = 0.035f + windStretchFactor * 0.045f
            val targetY = leaf.homeY + sin(elapsedSeconds * leaf.swayFreq + leaf.phase) * waveAmp
            leaf.y = targetY.coerceIn(0.10f, 0.94f)
            val spinDrive = 0.55f + baseWindSpeedNorm * 6.5f + gustFactor * 1.4f
            leaf.angle = (leaf.angle + leaf.spinSpeed * spinDrive * 42f * dirSignScale * dt) % 360f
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

        // Étoile filante (fréquence renforcée pendant les pluies de météores connues)
        val showerMult = (scene?.meteorShower?.rateMultiplier ?: 1f).coerceIn(1f, 5f)
        if (shootingStarProgress >= 0f) {
            shootingStarProgress += dt * (1.15f + (showerMult - 1f) * 0.08f)
            if (shootingStarProgress > 1f) {
                shootingStarProgress = -1f
                nextShootingStarInSec = (6.0f + random.nextFloat() * 8.0f) / showerMult
            }
        } else {
            nextShootingStarInSec -= dt * (if (showerMult > 1.2f) 1.0f + (showerMult - 1f) * 0.35f else 1f)
            if (nextShootingStarInSec <= 0f) {
                shootingStarProgress = 0f
                shootingStarStartX = 0.12f + random.nextFloat() * 0.62f
                shootingStarStartY = 0.08f + random.nextFloat() * 0.24f
            }
        }

        // Braises / cendres légères montant doucement depuis l'horizon, déportées par le même vent
        for (ember in embers) {
            ember.y -= ember.speed * dt
            ember.x += windVelocityX * PARALLAX_EMBER_DRIFT * dt
            if (!ember.y.isFinite() || ember.y < EMBER_MIN_Y) {
                ember.y = EMBER_MAX_Y
                ember.x = random.nextFloat()
            }
            if (!ember.x.isFinite()) ember.x = random.nextFloat()
            else if (ember.x > 1.06f) ember.x -= 1.12f
            else if (ember.x < -0.06f) ember.x += 1.12f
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

        // Interaction météo / catastrophes avec la colline et l'horizon (transitions douces)
        if (scene != null || disaster != null) {
            landscape.step(
                dtSeconds = dt,
                scene = scene,
                disaster = disaster,
                windStretchFactor = windStretchFactor,
                lightningAlpha = lightningAlpha
            )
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
        var homeY: Float,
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
        const val MAX_RAIN = PrecipitationScale.MAX_RAIN_DROPS
        const val MAX_SNOW = PrecipitationScale.MAX_SNOW_FLAKES
        const val MAX_HAIL = PrecipitationScale.MAX_HAIL_STONES
        const val MAX_EMBERS = 24
        const val MAX_DUST = 48
        const val MAX_DEBRIS = 22
        private const val TREMOR_DURATION_SEC = 0.38f

        // Marges de recyclage hors écran pour braises et bords flous de nuages / brouillard
        const val EMBER_MIN_Y = 0.44f
        const val EMBER_MAX_Y = 1.02f
        const val CLOUD_EDGE_BLUR_MARGIN = 0.04f
        const val FOG_EDGE_BLUR_MARGIN = 0.04f

        // Constantes de vent partagé & parallaxe crédible (ratio total max ~2,2x, jamais 10x)
        // Périodes larges pour que chaque trait / cirrus / ombre soit 100 % hors écran au recyclage
        const val STREAK_WRAP_PERIOD = 1.9f
        const val STREAK_WRAP_ORIGIN = -0.45f
        const val CIRRUS_WRAP_PERIOD = 2.4f
        const val CIRRUS_WRAP_ORIGIN = -0.70f
        const val SHADOW_WRAP_PERIOD = 2.4f
        const val SHADOW_WRAP_ORIGIN = -0.70f
        const val MAX_BASE_WIND_SPEED_NORM = 0.78f
        private const val MIN_WIND_DIR_MAG = 0.22f
        private const val WIND_SPEED_FADE_TAU_SEC = 0.52f
        private const val WIND_DIR_FADE_TAU_SEC = 0.32f

        const val PARALLAX_CIRRUS = 0.52f
        const val PARALLAX_CLOUD_FAR = 0.62f
        const val PARALLAX_SMOKE = 0.68f
        const val PARALLAX_SNOW_DRIFT = 0.62f
        const val PARALLAX_EMBER_DRIFT = 0.65f
        const val PARALLAX_FOG_MIN = 0.74f
        const val PARALLAX_HAIL_DRIFT = 0.78f
        const val PARALLAX_CLOUD_MID = 0.86f
        const val PARALLAX_SHADOW = 0.96f
        const val PARALLAX_CLOUD_NEAR = 1.12f
        const val PARALLAX_STREAK_FAR = 1.22f
        const val PARALLAX_STREAK_NEAR = 1.38f

        /**
         * Géométrie partagée des nuages entre [ParticleEngine] (recyclage hors écran)
         * et [AtmosphericSceneDrawer] (dessin) : garantit zéro coupure et zéro saut aux bordures.
         */
        fun cloudBaseWidthFactor(layer: Int): Float = 0.38f + layer * 0.08f

        fun cloudStretchX(windStretchFactor: Float): Float =
            1f + windStretchFactor.coerceIn(0f, 1f) * 0.46f

        fun cloudFlattenY(windStretchFactor: Float): Float =
            1f - windStretchFactor.coerceIn(0f, 1f) * 0.18f

        fun cloudShearRatio(windStretchFactor: Float, gustFactor: Float): Float =
            windStretchFactor.coerceIn(0f, 1f) * (0.085f + gustFactor.coerceIn(0f, 1f) * 0.03f)

        /**
         * Demi-largeur visuelle réelle du nuage (fraction de largeur d'écran) incluant
         * étirement, cisaillement, halo externe, volutes et marge de flou.
         */
        fun cloudHalfWidthNorm(
            cloud: CloudParticle,
            windStretchFactor: Float,
            gustFactor: Float = 0f
        ): Float {
            val s = windStretchFactor.coerceIn(0f, 1f)
            val baseW = cloudBaseWidthFactor(cloud.layer) * cloud.scale * cloudStretchX(s)
            val shearRatio = cloudShearRatio(s, gustFactor)
            val haloReach = 0.68f
            val bodyReach = 0.62f + shearRatio * 0.45f + 0.035f
            val wispReach = if (s > 0.08f) 0.62f + s * 0.21f + shearRatio * 0.45f else 0f
            val maxReachFactor = maxOf(haloReach, bodyReach, wispReach)
            return baseW * maxReachFactor + CLOUD_EDGE_BLUR_MARGIN
        }

        /**
         * Demi-largeur visuelle réelle d'une bande de brouillard (fraction de largeur d'écran).
         */
        fun fogHalfWidthNorm(band: FogBandParticle): Float =
            band.widthFraction * 0.65f + FOG_EDGE_BLUR_MARGIN

        /**
         * Convertit une vitesse de vent effective (km/h) en vitesse horizontale de scène
         * normalisée (largeurs d'écran / seconde).
         * - 10 km/h -> ~0.020 w/s (dérive lente ~50 s)
         * - 40 km/h -> ~0.121 w/s (déplacement net ~8 s)
         * - 90 km/h -> ~0.382 w/s (traversée en ~2,6 s)
         * - 120+ km/h -> ~0.58..0.78 w/s (défilement rapide de tempête)
         */
        fun windSpeedToBaseNorm(kmh: Float): Float {
            val safe = kmh.coerceAtLeast(0f)
            val curved = 0.004f + (safe / 100f).pow(1.45f) * 0.44f
            return curved.coerceIn(0.004f, MAX_BASE_WIND_SPEED_NORM)
        }

        private fun metDirToScreenX(windDirectionDeg: Double): Float {
            val raw = -sin(Math.toRadians(windDirectionDeg)).toFloat()
            return if (abs(raw) < MIN_WIND_DIR_MAG) {
                if (raw >= 0f) MIN_WIND_DIR_MAG else -MIN_WIND_DIR_MAG
            } else {
                raw
            }
        }

        internal fun wrapPositive(value: Float, period: Float): Float {
            if (!value.isFinite() || period <= 0f) return 0f
            val mod = value % period
            return if (mod < 0f) mod + period else mod
        }
    }
}
