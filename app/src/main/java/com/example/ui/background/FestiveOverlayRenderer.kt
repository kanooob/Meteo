package com.example.ui.background

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.FestiveEvent
import com.example.model.WeatherScene
import com.example.ui.background.NativeSceneRenderer.Companion.applyAlpha
import com.example.ui.background.NativeSceneRenderer.Companion.resetFill
import com.example.ui.background.NativeSceneRenderer.Companion.resetStroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Moteur de rendu discret et économe en batterie pour les animations de fêtes et d'événements
 * astronomiques, superposé par-dessus la vraie scène météo (jamais à sa place).
 *
 * - Toutes les particules sont bornées et pré-calculées sans allocation par frame.
 * - Intensité volontairement mesurée pour préserver la lisibilité des icônes et de la météo.
 * - Entièrement piloté par le temps écoulé ([ParticleEngine.elapsedSeconds]) : fonctionne aussi
 *   bien en direct que dans les aperçus et widgets figés.
 */
class FestiveOverlayRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private class ConfettiSpec(val x: Float, val phase: Float, val speed: Float, val sway: Float, val color: Int, val size: Float)
    private class HeartSpec(val x: Float, val phase: Float, val speed: Float, val sway: Float, val size: Float, val color: Int)
    private class SparkleSpec(val x: Float, val phase: Float, val speed: Float, val size: Float)
    private class BatSpec(val baseY: Float, val phase: Float, val speed: Float, val scale: Float, val dir: Float)
    private class MeteorSpec(val startX: Float, val startY: Float, val phase: Float, val period: Float, val length: Float)

    private val confettiPool: Array<ConfettiSpec> = Array(26) { i ->
        val r = Random(4100 + i * 17)
        val palette = intArrayOf(
            0xFFFFC857.toInt(),
            0xFFFF6B8B.toInt(),
            0xFF63D2FF.toInt(),
            0xFF9BF6B5.toInt(),
            0xFFC7A4FF.toInt(),
            0xFFFF9B6A.toInt()
        )
        ConfettiSpec(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            speed = 0.08f + r.nextFloat() * 0.08f,
            sway = 0.015f + r.nextFloat() * 0.025f,
            color = palette[i % palette.size],
            size = 0.008f + r.nextFloat() * 0.006f
        )
    }

    private val heartPool: Array<HeartSpec> = Array(12) { i ->
        val r = Random(5200 + i * 23)
        val colors = intArrayOf(0xFFFF6B8B.toInt(), 0xFFFF8FAB.toInt(), 0xFFFFB3C6.toInt())
        HeartSpec(
            x = 0.08f + r.nextFloat() * 0.84f,
            phase = r.nextFloat(),
            speed = 0.045f + r.nextFloat() * 0.035f,
            sway = 0.018f + r.nextFloat() * 0.02f,
            size = 0.014f + r.nextFloat() * 0.010f,
            color = colors[i % colors.size]
        )
    }

    private val sparklePool: Array<SparkleSpec> = Array(18) { i ->
        val r = Random(6300 + i * 13)
        SparkleSpec(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            speed = 0.04f + r.nextFloat() * 0.04f,
            size = 0.005f + r.nextFloat() * 0.005f
        )
    }

    private val batPool: Array<BatSpec> = Array(5) { i ->
        val r = Random(7400 + i * 31)
        BatSpec(
            baseY = 0.14f + r.nextFloat() * 0.24f,
            phase = r.nextFloat(),
            speed = 0.045f + r.nextFloat() * 0.035f,
            scale = 0.82f + r.nextFloat() * 0.45f,
            dir = if (i % 2 == 0) 1f else -1f
        )
    }

    private val meteorPool: Array<MeteorSpec> = Array(4) { i ->
        val r = Random(8500 + i * 29)
        MeteorSpec(
            startX = 0.12f + r.nextFloat() * 0.56f,
            startY = 0.06f + r.nextFloat() * 0.22f,
            phase = i * 1.45f,
            period = 4.6f + r.nextFloat() * 2.2f,
            length = 0.15f + r.nextFloat() * 0.08f
        )
    }

    /**
     * Dessine l'animation festive ou astronomique par-dessus la scène météo réelle.
     * Ne remplace jamais la météo et reste sobre.
     */
    fun drawOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        event: FestiveEvent,
        scene: WeatherScene,
        engine: ParticleEngine,
        forWallpaper: Boolean,
        alpha: Float = 1f
    ) {
        if (width <= 0f || height <= 0f || alpha <= 0.01f) return
        val t = engine.elapsedSeconds
        // Légèrement plus discret sur le fond d'écran d'accueil pour préserver les icônes.
        val intensity = (if (forWallpaper) 0.72f else 0.90f) * alpha.coerceIn(0f, 1f)

        try {
            when (event) {
                FestiveEvent.NEW_YEAR,
                FestiveEvent.NATIONAL_DAY -> drawFireworks(canvas, width, height, t, intensity, isNational = event == FestiveEvent.NATIONAL_DAY)
                FestiveEvent.CHRISTMAS -> drawChristmas(canvas, width, height, t, intensity, forWallpaper = forWallpaper)
                FestiveEvent.HALLOWEEN -> drawHalloween(canvas, width, height, t, intensity)
                FestiveEvent.VALENTINES -> drawHearts(canvas, width, height, t, intensity)
                FestiveEvent.EASTER -> drawEaster(canvas, width, height, t, intensity)
                FestiveEvent.BIRTHDAY -> drawConfetti(canvas, width, height, t, intensity)
                FestiveEvent.PERSEIDS,
                FestiveEvent.GEMINIDS,
                FestiveEvent.QUADRANTIDS,
                FestiveEvent.LYRIDS -> drawMeteorShower(canvas, width, height, t, intensity, event)
                FestiveEvent.SOLAR_ECLIPSE -> drawSolarEclipse(canvas, width, height, scene, t, intensity)
                FestiveEvent.LUNAR_ECLIPSE -> drawLunarEclipse(canvas, width, height, scene, t, intensity)
            }
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
        }
    }

    private fun drawFireworks(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        alpha: Float,
        isNational: Boolean
    ) {
        val minDim = min(width, height)
        val palettes = if (isNational) {
            arrayOf(
                intArrayOf(0xFF4DA8FF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF5C5C.toInt()),
                intArrayOf(0xFFFFD86B.toInt(), 0xFFFF8C6B.toInt(), 0xFFFFFFFF.toInt())
            )
        } else {
            arrayOf(
                intArrayOf(0xFFFFD86B.toInt(), 0xFFFFF4C2.toInt(), 0xFFFF9E5E.toInt()),
                intArrayOf(0xFF8ED6FF.toInt(), 0xFFD9A6FF.toInt(), 0xFFFFFFFF.toInt())
            )
        }
        // 2 fusées décalées, max 16 étincelles chacune (total borné à 32)
        for (burstIdx in 0 until 2) {
            val period = 4.2f
            val localT = ((time + burstIdx * 2.1f) % period) / period
            val cycle = ((time + burstIdx * 2.1f) / period).toInt()
            val rng = Random(9100 + burstIdx * 97 + (cycle % 12) * 19)
            val cx = width * (0.20f + rng.nextFloat() * 0.60f)
            val cy = height * (0.38f + rng.nextFloat() * 0.16f)
            val colors = palettes[(burstIdx + cycle) % palettes.size]

            if (localT < 0.22f) {
                // Ascension discrète de la fusée
                val p = localT / 0.22f
                val startY = height * 0.66f
                val y = startY + (cy - startY) * p
                fillPaint.resetFill()
                fillPaint.color = applyAlpha(colors[0], alpha * 0.58f * (1f - p * 0.25f))
                canvas.drawCircle(cx, y, (2.0f + minDim * 0.0038f), fillPaint)
            } else {
                // Éclosion douce dans le ciel médian (sous l'en-tête ville/icônes)
                val bp = ((localT - 0.22f) / 0.78f).coerceIn(0f, 1f)
                val eased = 1f - (1f - bp).pow(2.4f)
                val fade = (1f - bp).pow(1.4f) * alpha * 0.68f
                if (fade <= 0.015f) continue
                val maxR = minDim * (0.105f + (burstIdx % 2) * 0.020f)

                // Halo central doux
                fillPaint.resetFill()
                fillPaint.shader = RadialGradient(
                    cx, cy, maxR * 0.62f,
                    intArrayOf(applyAlpha(colors[0], fade * 0.22f), applyAlpha(colors[0], 0f)),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, maxR * 0.62f, fillPaint)
                fillPaint.resetFill()

                val sparkCount = 16
                strokePaint.resetStroke((minDim * 0.0042f).coerceIn(1.5f, 4.0f))
                for (s in 0 until sparkCount) {
                    val angle = (s.toFloat() / sparkCount) * (2f * PI.toFloat()) + burstIdx * 0.25f
                    val dist = maxR * eased * (0.85f + (s % 3) * 0.12f)
                    val prevDist = dist * 0.72f
                    val gravity = bp * bp * minDim * 0.035f
                    val x0 = cx + cos(angle) * prevDist
                    val y0 = cy + sin(angle) * prevDist + gravity * 0.55f
                    val x1 = cx + cos(angle) * dist
                    val y1 = cy + sin(angle) * dist + gravity
                    val col = colors[s % colors.size]
                    strokePaint.color = applyAlpha(col, fade)
                    canvas.drawLine(x0, y0, x1, y1, strokePaint)
                }
            }
        }
    }

    private fun drawChristmas(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float, forWallpaper: Boolean = true) {
        val minDim = min(width, height)
        // 1. Guirlande lumineuse discrète en haut (bord supérieur en mode app pour ne jamais masquer titre/icônes)
        val baseY = if (forWallpaper) height * 0.065f else height * 0.022f
        val sag = if (forWallpaper) height * 0.036f else height * 0.020f
        val bulbs = 11
        strokePaint.resetStroke((minDim * 0.0032f).coerceIn(1.2f, 3.0f))
        strokePaint.color = applyAlpha(0xFF1F2D3A.toInt(), alpha * 0.55f)
        path.reset()
        path.moveTo(-width * 0.04f, baseY)
        path.quadTo(width * 0.5f, baseY + sag * 2f, width * 1.04f, baseY)
        canvas.drawPath(path, strokePaint)

        val bulbColors = intArrayOf(0xFFFFD86B.toInt(), 0xFFFF6B6B.toInt(), 0xFF63D49B.toInt(), 0xFF8ED6FF.toInt())
        for (i in 0 until bulbs) {
            val u = (i + 0.5f) / bulbs
            val bx = width * u
            val by = baseY + 4f * sag * u * (1f - u)
            val twinkle = 0.62f + 0.38f * sin(time * 2.2f + i * 1.3f)
            val col = bulbColors[i % bulbColors.size]
            val r = (minDim * 0.0095f).coerceIn(3.2f, 8.5f)
            fillPaint.resetFill()
            fillPaint.shader = RadialGradient(
                bx, by, r * 3.0f,
                intArrayOf(applyAlpha(col, alpha * 0.55f * twinkle), applyAlpha(col, 0f)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by, r * 3.0f, fillPaint)
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(col, alpha * 0.92f * twinkle)
            canvas.drawCircle(bx, by, r, fillPaint)
        }

        // 2. Quelques flocons scintillants bornés (blanc pur)
        for (sp in sparklePool) {
            val y = ((sp.phase + time * sp.speed) % 1f) * height * 0.85f
            val x = (sp.x + sin(time * 0.9f + sp.phase * 10f) * 0.025f) * width
            val shimmer = 0.35f + 0.65f * ((sin(time * 4.5f + sp.phase * 18f) + 1f) * 0.5f)
            val size = sp.size * minDim
            strokePaint.resetStroke(1.3f)
            strokePaint.color = applyAlpha(0xFFFFFFFF.toInt(), alpha * 0.68f * shimmer)
            canvas.drawLine(x - size, y, x + size, y, strokePaint)
            canvas.drawLine(x, y - size, x, y + size, strokePaint)
        }
    }

    private fun drawHalloween(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val minDim = min(width, height)
        // 1. Petites chauves-souris traversant doucement le haut du ciel
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFF10131C.toInt(), alpha * 0.78f)
        for (b in batPool) {
            val progress = (b.phase + time * b.speed) % 1.24f - 0.12f
            val bx = if (b.dir > 0f) progress * width else (1f - progress) * width
            val by = (b.baseY + sin(time * 1.4f + b.phase * 12f) * 0.022f) * height
            val flap = sin(time * 10f + b.phase * 20f) * 0.38f
            val s = minDim * 0.024f * b.scale
            path.reset()
            path.moveTo(bx, by)
            path.quadTo(bx - s * 0.7f, by - s * (0.45f + flap), bx - s * 1.35f, by + s * (0.10f - flap))
            path.quadTo(bx - s * 0.65f, by + s * 0.25f, bx, by + s * 0.20f)
            path.quadTo(bx + s * 0.65f, by + s * 0.25f, bx + s * 1.35f, by + s * (0.10f - flap))
            path.quadTo(bx + s * 0.7f, by - s * (0.45f + flap), bx, by)
            path.close()
            canvas.drawPath(path, fillPaint)
        }

        // 2. Trois petites citrouilles lumineuses discrètes posées près du bas de la colline
        val pumpkinXs = floatArrayOf(0.16f, 0.21f, 0.84f)
        val pumpkinScales = floatArrayOf(1.0f, 0.72f, 0.90f)
        val groundY = height * 0.83f
        for (i in pumpkinXs.indices) {
            val px = width * pumpkinXs[i]
            val py = groundY + (if (i == 1) minDim * 0.014f else 0f)
            val r = minDim * 0.026f * pumpkinScales[i]
            val glow = 0.78f + 0.22f * sin(time * 3.1f + i * 2.1f)
            // Halo chaud discret
            fillPaint.resetFill()
            fillPaint.shader = RadialGradient(
                px, py, r * 2.3f,
                intArrayOf(applyAlpha(0xFFFF8C2E.toInt(), alpha * 0.34f * glow), applyAlpha(0xFFFF8C2E.toInt(), 0f)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(px, py, r * 2.3f, fillPaint)
            fillPaint.resetFill()
            // Corps
            fillPaint.color = applyAlpha(0xFFE06D22.toInt(), alpha * 0.90f)
            rect.set(px - r * 1.15f, py - r * 0.82f, px + r * 1.15f, py + r * 0.82f)
            canvas.drawOval(rect, fillPaint)
            // Tige
            fillPaint.color = applyAlpha(0xFF3E5930.toInt(), alpha * 0.90f)
            canvas.drawRect(px - r * 0.14f, py - r * 1.12f, px + r * 0.14f, py - r * 0.72f, fillPaint)
            // Yeux lumineux
            fillPaint.color = applyAlpha(0xFFFFE57F.toInt(), alpha * 0.92f * glow)
            canvas.drawCircle(px - r * 0.38f, py - r * 0.16f, r * 0.17f, fillPaint)
            canvas.drawCircle(px + r * 0.38f, py - r * 0.16f, r * 0.17f, fillPaint)
        }
    }

    private fun drawHearts(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val minDim = min(width, height)
        for (h in heartPool) {
            val p = (h.phase + time * h.speed) % 1f
            val y = height * (0.94f - p * 0.82f)
            val x = (h.x + sin(time * 1.2f + h.phase * 11f) * h.sway) * width
            val edgeFade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            val s = h.size * minDim
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(h.color, alpha * 0.56f * edgeFade)
            drawHeartPath(canvas, x, y, s)
        }
    }

    private fun drawHeartPath(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        path.reset()
        path.moveTo(cx, cy + size * 0.55f)
        path.cubicTo(cx - size * 1.1f, cy - size * 0.05f, cx - size * 0.95f, cy - size * 0.95f, cx, cy - size * 0.35f)
        path.cubicTo(cx + size * 0.95f, cy - size * 0.95f, cx + size * 1.1f, cy - size * 0.05f, cx, cy + size * 0.55f)
        path.close()
        canvas.drawPath(path, fillPaint)
    }

    private fun drawEaster(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val minDim = min(width, height)
        val groundY = height * 0.84f
        // 3 œufs pastel posés sur la colline
        val eggXs = floatArrayOf(0.18f, 0.24f, 0.80f)
        val eggColors = intArrayOf(0xFFF6C1D0.toInt(), 0xFFBDE0FE.toInt(), 0xFFC8F2D0.toInt())
        val stripeColors = intArrayOf(0xFFFFD86B.toInt(), 0xFFFFFFFF.toInt(), 0xFFF7A8B8.toInt())
        for (i in eggXs.indices) {
            val ex = width * eggXs[i]
            val ey = groundY + (if (i == 1) minDim * 0.01f else 0f)
            val rx = minDim * 0.018f
            val ry = minDim * 0.024f
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(eggColors[i], alpha * 0.92f)
            rect.set(ex - rx, ey - ry, ex + rx, ey + ry)
            canvas.drawOval(rect, fillPaint)
            strokePaint.resetStroke((minDim * 0.004f).coerceIn(1.2f, 3.2f))
            strokePaint.color = applyAlpha(stripeColors[i], alpha * 0.78f)
            canvas.drawLine(ex - rx * 0.85f, ey, ex + rx * 0.85f, ey, strokePaint)
        }
        // Petit lapin discret effectuant un léger saut périodique
        val hopPhase = (time * 0.75f) % 1f
        val hop = if (hopPhase < 0.35f) sin(hopPhase / 0.35f * PI.toFloat()) * minDim * 0.026f else 0f
        val bx = width * 0.73f
        val by = groundY - hop
        val r = minDim * 0.022f
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFFF2ECE4.toInt(), alpha * 0.88f)
        // Corps + tête
        canvas.drawCircle(bx, by, r * 0.95f, fillPaint)
        canvas.drawCircle(bx + r * 0.65f, by - r * 0.75f, r * 0.62f, fillPaint)
        // Oreilles
        rect.set(bx + r * 0.38f, by - r * 1.95f, bx + r * 0.66f, by - r * 0.95f)
        canvas.drawOval(rect, fillPaint)
        rect.set(bx + r * 0.72f, by - r * 1.85f, bx + r * 0.98f, by - r * 0.95f)
        canvas.drawOval(rect, fillPaint)
        // Queue
        canvas.drawCircle(bx - r * 0.92f, by + r * 0.15f, r * 0.32f, fillPaint)
    }

    private fun drawConfetti(canvas: Canvas, width: Float, height: Float, time: Float, alpha: Float) {
        val minDim = min(width, height)
        for (c in confettiPool) {
            val p = (c.phase + time * c.speed) % 1f
            val y = p * height
            val x = (c.x + sin(time * 2.0f + c.phase * 14f) * c.sway) * width
            val spin = sin(time * 5.0f + c.phase * 22f)
            val w = c.size * minDim
            val h = w * (0.45f + 0.55f * kotlin.math.abs(spin))
            val fade = (if (p < 0.08f) p / 0.08f else if (p > 0.88f) (1f - p) / 0.12f else 1f).coerceIn(0f, 1f)
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(c.color, alpha * 0.78f * fade)
            rect.set(x - w * 0.5f, y - h * 0.5f, x + w * 0.5f, y + h * 0.5f)
            canvas.drawRoundRect(rect, 2f, 2f, fillPaint)
        }
    }

    private fun drawMeteorShower(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        alpha: Float,
        event: FestiveEvent
    ) {
        val minDim = min(width, height)
        val tint = when (event) {
            FestiveEvent.GEMINIDS -> 0xFFD9F0FF.toInt()
            FestiveEvent.PERSEIDS -> 0xFFFFF1D6.toInt()
            else -> 0xFFEAF4FF.toInt()
        }
        for (m in meteorPool) {
            val cycleT = (time + m.phase) % m.period
            val activeDuration = 1.05f
            if (cycleT > activeDuration) continue
            val p = (cycleT / activeDuration).coerceIn(0f, 1f)
            val xHead = (m.startX + p * 0.28f) * width
            val yHead = (m.startY + p * 0.16f) * height
            val xTail = xHead - m.length * width * 0.85f
            val yTail = yHead - m.length * height * 0.48f
            val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f) * alpha * 0.90f
            strokePaint.resetStroke((minDim * 0.0052f).coerceIn(1.6f, 4.2f))
            strokePaint.shader = LinearGradient(
                xTail, yTail, xHead, yHead,
                intArrayOf(applyAlpha(tint, 0f), applyAlpha(tint, fade * 0.55f), applyAlpha(Color.WHITE, fade)),
                floatArrayOf(0f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawLine(xTail, yTail, xHead, yHead, strokePaint)
            strokePaint.shader = null
        }
    }

    private fun drawSolarEclipse(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        time: Float,
        alpha: Float
    ) {
        val minDim = min(width, height)
        val light = SceneLightingResolver.resolve(scene)
        val cx = width * light.xFraction
        val cy = height * light.yFraction.coerceIn(0.14f, 0.42f)
        val r = minDim * 0.068f
        val pulse = 0.92f + 0.08f * sin(time * 1.4f)

        // Assombrissement subtil du ciel ambiant
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFF060B18.toInt(), alpha * 0.28f)
        canvas.drawRect(0f, 0f, width, height, fillPaint)

        // Couronne solaire dorée
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            cx, cy, r * 2.7f * pulse,
            intArrayOf(
                applyAlpha(0xFFFFD87A.toInt(), alpha * 0.78f),
                applyAlpha(0xFFFFB24D.toInt(), alpha * 0.28f),
                applyAlpha(0xFFFFB24D.toInt(), 0f)
            ),
            floatArrayOf(0.32f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 2.7f * pulse, fillPaint)
        fillPaint.resetFill()

        // Disque lunaire sombre occultant le soleil
        fillPaint.color = applyAlpha(0xFF060912.toInt(), alpha * 0.95f)
        canvas.drawCircle(cx, cy, r * 0.96f, fillPaint)
        strokePaint.resetStroke((minDim * 0.004f).coerceIn(1.5f, 3.8f))
        strokePaint.color = applyAlpha(0xFFFFF2CC.toInt(), alpha * 0.88f)
        canvas.drawCircle(cx, cy, r * 0.98f, strokePaint)
    }

    private fun drawLunarEclipse(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        time: Float,
        alpha: Float
    ) {
        val minDim = min(width, height)
        val light = SceneLightingResolver.resolve(scene)
        val cx = width * light.xFraction
        val cy = height * light.yFraction.coerceIn(0.14f, 0.30f)
        val r = minDim * 0.068f
        val pulse = 0.90f + 0.10f * sin(time * 0.9f)

        // Halo cuivré discret de « lune rousse » sur la position réelle de la lune
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            cx, cy, r * 2.4f * pulse,
            intArrayOf(
                applyAlpha(0xFFC84B31.toInt(), alpha * 0.56f),
                applyAlpha(0xFF8C2D19.toInt(), alpha * 0.22f),
                applyAlpha(0xFF8C2D19.toInt(), 0f)
            ),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 2.4f * pulse, fillPaint)
        fillPaint.resetFill()

        fillPaint.color = applyAlpha(0xFFA83E28.toInt(), alpha * 0.68f)
        canvas.drawCircle(cx, cy, r, fillPaint)
    }
}
