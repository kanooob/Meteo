package com.example.ui.background

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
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
 * Ressources bitmap procédurales légères générées une seule fois par moteur de rendu :
 * - puff suave (nuages volumétriques, bokeh de neige, brume) sans allocations par image
 * - tuile de grain quasi invisible pour éliminer le banding sur les dégradés AMOLED
 */
class AtmosphericTextures {
    val softPuff: Bitmap = createSoftPuffBitmap(256)
    val grainShader: BitmapShader = BitmapShader(
        createGrainBitmap(64),
        Shader.TileMode.REPEAT,
        Shader.TileMode.REPEAT
    )

    private fun createSoftPuffBitmap(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // Marge transparente garantie sur les 4 bords (zéro bordure rectangulaire lors du filtrage bilinéaire)
        val maxR = size * 0.465f
        val stopCount = 14
        val colors = IntArray(stopCount)
        val positions = FloatArray(stopCount)
        for (i in 0 until stopCount) {
            val t = i / (stopCount - 1f)
            // Pente nulle au centre et au bord (courbe cosinus adoucie) -> zéro contour d'ellipse / Mach band
            val cosine = (1f + cos(t * PI.toFloat())) * 0.5f
            val shaped = cosine.pow(1.45f)
            val a = if (i == stopCount - 1) 0 else (shaped * 255f).toInt().coerceIn(0, 255)
            colors[i] = Color.argb(a, 255, 255, 255)
            positions[i] = t
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            shader = RadialGradient(
                size * 0.5f,
                size * 0.5f,
                maxR,
                colors,
                positions,
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(size * 0.5f, size * 0.5f, maxR, p)
        return bmp
    }

    private fun createGrainBitmap(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rng = Random(7331)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            val lum = if (rng.nextBoolean()) 255 else 0
            val a = rng.nextInt(4, 14) // très discret (1.5% - 5.5%)
            pixels[i] = Color.argb(a, lum, lum, lum)
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    /**
     * Dessine une bouffée douce colorée en utilisant [LightingColorFilter] sans allouer de shader.
     */
    fun drawTintedPuff(
        canvas: Canvas,
        paint: Paint,
        dst: RectF,
        cx: Float,
        cy: Float,
        radiusX: Float,
        radiusY: Float,
        colorRgb: Int,
        alpha: Float
    ) {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        if (a <= 1 || radiusX <= 0.5f || radiusY <= 0.5f) return
        val rgb = colorRgb and 0x00FFFFFF
        paint.shader = null
        paint.color = Color.WHITE
        paint.alpha = a
        paint.colorFilter = LightingColorFilter(rgb, 0)
        dst.set(cx - radiusX, cy - radiusY, cx + radiusX, cy + radiusY)
        canvas.drawBitmap(softPuff, null, dst, paint)
        paint.colorFilter = null
    }
}

/**
 * Données de lumière (position et teinte du soleil ou de la lune) partagées entre
 * les nuages, l'horizon, les reflets au sol/sur l'eau et le voile atmosphérique.
 */
data class CelestialLight(
    val xFraction: Float,
    val yFraction: Float,
    val isNight: Boolean,
    val isWarm: Boolean,
    val glowColor: Int,
    val cloudLitColor: Int,
    val cloudShadowColor: Int,
    val ridgeFarColor: Int,
    val ridgeMidColor: Int,
    val ridgeNearColor: Int,
    val groundReflectionColor: Int,
    val horizonHazeColor: Int
)

/**
 * Résout l'ensemble des teintes harmonieuses (lumière, ombres, crêtes d'horizon, brume)
 * à partir de la scène courante afin que ciel, nuages et sol forment un tableau cohérent.
 */
object SceneLightingResolver {

    fun resolve(scene: WeatherScene): CelestialLight {
        val v = scene.variant
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        val isDawn = scene.timeOfDay == TimeOfDay.DAWN
        val isDusk = scene.timeOfDay == TimeOfDay.DUSK
        val isSand = v == WeatherVariant.SANDSTORM || v == WeatherVariant.HABOOB ||
            v == WeatherVariant.SAND_HAZE || v == WeatherVariant.DUST_CLOUD
        val isTornado = v == WeatherVariant.VIOLENT_TORNADO || v == WeatherVariant.MULTIPLE_TORNADOES ||
            v == WeatherVariant.WEAK_TORNADO
        val isTropical = v == WeatherVariant.CYCLONE || v == WeatherVariant.TYPHOON ||
            (v?.hurricaneCategory ?: 0) >= 1 || v == WeatherVariant.TROPICAL_STORM ||
            v == WeatherVariant.TROPICAL_DEPRESSION
        val isHot = v == WeatherVariant.HEAT_WAVE || v == WeatherVariant.TORRID ||
            v == WeatherVariant.SWELTERING_HEAT
        val isCold = v == WeatherVariant.FREEZING_COLD || v == WeatherVariant.COLD_WAVE ||
            v == WeatherVariant.HOAR_FROST || v == WeatherVariant.HARD_FROST ||
            v == WeatherVariant.FREEZING_FOG
        val isSnow = scene.kind == SceneKind.SNOW
        val isStorm = scene.kind == SceneKind.THUNDERSTORM || scene.kind == SceneKind.HAIL ||
            scene.kind == SceneKind.HEAVY_SHOWERS
        val isRain = scene.kind == SceneKind.RAIN

        val sunX = when {
            isDawn || isDusk -> 0.50f
            isNight -> 0.76f
            else -> 0.79f
        }
        val sunY = when {
            isDawn -> 0.43f
            isDusk -> 0.46f
            isNight -> 0.17f
            else -> 0.16f
        }

        return when {
            isSand -> CelestialLight(
                xFraction = 0.62f, yFraction = 0.24f, isNight = isNight, isWarm = true,
                glowColor = 0xFFF2BC72.toInt(),
                cloudLitColor = 0xFFD9AE74.toInt(),
                cloudShadowColor = 0xFF7D542E.toInt(),
                ridgeFarColor = 0xFF9C7248.toInt(),
                ridgeMidColor = 0xFF724E2D.toInt(),
                ridgeNearColor = 0xFF4C321C.toInt(),
                groundReflectionColor = 0xFFEBC082.toInt(),
                horizonHazeColor = 0xFFD4A26A.toInt()
            )
            isTornado -> CelestialLight(
                xFraction = 0.35f, yFraction = 0.20f, isNight = isNight, isWarm = false,
                glowColor = 0xFF8CB0A6.toInt(),
                cloudLitColor = 0xFF6B8580.toInt(),
                cloudShadowColor = 0xFF1F2E30.toInt(),
                ridgeFarColor = 0xFF283B3B.toInt(),
                ridgeMidColor = 0xFF1C2A2B.toInt(),
                ridgeNearColor = 0xFF121C1D.toInt(),
                groundReflectionColor = 0xFF9CBDB6.toInt(),
                horizonHazeColor = 0xFF4E6B66.toInt()
            )
            isStorm || isTropical -> CelestialLight(
                xFraction = 0.45f, yFraction = 0.18f, isNight = true, isWarm = false,
                glowColor = 0xFFAEC7E6.toInt(),
                cloudLitColor = 0xFF566B85.toInt(),
                cloudShadowColor = 0xFF192232.toInt(),
                ridgeFarColor = 0xFF223045.toInt(),
                ridgeMidColor = 0xFF162030.toInt(),
                ridgeNearColor = 0xFF0E1522.toInt(),
                groundReflectionColor = 0xFF9AC0E8.toInt(),
                horizonHazeColor = 0xFF3E526B.toInt()
            )
            isHot && !isNight -> CelestialLight(
                xFraction = 0.78f, yFraction = 0.16f, isNight = false, isWarm = true,
                glowColor = 0xFFFFC56B.toInt(),
                cloudLitColor = 0xFFFFE6BF.toInt(),
                cloudShadowColor = 0xFFC29067.toInt(),
                ridgeFarColor = 0xFF9E7B64.toInt(),
                ridgeMidColor = 0xFF705344.toInt(),
                ridgeNearColor = 0xFF493329.toInt(),
                groundReflectionColor = 0xFFFFCE78.toInt(),
                horizonHazeColor = 0xFFEBB880.toInt()
            )
            isDawn -> CelestialLight(
                xFraction = sunX, yFraction = sunY, isNight = false, isWarm = true,
                glowColor = 0xFFFFC49A.toInt(),
                cloudLitColor = 0xFFFFD1B5.toInt(),
                cloudShadowColor = 0xFF6B4C72.toInt(),
                ridgeFarColor = 0xFF63486E.toInt(),
                ridgeMidColor = 0xFF423254.toInt(),
                ridgeNearColor = 0xFF281F38.toInt(),
                groundReflectionColor = 0xFFFFC28E.toInt(),
                horizonHazeColor = 0xFFF2AA8A.toInt()
            )
            isDusk -> CelestialLight(
                xFraction = sunX, yFraction = sunY, isNight = false, isWarm = true,
                glowColor = 0xFFFFA572.toInt(),
                cloudLitColor = 0xFFFFB68C.toInt(),
                cloudShadowColor = 0xFF52355B.toInt(),
                ridgeFarColor = 0xFF4E345A.toInt(),
                ridgeMidColor = 0xFF342242.toInt(),
                ridgeNearColor = 0xFF1E152B.toInt(),
                groundReflectionColor = 0xFFFFA66B.toInt(),
                horizonHazeColor = 0xFFEA8E6C.toInt()
            )
            isNight -> CelestialLight(
                xFraction = sunX, yFraction = sunY, isNight = true, isWarm = false,
                glowColor = 0xFFDCE8FF.toInt(),
                cloudLitColor = 0xFF4A628A.toInt(),
                cloudShadowColor = 0xFF16213A.toInt(),
                ridgeFarColor = 0xFF16223D.toInt(),
                ridgeMidColor = 0xFF0E172C.toInt(),
                ridgeNearColor = 0xFF080E1C.toInt(),
                groundReflectionColor = 0xFFC5DCFA.toInt(),
                horizonHazeColor = 0xFF24375C.toInt()
            )
            isSnow || isCold -> CelestialLight(
                xFraction = 0.72f, yFraction = 0.17f, isNight = false, isWarm = false,
                glowColor = 0xFFF2F8FF.toInt(),
                cloudLitColor = 0xFFF4F8FC.toInt(),
                cloudShadowColor = 0xFF7B95AE.toInt(),
                ridgeFarColor = 0xFF7E99B4.toInt(),
                ridgeMidColor = 0xFF5A748E.toInt(),
                ridgeNearColor = 0xFF3C536A.toInt(),
                groundReflectionColor = 0xFFE6F3FF.toInt(),
                horizonHazeColor = 0xFFBFD4E8.toInt()
            )
            isRain -> CelestialLight(
                xFraction = 0.65f, yFraction = 0.18f, isNight = false, isWarm = false,
                glowColor = 0xFFBDD3E8.toInt(),
                cloudLitColor = 0xFF889FB5.toInt(),
                cloudShadowColor = 0xFF304257.toInt(),
                ridgeFarColor = 0xFF374C63.toInt(),
                ridgeMidColor = 0xFF253548.toInt(),
                ridgeNearColor = 0xFF172230.toInt(),
                groundReflectionColor = 0xFFACCBE6.toInt(),
                horizonHazeColor = 0xFF6B839C.toInt()
            )
            scene.kind == SceneKind.FOG -> CelestialLight(
                xFraction = 0.56f, yFraction = 0.24f, isNight = false, isWarm = false,
                glowColor = 0xFFE4ECF2.toInt(),
                cloudLitColor = 0xFFDFE7EE.toInt(),
                cloudShadowColor = 0xFF7F8F9E.toInt(),
                ridgeFarColor = 0xFF81919F.toInt(),
                ridgeMidColor = 0xFF647584.toInt(),
                ridgeNearColor = 0xFF475766.toInt(),
                groundReflectionColor = 0xFFD9E6F0.toInt(),
                horizonHazeColor = 0xFFB8C7D4.toInt()
            )
            scene.kind == SceneKind.CLOUDY -> CelestialLight(
                xFraction = 0.78f, yFraction = 0.16f, isNight = false, isWarm = false,
                glowColor = 0xFFFFEDC2.toInt(),
                cloudLitColor = 0xFFF2F6FA.toInt(),
                cloudShadowColor = 0xFF6E849C.toInt(),
                ridgeFarColor = 0xFF56708A.toInt(),
                ridgeMidColor = 0xFF3D536B.toInt(),
                ridgeNearColor = 0xFF28394C.toInt(),
                groundReflectionColor = 0xFFDCEBF7.toInt(),
                horizonHazeColor = 0xFF9EB4C9.toInt()
            )
            else -> CelestialLight(
                xFraction = sunX, yFraction = sunY, isNight = false, isWarm = true,
                glowColor = 0xFFFFE7A3.toInt(),
                cloudLitColor = 0xFFFFFFFF.toInt(),
                cloudShadowColor = 0xFF7FA3C9.toInt(),
                ridgeFarColor = 0xFF4B7CAE.toInt(),
                ridgeMidColor = 0xFF2F5B88.toInt(),
                ridgeNearColor = 0xFF1E3E61.toInt(),
                groundReflectionColor = 0xFFFFE9AE.toInt(),
                horizonHazeColor = 0xFFBCE0FA.toInt()
            )
        }
    }
}

/**
 * Rendu des éléments célestes et paysagers haut de gamme (niveau fond d'écran Samsung) :
 * - soleil avec couronne douce et rayons crépusculaires subtils
 * - lune avec lumière cendrée et cratères discrets
 * - voie lactée discrète et étoiles à température de couleur variée + scintillement
 * - nuages volumétriques multicouches à bords flous éclairés directionnellement
 * - horizon en couches de collines / silhouette urbaine très douce
 * - sol / eau réfléchissants et brume d'éclaboussures
 */
class AtmosphericSceneDrawer(private val textures: AtmosphericTextures) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratchRect = RectF()
    private val scratchPath = Path()
    private val dstOutXfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

    fun drawMilkyWay(
        canvas: Canvas,
        width: Float,
        height: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val save = canvas.save()
        try {
            canvas.rotate(-26f, width * 0.45f, height * 0.24f)
            // Voile galactique très doux et étiré
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = width * 0.45f, cy = height * 0.22f,
                radiusX = width * 0.72f, radiusY = height * 0.14f,
                colorRgb = 0xFF8CA8E8.toInt(), alpha = 0.11f * alpha
            )
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = width * 0.36f, cy = height * 0.20f,
                radiusX = width * 0.38f, radiusY = height * 0.09f,
                colorRgb = 0xFFB8C6FF.toInt(), alpha = 0.09f * alpha
            )
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = width * 0.56f, cy = height * 0.25f,
                radiusX = width * 0.32f, radiusY = height * 0.075f,
                colorRgb = 0xFFE3C8F5.toInt(), alpha = 0.07f * alpha
            )
            // Poussière stellaire fine le long de la bande
            fillPaint.resetFill()
            val rng = Random(4207)
            for (i in 0 until 44) {
                val u = rng.nextFloat() * 1.1f - 0.05f
                val spread = (rng.nextFloat() + rng.nextFloat() - 1f) * height * 0.065f
                val sx = u * width
                val sy = height * 0.22f + spread
                val sr = 0.6f + rng.nextFloat() * 1.1f
                fillPaint.color = applyAlpha(0xFFEAF0FF.toInt(), (0.14f + rng.nextFloat() * 0.24f) * alpha)
                canvas.drawCircle(sx, sy, sr, fillPaint)
            }
        } finally {
            canvas.restoreToCount(save)
            fillPaint.resetFill()
        }
    }

    fun drawStarsRich(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        time: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        fillPaint.resetFill()
        strokePaint.resetStroke(1.0f)
        for (i in engine.stars.indices) {
            val star = engine.stars[i]
            val sx = star.x * width
            val sy = star.y * height
            val twinkle = 0.38f + 0.62f * ((sin(time * star.speed + star.phase) + 1f) * 0.5f)
            val tint = when (i % 7) {
                0 -> 0xFFB8D6FF.toInt() // étoile bleutée chaude
                1 -> 0xFFFFE6C2.toInt() // étoile ambrée douce
                else -> 0xFFFFFFFF.toInt()
            }
            val starAlpha = twinkle * alpha * (0.45f + (star.radius / 3.0f) * 0.50f)

            if (star.radius >= 2.1f) {
                // Halo doux et discrète croix de diffraction sur les étoiles brillantes
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = sx, cy = sy,
                    radiusX = star.radius * 3.8f, radiusY = star.radius * 3.8f,
                    colorRgb = tint, alpha = starAlpha * 0.42f
                )
                val flareLen = star.radius * (2.6f + twinkle * 1.6f)
                strokePaint.color = applyAlpha(tint, starAlpha * 0.48f)
                strokePaint.strokeWidth = 0.9f
                canvas.drawLine(sx - flareLen, sy, sx + flareLen, sy, strokePaint)
                canvas.drawLine(sx, sy - flareLen, sx, sy + flareLen, strokePaint)
            }
            fillPaint.color = applyAlpha(tint, starAlpha)
            canvas.drawCircle(sx, sy, star.radius * 0.85f, fillPaint)
        }
        fillPaint.resetFill()
        strokePaint.resetStroke()
    }

    fun drawSunPremium(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        minDim: Float,
        time: Float,
        alpha: Float,
        warmColor: Int,
        sizeFactor: Float,
        showCrepuscularRays: Boolean
    ) {
        if (alpha <= 0.01f) return
        val pulse = 1f + sin(time * 0.65f) * 0.035f
        val baseRadius = minDim * 0.088f * sizeFactor

        // 1. Halo atmosphérique très large et soyeux (Mie scattering)
        textures.drawTintedPuff(
            canvas, puffPaint, scratchRect,
            cx = cx, cy = cy,
            radiusX = baseRadius * 5.8f * pulse,
            radiusY = baseRadius * 5.8f * pulse,
            colorRgb = warmColor,
            alpha = 0.30f * alpha
        )
        textures.drawTintedPuff(
            canvas, puffPaint, scratchRect,
            cx = cx, cy = cy,
            radiusX = baseRadius * 3.1f * pulse,
            radiusY = baseRadius * 3.1f * pulse,
            colorRgb = 0xFFFFEFC4.toInt(),
            alpha = 0.38f * alpha
        )

        // 2. Rayons subtils (plus présents à l'aube et au crépuscule)
        val rayStrength = if (showCrepuscularRays) 0.16f else 0.085f
        val rayCount = if (showCrepuscularRays) 10 else 8
        fillPaint.resetFill()
        for (i in 0 until rayCount) {
            val angle = (i * (2.0 * PI / rayCount)) + time * 0.018 + (if (showCrepuscularRays) 0.15 else 0.0)
            val halfSpread = if (i % 2 == 0) 0.085 else 0.048
            val innerR = baseRadius * 0.92f
            val outerR = baseRadius * (if (showCrepuscularRays) 4.8f else 3.1f) *
                (0.88f + 0.16f * sin(time * 0.4f + i * 1.3f))
            scratchPath.reset()
            scratchPath.moveTo(
                cx + cos(angle - halfSpread * 0.4).toFloat() * innerR,
                cy + sin(angle - halfSpread * 0.4).toFloat() * innerR
            )
            scratchPath.lineTo(
                cx + cos(angle - halfSpread).toFloat() * outerR,
                cy + sin(angle - halfSpread).toFloat() * outerR
            )
            scratchPath.lineTo(
                cx + cos(angle + halfSpread).toFloat() * outerR,
                cy + sin(angle + halfSpread).toFloat() * outerR
            )
            scratchPath.lineTo(
                cx + cos(angle + halfSpread * 0.4).toFloat() * innerR,
                cy + sin(angle + halfSpread * 0.4).toFloat() * innerR
            )
            scratchPath.close()
            fillPaint.shader = RadialGradient(
                cx, cy, outerR,
                intArrayOf(
                    applyAlpha(0xFFFFF4D2.toInt(), rayStrength * alpha),
                    applyAlpha(warmColor, rayStrength * 0.35f * alpha),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.15f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(scratchPath, fillPaint)
        }
        fillPaint.resetFill()

        // 3. Couronne serrée + disque net photosphère
        val coreR = baseRadius * 0.72f
        fillPaint.shader = RadialGradient(
            cx, cy, coreR * 1.48f,
            intArrayOf(
                applyAlpha(0xFFFFFFFF.toInt(), 0.98f * alpha),
                applyAlpha(0xFFFFF7DC.toInt(), 0.95f * alpha),
                applyAlpha(warmColor, 0.55f * alpha),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.58f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 1.48f, fillPaint)
        fillPaint.resetFill()
    }

    fun drawMoonPremium(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        // Halo lunaire nacré large
        textures.drawTintedPuff(
            canvas, puffPaint, scratchRect,
            cx = cx, cy = cy,
            radiusX = radius * 4.4f, radiusY = radius * 4.4f,
            colorRgb = 0xFFBCD3FA.toInt(), alpha = 0.22f * alpha
        )
        textures.drawTintedPuff(
            canvas, puffPaint, scratchRect,
            cx = cx, cy = cy,
            radiusX = radius * 2.1f, radiusY = radius * 2.1f,
            colorRgb = 0xFFEAF2FF.toInt(), alpha = 0.26f * alpha
        )

        // Lumière cendrée (face dans l'ombre faiblement éclairée par le reflet de la Terre)
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFF425575.toInt(), 0.30f * alpha)
        canvas.drawCircle(cx, cy, radius * 0.98f, fillPaint)

        // Croissant découpé proprement en calque local avec cratères discrets
        val pad = radius * 1.4f
        val layer = canvas.saveLayer(cx - pad, cy - pad, cx + pad, cy + pad, null)
        try {
            fillPaint.resetFill()
            fillPaint.shader = RadialGradient(
                cx - radius * 0.28f, cy + radius * 0.16f, radius * 1.5f,
                intArrayOf(
                    applyAlpha(0xFFF9FBFF.toInt(), 0.96f * alpha),
                    applyAlpha(0xFFE1EAF7.toInt(), 0.90f * alpha),
                    applyAlpha(0xFFC0CEE3.toInt(), 0.84f * alpha)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, fillPaint)
            fillPaint.resetFill()

            // Cratères lunaires très discrets côté éclairé
            val craters = arrayOf(
                floatArrayOf(-0.42f, -0.18f, 0.16f),
                floatArrayOf(-0.56f, 0.24f, 0.12f),
                floatArrayOf(-0.24f, 0.48f, 0.18f),
                floatArrayOf(-0.18f, -0.52f, 0.10f),
                floatArrayOf(-0.48f, 0.04f, 0.08f)
            )
            for (c in craters) {
                fillPaint.color = applyAlpha(0xFF9AAEC9.toInt(), 0.24f * alpha)
                canvas.drawCircle(cx + c[0] * radius, cy + c[1] * radius, c[2] * radius, fillPaint)
            }

            // Découpe de la phase croissante (DST_OUT strictement dans le calque local)
            fillPaint.xfermode = dstOutXfermode
            fillPaint.color = Color.BLACK
            canvas.drawCircle(cx + radius * 0.36f, cy - radius * 0.20f, radius * 0.88f, fillPaint)
        } finally {
            fillPaint.resetFill()
            canvas.restoreToCount(layer)
        }
    }

    /**
     * Nuages volumétriques multicouches à bords flous, éclairés sur le dessus et ombrés dessous
     * selon la direction du soleil ou de la lune ([light]).
     */
    fun drawVolumetricClouds(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        coverage: Float,
        light: CelestialLight,
        alpha: Float,
        particleScale: Float,
        isStormy: Boolean
    ) {
        if (alpha <= 0.01f) return
        val scaledCoverage = (coverage * (0.68f + particleScale * 0.32f)).coerceIn(0.22f, 1f)
        val activeClouds = (engine.clouds.size * scaledCoverage).toInt().coerceAtLeast(3)

        // Déformation douce et cohérente par le vent (partagée avec ParticleEngine.cloudHalfWidthNorm)
        val stretch = engine.windStretchFactor.coerceIn(0f, 1f)
        val dirSign = if (engine.windDirX >= 0f) 1f else -1f
        val stretchX = ParticleEngine.cloudStretchX(stretch)
        val flattenY = ParticleEngine.cloudFlattenY(stretch)
        val time = engine.elapsedSeconds
        val gustBoost = engine.gustFactor.coerceIn(0f, 1f)
        val shearRatio = ParticleEngine.cloudShearRatio(stretch, gustBoost)

        // Dessine du plan le plus éloigné (0) au plus proche (2) pour la parallaxe
        for (targetLayer in 0..2) {
            val layerOpacity = when (targetLayer) {
                0 -> if (isStormy) 0.44f else 0.34f
                1 -> if (isStormy) 0.58f else 0.46f
                else -> if (isStormy) 0.70f else 0.54f
            }
            val baseFactor = ParticleEngine.cloudBaseWidthFactor(targetLayer)
            for (i in 0 until activeClouds) {
                val cloud = engine.clouds[i]
                if (cloud.layer != targetLayer) continue

                val cx = cloud.x * width
                val cy = cloud.y * height
                val rawWidth = width * baseFactor * cloud.scale
                val baseW = rawWidth * stretchX
                val baseH = rawWidth * 0.30f * flattenY
                val cloudAlpha = (layerOpacity * cloud.alphaFactor * alpha).coerceIn(0f, 0.90f)

                // Ignore les nuages totalement hors écran (même géométrie que ParticleEngine)
                val halfPx = ParticleEngine.cloudHalfWidthNorm(cloud, stretch, gustBoost) * width
                if (cx + halfPx < 0f || cx - halfPx > width) continue

                // Cisaillement mesuré pour incliner la masse sans jamais détacher les volutes
                val shearX = dirSign * baseW * shearRatio

                // Dérive de lumière bornée pour rester strictement dans cloudHalfWidthNorm
                val lightOffsetX = (((light.xFraction * width - cx) / width).coerceIn(-0.6f, 0.6f) * 0.05f * baseW)
                    .coerceIn(-0.03f * baseW, 0.03f * baseW)

                val shadowColor = light.cloudShadowColor
                val midColor = blendColor(shadowColor, light.cloudLitColor, if (isStormy) 0.36f else 0.62f)
                val trailColor = blendColor(shadowColor, light.cloudLitColor, if (isStormy) 0.30f else 0.50f)

                // Passe 0a : halo atmosphérique très large pour dissoudre totalement le nuage dans le ciel
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx, cy = cy + baseH * 0.04f,
                    radiusX = baseW * 0.68f, radiusY = baseH * 0.80f,
                    colorRgb = midColor, alpha = cloudAlpha * 0.24f
                )

                // Passe 0b : volutes organiques fondues (aucune pointe fine ni barre rigide)
                if (stretch > 0.08f) {
                    val wispFade = ((stretch - 0.08f) / 0.28f).coerceIn(0f, 1f)
                    val smoothWisp = wispFade * wispFade * (3f - 2f * wispFade)
                    val wispAlpha = cloudAlpha * smoothWisp * (0.28f + stretch * 0.24f).coerceAtMost(0.52f)
                    val flutter = sin(time * (1.8f + stretch * 2.0f) + i * 1.9f)

                    // Trainée amont ample et arrondie (opposée au sens du vent)
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx - dirSign * baseW * (0.34f + stretch * 0.12f),
                        cy = cy + baseH * (0.04f + 0.035f * flutter),
                        radiusX = baseW * (0.28f + stretch * 0.09f),
                        radiusY = baseH * (0.44f - stretch * 0.06f),
                        colorRgb = trailColor, alpha = wispAlpha * 0.72f
                    )
                    // Mèche secondaire supérieure soudée au corps du nuage
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx - dirSign * baseW * (0.24f + stretch * 0.12f) + shearX * 0.45f,
                        cy = cy - baseH * (0.16f + 0.03f * flutter),
                        radiusX = baseW * (0.24f + stretch * 0.08f),
                        radiusY = baseH * (0.36f - stretch * 0.04f),
                        colorRgb = light.cloudLitColor, alpha = wispAlpha * 0.48f
                    )
                    // Volute aval progressive (vers où le vent pousse)
                    if (stretch > 0.25f) {
                        val leadFade = ((stretch - 0.25f) / 0.30f).coerceIn(0f, 1f)
                        val smoothLead = leadFade * leadFade * (3f - 2f * leadFade)
                        textures.drawTintedPuff(
                            canvas, puffPaint, scratchRect,
                            cx = cx + dirSign * baseW * (0.30f + stretch * 0.10f) + shearX * 0.45f,
                            cy = cy - baseH * (0.02f - 0.03f * flutter),
                            radiusX = baseW * (0.24f + stretch * 0.08f),
                            radiusY = baseH * (0.36f - stretch * 0.04f),
                            colorRgb = trailColor, alpha = wispAlpha * smoothLead * 0.56f
                        )
                    }
                }

                // Passe 1 : corps ombré (dessous du nuage, légèrement en retrait sous le cisaillement)
                val shadowShift = -shearX * 0.28f
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + shadowShift - lightOffsetX * 0.35f, cy = cy + baseH * 0.20f,
                    radiusX = baseW * 0.54f, radiusY = baseH * 0.64f,
                    colorRgb = shadowColor, alpha = cloudAlpha * 0.80f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + shadowShift - baseW * 0.24f, cy = cy + baseH * 0.22f,
                    radiusX = baseW * 0.38f, radiusY = baseH * 0.52f,
                    colorRgb = shadowColor, alpha = cloudAlpha * 0.66f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + shadowShift + baseW * 0.24f, cy = cy + baseH * 0.22f,
                    radiusX = baseW * 0.38f, radiusY = baseH * 0.54f,
                    colorRgb = shadowColor, alpha = cloudAlpha * 0.68f
                )

                // Passe 2 : volume principal intermédiaire (mélange doux, solidaire du corps)
                val midShift = shearX * 0.18f
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + midShift - baseW * 0.20f, cy = cy - baseH * 0.02f,
                    radiusX = baseW * 0.34f, radiusY = baseH * 0.58f,
                    colorRgb = midColor, alpha = cloudAlpha * 0.78f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + midShift + baseW * 0.03f, cy = cy - baseH * 0.12f,
                    radiusX = baseW * 0.38f, radiusY = baseH * 0.68f,
                    colorRgb = midColor, alpha = cloudAlpha * 0.84f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + midShift + baseW * 0.23f, cy = cy + baseH * 0.02f,
                    radiusX = baseW * 0.32f, radiusY = baseH * 0.54f,
                    colorRgb = midColor, alpha = cloudAlpha * 0.74f
                )

                // Passe 3 : crête éclairée sur le dessus par le soleil ou la lune
                val rimAlpha = cloudAlpha * (if (isStormy) 0.34f else if (light.isNight) 0.42f else 0.70f)
                val rimShift = shearX * 0.45f
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + rimShift + lightOffsetX * 0.55f - baseW * 0.14f, cy = cy - baseH * 0.16f,
                    radiusX = baseW * 0.28f, radiusY = baseH * 0.44f,
                    colorRgb = light.cloudLitColor, alpha = rimAlpha * 0.78f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + rimShift + lightOffsetX * 0.70f + baseW * 0.05f, cy = cy - baseH * 0.24f,
                    radiusX = baseW * 0.32f, radiusY = baseH * 0.48f,
                    colorRgb = light.cloudLitColor, alpha = rimAlpha * 0.94f
                )
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx + rimShift + lightOffsetX * 0.55f + baseW * 0.21f, cy = cy - baseH * 0.12f,
                    radiusX = baseW * 0.25f, radiusY = baseH * 0.38f,
                    colorRgb = light.cloudLitColor, alpha = rimAlpha * 0.68f
                )
            }
        }
    }

    /**
     * Horizon en couches douces (collines lointaines, crête intermédiaire + silhouette urbaine
     * très floue en fond) donnant une vraie profondeur photographique à toutes les scènes.
     */
    fun drawHorizonLandscape(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        light: CelestialLight,
        time: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val isSnow = scene.kind == SceneKind.SNOW ||
            scene.variant == WeatherVariant.HOAR_FROST ||
            scene.variant == WeatherVariant.HARD_FROST ||
            scene.variant == WeatherVariant.COLD_WAVE
        val isWet = scene.kind == SceneKind.RAIN ||
            scene.kind == SceneKind.HEAVY_SHOWERS ||
            scene.kind == SceneKind.THUNDERSTORM ||
            scene.kind == SceneKind.HAIL

        val farY = height * 0.795f
        val midY = height * 0.848f
        val nearY = height * 0.898f

        // 1. Brume atmosphérique de séparation ciel / horizon (module selon humidité et visibilité)
        val humidityBoost = ((scene.relativeHumidity ?: 55) - 45).coerceAtLeast(0) / 55f
        val visBoost = scene.visibilityMeters?.let { vis ->
            when {
                vis < 1500.0 -> 0.35f
                vis < 5000.0 -> 0.20f
                vis < 10000.0 -> 0.10f
                else -> 0f
            }
        } ?: 0f
        val hazeAlpha = (0.18f + humidityBoost * 0.16f + visBoost).coerceIn(0.14f, 0.56f) * alpha
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, farY - height * 0.14f, 0f, nearY + height * 0.04f,
            intArrayOf(
                Color.TRANSPARENT,
                applyAlpha(light.horizonHazeColor, hazeAlpha),
                applyAlpha(light.horizonHazeColor, hazeAlpha * 0.55f),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, farY - height * 0.14f, width, nearY + height * 0.04f, fillPaint)
        fillPaint.resetFill()

        // 2. Crête lointaine douce (montagnes/collines)
        drawRidge(
            canvas, width, height, farY,
            amp1 = height * 0.036f, amp2 = height * 0.018f, phase = 0.6f,
            topColor = light.ridgeFarColor,
            bottomColor = blendColor(light.ridgeFarColor, light.ridgeMidColor, 0.5f),
            alpha = alpha * 0.58f
        )

        // 3. Silhouette de ville très douce et distante dans la vallée
        drawDistantSoftSkyline(
            canvas, width, height, midY + height * 0.008f,
            color = blendColor(light.ridgeFarColor, light.ridgeMidColor, 0.65f),
            windowGlow = light.isNight || scene.timeOfDay == TimeOfDay.DUSK,
            alpha = alpha * 0.34f
        )

        // 4. Colline intermédiaire
        drawRidge(
            canvas, width, height, midY,
            amp1 = height * 0.025f, amp2 = height * 0.012f, phase = 2.4f,
            topColor = if (isSnow) blendColor(light.ridgeMidColor, 0xFFE6F0FA.toInt(), 0.35f) else light.ridgeMidColor,
            bottomColor = light.ridgeNearColor,
            alpha = alpha * 0.72f
        )

        // 5. Sol premier plan (adapté : mouillé brillant, enneigé, sec ou neutre)
        drawRidge(
            canvas, width, height, nearY,
            amp1 = height * 0.014f, amp2 = height * 0.007f, phase = 4.1f,
            topColor = when {
                isSnow -> blendColor(light.ridgeNearColor, 0xFFDCEBF7.toInt(), 0.45f)
                isWet -> blendColor(light.ridgeNearColor, 0xFF28425E.toInt(), 0.35f)
                else -> light.ridgeNearColor
            },
            bottomColor = blendColor(light.ridgeNearColor, Color.BLACK, 0.35f),
            alpha = alpha * 0.88f
        )

        // 6. Reflets lumineux du soleil / de la lune sur le sol mouillé ou les nappes d'eau
        if (isWet || scene.kind == SceneKind.CLEAR_DAWN_DUSK || scene.kind == SceneKind.CLEAR_NIGHT) {
            val shimmerStrength = when {
                isWet -> 0.28f
                scene.kind == SceneKind.CLEAR_DAWN_DUSK -> 0.16f
                else -> 0.11f
            }
            drawGroundLightReflection(
                canvas = canvas,
                width = width,
                height = height,
                topY = nearY + height * 0.005f,
                lightXFraction = light.xFraction,
                reflectionColor = light.groundReflectionColor,
                time = time,
                alpha = alpha * shimmerStrength
            )
        }

        // 7. Légère brume d'éclaboussure et vaguelettes fines sous la pluie
        if (isWet) {
            val intensity = when (scene.kind) {
                SceneKind.HEAVY_SHOWERS, SceneKind.THUNDERSTORM, SceneKind.HAIL -> 1.0f
                else -> 0.45f + scene.intensity * 0.18f
            }
            drawRainGroundMistAndRipples(
                canvas = canvas,
                width = width,
                height = height,
                groundY = nearY + height * 0.012f,
                time = time,
                intensity = intensity,
                color = light.groundReflectionColor,
                alpha = alpha
            )
        }
    }

    private fun drawRidge(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        topColor: Int,
        bottomColor: Int,
        alpha: Float
    ) {
        scratchPath.reset()
        scratchPath.moveTo(0f, height)
        val steps = 28
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = t * width
            val y = baseY -
                sin(t * PI.toFloat() * 1.65f + phase) * amp1 -
                sin(t * PI.toFloat() * 3.8f + phase * 1.9f) * amp2
            scratchPath.lineTo(x, y)
        }
        scratchPath.lineTo(width, height)
        scratchPath.close()
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, baseY - amp1 - amp2, 0f, height,
            intArrayOf(applyAlpha(topColor, alpha), applyAlpha(bottomColor, alpha)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(scratchPath, fillPaint)
        fillPaint.resetFill()
    }

    private fun drawDistantSoftSkyline(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        color: Int,
        windowGlow: Boolean,
        alpha: Float
    ) {
        val buildings = floatArrayOf(
            0.06f, 0.025f, 0.032f,
            0.10f, 0.030f, 0.045f,
            0.15f, 0.022f, 0.028f,
            0.22f, 0.038f, 0.052f,
            0.27f, 0.024f, 0.036f,
            0.33f, 0.028f, 0.026f,
            0.62f, 0.026f, 0.030f,
            0.67f, 0.034f, 0.048f,
            0.73f, 0.022f, 0.038f,
            0.78f, 0.036f, 0.055f,
            0.84f, 0.026f, 0.034f,
            0.90f, 0.030f, 0.026f
        )
        fillPaint.resetFill()
        var idx = 0
        while (idx + 2 < buildings.size) {
            val bx = buildings[idx] * width
            val bw = buildings[idx + 1] * width
            val bh = buildings[idx + 2] * height
            // Effet très doux : halo flou derrière + silhouette amortie
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = bx + bw * 0.5f, cy = baseY - bh * 0.35f,
                radiusX = bw * 1.15f, radiusY = bh * 0.85f,
                colorRgb = color, alpha = alpha * 0.65f
            )
            fillPaint.color = applyAlpha(color, alpha * 0.55f)
            scratchRect.set(bx, baseY - bh, bx + bw, baseY + height * 0.04f)
            canvas.drawRoundRect(scratchRect, 4f, 4f, fillPaint)
            if (windowGlow) {
                fillPaint.color = applyAlpha(0xFFFFD9A0.toInt(), alpha * 0.50f)
                canvas.drawCircle(bx + bw * 0.35f, baseY - bh * 0.65f, 1.3f, fillPaint)
                canvas.drawCircle(bx + bw * 0.68f, baseY - bh * 0.42f, 1.2f, fillPaint)
            }
            idx += 3
        }
        fillPaint.resetFill()
    }

    private fun drawGroundLightReflection(
        canvas: Canvas,
        width: Float,
        height: Float,
        topY: Float,
        lightXFraction: Float,
        reflectionColor: Int,
        time: Float,
        alpha: Float
    ) {
        val cx = lightXFraction * width
        textures.drawTintedPuff(
            canvas, puffPaint, scratchRect,
            cx = cx, cy = topY + (height - topY) * 0.35f,
            radiusX = width * 0.30f, radiusY = (height - topY) * 0.90f,
            colorRgb = reflectionColor, alpha = alpha * 0.72f
        )
        strokePaint.resetStroke(1.8f)
        for (i in 0 until 8) {
            val depth = (i + 1) / 9f
            val y = topY + (height - topY) * depth
            val shimmer = 0.45f + 0.55f * sin(time * 2.0f + i * 1.9f)
            val segW = width * (0.04f + depth * 0.14f) * (0.7f + 0.3f * shimmer)
            val jitterX = sin(time * 0.9f + i * 2.3f) * width * 0.025f
            strokePaint.color = applyAlpha(reflectionColor, alpha * shimmer * 0.85f)
            canvas.drawLine(cx - segW * 0.5f + jitterX, y, cx + segW * 0.5f + jitterX, y, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawRainGroundMistAndRipples(
        canvas: Canvas,
        width: Float,
        height: Float,
        groundY: Float,
        time: Float,
        intensity: Float,
        color: Int,
        alpha: Float
    ) {
        // Brume basse d'éclaboussures
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, groundY - height * 0.055f, 0f, height,
            intArrayOf(
                Color.TRANSPARENT,
                applyAlpha(color, 0.16f * intensity * alpha),
                applyAlpha(color, 0.06f * intensity * alpha)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, groundY - height * 0.055f, width, height, fillPaint)
        fillPaint.resetFill()

        // Petites ondelettes elliptiques éphémères (éclaboussures au sol)
        strokePaint.resetStroke(1.2f)
        val rippleCount = (5 + (intensity * 7).toInt()).coerceAtMost(12)
        for (i in 0 until rippleCount) {
            val cycle = ((time * (0.95f + (i % 3) * 0.25f) + i * 0.37f) % 1f)
            val rx = width * (0.008f + cycle * 0.028f)
            val ry = rx * 0.28f
            val cx = (((i * 37 + 13) % 94) + 3) / 100f * width
            val cy = groundY + ((i * 23) % 100) / 100f * (height - groundY) * 0.85f
            val fade = (1f - cycle) * intensity * 0.42f * alpha
            strokePaint.color = applyAlpha(0xFFE4F4FF.toInt(), fade)
            scratchRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            canvas.drawOval(scratchRect, strokePaint)
        }
        strokePaint.resetStroke()
    }

    /**
     * Vignettage photographique ultra-léger + micro-grain imperceptible qui supprime
     * les bandes de dégradé sur les écrans OLED sans alourdir la scène.
     */
    fun drawAtmosphericFinish(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        forWallpaper: Boolean
    ) {
        val vignetteAlpha = if (forWallpaper) 0.16f else 0.13f
        val maxR = min(width, height) * 0.96f
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            width * 0.5f, height * 0.42f, maxR * 1.18f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                applyAlpha(Color.BLACK, vignetteAlpha)
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()

        // Grain quasi invisible anti-banding
        grainPaint.shader = textures.grainShader
        grainPaint.alpha = if (scene.timeOfDay == TimeOfDay.NIGHT) 90 else 65
        canvas.drawRect(0f, 0f, width, height, grainPaint)
        grainPaint.shader = null
    }

    fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt()
        return Color.rgb(r, g, b)
    }
}
