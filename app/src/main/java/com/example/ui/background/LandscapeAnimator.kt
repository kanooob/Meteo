package com.example.ui.background

import com.example.model.AlertPhenomenon
import com.example.model.DisasterOverlay
import com.example.model.PrecipitationScale
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import kotlin.math.exp

/**
 * État lissé des interactions entre la météo / les catastrophes et le paysage
 * (collines, toits, végétation, vallée, horizon).
 *
 * Garantit des transitions douces (accumulation, fonte, montée des eaux, assèchement,
 * propagation d'incendie, éclairage par flash d'orage) sans aucune bascule instantanée.
 */
class LandscapeAnimator {

    private var initialized = false

    /** Accumulation de neige sur les crêtes et les toits [0..1]. */
    var snowAccumulation: Float = 0f
        private set

    /** Givre / gelée blanche sur les hauteurs au petit matin [0..1]. */
    var frostAmount: Float = 0f
        private set

    /** Humidité / ruissellement de pluie sur les pentes [0..1]. */
    var rainWetness: Float = 0f
        private set

    /** Niveau d'inondation montant contre la colline et noyant le bas de la ville [0..1]. */
    var floodLevel: Float = 0f
        private set

    /** Brouillard accroché dans les creux (les sommets dépassent) [0..1]. */
    var fogValleyDepth: Float = 0f
        private set

    /** Inclinaison de la végétation sous le vent [0..1]. */
    var windBend: Float = 0f
        private set

    /** Propagation d'un feu de forêt sur un versant [0..1]. */
    var wildfireSpread: Float = 0f
        private set

    /** Sécheresse : jaunissement puis craquelures sur les pentes [0..1]. */
    var droughtLevel: Float = 0f
        private set

    /** Flash d'éclair illuminant les crêtes de la colline [0..1]. */
    var lightningHillFlash: Float = 0f
        private set

    data class Targets(
        val snow: Float,
        val frost: Float,
        val rain: Float,
        val flood: Float,
        val fog: Float,
        val wildfire: Float,
        val drought: Float
    )

    fun resolveTargets(
        scene: WeatherScene?,
        disaster: DisasterOverlay?
    ): Targets {
        val v = scene?.variant
        val kind = scene?.kind
        val phenom = disaster?.phenomenon
        val sev = disaster?.intensityFactor ?: 0f

        val gp = scene?.groundPhysics
        val baseSnowTarget = when {
            phenom == AlertPhenomenon.SNOW -> maxOf(0.55f, sev)
            phenom == AlertPhenomenon.AVALANCHE -> maxOf(0.75f, sev)
            v == WeatherVariant.BLIZZARD || v == WeatherVariant.WINTER_STORM || v == WeatherVariant.SNOW_DRIFTS -> 1.0f
            v == WeatherVariant.POWDER_SNOW || v == WeatherVariant.WET_SNOW -> 0.72f
            v == WeatherVariant.LIGHT_SNOW || v == WeatherVariant.SNOW_PELLETS -> 0.48f
            kind == SceneKind.SNOW -> 0.55f + ((scene.intensity).coerceIn(0, 3) * 0.14f)
            else -> 0f
        }.coerceIn(0f, 1f)
        val snowTarget = maxOf(baseSnowTarget, gp?.snowGroundTarget ?: 0f).coerceIn(0f, 1f)

        val frostTarget = when {
            phenom == AlertPhenomenon.ICE || phenom == AlertPhenomenon.EXTREME_COLD -> maxOf(0.60f, sev)
            v == WeatherVariant.HARD_FROST || v == WeatherVariant.COLD_WAVE -> 0.95f
            v == WeatherVariant.HOAR_FROST || v == WeatherVariant.FREEZING_FOG -> 0.85f
            v == WeatherVariant.FROST || v == WeatherVariant.BLACK_ICE -> 0.62f
            scene?.timeOfDay == TimeOfDay.DAWN && (v == WeatherVariant.FREEZING_COLD || snowTarget > 0.3f) -> 0.55f
            else -> 0f
        }.coerceIn(0f, 1f)

        val baseRainTarget = when {
            kind == SceneKind.HEAVY_SHOWERS || kind == SceneKind.THUNDERSTORM || kind == SceneKind.HAIL -> {
                if (scene?.precipitationRateMmH != null) {
                    PrecipitationScale.rivuletIntensity(
                        precipitationMmH = scene.precipitationRateMmH,
                        variant = v,
                        intensity = scene.intensity,
                        isPouringOrStorm = true
                    ).coerceIn(0f, 1.38f)
                } else {
                    1.0f
                }
            }
            kind == SceneKind.RAIN -> PrecipitationScale.rivuletIntensity(
                precipitationMmH = scene.precipitationRateMmH,
                variant = v,
                intensity = scene.intensity,
                isPouringOrStorm = v == WeatherVariant.POURING_RAIN
            ).coerceIn(0f, 1.38f)
            phenom == AlertPhenomenon.FLOOD || phenom == AlertPhenomenon.FLASH_FLOOD -> 0.80f
            else -> 0f
        }.coerceIn(0f, 1f)
        val rainTarget = maxOf(baseRainTarget, gp?.puddleResidualTarget ?: 0f).coerceIn(0f, 1f)

        val floodTarget = when {
            phenom == AlertPhenomenon.FLOOD -> (0.38f + sev * 0.52f)
            phenom == AlertPhenomenon.FLASH_FLOOD || phenom == AlertPhenomenon.COASTAL_FLOOD -> (0.50f + sev * 0.48f)
            phenom == AlertPhenomenon.TSUNAMI -> (0.45f + sev * 0.45f)
            v == WeatherVariant.WATERSPOUT -> 0.35f
            else -> 0f
        }.coerceIn(0f, 1f)

        val baseFogTarget = when {
            phenom == AlertPhenomenon.DENSE_FOG -> maxOf(0.65f, sev)
            v == WeatherVariant.DENSE_FOG || v == WeatherVariant.FREEZING_FOG -> 0.95f
            v == WeatherVariant.MORNING_FOG -> (gp?.morningFogLiftFactor ?: 0.78f).coerceIn(0.28f, 0.92f)
            v == WeatherVariant.COASTAL_FOG -> 0.78f
            v == WeatherVariant.FOG_BANKS -> 0.62f
            kind == SceneKind.FOG -> maxOf(0.45f, gp?.morningFogLiftFactor ?: 0.72f)
            scene?.phenomena?.contains(ScenePhenomenon.MORNING_DEW) == true -> 0.32f
            else -> gp?.morningFogLiftFactor ?: 0f
        }.coerceIn(0f, 1f)
        val fogTarget = baseFogTarget

        val wildfireTarget = when {
            phenom == AlertPhenomenon.WILDFIRE -> (0.48f + sev * 0.52f)
            scene?.phenomena?.contains(ScenePhenomenon.WILDFIRE_SMOKE) == true -> 0.42f
            else -> 0f
        }.coerceIn(0f, 1f)

        val droughtTarget = when {
            phenom == AlertPhenomenon.DROUGHT -> maxOf(0.65f, sev)
            v == WeatherVariant.DROUGHT || v == WeatherVariant.ARID -> 0.92f
            v == WeatherVariant.TORRID -> 0.80f
            v == WeatherVariant.HEAT_WAVE || v == WeatherVariant.SWELTERING_HEAT -> 0.58f
            scene != null && scene.dryIntensity > 0.15f -> scene.dryIntensity.coerceIn(0f, 1f)
            else -> 0f
        }.coerceIn(0f, 1f)

        return Targets(
            snow = snowTarget,
            frost = frostTarget,
            rain = rainTarget,
            flood = floodTarget,
            fog = fogTarget,
            wildfire = wildfireTarget,
            drought = droughtTarget
        )
    }

    /** Aligne instantanément l'état sur la scène courante (utile pour premier frame et rendu statique widget). */
    fun snapTo(
        scene: WeatherScene?,
        disaster: DisasterOverlay?,
        windStretchFactor: Float = 0f,
        lightningAlpha: Float = 0f
    ) {
        val t = resolveTargets(scene, disaster)
        snowAccumulation = t.snow
        frostAmount = t.frost
        rainWetness = t.rain
        floodLevel = t.flood
        fogValleyDepth = t.fog
        wildfireSpread = t.wildfire
        droughtLevel = t.drought
        windBend = windStretchFactor.coerceIn(0f, 1f)
        lightningHillFlash = lightningAlpha.coerceIn(0f, 1f)
        initialized = true
    }

    /** Avance progressivement l'état du paysage de [dtSeconds] sans aucune bascule instantanée. */
    fun step(
        dtSeconds: Float,
        scene: WeatherScene?,
        disaster: DisasterOverlay?,
        windStretchFactor: Float,
        lightningAlpha: Float
    ) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        if (!initialized) {
            snapTo(scene, disaster, windStretchFactor, lightningAlpha)
            return
        }
        val t = resolveTargets(scene, disaster)

        snowAccumulation = approach(snowAccumulation, t.snow, dt, riseTau = 4.2f, fallTau = 6.2f)
        frostAmount = approach(frostAmount, t.frost, dt, riseTau = 3.6f, fallTau = 5.4f)
        rainWetness = approach(rainWetness, t.rain, dt, riseTau = 2.4f, fallTau = 5.8f)
        floodLevel = approach(floodLevel, t.flood, dt, riseTau = 3.8f, fallTau = 5.5f)
        fogValleyDepth = approach(fogValleyDepth, t.fog, dt, riseTau = 3.2f, fallTau = 4.8f)
        wildfireSpread = approach(wildfireSpread, t.wildfire, dt, riseTau = 4.0f, fallTau = 5.5f)
        droughtLevel = approach(droughtLevel, t.drought, dt, riseTau = 4.8f, fallTau = 6.0f)

        val bendTarget = windStretchFactor.coerceIn(0f, 1f)
        windBend = approach(windBend, bendTarget, dt, riseTau = 0.45f, fallTau = 0.85f)

        // Le flash sur les crêtes suit immédiatement la foudre puis s'éteint doucement
        lightningHillFlash = if (lightningAlpha >= lightningHillFlash) {
            lightningAlpha.coerceIn(0f, 1f)
        } else {
            approach(lightningHillFlash, lightningAlpha.coerceIn(0f, 1f), dt, riseTau = 0.04f, fallTau = 0.22f)
        }
    }

    private fun approach(
        current: Float,
        target: Float,
        dt: Float,
        riseTau: Float,
        fallTau: Float
    ): Float {
        val tau = if (target > current) riseTau else fallTau
        val blend = (1f - exp(-dt / tau.coerceAtLeast(0.01f))).coerceIn(0f, 1f)
        return (current + (target - current) * blend).coerceIn(0f, 1f)
    }
}
