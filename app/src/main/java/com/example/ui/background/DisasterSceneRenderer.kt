package com.example.ui.background

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.AlertPhenomenon
import com.example.model.DisasterOverlay
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.ui.background.NativeSceneRenderer.Companion.resetFill
import com.example.ui.background.NativeSceneRenderer.Companion.resetStroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Moteur de rendu des effets de catastrophes / vigilances combinés à la scène météo courante.
 * Conçu pour rester esthétique, proportionné au niveau d'alerte et lisible derrière les cartes
 * et les icônes de l'écran d'accueil.
 */
class DisasterSceneRenderer(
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
    private val crestPath = Path()
    private val rect = RectF()

    fun drawOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        overlay: DisasterOverlay,
        weatherScene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float,
        forWallpaper: Boolean
    ) {
        if (alpha <= 0.005f || width <= 0f || height <= 0f) return

        val tone = if (forWallpaper) 0.72f else 1.0f
        val effectiveAlpha = (alpha * tone).coerceIn(0f, 1f)
        val severity = overlay.intensityFactor
        val time = engine.elapsedSeconds
        val isNight = weatherScene.timeOfDay == TimeOfDay.NIGHT

        try {
            when (overlay.phenomenon) {
                AlertPhenomenon.FLOOD,
                AlertPhenomenon.FLASH_FLOOD,
                AlertPhenomenon.COASTAL_FLOOD -> drawFloodWater(
                    canvas, width, height, weatherScene, time, severity, effectiveAlpha,
                    choppy = overlay.phenomenon != AlertPhenomenon.FLOOD
                )

            AlertPhenomenon.TSUNAMI -> drawTsunamiWave(
                canvas, width, height, isNight, time, severity, effectiveAlpha
            )

            AlertPhenomenon.TORNADO -> drawTornado(
                canvas, width, height, weatherScene, time, severity, effectiveAlpha
            )

            AlertPhenomenon.EARTHQUAKE -> drawEarthquakeGround(
                canvas, width, height, isNight, severity, effectiveAlpha
            )

            AlertPhenomenon.WILDFIRE -> drawWildfireHorizon(
                canvas, width, height, engine, time, severity, effectiveAlpha
            )

            AlertPhenomenon.TROPICAL_CYCLONE -> drawCycloneOverlay(
                canvas, width, height, engine, weatherScene, time, severity, effectiveAlpha
            )

            AlertPhenomenon.VOLCANO -> drawVolcanoScene(
                canvas, width, height, engine, weatherScene, time, severity, effectiveAlpha
            )

            AlertPhenomenon.SNOW -> drawSnowGround(
                canvas, width, height, engine, weatherScene, isNight, severity, effectiveAlpha
            )

            AlertPhenomenon.ICE,
            AlertPhenomenon.EXTREME_COLD -> drawIceGround(
                canvas, width, height, isNight, time, severity, effectiveAlpha
            )

            AlertPhenomenon.HEAT_WAVE -> drawHeatHaze(
                canvas, width, height, isNight, time, severity, effectiveAlpha
            )

            AlertPhenomenon.DROUGHT -> drawDroughtGround(
                canvas, width, height, isNight, severity, effectiveAlpha
            )

            AlertPhenomenon.AVALANCHE -> drawAvalancheSlope(
                canvas, width, height, engine, isNight, time, severity, effectiveAlpha
            )

            AlertPhenomenon.HIGH_WIND,
            AlertPhenomenon.STORM -> drawWindRibbons(
                canvas, width, height, engine, severity, effectiveAlpha,
                intense = overlay.phenomenon == AlertPhenomenon.STORM
            )

            AlertPhenomenon.SEVERE_THUNDERSTORM -> drawDistantStormOverlay(
                canvas, width, height, engine, weatherScene, severity, effectiveAlpha
            )

            AlertPhenomenon.DENSE_FOG,
            AlertPhenomenon.AIR_QUALITY -> drawLowHaze(
                canvas, width, height, engine, severity, effectiveAlpha,
                polluted = overlay.phenomenon == AlertPhenomenon.AIR_QUALITY
            )

                AlertPhenomenon.OTHER -> Unit
            }
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
        }
    }

    /** Eau montante en bas de l'écran avec vagues ondulantes, écume et reflets du ciel. */
    private fun drawFloodWater(
        canvas: Canvas,
        width: Float,
        height: Float,
        weatherScene: WeatherScene,
        time: Float,
        severity: Float,
        alpha: Float,
        choppy: Boolean
    ) {
        // Hauteur relevée avec les collines (jaune ~16%, orange ~21%, rouge ~26%, violet ~30%)
        val waterFraction = 0.11f + severity * 0.19f
        val baseY = height * (1f - waterFraction)
        val waveAmp = (if (choppy) 10f else 6f) + severity * (if (choppy) 14f else 8f)
        val speed = if (choppy) 2.2f else 1.25f

        val isNight = weatherScene.timeOfDay == TimeOfDay.NIGHT
        val isSunny = weatherScene.kind == SceneKind.CLEAR_DAY
        val isDawnDusk = weatherScene.timeOfDay == TimeOfDay.DAWN || weatherScene.timeOfDay == TimeOfDay.DUSK

        val backTopColor = when {
            isNight -> 0xFF16324A.toInt()
            isDawnDusk -> 0xFF3E4E6E.toInt()
            isSunny -> 0xFF2878A8.toInt()
            else -> 0xFF274A63.toInt()
        }
        val frontTopColor = when {
            isNight -> 0xFF1A425E.toInt()
            isDawnDusk -> 0xFF2D5978.toInt()
            isSunny -> 0xFF1F87BD.toInt()
            else -> 0xFF255973.toInt()
        }
        val deepColor = when {
            isNight -> 0xFF0A1B2B.toInt()
            else -> 0xFF0F2D42.toInt()
        }

        // Vague arrière plus douce
        buildWavePath(path, null, width, height, baseY - waveAmp * 0.55f, waveAmp * 0.72f, time * speed * 0.7f, 2.3f, 1.4f)
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, baseY - waveAmp, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(backTopColor, 0.58f * alpha),
                NativeSceneRenderer.applyAlpha(deepColor, 0.80f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        // Vague principale avant avec crête d'écume
        buildWavePath(path, crestPath, width, height, baseY, waveAmp, time * speed, 3.0f, 0f)
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, baseY - waveAmp, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(frontTopColor, 0.76f * alpha),
                NativeSceneRenderer.applyAlpha(deepColor, 0.90f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        // Ligne d'écume fine
        strokePaint.resetStroke(2.4f + severity * 2.0f)
        strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFE3F4FF.toInt(), (0.28f + severity * 0.24f) * alpha)
        canvas.drawPath(crestPath, strokePaint)

        // Reflets horizontaux du soleil/lune/ciel sur la surface de l'eau
        val reflectionColor = when {
            isSunny -> 0xFFFFE59A.toInt()
            isDawnDusk -> 0xFFFFB284.toInt()
            isNight -> 0xFFB8D6F5.toInt()
            else -> 0xFFC7E0F0.toInt()
        }
        val reflectionCount = 10
        strokePaint.strokeWidth = 2.4f
        for (i in 0 until reflectionCount) {
            val depthFrac = (i + 1) / (reflectionCount + 1f)
            val y = baseY + (height - baseY) * depthFrac
            val shimmer = 0.5f + 0.5f * sin(time * 2.2f + i * 1.7f)
            val segWidth = width * (0.09f + (i % 3) * 0.06f) * (1f - depthFrac * 0.35f)
            val centerBaseX = if (isSunny || isNight) width * 0.74f else width * 0.5f
            val cx = centerBaseX + sin(time * 0.9f + i * 2.1f) * width * 0.14f
            strokePaint.color = NativeSceneRenderer.applyAlpha(reflectionColor, (0.08f + shimmer * 0.18f) * alpha)
            canvas.drawLine(cx - segWidth * 0.5f, y, cx + segWidth * 0.5f, y, strokePaint)
        }
        strokePaint.resetStroke()
    }

    /** Vague massive stylisée à l'horizon pour les alertes tsunami. */
    private fun drawTsunamiWave(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val baseY = height * (0.83f - severity * 0.10f)
        val crestY = baseY - height * (0.12f + severity * 0.10f)
        val sway = sin(time * 1.1f) * width * 0.025f
        val crestX = width * 0.58f + sway

        path.reset()
        path.moveTo(0f, height)
        path.lineTo(0f, baseY + height * 0.03f)
        path.cubicTo(
            width * 0.20f, baseY + height * 0.02f,
            width * 0.34f, crestY + height * 0.06f,
            crestX, crestY
        )
        // Boucle élégante de la crête
        path.cubicTo(
            crestX + width * 0.16f, crestY + height * 0.02f,
            crestX + width * 0.12f, crestY + height * 0.11f,
            width * 0.74f + sway * 0.5f, baseY - height * 0.02f
        )
        path.cubicTo(
            width * 0.85f, baseY + height * 0.02f,
            width * 0.94f, baseY,
            width, baseY + height * 0.01f
        )
        path.lineTo(width, height)
        path.close()

        val topCol = if (isNight) 0xFF1A4B63.toInt() else 0xFF1F6A87.toInt()
        val deepCol = if (isNight) 0xFF071624.toInt() else 0xFF0B2A3F.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, crestY, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(topCol, 0.72f * alpha),
                NativeSceneRenderer.applyAlpha(deepCol, 0.92f * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        // Écume de crête lumineuse
        crestPath.reset()
        crestPath.moveTo(width * 0.36f, crestY + height * 0.045f)
        crestPath.cubicTo(
            width * 0.48f, crestY - height * 0.008f,
            crestX + width * 0.06f, crestY - height * 0.004f,
            crestX + width * 0.11f, crestY + height * 0.042f
        )
        strokePaint.resetStroke(3.5f + severity * 3.5f)
        strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFEAF7FF.toInt(), (0.45f + severity * 0.30f) * alpha)
        canvas.drawPath(crestPath, strokePaint)
        strokePaint.resetStroke()

        // Mousse secondaire en avant-plan
        buildWavePath(path, null, width, height, height * (0.93f - severity * 0.04f), 8f + severity * 7f, time * 1.9f, 2.6f, 0.8f)
        fillPaint.resetFill()
        fillPaint.color = NativeSceneRenderer.applyAlpha(deepCol, 0.65f * alpha)
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()
    }

    /** Entonnoir rotatif au loin avec voile d'orage pour les alertes tornade. */
    private fun drawTornado(
        canvas: Canvas,
        width: Float,
        height: Float,
        weatherScene: WeatherScene,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        // Légère teinte orageuse gris-vert au loin si le ciel est dégagé
        if (weatherScene.kind != SceneKind.THUNDERSTORM) {
            fillPaint.resetFill()
            fillPaint.shader = LinearGradient(
                0f, 0f, 0f, height * 0.65f,
                intArrayOf(
                    NativeSceneRenderer.applyAlpha(0xFF1D2C30.toInt(), 0.36f * severity * alpha),
                    NativeSceneRenderer.applyAlpha(0xFF1D2C30.toInt(), 0f)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height * 0.65f, fillPaint)
            fillPaint.resetFill()
        }

        val anchorX = width * 0.78f
        val topY = height * 0.28f
        val bottomY = height * 0.88f
        val rings = 20
        val baseFunnelColor = 0xFF4A5662.toInt()
        val highlightColor = 0xFFB8C4CF.toInt()

        fillPaint.resetFill()
        strokePaint.resetStroke(1.6f)
        for (i in 0..rings) {
            val t = i / rings.toFloat() // 0 = haut (large), 1 = bas (fin)
            val y = topY + (bottomY - topY) * t
            val sway = sin(time * 2.2f + t * 5.0f) * width * (0.015f + 0.025f * (1f - t))
            val curveOffset = (1f - t) * width * 0.04f - t * width * 0.05f
            val cx = anchorX + sway + curveOffset
            val rx = width * (0.012f + (1f - t) * (1f - t) * (0.09f + severity * 0.045f))
            val ry = rx * 0.32f

            fillPaint.color = NativeSceneRenderer.applyAlpha(
                baseFunnelColor,
                (0.14f + severity * 0.22f) * (0.55f + 0.45f * (1f - t)) * alpha
            )
            rect.set(cx - rx, y - ry, cx + rx, y + ry)
            canvas.drawOval(rect, fillPaint)

            // Reflet de rotation
            val rotX = cx + cos(time * 5.5f + i * 0.9f) * rx * 0.35f
            strokePaint.color = NativeSceneRenderer.applyAlpha(highlightColor, 0.16f * severity * alpha)
            canvas.drawArc(
                rotX - rx * 0.55f, y - ry, rotX + rx * 0.55f, y + ry,
                20f, 140f, false, strokePaint
            )
        }
        strokePaint.resetStroke()

        // Nuage de poussière discret à la base de l'entonnoir
        val baseX = anchorX - width * 0.05f + sin(time * 2.2f + 5f) * width * 0.015f
        val dustRadius = width * (0.08f + severity * 0.06f)
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            baseX, bottomY, dustRadius,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFF5D534A.toInt(), 0.42f * severity * alpha),
                NativeSceneRenderer.applyAlpha(0xFF5D534A.toInt(), 0f)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(baseX, bottomY, dustRadius, fillPaint)
        fillPaint.resetFill()
    }

    /** Sol fissuré subtil au bas de l'écran pour les séismes récents. */
    private fun drawEarthquakeGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        severity: Float,
        alpha: Float
    ) {
        val groundTop = height * 0.84f
        val groundColor = if (isNight) 0xFF1E1B1A.toInt() else 0xFF3E352F.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, groundTop - 16f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(groundColor, 0f),
                NativeSceneRenderer.applyAlpha(groundColor, (0.48f + severity * 0.25f) * alpha),
                NativeSceneRenderer.applyAlpha(groundColor, (0.72f + severity * 0.20f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, groundTop - 16f, width, height, fillPaint)
        fillPaint.resetFill()

        // Fissures minérales nettes mais sobres
        val crackColor = if (isNight) 0xFF0A0908.toInt() else 0xFF1C1612.toInt()
        val glowColor = 0xFFD99A6C.toInt()
        strokePaint.resetStroke(2.0f + severity * 1.8f)

        val cracks = arrayOf(
            floatArrayOf(0.18f, 0.90f, 0.27f, 0.93f, 0.33f, 0.91f, 0.42f, 0.98f),
            floatArrayOf(0.33f, 0.91f, 0.36f, 0.96f),
            floatArrayOf(0.62f, 0.99f, 0.69f, 0.92f, 0.78f, 0.94f, 0.88f, 0.89f),
            floatArrayOf(0.69f, 0.92f, 0.72f, 0.97f)
        )
        for (pts in cracks) {
            path.reset()
            path.moveTo(pts[0] * width, pts[1] * height)
            var idx = 2
            while (idx + 1 < pts.size) {
                path.lineTo(pts[idx] * width, pts[idx + 1] * height)
                idx += 2
            }
            strokePaint.color = NativeSceneRenderer.applyAlpha(crackColor, (0.48f + severity * 0.34f) * alpha)
            strokePaint.strokeWidth = 2.0f + severity * 1.8f
            canvas.drawPath(path, strokePaint)

            // Liseré de poussière claire
            strokePaint.color = NativeSceneRenderer.applyAlpha(glowColor, 0.14f * severity * alpha)
            strokePaint.strokeWidth = 1.1f
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    /** Lueur orange à l'horizon, panaches de fumée et quelques braises pour les feux de forêt. */
    private fun drawWildfireHorizon(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val pulse = 0.88f + 0.12f * sin(time * 2.1f)
        val glowRadius = width * (0.85f + severity * 0.35f)
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            width * 0.5f, height * 0.98f, glowRadius,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFFFF6D2E.toInt(), (0.36f + severity * 0.28f) * pulse * alpha),
                NativeSceneRenderer.applyAlpha(0xFFD94B1E.toInt(), (0.18f + severity * 0.16f) * alpha),
                NativeSceneRenderer.applyAlpha(0xFFD94B1E.toInt(), 0f)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, height * 0.42f, width, height, fillPaint)
        fillPaint.resetFill()

        // Volutes de fumée douce montant de l'horizon et déportées dans le sens du vent
        val smokeCount = 5
        val smokeDir = if (engine.windDirX >= 0f) 1f else -1f
        val smokeDrift = smokeDir * (0.06f + engine.windStretchFactor * 0.28f)
        val smokeBase = if (smokeDir >= 0f) engine.windSmokePhase else (1f - engine.windSmokePhase)
        for (i in 0 until smokeCount) {
            val phase = ParticleEngine.wrapPositive(smokeBase + i * 0.20f, 1f)
            val fadeIn = (phase / 0.18f).coerceIn(0f, 1f)
            val cxNorm = 0.12f + i * 0.20f + smokeDrift * phase
            val cx = width * cxNorm + sin(time * 0.5f + i * 1.6f) * width * 0.04f
            val cy = height * (0.94f - phase * (0.38f - engine.windStretchFactor * 0.12f))
            val r = width * (0.16f + phase * (0.13f + engine.windStretchFactor * 0.05f))
            val edgeFadeX = when {
                cxNorm < 0.04f -> ((cxNorm + 0.18f) / 0.22f).coerceIn(0f, 1f)
                cxNorm > 0.96f -> ((1.18f - cxNorm) / 0.22f).coerceIn(0f, 1f)
                else -> 1f
            }
            val smokeAlpha = fadeIn * (1f - phase) * edgeFadeX * (0.18f + severity * 0.16f) * alpha
            if (smokeAlpha <= 0.004f || cx + r < 0f || cx - r > width) continue
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = rect,
                cx = cx,
                cy = cy,
                radiusX = r * 1.15f,
                radiusY = r * 0.92f,
                colorRgb = 0xFF3B302C.toInt(),
                alpha = smokeAlpha
            )
        }

        // Quelques braises orangées flottantes (fondu doux aux 4 bordures)
        val emberCount = (ParticleEngine.MAX_EMBERS * severity).toInt().coerceIn(5, engine.embers.size)
        fillPaint.resetFill()
        for (i in 0 until emberCount) {
            val e = engine.embers[i]
            if (!e.x.isFinite() || !e.y.isFinite()) continue
            val topFade = ((e.y - ParticleEngine.EMBER_MIN_Y) / 0.12f).coerceIn(0f, 1f)
            val botFade = ((ParticleEngine.EMBER_MAX_Y - e.y) / 0.08f).coerceIn(0f, 1f)
            val edgeX = when {
                e.x < 0.03f -> ((e.x + 0.06f) / 0.09f).coerceIn(0f, 1f)
                e.x > 0.97f -> ((1.06f - e.x) / 0.09f).coerceIn(0f, 1f)
                else -> 1f
            }
            val a = e.alpha * topFade * botFade * edgeX * severity * alpha
            if (a <= 0.004f) continue
            val sway = sin(time * e.swayFreq + e.phase) * width * 0.015f
            fillPaint.color = NativeSceneRenderer.applyAlpha(0xFFFFB74D.toInt(), a)
            canvas.drawCircle(e.x * width + sway, e.y * height, e.size, fillPaint)
        }
        fillPaint.resetFill()
    }

    /** Spirale nuageuse en rotation et pluie oblique soutenue pour les cyclones / ouragans / typhons. */
    private fun drawCycloneOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        weatherScene: WeatherScene,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val cx = width * 0.5f
        val cy = height * 0.28f
        val maxR = min(width, height) * 0.55f

        // Bras spiraux translucides
        strokePaint.resetStroke(10f + severity * 8f)
        val arms = 4
        for (arm in 0 until arms) {
            path.reset()
            val armOffset = (arm * 2.0 * PI / arms).toFloat()
            val steps = 28
            for (s in 0..steps) {
                val frac = s / steps.toFloat()
                val angle = armOffset + frac * 3.4f - time * (0.42f + severity * 0.25f)
                val r = maxR * (0.12f + frac * 0.88f)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r * 0.56f
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            strokePaint.color = NativeSceneRenderer.applyAlpha(
                0xFFD4E4F2.toInt(),
                (0.08f + severity * 0.12f) * alpha
            )
            canvas.drawPath(path, strokePaint)
        }

        // Pluie inclinée forte si la météo courante ne rend pas déjà de pluie intense
        if (weatherScene.kind != SceneKind.HEAVY_SHOWERS && weatherScene.kind != SceneKind.THUNDERSTORM) {
            val slant = ((engine.effectiveWindKmh / 34.0f).coerceIn(0.45f, 2.4f)) * 0.020f * engine.windDirX
            val dropCount = (52 * severity).toInt().coerceIn(20, engine.rainDrops.size)
            strokePaint.color = NativeSceneRenderer.applyAlpha(0xFFD9EEFF.toInt(), (0.28f + severity * 0.28f) * alpha)
            for (i in 0 until dropCount) {
                val d = engine.rainDrops[i]
                if (!d.x.isFinite() || !d.y.isFinite()) continue
                val x1 = d.x * width
                val y1 = d.y * height
                strokePaint.strokeWidth = d.thickness * 1.1f
                canvas.drawLine(x1, y1, x1 + slant * width, y1 + d.length * height * 1.35f, strokePaint)
            }
        }
        strokePaint.resetStroke()
    }

    /** Silhouette volcanique, lueur de lave et panache de fumée/cendres. */
    private fun drawVolcanoScene(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        weatherScene: WeatherScene,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val peakX = width * 0.72f
        val peakY = height * 0.66f
        val baseY = height

        // Panache de fumée montant du cratère et poussé par la vitesse/direction communes du vent
        val windDir = engine.windDirX
        val plumeReach = 0.22f + engine.windStretchFactor * 0.34f
        val plumeRise = 0.36f - engine.windStretchFactor * 0.14f
        val smokePhaseBase = if (windDir >= 0f) engine.windSmokePhase else (1f - engine.windSmokePhase)
        for (i in 0 until 6) {
            val phase = ParticleEngine.wrapPositive(smokePhaseBase + i * 0.165f, 1f)
            val fadeIn = (phase / 0.16f).coerceIn(0f, 1f)
            val px = peakX + windDir * phase * width * plumeReach + sin(time + i) * 8f
            val py = peakY - phase * height * plumeRise
            val pr = width * (0.06f + phase * (0.16f + engine.windStretchFactor * 0.06f))
            val pxNorm = px / width
            val edgeFadeX = when {
                pxNorm < 0.04f -> ((pxNorm + 0.16f) / 0.20f).coerceIn(0f, 1f)
                pxNorm > 0.96f -> ((1.16f - pxNorm) / 0.20f).coerceIn(0f, 1f)
                else -> 1f
            }
            val smokeAlpha = fadeIn * (1f - phase) * edgeFadeX * (0.28f + severity * 0.20f) * alpha
            if (smokeAlpha <= 0.004f || px + pr < 0f || px - pr > width) continue
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = rect,
                cx = px,
                cy = py,
                radiusX = pr * 1.15f,
                radiusY = pr * 0.90f,
                colorRgb = 0xFF453D3B.toInt(),
                alpha = smokeAlpha
            )
        }

        // Lueur magmatique subtile au sommet/horizon
        val glowR = width * (0.26f + severity * 0.14f)
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            peakX, peakY, glowR,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFFFF5E2A.toInt(), (0.34f + severity * 0.25f) * alpha),
                NativeSceneRenderer.applyAlpha(0xFFFF5E2A.toInt(), (0.12f + severity * 0.08f) * alpha),
                NativeSceneRenderer.applyAlpha(0xFFFF5E2A.toInt(), 0f)
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(peakX, peakY, glowR, fillPaint)
        fillPaint.resetFill()

        // Cône volcanique sobre au loin
        path.reset()
        path.moveTo(peakX - width * 0.34f, baseY)
        path.quadTo(peakX - width * 0.10f, peakY + height * 0.10f, peakX - width * 0.045f, peakY)
        path.lineTo(peakX + width * 0.045f, peakY)
        path.quadTo(peakX + width * 0.12f, peakY + height * 0.10f, peakX + width * 0.36f, baseY)
        path.close()
        fillPaint.resetFill()
        fillPaint.color = NativeSceneRenderer.applyAlpha(0xFF231C1B.toInt(), (0.58f + severity * 0.26f) * alpha)
        canvas.drawPath(path, fillPaint)

        // Cendres / braises discrètes avec fondu doux aux 4 bordures
        val count = (16 * severity).toInt().coerceIn(4, engine.embers.size)
        for (i in 0 until count) {
            val e = engine.embers[i]
            if (!e.x.isFinite() || !e.y.isFinite()) continue
            val topFade = ((e.y - ParticleEngine.EMBER_MIN_Y) / 0.12f).coerceIn(0f, 1f)
            val botFade = ((ParticleEngine.EMBER_MAX_Y - e.y) / 0.08f).coerceIn(0f, 1f)
            val edgeX = when {
                e.x < 0.03f -> ((e.x + 0.06f) / 0.09f).coerceIn(0f, 1f)
                e.x > 0.97f -> ((1.06f - e.x) / 0.09f).coerceIn(0f, 1f)
                else -> 1f
            }
            val a = e.alpha * 0.7f * topFade * botFade * edgeX * severity * alpha
            if (a <= 0.004f) continue
            val col = if (i % 3 == 0) 0xFFFF8A4C.toInt() else 0xFFB0A6A2.toInt()
            fillPaint.color = NativeSceneRenderer.applyAlpha(col, a)
            canvas.drawCircle(e.x * width, e.y * height, e.size * 0.85f, fillPaint)
        }
        fillPaint.resetFill()
    }

    /** Couche de neige au sol + flocons légers si la météo n'en affiche pas déjà. */
    private fun drawSnowGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        weatherScene: WeatherScene,
        isNight: Boolean,
        severity: Float,
        alpha: Float
    ) {
        val snowY = height * (0.87f - severity * 0.05f)
        path.reset()
        path.moveTo(0f, height)
        path.lineTo(0f, snowY)
        path.cubicTo(
            width * 0.25f, snowY - 18f * severity,
            width * 0.55f, snowY + 12f * severity,
            width, snowY - 6f * severity
        )
        path.lineTo(width, height)
        path.close()

        val topSnow = if (isNight) 0xFF9EB4CE.toInt() else 0xFFF2F7FC.toInt()
        val bottomSnow = if (isNight) 0xFF6B819B.toInt() else 0xFFD4E2F0.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, snowY - 18f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(topSnow, (0.58f + severity * 0.26f) * alpha),
                NativeSceneRenderer.applyAlpha(bottomSnow, (0.76f + severity * 0.18f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        if (weatherScene.kind != SceneKind.SNOW) {
            val flakeCount = (30 * severity).toInt().coerceIn(10, engine.snowFlakes.size)
            for (i in 0 until flakeCount) {
                val f = engine.snowFlakes[i]
                if (!f.x.isFinite() || !f.y.isFinite()) continue
                fillPaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, f.alpha * 0.65f * alpha)
                canvas.drawCircle(f.x * width, f.y * height, f.radius * 0.85f, fillPaint)
            }
            fillPaint.resetFill()
        }
    }

    /** Surface glacée brillante au bas de l'écran pour les alertes verglas. */
    private fun drawIceGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val iceTop = height * (0.86f - severity * 0.04f)
        val topCol = if (isNight) 0xFF7CA7CC.toInt() else 0xFFC5E6FA.toInt()
        val botCol = if (isNight) 0xFF3E6182.toInt() else 0xFF83B8DB.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, iceTop - 16f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(topCol, 0f),
                NativeSceneRenderer.applyAlpha(topCol, (0.40f + severity * 0.25f) * alpha),
                NativeSceneRenderer.applyAlpha(botCol, (0.65f + severity * 0.20f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, iceTop - 16f, width, height, fillPaint)
        fillPaint.resetFill()

        // Reflets cristallins glissants avec fondu doux aux bords
        val sheenCount = 6
        strokePaint.resetStroke(2.5f)
        for (i in 0 until sheenCount) {
            val progress = ((time * 0.16f + i * 0.19f) % 1f)
            val x = progress * width * 1.4f - width * 0.2f
            val y = iceTop + (height - iceTop) * (0.25f + (i % 3) * 0.24f)
            val len = width * 0.14f
            val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
            strokePaint.color = NativeSceneRenderer.applyAlpha(Color.WHITE, (0.22f + severity * 0.24f) * fade * alpha)
            canvas.drawLine(x, y, x + len, y - 6f, strokePaint)
        }
        strokePaint.resetStroke()
    }

    /** Voile de chaleur ondulant à l'horizon pour les alertes canicule. */
    private fun drawHeatHaze(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val hazeTop = height * (0.62f - severity * 0.08f)
        val warmCol = if (isNight) 0xFFD9783B.toInt() else 0xFFFFB24D.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, hazeTop, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(warmCol, 0f),
                NativeSceneRenderer.applyAlpha(warmCol, (0.16f + severity * 0.16f) * alpha),
                NativeSceneRenderer.applyAlpha(0xFFE67E22.toInt(), (0.26f + severity * 0.18f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, hazeTop, width, height, fillPaint)
        fillPaint.resetFill()

        // Rubans ondulants de mirage thermique sans bords latéraux nets
        val shimmerRgb = 0xFFFFE5B5.toInt()
        val shimmerZero = NativeSceneRenderer.applyAlpha(shimmerRgb, 0f)
        strokePaint.resetStroke(6f + severity * 4f)
        for (i in 0 until 5) {
            val yBase = hazeTop + (height - hazeTop) * (0.20f + i * 0.18f)
            path.reset()
            val steps = 20
            for (s in 0..steps) {
                val x = -width * 0.04f + (s / steps.toFloat()) * width * 1.08f
                val y = yBase + sin(s * 0.65f + time * (1.8f + i * 0.2f) + i) * (5f + severity * 4f)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val peak = NativeSceneRenderer.applyAlpha(shimmerRgb, (0.09f + severity * 0.08f) * alpha)
            strokePaint.shader = LinearGradient(
                0f, yBase, width, yBase,
                intArrayOf(shimmerZero, peak, peak, shimmerZero),
                floatArrayOf(0f, 0.18f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.resetStroke()
    }

    /** Sol sec et craquelé pour les alertes sécheresse. */
    private fun drawDroughtGround(
        canvas: Canvas,
        width: Float,
        height: Float,
        isNight: Boolean,
        severity: Float,
        alpha: Float
    ) {
        val groundTop = height * (0.84f - severity * 0.03f)
        val earthLight = if (isNight) 0xFF5A422B.toInt() else 0xFFB08454.toInt()
        val earthDark = if (isNight) 0xFF332316.toInt() else 0xFF7D5836.toInt()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, groundTop - 18f, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(earthLight, 0f),
                NativeSceneRenderer.applyAlpha(earthLight, (0.48f + severity * 0.24f) * alpha),
                NativeSceneRenderer.applyAlpha(earthDark, (0.72f + severity * 0.18f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, groundTop - 18f, width, height, fillPaint)
        fillPaint.resetFill()

        strokePaint.resetStroke(1.8f + severity * 1.1f)
        strokePaint.color = NativeSceneRenderer.applyAlpha(0xFF3A2414.toInt(), (0.34f + severity * 0.30f) * alpha)
        val net = arrayOf(
            floatArrayOf(0.08f, 0.91f, 0.20f, 0.94f, 0.15f, 0.99f),
            floatArrayOf(0.20f, 0.94f, 0.34f, 0.92f, 0.41f, 0.98f),
            floatArrayOf(0.34f, 0.92f, 0.30f, 0.88f),
            floatArrayOf(0.50f, 0.96f, 0.62f, 0.91f, 0.75f, 0.95f, 0.72f, 0.99f),
            floatArrayOf(0.75f, 0.95f, 0.89f, 0.91f, 0.96f, 0.97f)
        )
        for (pts in net) {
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

    /**
     * Scène d'avalanche alignée sur les collines relevées : versant enneigé abrupt à gauche,
     * coulées de plaques/langues de neige, nuage de poudreuse dévalant la pente et embruns
     * neigeux soulevés dans le sens du vent (adapté jour/nuit et gravité).
     */
    private fun drawAvalancheSlope(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        isNight: Boolean,
        time: Float,
        severity: Float,
        alpha: Float
    ) {
        val speed = 0.26f + severity * 0.18f
        val slopeTopY = height * 0.57f
        val slopeMidX = width * 0.31f
        val slopeMidY = height * 0.76f
        val slopeToeX = width * 0.72f

        // 1. Versant montagneux enneigé avec dégradé de relief (zéro contour blanc dur sur la crête)
        val crestCol = if (isNight) 0xFF8AA4C2.toInt() else 0xFFEBF3FA.toInt()
        val midCol = if (isNight) 0xFF536B88.toInt() else 0xFFB8CCE0.toInt()
        val baseCol = if (isNight) 0xFF283952.toInt() else 0xFF7E9AB8.toInt()
        path.reset()
        path.moveTo(-4f, height + 4f)
        path.lineTo(-4f, slopeTopY)
        path.cubicTo(
            width * 0.14f, slopeTopY + height * 0.055f,
            slopeMidX, slopeMidY - height * 0.01f,
            slopeToeX, height + 4f
        )
        path.close()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, slopeTopY, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(crestCol, (0.70f + severity * 0.20f) * alpha),
                NativeSceneRenderer.applyAlpha(midCol, (0.78f + severity * 0.16f) * alpha),
                NativeSceneRenderer.applyAlpha(baseCol, (0.88f + severity * 0.10f) * alpha)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.resetFill()

        // Ombre du versant pour donner du volume aux langues de neige qui dévalent
        val clipSave = canvas.save()
        try {
            canvas.clipPath(path)

            // 2. Coulées / plaques de neige en mouvement le long de la pente
            val slideCount = 3 + (severity * 2f).toInt().coerceAtMost(2)
            val tongueRgb = if (isNight) 0xFFD2E2F2.toInt() else 0xFFFFFFFF.toInt()
            for (s in 0 until slideCount) {
                val p = ((time * speed * (0.85f + s * 0.10f) + s * (1f / slideCount)) % 1f)
                val fadeIn = (p / 0.12f).coerceIn(0f, 1f)
                val fadeOut = ((1f - p) / 0.20f).coerceIn(0f, 1f)
                val slideAlpha = fadeIn * fadeOut * (0.42f + severity * 0.28f) * alpha
                if (slideAlpha <= 0.005f) continue

                val laneOffset = (s % 3 - 1) * 0.025f
                val headX = width * (0.04f + p * 0.56f)
                val headY = slopeTopY + (height - slopeTopY) * (p * 0.96f) + height * laneOffset
                val rx = width * (0.075f + p * 0.085f + severity * 0.02f)
                val ry = height * (0.028f + p * 0.022f)
                atmosphericTextures.drawTintedPuff(
                    canvas = canvas,
                    paint = puffPaint,
                    dst = rect,
                    cx = headX,
                    cy = headY,
                    radiusX = rx,
                    radiusY = ry,
                    colorRgb = tongueRgb,
                    alpha = slideAlpha
                )
            }
        } finally {
            canvas.restoreToCount(clipSave)
        }

        // 3. Nuage de poudreuse épais et déferlant sur la pente (8 volutes multicouches)
        val cloudRgb = if (isNight) 0xFFC5D8EC.toInt() else 0xFFF7FBFF.toInt()
        val windBias = engine.windDirX * engine.windStretchFactor * width * 0.06f
        val puffCount = 8
        for (i in 0 until puffCount) {
            val phase = ((time * speed * (0.90f + (i % 3) * 0.08f) + i * (1f / puffCount)) % 1f)
            val fadeIn = (phase / 0.16f).coerceIn(0f, 1f)
            val fadeOut = ((1f - phase) / 0.22f).coerceIn(0f, 1f)
            val puffAlpha = fadeIn * fadeOut * (0.36f + severity * 0.26f) * alpha
            if (puffAlpha <= 0.004f) continue

            // Trajectoire courbe qui épouse la pente puis s'étale vers le bas de l'écran
            val u = phase
            val cx = width * (0.02f + u * 0.58f) + windBias * u + sin(time * 1.4f + i * 2.1f) * width * 0.015f
            val slopeCurveY = slopeTopY + (height * 0.96f - slopeTopY) * (u * (0.68f + 0.32f * u))
            val cy = slopeCurveY - height * (0.018f + (i % 2) * 0.022f) * sin(u * PI.toFloat())
            val rx = width * (0.08f + u * 0.135f + severity * 0.025f)
            val ry = rx * (0.70f + (i % 2) * 0.16f)

            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = rect,
                cx = cx,
                cy = cy,
                radiusX = rx,
                radiusY = ry,
                colorRgb = cloudRgb,
                alpha = puffAlpha
            )
        }

        // 4. Embruns de poudreuse (spindrift) projetés vers le bas et la droite
        val sprayCount = (14 + severity * 16).toInt().coerceIn(10, 32)
        val sprayRgb = if (isNight) 0xFFDCEAF7.toInt() else 0xFFFFFFFF.toInt()
        fillPaint.resetFill()
        for (i in 0 until sprayCount) {
            val p = ((time * (0.42f + (i % 5) * 0.09f) + i * 0.173f) % 1f)
            val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            val a = fade * (0.35f + severity * 0.35f) * alpha
            if (a <= 0.005f) continue
            val sx = width * (0.02f + p * (0.58f + (i % 4) * 0.07f)) + windBias * p
            val sy = slopeTopY + (height * 0.97f - slopeTopY) * (p * (0.62f + (i % 3) * 0.14f)) -
                sin(p * PI.toFloat() * 1.3f + i) * height * 0.055f
            val r = (1.6f + (i % 4) * 0.9f) * (0.8f + severity * 0.4f)
            fillPaint.color = NativeSceneRenderer.applyAlpha(sprayRgb, a)
            canvas.drawCircle(sx, sy, r, fillPaint)
        }
        fillPaint.resetFill()
    }

    /** Rubans de rafales synchronisés avec les nuages et les courants de vent de la scène. */
    private fun drawWindRibbons(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        severity: Float,
        alpha: Float,
        intense: Boolean
    ) {
        val count = if (intense) 6 else 4
        WeatherVariantRenderer.drawSynchronizedWindStreaks(
            canvas = canvas,
            width = width,
            height = height,
            engine = engine,
            count = count,
            alpha = (0.16f + severity * 0.20f) * alpha,
            color = 0xFFEAF5FF.toInt(),
            strokePaint = strokePaint,
            path = path,
            strokeWidth = 2.0f + severity * 1.3f,
            baseYFraction = 0.29f,
            laneSpacingFraction = 0.098f,
            phaseOffset = 0.37f,
            waveAmplitude = 12f + severity * 4f,
            textures = atmosphericTextures,
            puffPaint = puffPaint,
            scratchRect = rect
        )
    }

    /** Enclume sombre discrète en haut + lueur d'éclair si le ciel n'est pas déjà orageux. */
    private fun drawDistantStormOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        weatherScene: WeatherScene,
        severity: Float,
        alpha: Float
    ) {
        if (weatherScene.kind == SceneKind.THUNDERSTORM) return
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.42f,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(0xFF101828.toInt(), (0.28f + severity * 0.22f) * alpha),
                NativeSceneRenderer.applyAlpha(0xFF101828.toInt(), 0f)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height * 0.42f, fillPaint)
        fillPaint.resetFill()

        if (engine.lightningAlpha > 0.08f) {
            fillPaint.shader = LinearGradient(
                0f, 0f, 0f, height * 0.65f,
                intArrayOf(
                    NativeSceneRenderer.applyAlpha(0xFFE2EEFF.toInt(), engine.lightningAlpha * 0.18f * severity * alpha),
                    NativeSceneRenderer.applyAlpha(0xFFE2EEFF.toInt(), 0f)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height * 0.65f, fillPaint)
            fillPaint.resetFill()
        }
    }

    /** Nappe basse de brume dense ou de pollution atmosphérique (bouffées douces synchronisées au vent). */
    private fun drawLowHaze(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        severity: Float,
        alpha: Float,
        polluted: Boolean
    ) {
        val hazeColor = if (polluted) 0xFFB8A386.toInt() else 0xFFD9E3EC.toInt()
        val top = height * (0.60f - severity * 0.08f)
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, top, 0f, height,
            intArrayOf(
                NativeSceneRenderer.applyAlpha(hazeColor, 0f),
                NativeSceneRenderer.applyAlpha(hazeColor, (0.20f + severity * 0.18f) * alpha),
                NativeSceneRenderer.applyAlpha(hazeColor, (0.34f + severity * 0.22f) * alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, top, width, height, fillPaint)
        fillPaint.resetFill()

        val rx = width * 0.44f
        val ry = height * 0.10f
        for (i in 0 until 3) {
            val normPhase = ParticleEngine.wrapPositive(
                engine.windShadowPhase + i * (ParticleEngine.SHADOW_WRAP_PERIOD / 3f),
                ParticleEngine.SHADOW_WRAP_PERIOD
            )
            val cx = width * (normPhase + ParticleEngine.SHADOW_WRAP_ORIGIN)
            if (cx + rx < 0f || cx - rx > width) continue
            val cy = height * (0.76f + i * 0.08f)
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = rect,
                cx = cx,
                cy = cy,
                radiusX = rx,
                radiusY = ry,
                colorRgb = hazeColor,
                alpha = (0.18f * severity * alpha).coerceIn(0f, 0.42f)
            )
        }
    }

    private fun buildWavePath(
        outFill: Path,
        outCrest: Path?,
        width: Float,
        height: Float,
        baseY: Float,
        amp: Float,
        phase: Float,
        freq: Float,
        phaseShift: Float
    ) {
        outFill.reset()
        outCrest?.reset()
        val steps = 32
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = t * width
            val y = baseY +
                sin(t * PI.toFloat() * freq + phase + phaseShift) * amp +
                sin(t * PI.toFloat() * (freq * 1.9f) - phase * 0.7f) * (amp * 0.35f)
            if (i == 0) {
                outFill.moveTo(0f, height)
                outFill.lineTo(x, y)
                outCrest?.moveTo(x, y)
            } else {
                outFill.lineTo(x, y)
                outCrest?.lineTo(x, y)
            }
        }
        outFill.lineTo(width, height)
        outFill.close()
    }
}
