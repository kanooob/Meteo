package com.example.ui.background

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import com.example.ui.background.NativeSceneRenderer.Companion.resetFill
import com.example.ui.background.NativeSceneRenderer.Companion.resetStroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Calques visuels spécifiques aux variantes fines météo et phénomènes atmosphériques
 * (ciel, voiles, cirrus, ombres mobiles, sol glacé/craquelé/congères, haboob, spirales
 * tropicales cat. 1-5, tornades, arc-en-ciel, halo, aurores boréales, étoiles filantes,
 * rosée matinale, fumée d'incendie).
 *
 * Partagé entre l'application Jetpack Compose et le Live Wallpaper : aucune duplication.
 */
class WeatherVariantRenderer(
    private val atmosphericTextures: AtmosphericTextures = AtmosphericTextures()
) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val path = Path()
    private val rect = RectF()

    fun skyColorsOverride(scene: WeatherScene): IntArray? {
        val v = scene.variant ?: return null
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        return when (v) {
            WeatherVariant.SUNNY_BRIGHT -> if (isNight) null else intArrayOf(
                0xFF0A4091.toInt(), 0xFF1766C4.toInt(), 0xFF338EE2.toInt(), 0xFF6BB7F2.toInt(), 0xFFBCE2FB.toInt()
            )
            WeatherVariant.GREY -> if (isNight) {
                intArrayOf(0xFF141B26.toInt(), 0xFF1E2733.toInt(), 0xFF2B3543.toInt(), 0xFF3B4655.toInt(), 0xFF4A5666.toInt())
            } else {
                intArrayOf(0xFF606E7D.toInt(), 0xFF768492.toInt(), 0xFF8E9CA8.toInt(), 0xFFA8B4BE.toInt(), 0xFFC2CCD4.toInt())
            }
            WeatherVariant.VEILED -> if (isNight) {
                intArrayOf(0xFF0E172C.toInt(), 0xFF1A2945.toInt(), 0xFF2A3E5E.toInt(), 0xFF3E5476.toInt(), 0xFF546B8E.toInt())
            } else {
                intArrayOf(0xFF3C6391.toInt(), 0xFF5A82B0.toInt(), 0xFF7DA3CC.toInt(), 0xFFA6C3DF.toInt(), 0xFFCBDCEB.toInt())
            }
            WeatherVariant.HEAVY_THUNDERSTORM, WeatherVariant.SEVERE_THUNDERSTORM -> intArrayOf(
                0xFF070A13.toInt(), 0xFF101726.toInt(), 0xFF1B253A.toInt(), 0xFF283650.toInt(), 0xFF384966.toInt()
            )
            WeatherVariant.DRY_THUNDERSTORM -> intArrayOf(
                0xFF191529.toInt(), 0xFF2A2138.toInt(), 0xFF423146.toInt(), 0xFF63434C.toInt(), 0xFF855652.toInt()
            )
            WeatherVariant.FREEZING_FOG, WeatherVariant.HOAR_FROST, WeatherVariant.HARD_FROST -> if (isNight) {
                intArrayOf(0xFF0E1A2B.toInt(), 0xFF192B42.toInt(), 0xFF28405B.toInt(), 0xFF3B5775.toInt(), 0xFF506E8C.toInt())
            } else {
                intArrayOf(0xFF476987.toInt(), 0xFF6588A5.toInt(), 0xFF8BAAC4.toInt(), 0xFFB3CCE0.toInt(), 0xFFD6E6F2.toInt())
            }
            WeatherVariant.COLD_WAVE, WeatherVariant.FREEZING_COLD -> intArrayOf(
                0xFF1A3A5E.toInt(), 0xFF2E5680.toInt(), 0xFF4C7AA3.toInt(), 0xFF7AA3C4.toInt(), 0xFFADCBE0.toInt()
            )
            WeatherVariant.HEAT_WAVE, WeatherVariant.SWELTERING_HEAT -> if (isNight) {
                intArrayOf(0xFF1E1426.toInt(), 0xFF38212E.toInt(), 0xFF593135.toInt(), 0xFF7E4438.toInt(), 0xFFA35D44.toInt())
            } else {
                intArrayOf(0xFF24578C.toInt(), 0xFF4C7496.toInt(), 0xFF9C846E.toInt(), 0xFFD4975E.toInt(), 0xFFF2BE7E.toInt())
            }
            WeatherVariant.TORRID -> intArrayOf(
                0xFF693B22.toInt(), 0xFF96562E.toInt(), 0xFFC4773C.toInt(), 0xFFE3A05C.toInt(), 0xFFF4C886.toInt()
            )
            WeatherVariant.DROUGHT, WeatherVariant.ARID -> if (isNight) null else intArrayOf(
                0xFF315E8E.toInt(), 0xFF587C9E.toInt(), 0xFF9A927F.toInt(), 0xFFC9B08A.toInt(), 0xFFE6CE9F.toInt()
            )
            WeatherVariant.SANDSTORM, WeatherVariant.HABOOB -> intArrayOf(
                0xFF432916.toInt(), 0xFF6E4525.toInt(), 0xFF9E6836.toInt(), 0xFFC78F52.toInt(), 0xFFE2B576.toInt()
            )
            WeatherVariant.SAND_HAZE, WeatherVariant.DUST_CLOUD -> intArrayOf(
                0xFF524436.toInt(), 0xFF76624B.toInt(), 0xFF9C8263.toInt(), 0xFFC1A67E.toInt(), 0xFFDEC8A0.toInt()
            )
            WeatherVariant.WINTER_STORM, WeatherVariant.BLIZZARD -> intArrayOf(
                0xFF27384B.toInt(), 0xFF3F5469.toInt(), 0xFF62788D.toInt(), 0xFF8EA3B6.toInt(), 0xFFBDCDD9.toInt()
            )
            WeatherVariant.CYCLONE, WeatherVariant.TYPHOON,
            WeatherVariant.HURRICANE_1, WeatherVariant.HURRICANE_2,
            WeatherVariant.HURRICANE_3, WeatherVariant.HURRICANE_4, WeatherVariant.HURRICANE_5 -> intArrayOf(
                0xFF0A1320.toInt(), 0xFF132234.toInt(), 0xFF1F3248.toInt(), 0xFF2E465E.toInt(), 0xFF415C76.toInt()
            )
            WeatherVariant.VIOLENT_TORNADO, WeatherVariant.MULTIPLE_TORNADOES -> intArrayOf(
                0xFF0C181B.toInt(), 0xFF16282A.toInt(), 0xFF233B3B.toInt(), 0xFF35504D.toInt(), 0xFF4B665F.toInt()
            )
            WeatherVariant.SATURATED, WeatherVariant.STIFLING, WeatherVariant.MUGGY -> if (isNight) null else intArrayOf(
                0xFF334C5E.toInt(), 0xFF4D697A.toInt(), 0xFF6F8A9A.toInt(), 0xFF95AEBC.toInt(), 0xFFBACDD6.toInt()
            )
            else -> null
        }
    }

    /** Teinte orange subtile quand fumée d'incendie lointain est active. */
    fun drawAtmosphericPreEffects(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float,
        light: CelestialLight? = null
    ) {
        if (alpha <= 0.005f) return
        val time = engine.elapsedSeconds
        val v = scene.variant

        try {
            // Aurores boréales aux hautes latitudes par nuit claire
            if (ScenePhenomenon.AURORA in scene.phenomena) {
                drawAurora(canvas, width, height, time, alpha)
            }

            // Étoile filante (renforcée pendant les pluies de météores connues)
            val clearEnoughForMeteors = (scene.cloudLayers?.effectiveOpacity ?: scene.cloudCoverage) <= 0.45f
            if (ScenePhenomenon.SHOOTING_STARS in scene.phenomena && clearEnoughForMeteors && engine.shootingStarProgress >= 0f) {
                drawShootingStar(canvas, width, height, engine, alpha)
            }

            // Voile de cirrus fins pour temps voilé
            if (v == WeatherVariant.VEILED) {
                drawCirrusVeil(canvas, width, height, engine, alpha)
            }

            // Halo solaire ou lunaire 22° aligné sur la position réelle de l'astre
            if (ScenePhenomenon.SOLAR_HALO in scene.phenomena) {
                val isNight = scene.timeOfDay == TimeOfDay.NIGHT
                val sunVisible = scene.sunPosition?.isAboveHorizon ?: !isNight
                val cx = if (light != null) width * light.xFraction else if (isNight) width * 0.78f else width * 0.80f
                val cy = if (light != null) height * light.yFraction else if (isNight) height * 0.16f else height * 0.15f
                if (isNight || sunVisible) {
                    drawHaloRing(canvas, cx, cy, min(width, height) * 0.24f, isNight, alpha)
                }
            }

            // Arc-en-ciel opposé au soleil bas (hauteur <= 42°)
            if (ScenePhenomenon.RAINBOW in scene.phenomena) {
                val sunPos = scene.sunPosition
                val rainbowAllowed = sunPos == null || sunPos.isLowSunForRainbow
                if (rainbowAllowed) {
                    val sunXFrac = light?.xFraction ?: sunPos?.skyArcProgress?.let { 0.12f + it * 0.76f } ?: 0.22f
                    drawRainbow(canvas, width, height, alpha, sunXFrac, sunPos?.altitudeDeg)
                }
            }

            // Fumée d'incendie lointain teintant le ciel orange
            if (ScenePhenomenon.WILDFIRE_SMOKE in scene.phenomena) {
                drawWildfireSmokeTint(canvas, width, height, engine, alpha)
            }
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
        }
    }

    /** Effets de variante dessinés au-dessus des nuages/précipitations de base (voiles, sol, spirale, tornades). */
    fun drawVariantEffects(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float,
        particleScale: Float
    ) {
        if (alpha <= 0.005f) return
        val v = scene.variant
        val time = engine.elapsedSeconds
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT

        try {
            // Ombres mobiles de nuages passant devant le soleil (synchronisées sur la phase de vent partagée)
            if (v == WeatherVariant.SUNNY_BREAKS || v == WeatherVariant.SUNNY_SLIGHT) {
                val shadowX = engine.windShadowPhase + ParticleEngine.SHADOW_WRAP_ORIGIN
                fillPaint.resetFill()
                fillPaint.shader = RadialGradient(
                    shadowX * width, height * 0.42f, width * 0.55f,
                    intArrayOf(
                        NativeSceneRenderer.applyAlpha(0xFF162436.toInt(), 0.12f * alpha),
                        NativeSceneRenderer.applyAlpha(0xFF162436.toInt(), 0.04f * alpha),
                        NativeSceneRenderer.applyAlpha(0xFF162436.toInt(), 0f)
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
            }

            // Sol spécifique lié à la durée sans pluie (sécheresse / aridité)
            if (scene.dryIntensity > 0.2f && v != WeatherVariant.HABOOB && v != WeatherVariant.SANDSTORM) {
                drawCrackedDryGround(canvas, width, height, isNight, scene.dryIntensity, alpha)
            }

            // Rosée matinale discrète
            if (ScenePhenomenon.MORNING_DEW in scene.phenomena) {
                drawMorningDew(canvas, width, height, time, alpha)
            }

            if (v == null) return

            when (v) {
                WeatherVariant.GREY -> {
                    fillPaint.resetFill()
                    fillPaint.shader = LinearGradient(
                        0f, 0f, 0f, height * 0.65f,
                        intArrayOf(
                            NativeSceneRenderer.applyAlpha(0xFF7B8590.toInt(), 0.16f * alpha),
                            NativeSceneRenderer.applyAlpha(0xFF7B8590.toInt(), 0f)
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, width, height * 0.65f, fillPaint)
                    fillPaint.resetFill()
                }
                WeatherVariant.WET_SNOW -> {
                    drawSnowDriftsGround(canvas, width, height, isNight, heightFactor = 0.055f, melting = true, alpha = alpha)
                }
                WeatherVariant.SNOW_DRIFTS -> {
                    drawSnowDriftsGround(canvas, width, height, isNight, heightFactor = 0.11f, melting = false, alpha = alpha)
                }
                WeatherVariant.WINTER_STORM, WeatherVariant.BLIZZARD -> {
                    val veilAlpha = if (v == WeatherVariant.BLIZZARD) 0.30f else 0.18f
                    fillPaint.resetFill()
                    fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFEBF2F8.toInt(), veilAlpha * alpha)
                    canvas.drawRect(0f, 0f, width, height, fillPaint)
                    fillPaint.resetFill()
                    drawSnowDriftsGround(canvas, width, height, isNight, heightFactor = 0.09f, melting = false, alpha = alpha)
                    drawWindStreaks(canvas, width, height, engine, 6, 0.28f * alpha, 0xFFF2F8FF.toInt())
                }
            WeatherVariant.FREEZING_RAIN, WeatherVariant.FREEZING_SLEET, WeatherVariant.SLEET -> {
                drawBlackIceGround(canvas, width, height, time, mirror = false, alpha = alpha)
            }
            WeatherVariant.BLACK_ICE -> {
                drawBlackIceGround(canvas, width, height, time, mirror = true, alpha = alpha)
            }
            WeatherVariant.HOAR_FROST, WeatherVariant.FROST, WeatherVariant.HARD_FROST, WeatherVariant.COLD_WAVE -> {
                val intensity = when (v) {
                    WeatherVariant.COLD_WAVE -> 0.85f
                    WeatherVariant.HARD_FROST -> 0.78f
                    WeatherVariant.HOAR_FROST -> 0.68f
                    else -> 0.48f
                }
                drawFrostGround(canvas, width, height, time, intensity, alpha)
            }
            WeatherVariant.FREEZING_FOG -> {
                drawFrostGround(canvas, width, height, time, 0.72f, alpha)
                drawFogHalo(canvas, width, height, alpha * 0.6f)
            }
            WeatherVariant.DENSE_FOG -> {
                fillPaint.resetFill()
                fillPaint.color = NativeSceneRenderer.applyAlpha(
                    if (isNight) 0xFF394654.toInt() else 0xFFD9E2E9.toInt(),
                    0.34f * alpha
                )
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
                drawFogHalo(canvas, width, height, alpha)
            }
            WeatherVariant.COASTAL_FOG -> {
                fillPaint.resetFill()
                fillPaint.shader = LinearGradient(
                    0f, height * 0.40f, 0f, height,
                    intArrayOf(
                        NativeSceneRenderer.applyAlpha(0xFFD5E4EE.toInt(), 0f),
                        NativeSceneRenderer.applyAlpha(0xFFD5E4EE.toInt(), 0.28f * alpha),
                        NativeSceneRenderer.applyAlpha(0xFFBED4E2.toInt(), 0.40f * alpha)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, height * 0.40f, width, height, fillPaint)
                fillPaint.resetFill()
            }
            WeatherVariant.MORNING_FOG -> {
                fillPaint.resetFill()
                fillPaint.shader = LinearGradient(
                    0f, height * 0.50f, 0f, height,
                    intArrayOf(
                        NativeSceneRenderer.applyAlpha(0xFFFFDFC4.toInt(), 0f),
                        NativeSceneRenderer.applyAlpha(0xFFFFDFC4.toInt(), 0.22f * alpha),
                        NativeSceneRenderer.applyAlpha(0xFFE7ECF0.toInt(), 0.30f * alpha)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, height * 0.50f, width, height, fillPaint)
                fillPaint.resetFill()
            }
            WeatherVariant.DRY_MIST -> {
                fillPaint.resetFill()
                fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFE2CEB1.toInt(), 0.14f * alpha)
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
            }
            WeatherVariant.HAIL_STORM -> {
                drawBouncingHail(canvas, width, height, engine, alpha)
            }
            WeatherVariant.HEAT_WAVE, WeatherVariant.TORRID, WeatherVariant.SWELTERING_HEAT -> {
                val strength = if (v == WeatherVariant.TORRID) 1.0f else if (v == WeatherVariant.HEAT_WAVE) 0.78f else 0.52f
                drawHeatShimmer(canvas, width, height, time, strength, alpha)
            }
            WeatherVariant.MUGGY, WeatherVariant.STIFLING, WeatherVariant.SATURATED -> {
                val density = when (v) {
                    WeatherVariant.SATURATED -> 0.26f
                    WeatherVariant.STIFLING -> 0.18f
                    else -> 0.12f
                }
                fillPaint.resetFill()
                fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFDDECF2.toInt(), density * alpha)
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
                val dropCount = (28 * particleScale).toInt().coerceIn(8, engine.dustParticles.size)
                drawDustParticles(canvas, width, height, engine, dropCount, 0xFFEAF7FF.toInt(), 0.45f * alpha)
            }
            WeatherVariant.SANDSTORM, WeatherVariant.SAND_HAZE, WeatherVariant.DUST_CLOUD -> {
                val count = when (v) {
                    WeatherVariant.SANDSTORM -> (ParticleEngine.MAX_DUST * particleScale).toInt().coerceIn(18, engine.dustParticles.size)
                    WeatherVariant.DUST_CLOUD -> (34 * particleScale).toInt().coerceIn(12, engine.dustParticles.size)
                    else -> (20 * particleScale).toInt().coerceIn(8, engine.dustParticles.size)
                }
                val hazeAlpha = when (v) {
                    WeatherVariant.SANDSTORM -> 0.26f
                    WeatherVariant.DUST_CLOUD -> 0.16f
                    else -> 0.11f
                }
                fillPaint.resetFill()
                fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFCFA06A.toInt(), hazeAlpha * alpha)
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
                drawDustParticles(canvas, width, height, engine, count, 0xFFE6C28F.toInt(), 0.78f * alpha)
            }
            WeatherVariant.HABOOB -> {
                drawHaboobWall(canvas, width, height, engine, time, particleScale, alpha)
            }
            WeatherVariant.STRONG_WIND, WeatherVariant.VIOLENT_WIND, WeatherVariant.GALE,
            WeatherVariant.GUSTY, WeatherVariant.TEMPEST, WeatherVariant.LAND_WIND, WeatherVariant.WEST_WIND -> {
                val streakCount = when (v) {
                    WeatherVariant.TEMPEST, WeatherVariant.VIOLENT_WIND -> 8
                    WeatherVariant.GALE, WeatherVariant.GUSTY -> 6
                    else -> 4
                }
                val boost = if (v == WeatherVariant.GUSTY) 0.55f + engine.gustFactor * 0.9f else 1.0f
                drawWindStreaks(canvas, width, height, engine, streakCount, (0.24f * boost * alpha).coerceAtMost(0.45f), 0xFFEAF5FF.toInt())
            }
            WeatherVariant.TROPICAL_DEPRESSION, WeatherVariant.TROPICAL_STORM,
            WeatherVariant.CYCLONE, WeatherVariant.TYPHOON,
            WeatherVariant.HURRICANE_1, WeatherVariant.HURRICANE_2,
            WeatherVariant.HURRICANE_3, WeatherVariant.HURRICANE_4, WeatherVariant.HURRICANE_5 -> {
                val level = when (v) {
                    WeatherVariant.TROPICAL_DEPRESSION -> 0.35f
                    WeatherVariant.TROPICAL_STORM -> 0.52f
                    WeatherVariant.CYCLONE -> 0.76f
                    WeatherVariant.TYPHOON -> 0.86f
                    else -> 0.55f + v.hurricaneCategory * 0.09f
                }
                drawTropicalSpiral(canvas, width, height, time, level, alpha)
            }
            WeatherVariant.FUNNEL_CLOUD -> {
                drawTornadoFunnel(canvas, width, height, width * 0.62f, topYFrac = 0.24f, bottomYFrac = 0.64f, scale = 0.75f, time = time, alpha = alpha)
            }
            WeatherVariant.WATERSPOUT -> {
                drawWaterSurface(canvas, width, height, time, alpha)
                drawTornadoFunnel(canvas, width, height, width * 0.66f, topYFrac = 0.24f, bottomYFrac = 0.88f, scale = 0.85f, time = time, alpha = alpha)
            }
            WeatherVariant.WEAK_TORNADO -> {
                drawTornadoFunnel(canvas, width, height, width * 0.72f, topYFrac = 0.24f, bottomYFrac = 0.90f, scale = 0.80f, time = time, alpha = alpha)
            }
            WeatherVariant.VIOLENT_TORNADO -> {
                drawTornadoFunnel(canvas, width, height, width * 0.68f, topYFrac = 0.22f, bottomYFrac = 0.92f, scale = 1.25f, time = time, alpha = alpha)
                drawDustParticles(canvas, width, height, engine, 28, 0xFF8C7A68.toInt(), 0.6f * alpha)
            }
            WeatherVariant.MULTIPLE_TORNADOES -> {
                drawTornadoFunnel(canvas, width, height, width * 0.28f, topYFrac = 0.26f, bottomYFrac = 0.88f, scale = 0.68f, time = time * 1.1f + 1.2f, alpha = alpha * 0.85f)
                drawTornadoFunnel(canvas, width, height, width * 0.58f, topYFrac = 0.23f, bottomYFrac = 0.92f, scale = 1.05f, time = time, alpha = alpha)
                drawTornadoFunnel(canvas, width, height, width * 0.82f, topYFrac = 0.28f, bottomYFrac = 0.85f, scale = 0.55f, time = time * 0.9f + 2.4f, alpha = alpha * 0.75f)
            }
            else -> Unit
            }
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
        }
    }

    /** Voile de cirrus rendu par bouffées étirées très douces : zéro couture ou trait horizontal. */
    private fun drawCirrusVeil(canvas: Canvas, width: Float, height: Float, engine: ParticleEngine, alpha: Float) {
        val drift = engine.windCirrusPhase
        val cirrusRgb = 0xFFF2F7FC.toInt()
        for (i in 0 until 5) {
            val yBase = height * (0.10f + i * 0.072f)
            val normPhase = ParticleEngine.wrapPositive(
                drift + i * (ParticleEngine.CIRRUS_WRAP_PERIOD / 5f),
                ParticleEngine.CIRRUS_WRAP_PERIOD
            )
            val shift = normPhase + ParticleEngine.CIRRUS_WRAP_ORIGIN
            val centerX = (shift + 0.16f) * width
            val cycleFrac = (normPhase / ParticleEngine.CIRRUS_WRAP_PERIOD).coerceIn(0f, 1f)
            val fade = sin(cycleFrac * PI.toFloat()).coerceIn(0f, 1f)
            val peakAlpha = (0.09f + (i % 2) * 0.04f) * fade * alpha
            if (peakAlpha <= 0.004f) continue

            // 3 bouffées superposées très allongées avec fondu radial doux (aucun bord de calque ni trait)
            val rx = width * (0.28f + (i % 2) * 0.06f)
            val ry = height * (0.032f + (i % 2) * 0.010f)
            for (s in -1..1) {
                val px = centerX + s * rx * 0.62f
                val py = yBase + s * height * 0.008f + sin(i * 1.7f + s) * height * 0.006f
                val weight = if (s == 0) 1.0f else 0.68f
                atmosphericTextures.drawTintedPuff(
                    canvas = canvas,
                    paint = puffPaint,
                    dst = rect,
                    cx = px,
                    cy = py,
                    radiusX = rx,
                    radiusY = ry * weight,
                    colorRgb = cirrusRgb,
                    alpha = peakAlpha * weight
                )
            }
        }
    }

    private fun drawHaloRing(canvas: Canvas, cx: Float, cy: Float, radius: Float, isNight: Boolean, alpha: Float) {
        val color = if (isNight) 0xFFDCE8F8.toInt() else 0xFFFFF1CF.toInt()
        strokePaint.resetStroke(8f)
        strokePaint.color = NativeSceneRenderer.applyAlpha(color, 0.22f * alpha)
        canvas.drawCircle(cx, cy, radius, strokePaint)
        strokePaint.strokeWidth = 3f
        strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFB5D8FF.toInt(), 0.12f * alpha)
        canvas.drawCircle(cx, cy, radius + 5f, strokePaint)
        strokePaint.resetStroke()
    }

    private fun drawRainbow(
        canvas: Canvas,
        width: Float,
        height: Float,
        alpha: Float,
        sunXFraction: Float = 0.5f,
        sunAltitudeDeg: Double? = null
    ) {
        // L'arc-en-ciel est toujours centré au point antisolaire (opposé au soleil)
        val antiSunX = (1f - sunXFraction.coerceIn(0.1f, 0.9f)).coerceIn(0.24f, 0.76f)
        val cx = width * antiSunX
        // Plus le soleil est bas, plus l'arc monte dans le ciel
        val elevOffset = if (sunAltitudeDeg != null) {
            ((sunAltitudeDeg / 42.0).coerceIn(0.0, 1.0).toFloat()) * 0.24f
        } else {
            0f
        }
        val cy = height * (0.86f + elevOffset)
        val baseR = min(width, height) * 0.62f
        val colors = intArrayOf(
            0xFFFF5E5B.toInt(), 0xFFFFA64D.toInt(), 0xFFFFE566.toInt(),
            0xFF66E08A.toInt(), 0xFF5CB8FF.toInt(), 0xFF9E7BFF.toInt()
        )
        strokePaint.resetStroke(6.5f)
        colors.forEachIndexed { idx, col ->
            val r = baseR - idx * 6.5f
            rect.set(cx - r, cy - r, cx + r, cy + r)
            strokePaint.color = NativeSceneRenderer.applyAlpha(col, 0.22f * alpha)
            canvas.drawArc(rect, 200f, 140f, false, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawAurora(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val bands = listOf(0xFF39E6A4.toInt(), 0xFF57C6E8.toInt(), 0xFF9A6BFF.toInt())
        strokePaint.resetStroke(height * 0.065f)
        bands.forEachIndexed { idx, col ->
            val yBase = height * (0.20f + idx * 0.085f)
            path.reset()
            val steps = 20
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val x = -width * 0.06f + t * width * 1.12f
                val y = yBase + sin(t * PI.toFloat() * 2.4f + time * (0.45f + idx * 0.12f) + idx) * height * 0.045f
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val peak = NativeSceneRenderer.applyAlpha(col, (0.14f - idx * 0.02f) * alpha)
            val zero = NativeSceneRenderer.applyAlpha(col, 0f)
            strokePaint.shader = LinearGradient(
                0f, yBase, width, yBase,
                intArrayOf(zero, peak, peak, zero),
                floatArrayOf(0f, 0.18f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawShootingStar(canvas: Canvas, width: Float, height: Float, engine: ParticleEngine, alpha: Float) {
        val p = engine.shootingStarProgress.coerceIn(0f, 1f)
        val fade = sin(p * PI.toFloat())
        val x1 = (engine.shootingStarStartX + p * 0.24f) * width
        val y1 = (engine.shootingStarStartY + p * 0.12f) * height
        val x0 = x1 - width * 0.105f
        val y0 = y1 - height * 0.052f
        strokePaint.resetStroke(2.4f)
        strokePaint.shader = LinearGradient(
            x0, y0, x1, y1,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(Color.WHITE, 0f),
                NativeSceneRenderer.applyAlpha(0xFFE0EEFF.toInt(), 0.45f * fade * alpha),
                NativeSceneRenderer.applyAlpha(Color.WHITE, 0.92f * fade * alpha)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(x0, y0, x1, y1, strokePaint)
        strokePaint.resetStroke()
        fillPaint.resetFill()
        fillPaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, fade * alpha)
        canvas.drawCircle(x1, y1, 2.8f, fillPaint)
        fillPaint.resetFill()
    }

    private fun drawWildfireSmokeTint(canvas: Canvas, width: Float, height: Float, engine: ParticleEngine, alpha: Float) {
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFF9C4A1E.toInt(), 0.24f * alpha),
                NativeSceneRenderer.applyAlpha(0xFFD9722E.toInt(), 0.20f * alpha),
                NativeSceneRenderer.applyAlpha(0xFF4A2A1A.toInt(), 0.26f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()
        drawDustParticles(canvas, width, height, engine, 16, 0xFFFFB26B.toInt(), 0.35f * alpha)
    }

    private fun drawSnowDriftsGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        heightFactor: Float,
        melting: Boolean,
        alpha: Float
    ) {
        // Plus de rectangle/dalle blanche en bas : l'enneigement progressif est peint directement sur les collines.
        val driftColor = when {
            melting -> 0xFFB8C7D4.toInt()
            isNight -> 0xFFADC2D8.toInt()
            else -> 0xFFF4F8FC.toInt()
        }
        val baseY = height * (AtmosphericSceneDrawer.NEAR_RIDGE_Y + 0.045f)
        val puffs = 4
        for (i in 0 until puffs) {
            val cx = width * (0.14f + i * 0.24f)
            val cy = baseY + (i % 2) * height * 0.018f
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = rect,
                cx = cx,
                cy = cy,
                radiusX = width * (0.20f + heightFactor * 0.6f),
                radiusY = height * (0.025f + heightFactor * 0.18f),
                colorRgb = driftColor,
                alpha = (if (melting) 0.18f else 0.28f) * alpha
            )
        }
    }

    private fun drawBlackIceGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        mirror: Boolean,
        alpha: Float
    ) {
        val topY = height * (AtmosphericSceneDrawer.NEAR_RIDGE_Y + 0.04f)
        strokePaint.resetStroke(if (mirror) 2.2f else 1.8f)
        for (i in 0 until 7) {
            val p = ((time * 0.14f + i * 0.17f) % 1f)
            val x = p * width * 1.4f - width * 0.2f
            val y = topY + (height - topY) * (0.20f + (i % 3) * 0.26f)
            val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            strokePaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, (if (mirror) 0.42f else 0.26f) * fade * alpha)
            canvas.drawLine(x, y, x + width * 0.16f, y - 4f, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawFrostGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        intensity: Float,
        alpha: Float
    ) {
        val topY = height * AtmosphericSceneDrawer.NEAR_RIDGE_Y
        // Scintillements discrets de givre sur les versants (sans dalle opaque en bas)
        fillPaint.resetFill()
        for (i in 0 until 18) {
            val twinkle = 0.35f + 0.65f * ((sin(time * 2.1f + i * 1.7f) + 1f) * 0.5f)
            val x = ((i * 73) % 100) / 100f * width
            val y = topY + (((i * 29) % 100) / 100f) * (height - topY)
            fillPaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, twinkle * intensity * 0.62f * alpha)
            canvas.drawCircle(x, y, 2.1f, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawCrackedDryGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        dryIntensity: Float,
        alpha: Float
    ) {
        strokePaint.resetStroke(1.4f + dryIntensity * 1.2f)
        val crackCol = if (isNight) 0xFF1F1610.toInt() else 0xFF3A2414.toInt()
        strokePaint.color = NativeSceneRenderer.applyAlpha(crackCol, (0.24f + dryIntensity * 0.32f) * alpha)
        val cracks = arrayOf(
            floatArrayOf(0.08f, 0.92f, 0.22f, 0.95f, 0.16f, 0.99f),
            floatArrayOf(0.22f, 0.95f, 0.38f, 0.92f, 0.44f, 0.98f),
            floatArrayOf(0.56f, 0.96f, 0.68f, 0.91f, 0.80f, 0.95f, 0.92f, 0.90f)
        )
        val crackLimit = if (dryIntensity > 0.65f) cracks.size else 2
        for (c in 0 until crackLimit) {
            val pts = cracks[c]
            path.reset()
            path.moveTo(pts[0] * width, pts[1] * height)
            var idx = 2
            while (idx + 1 < pts.size) {
                path.lineTo(pts[idx] * width, pts[idx + 1] * height)
                idx += 2
            }
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawMorningDew(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val topY = height * 0.85f
        fillPaint.resetFill()
        for (i in 0 until 12) {
            val shimmer = 0.45f + 0.55f * ((sin(time * 1.6f + i * 2.1f) + 1f) * 0.5f)
            val x = ((i * 83 + 11) % 100) / 100f * width
            val y = topY + (((i * 41) % 100) / 100f) * (height - topY) * 0.85f
            fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFE0F7FF.toInt(), shimmer * 0.55f * alpha)
            canvas.drawCircle(x, y, 2.8f + (i % 2) * 1.2f, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawFogHalo(canvas: Canvas, width: Float, height: Float, alpha: Float) {
        val lamps = floatArrayOf(0.24f, 0.72f, 0.76f, 0.66f)
        var i = 0
        while (i + 1 < lamps.size) {
            val cx = lamps[i] * width
            val cy = lamps[i + 1] * height
            val r = min(width, height) * 0.16f
            fillPaint.resetFill()
            fillPaint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(
                    NativeSceneRenderer.applyAlpha(0xFFFFE5B8.toInt(), 0.24f * alpha),
                    NativeSceneRenderer.applyAlpha(0xFFFFE5B8.toInt(), 0f)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, fillPaint)
            fillPaint.resetFill()
            i += 2
        }
    }

    private fun drawBouncingHail(canvas: Canvas, width: Float, height: Float, engine: ParticleEngine, alpha: Float) {
        // Voile blanc granuleux léger + grêlons rebondissant au pied des collines
        fillPaint.resetFill()
        fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFEAF3FA.toInt(), 0.16f * alpha)
        canvas.drawRect(0f, 0f, width, height, fillPaint)

        val groundY = height * AtmosphericSceneDrawer.NEAR_RIDGE_Y + height * 0.055f
        val count = min(22, engine.hailStones.size)
        for (i in 0 until count) {
            val h = engine.hailStones[i]
            if (!h.x.isFinite()) continue
            val bouncePhase = (engine.elapsedSeconds * (3.6f + (i % 3) * 0.5f) + i * 0.57f) % 1f
            val bounceArc = abs(sin(bouncePhase * PI.toFloat())) * height * 0.036f
            val cx = h.x * width
            val cy = groundY + (i % 4) * height * 0.016f - bounceArc
            fillPaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, h.alpha * 0.85f * alpha)
            canvas.drawCircle(cx, cy, h.size * 0.92f, fillPaint)
            fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFA7C8E4.toInt(), h.alpha * 0.45f * alpha)
            canvas.drawCircle(cx + h.size * 0.2f, cy + h.size * 0.2f, h.size * 0.42f, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawHeatShimmer(canvas: Canvas, width: Float, height: Float, time: Float, strength: Float, alpha: Float) {
        val hazeTop = height * 0.72f
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, hazeTop, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFFFFB24D.toInt(), 0f),
                NativeSceneRenderer.applyAlpha(0xFFFFB24D.toInt(), 0.11f * strength * alpha),
                NativeSceneRenderer.applyAlpha(0xFFE67E22.toInt(), 0.19f * strength * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, hazeTop, width, height, fillPaint)
        fillPaint.resetFill()

        strokePaint.resetStroke(3.2f + strength * 1.8f)
        for (i in 0 until 3) {
            val yBase = height * (0.83f + i * 0.052f)
            path.reset()
            val steps = 18
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val x = -width * 0.05f + t * width * 1.10f
                val y = yBase + sin(s * 0.65f + time * (1.8f + i * 0.2f) + i) * (2.5f + strength * 2.5f)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val peak = NativeSceneRenderer.applyAlpha(0xFFFFE5B5.toInt(), 0.05f * strength * alpha)
            val zero = NativeSceneRenderer.applyAlpha(0xFFFFE5B5.toInt(), 0f)
            strokePaint.shader = LinearGradient(
                0f, yBase, width, yBase,
                intArrayOf(zero, peak, peak, zero),
                floatArrayOf(0f, 0.20f, 0.80f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawDustParticles(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        count: Int,
        color: Int,
        alpha: Float
    ) {
        val safeCount = count.coerceIn(0, engine.dustParticles.size)
        fillPaint.resetFill()
        for (i in 0 until safeCount) {
            val d = engine.dustParticles[i]
            if (!d.x.isFinite() || !d.y.isFinite()) continue
            val edgeX = when {
                d.x < 0.02f -> ((d.x + 0.08f) / 0.10f).coerceIn(0f, 1f)
                d.x > 0.98f -> ((1.08f - d.x) / 0.10f).coerceIn(0f, 1f)
                else -> 1f
            }
            val edgeY = when {
                d.y < 0.02f -> ((d.y + 0.06f) / 0.08f).coerceIn(0f, 1f)
                d.y > 0.98f -> ((1.06f - d.y) / 0.08f).coerceIn(0f, 1f)
                else -> 1f
            }
            val a = d.alpha * edgeX * edgeY * alpha
            if (a <= 0.004f) continue
            fillPaint.color = NativeSceneRenderer.applyAlpha(color, a)
            canvas.drawCircle(d.x * width, d.y * height, d.size, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawHaboobWall(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        time: Float,
        particleScale: Float,
        alpha: Float
    ) {
        // Mur de sable à sommet ondulant + fondu vertical doux (aucun rectangle net en haut)
        val advance = sin(time * 0.22f) * 0.08f
        val wallLeftX = width * (0.48f - advance)
        val crestTopY = height * 0.30f

        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, crestTopY - height * 0.12f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFF9C5E2E.toInt(), 0f),
                NativeSceneRenderer.applyAlpha(0xFF9C5E2E.toInt(), 0.42f * alpha),
                NativeSceneRenderer.applyAlpha(0xFF6B3A18.toInt(), 0.78f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(0f, height)
        path.lineTo(0f, height * 0.86f)
        path.cubicTo(
            wallLeftX * 0.45f, height * 0.76f,
            wallLeftX * 0.80f, crestTopY + height * 0.18f,
            wallLeftX + width * 0.18f, crestTopY + sin(time * 0.7f) * height * 0.015f
        )
        path.cubicTo(
            width * 0.82f, crestTopY - height * 0.06f,
            width * 0.94f, crestTopY + height * 0.01f,
            width, crestTopY - height * 0.02f
        )
        path.lineTo(width, height)
        path.close()
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        // Volutes très douces sur la crête du front de poussière (5 arrêts cosinus -> zéro bord d'ellipse)
        for (i in 0 until 4) {
            val puffX = wallLeftX + width * (0.04f + i * 0.17f)
            val puffY = crestTopY + height * (0.14f - i * 0.03f) + sin(time * 0.9f + i * 1.4f) * height * 0.018f
            val puffR = width * (0.24f + (i % 2) * 0.06f)
            val edgeFade = ((width - puffX + puffR) / (puffR * 0.8f)).coerceIn(0f, 1f)
            val baseA = 0.34f * alpha * edgeFade
            if (baseA <= 0.004f) continue
            fillPaint.shader = RadialGradient(
                puffX, puffY, puffR,
                intArrayOf(
                    NativeSceneRenderer.applyAlpha(0xFFA86A38.toInt(), baseA),
                    NativeSceneRenderer.applyAlpha(0xFFA86A38.toInt(), baseA * 0.62f),
                    NativeSceneRenderer.applyAlpha(0xFFA86A38.toInt(), baseA * 0.26f),
                    NativeSceneRenderer.applyAlpha(0xFFA86A38.toInt(), baseA * 0.06f),
                    NativeSceneRenderer.applyAlpha(0xFFA86A38.toInt(), 0f)
                ),
                floatArrayOf(0f, 0.28f, 0.56f, 0.80f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(puffX, puffY, puffR, fillPaint)
            fillPaint.resetFill()
        }

        val count = (ParticleEngine.MAX_DUST * particleScale).toInt().coerceIn(20, engine.dustParticles.size)
        drawDustParticles(canvas, width, height, engine, count, 0xFFE3B178.toInt(), 0.82f * alpha)
    }

    private fun drawWindStreaks(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        count: Int,
        alpha: Float,
        color: Int
    ) {
        drawSynchronizedWindStreaks(
            canvas = canvas,
            width = width,
            height = height,
            engine = engine,
            count = count,
            alpha = alpha,
            color = color,
            strokePaint = strokePaint,
            path = path,
            strokeWidth = 2.0f + engine.windStretchFactor * 0.9f,
            baseYFraction = 0.24f,
            laneSpacingFraction = 0.082f,
            phaseOffset = 0f,
            waveAmplitude = 10f + engine.windStretchFactor * 4f,
            textures = atmosphericTextures,
            puffPaint = puffPaint,
            scratchRect = rect
        )
    }

    private fun drawTropicalSpiral(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        level: Float,
        alpha: Float
    ) {
        val cx = width * 0.5f
        val cy = height * 0.28f
        val maxR = min(width, height) * (0.48f + level * 0.14f)
        val arms = if (level >= 0.8f) 6 else 4
        val speed = 0.45f + level * 0.95f
        strokePaint.resetStroke(8f + level * 11f)
        for (arm in 0 until arms) {
            path.reset()
            val armOffset = (arm * 2.0 * PI / arms).toFloat()
            val steps = 26
            for (s in 0..steps) {
                val frac = s / steps.toFloat()
                val angle = armOffset + frac * (3.0f + level * 1.2f) - time * speed
                val r = maxR * (0.10f + frac * 0.90f)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r * 0.54f
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFDCEBF8.toInt(), (0.09f + level * 0.12f) * alpha)
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawWaterSurface(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val waterTop = height * AtmosphericSceneDrawer.NEAR_RIDGE_Y - height * 0.01f
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, waterTop - 16f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFF205E7C.toInt(), 0f),
                NativeSceneRenderer.applyAlpha(0xFF205E7C.toInt(), 0.72f * alpha),
                NativeSceneRenderer.applyAlpha(0xFF0B293D.toInt(), 0.90f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(0f, height)
        val steps = 20
        for (s in 0..steps) {
            val t = s / steps.toFloat()
            val x = t * width
            val y = waterTop + sin(t * PI.toFloat() * 3f + time * 1.4f) * 5f
            path.lineTo(x, y)
        }
        path.lineTo(width, height)
        path.close()
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        strokePaint.resetStroke(2.2f)
        strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFDFF4FF.toInt(), 0.30f * alpha)
        for (i in 0 until 3) {
            val y = waterTop + (i + 1) * (height - waterTop) * 0.25f
            val shift = sin(time * 2.0f + i) * 16f
            canvas.drawLine(-20f + shift, y, width + 20f + shift, y, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawTornadoFunnel(
        canvas: Canvas,
        width: Float,
        height: Float,
        anchorX: Float,
        topYFrac: Float,
        bottomYFrac: Float,
        scale: Float,
        time: Float,
        alpha: Float
    ) {
        val topY = height * topYFrac
        val bottomY = height * bottomYFrac
        val rings = 18
        fillPaint.resetFill()
        for (i in 0..rings) {
            val t = i / rings.toFloat()
            val y = topY + (bottomY - topY) * t
            val sway = sin(time * 2.3f + t * 4.8f) * width * (0.014f + 0.020f * (1f - t)) * scale
            val cx = anchorX + sway + (1f - t) * width * 0.03f - t * width * 0.04f
            val rx = width * (0.011f + (1f - t) * (1f - t) * 0.095f) * scale
            val ry = rx * 0.32f
            fillPaint.color = NativeSceneRenderer.applyAlpha(0xFF475560.toInt(), (0.18f + 0.20f * (1f - t)) * alpha)
            rect.set(cx - rx, y - ry, cx + rx, y + ry)
            canvas.drawOval(rect, fillPaint)
        }
        fillPaint.resetFill()
    }

    companion object {
        /**
         * Dessin partagé des courants de vent synchronisés avec la vitesse, les rafales
         * et la direction communes du moteur [ParticleEngine].
         * Utilise des bouffées allongées très douces (et un lissage sans couture ni inversion
         * de gradient) pour supprimer définitivement les traits blancs horizontaux parasites.
         */
        internal fun drawSynchronizedWindStreaks(
            canvas: Canvas,
            width: Float,
            height: Float,
            engine: ParticleEngine,
            count: Int,
            alpha: Float,
            color: Int,
            strokePaint: Paint,
            path: Path,
            strokeWidth: Float,
            baseYFraction: Float,
            laneSpacingFraction: Float,
            phaseOffset: Float = 0f,
            waveAmplitude: Float = 12f,
            textures: AtmosphericTextures? = null,
            puffPaint: Paint? = null,
            scratchRect: RectF? = null
        ) {
            if (count <= 0 || alpha <= 0.005f) return
            val dir = engine.windDirX
            val dirSign = if (dir >= 0f) 1f else -1f
            val stretch = engine.windStretchFactor
            val gustBoost = 0.85f + engine.gustFactor * 0.30f
            val useSoftWisps = textures != null && puffPaint != null && scratchRect != null

            if (useSoftWisps) {
                for (i in 0 until count) {
                    val basePhase = if (i % 2 == 0) engine.windStreakPhaseNear else engine.windStreakPhaseFar
                    val normPhase = ParticleEngine.wrapPositive(
                        basePhase + i * (ParticleEngine.STREAK_WRAP_PERIOD / count.coerceAtLeast(1)) + phaseOffset,
                        ParticleEngine.STREAK_WRAP_PERIOD
                    )
                    val raw = normPhase + ParticleEngine.STREAK_WRAP_ORIGIN
                    val startX = raw * width
                    val len = width * (0.16f + (i % 2) * 0.08f + stretch * 0.08f) * dirSign
                    val centerX = startX + len * 0.5f
                    val yBase = height * (baseYFraction + i * laneSpacingFraction)
                    val cycleFrac = (normPhase / ParticleEngine.STREAK_WRAP_PERIOD).coerceIn(0f, 1f)
                    val fade = sin(cycleFrac * PI.toFloat()).coerceIn(0f, 1f)
                    val peakAlpha = (fade * alpha * gustBoost * 0.52f).coerceIn(0f, 0.34f)
                    if (peakAlpha <= 0.004f || abs(len) < 2f) continue

                    val wave = waveAmplitude * (if (i % 2 == 0) 0.55f else -0.45f)
                    val rx = (abs(len) * 0.42f).coerceAtLeast(14f)
                    val ry = (strokeWidth * 3.8f + height * 0.009f).coerceIn(6f, height * 0.028f)
                    // 3 volutes allongées qui s'estompent à 0 avant le bord — zéro trait de 2px
                    for (s in -1..1) {
                        val frac = s * 0.46f
                        val px = centerX + frac * abs(len) * 0.65f * dirSign
                        val py = yBase + sin((frac + 0.5f) * PI.toFloat()) * wave
                        val w = if (s == 0) 1.0f else 0.62f
                        textures.drawTintedPuff(
                            canvas = canvas,
                            paint = puffPaint,
                            dst = scratchRect,
                            cx = px,
                            cy = py,
                            radiusX = rx * (if (s == 0) 1.0f else 0.72f),
                            radiusY = ry * (if (s == 0) 1.0f else 0.75f),
                            colorRgb = color,
                            alpha = peakAlpha * w
                        )
                    }
                }
                return
            }

            // Repli sûr si appelé sans textures : ruban courbé doux avec bornes triées (minX <= maxX)
            strokePaint.resetStroke(strokeWidth * 1.4f)
            val zeroColor = NativeSceneRenderer.applyAlpha(color, 0f)
            for (i in 0 until count) {
                val basePhase = if (i % 2 == 0) engine.windStreakPhaseNear else engine.windStreakPhaseFar
                val normPhase = ParticleEngine.wrapPositive(
                    basePhase + i * (ParticleEngine.STREAK_WRAP_PERIOD / count.coerceAtLeast(1)) + phaseOffset,
                    ParticleEngine.STREAK_WRAP_PERIOD
                )
                val raw = normPhase + ParticleEngine.STREAK_WRAP_ORIGIN
                val startX = raw * width
                val len = width * (0.17f + (i % 2) * 0.09f + stretch * 0.09f) * dirSign
                val endX = startX + len
                val minX = minOf(startX, endX)
                val maxX = maxOf(startX, endX)
                val y = height * (baseYFraction + i * laneSpacingFraction)
                val cycleFrac = (normPhase / ParticleEngine.STREAK_WRAP_PERIOD).coerceIn(0f, 1f)
                val fade = sin(cycleFrac * PI.toFloat()).coerceIn(0f, 1f)
                val peakAlpha = (fade * alpha * gustBoost * 0.55f).coerceIn(0f, 0.36f)
                if (peakAlpha <= 0.004f || maxX - minX < 2f) continue
                val wave = waveAmplitude * (if (i % 2 == 0) 1f else -0.8f)
                path.reset()
                path.moveTo(startX, y)
                path.cubicTo(
                    startX + len * 0.35f, y - wave,
                    startX + len * 0.70f, y + wave,
                    endX, y - wave * 0.25f
                )
                val peakColor = NativeSceneRenderer.applyAlpha(color, peakAlpha)
                strokePaint.shader = LinearGradient(
                    minX, y, maxX, y,
                    intArrayOf(zeroColor, peakColor, peakColor, zeroColor),
                    floatArrayOf(0f, 0.28f, 0.72f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(path, strokePaint)
            }
            strokePaint.resetStroke()
        }
    }
}
