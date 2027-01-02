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
import com.example.model.CloudLayers
import com.example.model.ForcedNightStyle
import com.example.model.MoonInfo
import com.example.model.NightSkyResolver
import com.example.model.PrecipitationScale
import com.example.model.ReliefType
import com.example.model.ResolvedScenePalette
import com.example.model.SceneBrightnessResolver
import com.example.model.SceneKind
import com.example.model.SeasonVisuals
import com.example.model.TimeOfDay
import com.example.model.WallpaperPaletteResolver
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
        // Marge transparente généreuse sur les 4 bords (zéro couture horizontale lors du filtrage bilinéaire)
        val maxR = size * 0.435f
        val stopCount = 16
        val colors = IntArray(stopCount)
        val positions = FloatArray(stopCount)
        for (i in 0 until stopCount) {
            val t = i / (stopCount - 1f)
            // Pente nulle au centre et au bord (courbe cosinus adoucie) -> zéro contour d'ellipse / Mach band
            val cosine = (1f + cos(t * PI.toFloat())) * 0.5f
            val shaped = cosine.pow(1.65f)
            val a = if (i >= stopCount - 1) 0 else (shaped * 255f).toInt().coerceIn(0, 255)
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
    val horizonHazeColor: Int,
    val moonIllumination: Float = 0.35f
)

/**
 * Résout l'ensemble des teintes harmonieuses (lumière, ombres, crêtes d'horizon, brume)
 * à partir de la scène courante afin que ciel, nuages et sol forment un tableau cohérent.
 */
object SceneLightingResolver {

    fun resolve(scene: WeatherScene, activePalette: ResolvedScenePalette? = null): CelestialLight {
        val raw = resolveRaw(scene)
        val styled = when (scene.forcedNightStyle) {
            ForcedNightStyle.DEEP_DARK -> raw.copy(
                glowColor = WallpaperPaletteResolver.scaleBrightness(raw.glowColor, 0.56f),
                cloudLitColor = WallpaperPaletteResolver.scaleBrightness(raw.cloudLitColor, 0.36f),
                cloudShadowColor = WallpaperPaletteResolver.scaleBrightness(raw.cloudShadowColor, 0.28f),
                ridgeFarColor = WallpaperPaletteResolver.scaleBrightness(raw.ridgeFarColor, 0.34f),
                ridgeMidColor = WallpaperPaletteResolver.scaleBrightness(raw.ridgeMidColor, 0.28f),
                ridgeNearColor = WallpaperPaletteResolver.scaleBrightness(raw.ridgeNearColor, 0.22f),
                groundReflectionColor = WallpaperPaletteResolver.scaleBrightness(raw.groundReflectionColor, 0.42f),
                horizonHazeColor = WallpaperPaletteResolver.scaleBrightness(raw.horizonHazeColor, 0.32f),
                moonIllumination = raw.moonIllumination * 0.65f
            )
            ForcedNightStyle.SOFT_DEEP_BLUE -> raw.copy(
                glowColor = blendColorsStatic(raw.glowColor, 0xFF7EA2E0.toInt(), 0.28f),
                cloudLitColor = blendColorsStatic(raw.cloudLitColor, 0xFF3E5E96.toInt(), 0.38f),
                cloudShadowColor = blendColorsStatic(raw.cloudShadowColor, 0xFF142447.toInt(), 0.42f),
                ridgeFarColor = blendColorsStatic(raw.ridgeFarColor, 0xFF1D335E.toInt(), 0.42f),
                ridgeMidColor = blendColorsStatic(raw.ridgeMidColor, 0xFF132242.toInt(), 0.44f),
                ridgeNearColor = blendColorsStatic(raw.ridgeNearColor, 0xFF0B162D.toInt(), 0.46f),
                groundReflectionColor = blendColorsStatic(raw.groundReflectionColor, 0xFF6B93D6.toInt(), 0.35f),
                horizonHazeColor = blendColorsStatic(raw.horizonHazeColor, 0xFF213A69.toInt(), 0.42f)
            )
            else -> raw
        }
        val solarAdjusted = applySolarBrightnessToLight(styled, scene)
        val palette = activePalette ?: return solarAdjusted
        if (!palette.shouldTintScene) return solarAdjusted
        val isNight = solarAdjusted.isNight || scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null
        val isSnow = scene.kind == SceneKind.SNOW
        return solarAdjusted.copy(
            glowColor = WallpaperPaletteResolver.tintCloudColor(solarAdjusted.glowColor, palette, isNight, isSnow),
            cloudLitColor = WallpaperPaletteResolver.tintCloudColor(solarAdjusted.cloudLitColor, palette, isNight, isSnow),
            cloudShadowColor = WallpaperPaletteResolver.tintCloudColor(solarAdjusted.cloudShadowColor, palette, isNight, isSnow),
            ridgeFarColor = WallpaperPaletteResolver.tintRidgeColor(solarAdjusted.ridgeFarColor, palette, isNight),
            ridgeMidColor = WallpaperPaletteResolver.tintRidgeColor(solarAdjusted.ridgeMidColor, palette, isNight),
            ridgeNearColor = WallpaperPaletteResolver.tintRidgeColor(solarAdjusted.ridgeNearColor, palette, isNight),
            groundReflectionColor = WallpaperPaletteResolver.tintCloudColor(solarAdjusted.groundReflectionColor, palette, isNight, isSnow),
            horizonHazeColor = WallpaperPaletteResolver.tintRidgeColor(solarAdjusted.horizonHazeColor, palette, isNight)
        )
    }

    private fun applySolarBrightnessToLight(light: CelestialLight, scene: WeatherScene): CelestialLight {
        if (light.isNight || scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null) return light
        val b = SceneBrightnessResolver.resolve(scene)
        val factor = when {
            scene.kind == SceneKind.THUNDERSTORM || scene.kind == SceneKind.HAIL ->
                (0.88f + b.ambient * 0.22f).coerceIn(0.88f, 1.04f)
            b.fromRadiationData -> (1f + (b.ambient - 0.72f) * 0.36f).coerceIn(0.86f, 1.12f)
            else -> (1f + (b.ambient - 0.72f) * 0.22f).coerceIn(0.92f, 1.06f)
        }
        if (kotlin.math.abs(factor - 1f) < 0.015f) return light
        return light.copy(
            glowColor = WallpaperPaletteResolver.scaleBrightness(light.glowColor, factor),
            cloudLitColor = WallpaperPaletteResolver.scaleBrightness(light.cloudLitColor, factor),
            cloudShadowColor = WallpaperPaletteResolver.scaleBrightness(light.cloudShadowColor, factor),
            ridgeFarColor = WallpaperPaletteResolver.scaleBrightness(light.ridgeFarColor, factor),
            ridgeMidColor = WallpaperPaletteResolver.scaleBrightness(light.ridgeMidColor, factor),
            ridgeNearColor = WallpaperPaletteResolver.scaleBrightness(light.ridgeNearColor, factor),
            horizonHazeColor = WallpaperPaletteResolver.scaleBrightness(light.horizonHazeColor, factor)
        )
    }

    private fun resolveRaw(scene: WeatherScene): CelestialLight {
        val v = scene.variant
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        val isDawn = scene.timeOfDay == TimeOfDay.DAWN
        val isDusk = scene.timeOfDay == TimeOfDay.DUSK
        val moonIllum = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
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
        val isStorm = scene.kind == SceneKind.THUNDERSTORM || scene.kind == SceneKind.HAIL
        val isHeavyShowers = scene.kind == SceneKind.HEAVY_SHOWERS
        val isRain = scene.kind == SceneKind.RAIN

        val sunPos = scene.sunPosition
        val sunProgress = scene.sunProgress
        val sunX = when {
            isNight -> 0.76f
            sunPos?.skyArcProgress != null -> 0.12f + sunPos.skyArcProgress.coerceIn(0f, 1f) * 0.76f
            sunProgress != null -> 0.14f + sunProgress.coerceIn(0f, 1f) * 0.72f
            isDawn -> 0.24f
            isDusk -> 0.76f
            else -> 0.79f
        }
        val sunY = when {
            isNight -> 0.17f
            sunPos != null -> {
                if (!sunPos.isAboveHorizon) {
                    0.76f
                } else {
                    // Hauteur solaire réelle : 0° -> crête (0.68), 65°+ -> zénith haut (0.14)
                    val elevNorm = (sunPos.altitudeDeg / 65.0).coerceIn(0.0, 1.0).toFloat()
                    (0.68f - elevNorm * 0.54f).coerceIn(0.14f, 0.70f)
                }
            }
            sunProgress != null -> {
                val p = sunProgress.coerceIn(0f, 1f)
                val arc = sin(p * PI).toFloat()
                // Lever / coucher derrière la crête relevée (0.69) jusqu'au zénith (0.16)
                (0.68f - arc * 0.52f).coerceIn(0.16f, 0.70f)
            }
            isDawn -> 0.58f
            isDusk -> 0.60f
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
                xFraction = 0.45f, yFraction = 0.18f, isNight = isNight, isWarm = false,
                glowColor = 0xFFAEC7E6.toInt(),
                cloudLitColor = if (isNight) 0xFF4D6078.toInt() else 0xFF6A7E96.toInt(),
                cloudShadowColor = if (isNight) 0xFF16202F.toInt() else 0xFF2B3A4E.toInt(),
                ridgeFarColor = if (isNight) 0xFF1E2B3E.toInt() else 0xFF314359.toInt(),
                ridgeMidColor = if (isNight) 0xFF131C2B.toInt() else 0xFF223042.toInt(),
                ridgeNearColor = if (isNight) 0xFF0C121D.toInt() else 0xFF172230.toInt(),
                groundReflectionColor = 0xFF9AC0E8.toInt(),
                horizonHazeColor = 0xFF4E637B.toInt()
            )
            isHot && !isNight -> CelestialLight(
                xFraction = sunX, yFraction = sunY, isNight = false, isWarm = true,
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
            isNight -> {
                val lift = 0.25f + 0.75f * moonIllum
                CelestialLight(
                    xFraction = sunX, yFraction = sunY, isNight = true, isWarm = false,
                    glowColor = blendColorsStatic(0xFF566B8F.toInt(), 0xFFEAF2FF.toInt(), moonIllum),
                    cloudLitColor = blendColorsStatic(0xFF1F2B42.toInt(), 0xFF7B95BD.toInt(), moonIllum),
                    cloudShadowColor = blendColorsStatic(0xFF0A0F1D.toInt(), 0xFF1E2D4C.toInt(), moonIllum),
                    ridgeFarColor = blendColorsStatic(0xFF0A1020.toInt(), 0xFF283D66.toInt(), moonIllum),
                    ridgeMidColor = blendColorsStatic(0xFF060B16.toInt(), 0xFF1B2B4B.toInt(), moonIllum),
                    ridgeNearColor = blendColorsStatic(0xFF04070F.toInt(), 0xFF101C34.toInt(), moonIllum),
                    groundReflectionColor = blendColorsStatic(0xFF42597E.toInt(), 0xFFE4F0FF.toInt(), moonIllum),
                    horizonHazeColor = blendColorsStatic(0xFF0C1528.toInt(), 0xFF3E5A88.toInt(), moonIllum),
                    moonIllumination = lift
                )
            }
            isSnow || isCold -> CelestialLight(
                xFraction = sunX, yFraction = sunY.coerceAtMost(0.45f), isNight = false, isWarm = false,
                glowColor = 0xFFF2F8FF.toInt(),
                cloudLitColor = 0xFFF4F8FC.toInt(),
                cloudShadowColor = 0xFF7B95AE.toInt(),
                ridgeFarColor = 0xFF7E99B4.toInt(),
                ridgeMidColor = 0xFF5A748E.toInt(),
                ridgeNearColor = 0xFF3C536A.toInt(),
                groundReflectionColor = 0xFFE6F3FF.toInt(),
                horizonHazeColor = 0xFFBFD4E8.toInt()
            )
            isHeavyShowers -> CelestialLight(
                xFraction = sunX, yFraction = sunY.coerceAtMost(0.24f), isNight = false, isWarm = false,
                glowColor = 0xFFC5D4E2.toInt(),
                cloudLitColor = 0xFFA2B3C4.toInt(),
                cloudShadowColor = 0xFF56687C.toInt(),
                ridgeFarColor = 0xFF526679.toInt(),
                ridgeMidColor = 0xFF3D4F61.toInt(),
                ridgeNearColor = 0xFF2B3B4B.toInt(),
                groundReflectionColor = 0xFFB8CCE0.toInt(),
                horizonHazeColor = 0xFF8396A8.toInt()
            )
            isRain -> CelestialLight(
                xFraction = sunX, yFraction = sunY.coerceAtMost(0.24f), isNight = false, isWarm = false,
                glowColor = 0xFFDCE7F0.toInt(),
                cloudLitColor = 0xFFC8D4E0.toInt(),
                cloudShadowColor = 0xFF72869A.toInt(),
                ridgeFarColor = 0xFF6B8196.toInt(),
                ridgeMidColor = 0xFF52677B.toInt(),
                ridgeNearColor = 0xFF3C4F62.toInt(),
                groundReflectionColor = 0xFFCDE0F0.toInt(),
                horizonHazeColor = 0xFF9EB2C4.toInt()
            )
            scene.kind == SceneKind.FOG -> CelestialLight(
                xFraction = 0.56f, yFraction = 0.24f, isNight = false, isWarm = false,
                glowColor = 0xFFECF2F6.toInt(),
                cloudLitColor = 0xFFE6EDF2.toInt(),
                cloudShadowColor = 0xFF9AA9B6.toInt(),
                ridgeFarColor = 0xFF99A8B5.toInt(),
                ridgeMidColor = 0xFF7D8D9B.toInt(),
                ridgeNearColor = 0xFF60707E.toInt(),
                groundReflectionColor = 0xFFE4EEF5.toInt(),
                horizonHazeColor = 0xFFCAD6E0.toInt()
            )
            scene.kind == SceneKind.CLOUDY -> CelestialLight(
                xFraction = 0.78f, yFraction = 0.16f, isNight = false, isWarm = false,
                glowColor = 0xFFFFF1CE.toInt(),
                cloudLitColor = 0xFFF7FAFD.toInt(),
                cloudShadowColor = 0xFF8B9FB3.toInt(),
                ridgeFarColor = 0xFF728BA3.toInt(),
                ridgeMidColor = 0xFF566E85.toInt(),
                ridgeNearColor = 0xFF3E5266.toInt(),
                groundReflectionColor = 0xFFE5F0FA.toInt(),
                horizonHazeColor = 0xFFB8CADB.toInt()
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

    private fun blendColorsStatic(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        return Color.argb(255, r, g, bl)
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

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        isDither = true
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        isDither = true
    }
    private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isDither = true
    }
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratchRect = RectF()
    private val scratchPath = Path()
    private val clipRidgePath = Path()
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
                    applyAlpha(warmColor, 0f)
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
                applyAlpha(warmColor, 0f)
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
        alpha: Float,
        moonInfo: MoonInfo? = null
    ) {
        if (alpha <= 0.01f) return
        val norm = (moonInfo?.normalizedPhase ?: 0.14f).toDouble()
        val illum = (moonInfo?.illuminationFraction ?: 0.25f).coerceIn(0f, 1f)
        val litOnRight = moonInfo?.litOnRight ?: true
        val tiltDeg = if (moonInfo?.isSouthernHemisphere == true) 11f else -11f

        // 1. Halo lunaire nacré proportionnel à la phase réelle
        if (illum > 0.04f) {
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = cx, cy = cy,
                radiusX = radius * (3.2f + 2.4f * illum),
                radiusY = radius * (3.2f + 2.4f * illum),
                colorRgb = blendColor(0xFF9CB6DF.toInt(), 0xFFD9E9FF.toInt(), illum),
                alpha = (0.08f + 0.30f * illum) * alpha
            )
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = cx, cy = cy,
                radiusX = radius * (1.8f + 0.9f * illum),
                radiusY = radius * (1.8f + 0.9f * illum),
                colorRgb = 0xFFEAF3FF.toInt(),
                alpha = (0.10f + 0.32f * illum) * alpha
            )
        }

        val save = canvas.save()
        try {
            canvas.rotate(tiltDeg, cx, cy)

            // 2. Lumière cendrée (reflet Terre sur la face sombre, maximale sur fin croissant)
            val earthshineAlpha = NightSkyResolver.earthshineIntensity(illum) * alpha
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(0xFF42587D.toInt(), earthshineAlpha)
            canvas.drawCircle(cx, cy, radius * 0.985f, fillPaint)

            // Fin liseré sombre-bleuté sur nouvelle lune pour suggérer le disque sans éblouir
            if (illum < 0.06f) {
                strokePaint.resetStroke((radius * 0.035f).coerceAtLeast(1f))
                strokePaint.color = applyAlpha(0xFF8AA4CC.toInt(), 0.22f * alpha)
                canvas.drawCircle(cx, cy, radius * 0.98f, strokePaint)
                strokePaint.resetStroke()
            }

            // 3. Disque éclairé selon la géométrie exacte du terminateur (sphère lambertienne)
            if (illum > 0.015f) {
                val side = if (litOnRight) 1f else -1f
                val k = cos(2.0 * PI * norm).toFloat() // +1 = nouvelle, 0 = quartier, -1 = pleine
                scratchPath.reset()
                if (illum >= 0.988f) {
                    scratchPath.addCircle(cx, cy, radius, Path.Direction.CW)
                } else {
                    val steps = 40
                    for (i in 0..steps) {
                        val t = (i / steps.toFloat()) * PI.toFloat()
                        val x = cx + side * radius * sin(t)
                        val y = cy - radius * cos(t)
                        if (i == 0) scratchPath.moveTo(x, y) else scratchPath.lineTo(x, y)
                    }
                    for (i in steps downTo 0) {
                        val t = (i / steps.toFloat()) * PI.toFloat()
                        val x = cx + side * k * radius * sin(t)
                        val y = cy - radius * cos(t)
                        scratchPath.lineTo(x, y)
                    }
                    scratchPath.close()
                }

                val clipSave = canvas.save()
                try {
                    canvas.clipPath(scratchPath)
                    fillPaint.resetFill()
                    fillPaint.shader = RadialGradient(
                        cx + side * radius * 0.24f, cy - radius * 0.14f, radius * 1.55f,
                        intArrayOf(
                            applyAlpha(0xFFFCFDFF.toInt(), (0.94f + 0.06f * illum) * alpha),
                            applyAlpha(0xFFE4ECF8.toInt(), (0.88f + 0.08f * illum) * alpha),
                            applyAlpha(0xFFBFCFDF.toInt(), (0.80f + 0.10f * illum) * alpha)
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, radius * 1.02f, fillPaint)
                    fillPaint.resetFill()

                    // Mers et cratères lunaires discrets répartis sur le disque
                    val craters = arrayOf(
                        floatArrayOf(-0.28f, -0.22f, 0.24f),
                        floatArrayOf(0.24f, -0.10f, 0.20f),
                        floatArrayOf(-0.18f, 0.26f, 0.22f),
                        floatArrayOf(0.32f, 0.28f, 0.15f),
                        floatArrayOf(0.06f, -0.44f, 0.13f),
                        floatArrayOf(-0.48f, 0.04f, 0.11f),
                        floatArrayOf(0.46f, -0.34f, 0.10f)
                    )
                    for (c in craters) {
                        fillPaint.color = applyAlpha(0xFF93A8C4.toInt(), (0.16f + 0.10f * illum) * alpha)
                        canvas.drawCircle(cx + c[0] * radius, cy + c[1] * radius, c[2] * radius, fillPaint)
                    }
                } finally {
                    canvas.restoreToCount(clipSave)
                }
            }
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
            canvas.restoreToCount(save)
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
        isStormy: Boolean,
        cloudLayers: CloudLayers? = null
    ) {
        if (alpha <= 0.01f) return
        val hasLayers = cloudLayers != null
        val uniformOvercast = if (hasLayers) {
            cloudLayers.isUniformOvercast
        } else {
            coverage >= 0.94f
        }

        // Voile gris uniforme UNIQUEMENT quand les 3 couches sont très chargées (ou tempête/couvert total)
        if (uniformOvercast) {
            val veilAlpha = (if (isStormy) 0.34f else 0.24f) * alpha
            val veilTop = blendColor(light.cloudShadowColor, light.cloudLitColor, if (isStormy) 0.26f else 0.42f)
            fillPaint.resetFill()
            fillPaint.shader = LinearGradient(
                0f, 0f, 0f, height * 0.56f,
                intArrayOf(
                    applyAlpha(veilTop, veilAlpha),
                    applyAlpha(light.cloudShadowColor, veilAlpha * 0.70f),
                    applyAlpha(light.cloudShadowColor, 0f)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(-2f, 0f, width + 2f, height * 0.56f, fillPaint)
            fillPaint.resetFill()
        }

        val scaleBoost = 0.68f + particleScale * 0.32f
        val time = engine.elapsedSeconds
        val gustBoost = engine.gustFactor.coerceIn(0f, 1f)

        // Dessine du plan le plus éloigné (0 = cirrus hauts fins/lents) au plus proche (2 = bas gris/rapides)
        for (targetLayer in 0..2) {
            val layerCov = when {
                cloudLayers != null -> when (targetLayer) {
                    0 -> cloudLayers.high
                    1 -> cloudLayers.mid
                    else -> cloudLayers.low
                }
                else -> coverage
            }.coerceIn(0f, 1f)
            if (layerCov < 0.05f) continue

            val layerDir = when (targetLayer) {
                0 -> engine.cloudDirXHigh
                1 -> engine.cloudDirXMid
                else -> engine.cloudDirXLow
            }
            val dirSign = if (layerDir >= 0f) 1f else -1f
            val stretch = when (targetLayer) {
                0 -> (0.48f + engine.windStretchFactor * 0.35f).coerceIn(0f, 1f)
                1 -> engine.windStretchFactor.coerceIn(0f, 1f)
                else -> (engine.windStretchFactor * 1.10f).coerceIn(0f, 1f)
            }
            val stretchX = ParticleEngine.cloudStretchX(stretch)
            val flattenY = ParticleEngine.cloudFlattenY(stretch) * when (targetLayer) {
                0 -> 0.42f // cirrus fins en altitude
                1 -> 0.84f
                else -> 1.06f
            }
            val shearRatio = ParticleEngine.cloudShearRatio(stretch, gustBoost)
            val layerOpacity = when (targetLayer) {
                0 -> if (isStormy) 0.28f else 0.22f + layerCov * 0.16f
                1 -> if (isStormy) 0.50f else 0.34f + layerCov * 0.22f
                else -> if (isStormy) 0.72f else 0.42f + layerCov * 0.28f
            }
            val baseFactor = ParticleEngine.cloudBaseWidthFactor(targetLayer)
            val layerIndices = engine.clouds.indices.filter { engine.clouds[it].layer == targetLayer }
            val activeInLayer = (layerIndices.size * (layerCov * scaleBoost).coerceIn(0.25f, 1f)).toInt().coerceAtLeast(1)

            for (pos in 0 until activeInLayer) {
                val i = layerIndices[pos]
                val cloud = engine.clouds[i]

                val cx = cloud.x * width
                val cy = cloud.y * height
                val rawWidth = width * baseFactor * cloud.scale
                val baseW = rawWidth * stretchX
                val baseH = rawWidth * 0.30f * flattenY
                val cloudAlpha = (layerOpacity * cloud.alphaFactor * alpha).coerceIn(0f, 0.90f)

                val halfPx = ParticleEngine.cloudHalfWidthNorm(cloud, stretch, gustBoost) * width
                if (cx + halfPx < 0f || cx - halfPx > width) continue

                val shearX = dirSign * baseW * shearRatio
                val lightOffsetX = (((light.xFraction * width - cx) / width).coerceIn(-0.6f, 0.6f) * 0.05f * baseW)
                    .coerceIn(-0.03f * baseW, 0.03f * baseW)

                // Couches basses plus grises et denses ; cirrus hauts fins et clairs
                val baseShadow = if (targetLayer == 2 && !isStormy) {
                    blendColor(light.cloudShadowColor, 0xFF5A6775.toInt(), 0.24f)
                } else {
                    light.cloudShadowColor
                }
                val shadowColor = if (targetLayer == 0) {
                    blendColor(light.cloudLitColor, baseShadow, 0.18f)
                } else baseShadow
                val midColor = blendColor(shadowColor, light.cloudLitColor, when {
                    targetLayer == 0 -> 0.84f
                    isStormy -> 0.34f
                    targetLayer == 2 -> 0.50f
                    else -> 0.64f
                })
                val trailColor = blendColor(shadowColor, light.cloudLitColor, if (isStormy) 0.30f else 0.54f)

                if (targetLayer == 0) {
                    // Cirrus fins effilochés en haute altitude
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx, cy = cy,
                        radiusX = baseW * 0.72f, radiusY = baseH * 0.72f,
                        colorRgb = light.cloudLitColor, alpha = cloudAlpha * 0.48f
                    )
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx + dirSign * baseW * 0.22f, cy = cy - baseH * 0.20f,
                        radiusX = baseW * 0.46f, radiusY = baseH * 0.48f,
                        colorRgb = light.cloudLitColor, alpha = cloudAlpha * 0.40f
                    )
                    continue
                }

                // Passe 0a : halo atmosphérique très large
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = cx, cy = cy + baseH * 0.04f,
                    radiusX = baseW * 0.68f, radiusY = baseH * 0.80f,
                    colorRgb = midColor, alpha = cloudAlpha * 0.24f
                )

                // Passe 0b : volutes organiques fondues
                if (stretch > 0.08f) {
                    val wispFade = ((stretch - 0.08f) / 0.28f).coerceIn(0f, 1f)
                    val smoothWisp = wispFade * wispFade * (3f - 2f * wispFade)
                    val wispAlpha = cloudAlpha * smoothWisp * (0.28f + stretch * 0.24f).coerceAtMost(0.52f)
                    val flutter = sin(time * (1.8f + stretch * 2.0f) + i * 1.9f)

                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx - dirSign * baseW * (0.34f + stretch * 0.12f),
                        cy = cy + baseH * (0.04f + 0.035f * flutter),
                        radiusX = baseW * (0.28f + stretch * 0.09f),
                        radiusY = baseH * (0.44f - stretch * 0.06f),
                        colorRgb = trailColor, alpha = wispAlpha * 0.72f
                    )
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = cx - dirSign * baseW * (0.24f + stretch * 0.12f) + shearX * 0.45f,
                        cy = cy - baseH * (0.16f + 0.03f * flutter),
                        radiusX = baseW * (0.24f + stretch * 0.08f),
                        radiusY = baseH * (0.36f - stretch * 0.04f),
                        colorRgb = light.cloudLitColor, alpha = wispAlpha * 0.48f
                    )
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

                // Passe 1 : corps ombré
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

                // Passe 2 : volume principal intermédiaire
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

                // Passe 3 : crête éclairée sur le dessus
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
     * très floue en fond) interagissant progressivement avec toutes les conditions météo
     * et catastrophes via [ParticleEngine.landscape].
     */
    fun drawHorizonLandscape(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        light: CelestialLight,
        time: Float,
        alpha: Float,
        engine: ParticleEngine? = null
    ) {
        if (alpha <= 0.01f) return
        val ls = engine?.landscape
        val snowAmt = ls?.snowAccumulation ?: if (
            scene.kind == SceneKind.SNOW ||
            scene.variant == WeatherVariant.HOAR_FROST ||
            scene.variant == WeatherVariant.HARD_FROST ||
            scene.variant == WeatherVariant.COLD_WAVE
        ) 0.75f else 0f
        val frostAmt = ls?.frostAmount ?: if (
            scene.variant == WeatherVariant.HOAR_FROST ||
            scene.variant == WeatherVariant.HARD_FROST ||
            scene.variant == WeatherVariant.FROST
        ) 0.72f else 0f
        val rainAmt = ls?.rainWetness ?: if (
            scene.kind == SceneKind.RAIN ||
            scene.kind == SceneKind.HEAVY_SHOWERS ||
            scene.kind == SceneKind.THUNDERSTORM ||
            scene.kind == SceneKind.HAIL
        ) 0.75f else 0f
        val floodAmt = ls?.floodLevel ?: 0f
        val valleyFogAmt = ls?.fogValleyDepth ?: if (scene.kind == SceneKind.FOG) 0.72f else 0f
        val windBend = ls?.windBend ?: engine?.windStretchFactor ?: 0f
        val windDir = engine?.windDirX ?: 1f
        val wildfireAmt = ls?.wildfireSpread ?: 0f
        val droughtAmt = ls?.droughtLevel ?: scene.dryIntensity.coerceIn(0f, 1f)
        val lightningFlash = ls?.lightningHillFlash ?: engine?.lightningAlpha ?: 0f

        val relief = scene.reliefType
        val isMountain = relief == ReliefType.MOUNTAIN
        val isCoastal = relief == ReliefType.COASTAL

        val farY = height * FAR_RIDGE_Y
        val midY = height * MID_RIDGE_Y
        val nearY = height * NEAR_RIDGE_Y
        val farAmp1 = height * FAR_AMP1 * when { isMountain -> 1.48f; isCoastal -> 0.42f; else -> 1.0f }
        val farAmp2 = height * FAR_AMP2 * when { isMountain -> 1.55f; isCoastal -> 0.35f; else -> 1.0f }
        val midAmp1 = height * MID_AMP1 * when { isMountain -> 1.32f; isCoastal -> 0.50f; else -> 1.0f }
        val midAmp2 = height * MID_AMP2 * when { isMountain -> 1.25f; isCoastal -> 0.42f; else -> 1.0f }
        val nearAmp1 = height * NEAR_AMP1 * when { isMountain -> 1.18f; isCoastal -> 0.58f; else -> 1.0f }
        val nearAmp2 = height * NEAR_AMP2 * when { isMountain -> 1.12f; isCoastal -> 0.48f; else -> 1.0f }

        val precipRainParams = PrecipitationScale.rainParams(
            precipitationMmH = scene.precipitationRateMmH,
            variant = scene.variant,
            intensity = scene.intensity,
            isPouringOrStorm = scene.kind == SceneKind.HEAVY_SHOWERS ||
                scene.kind == SceneKind.THUNDERSTORM ||
                scene.variant == WeatherVariant.POURING_RAIN
        )

        // Teintes saisonnières (printemps vert, été sec, automne orange, hiver tempéré) puis sécheresse
        val season = scene.seasonVisuals
        val seasonFar = if (season != null && !light.isNight) {
            blendColor(light.ridgeFarColor, season.hillTintArgb, season.hillTintStrength * 0.45f)
        } else light.ridgeFarColor
        val seasonMid = if (season != null && !light.isNight) {
            blendColor(light.ridgeMidColor, season.hillTintArgb, season.hillTintStrength * 0.72f)
        } else light.ridgeMidColor
        val seasonNear = if (season != null && !light.isNight) {
            blendColor(light.ridgeNearColor, season.hillTintArgb, season.hillTintStrength * 0.85f)
        } else light.ridgeNearColor

        val farTopColor = if (droughtAmt > 0.05f) {
            blendColor(seasonFar, 0xFF9C8454.toInt(), droughtAmt * 0.55f)
        } else seasonFar
        val midBaseColor = if (droughtAmt > 0.05f) {
            blendColor(seasonMid, 0xFF83683E.toInt(), droughtAmt * 0.62f)
        } else seasonMid
        val nearBaseColor = if (droughtAmt > 0.05f) {
            blendColor(seasonNear, 0xFF5D4629.toInt(), droughtAmt * 0.68f)
        } else seasonNear

        // 1. Brume atmosphérique de séparation ciel / horizon (zero Color.TRANSPARENT -> pas de liseré)
        val humidityBoost = ((scene.relativeHumidity ?: 55) - 45).coerceAtLeast(0) / 55f
        val visBoost = scene.visibilityMeters?.let { vis ->
            when {
                vis < 1500.0 -> 0.35f
                vis < 5000.0 -> 0.20f
                vis < 10000.0 -> 0.10f
                else -> 0f
            }
        } ?: 0f
        val hazeAlpha = (0.18f + humidityBoost * 0.16f + visBoost).coerceIn(0.14f, 0.52f) * alpha
        val hazeTop = farY - height * 0.16f
        val hazeBottom = nearY + height * 0.05f
        fillPaint.resetFill()
        fillPaint.isDither = true
        fillPaint.shader = LinearGradient(
            0f, hazeTop, 0f, hazeBottom,
            intArrayOf(
                applyAlpha(light.horizonHazeColor, 0f),
                applyAlpha(light.horizonHazeColor, hazeAlpha),
                applyAlpha(light.horizonHazeColor, hazeAlpha * 0.52f),
                applyAlpha(light.horizonHazeColor, 0f)
            ),
            floatArrayOf(0f, 0.45f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(-2f, hazeTop, width + 2f, hazeBottom, fillPaint)
        fillPaint.resetFill()

        // 1b. Halo de soleil / lune sur la crête lorsqu'un astre est bas sur l'horizon ou en transition
        val transition = scene.celestialTransition
        if (transition != null) {
            val glowStrength = transition.twilightGlow
            if (glowStrength > 0.03f) {
                val moonX = width * 0.26f
                val sunX = width * 0.74f
                val moonNearCrest = (1f - kotlin.math.abs(transition.moonElevation - 0.18f) * 2.2f).coerceIn(0f, 1f)
                if (moonNearCrest > 0.05f) {
                    val mIllum = (scene.moonInfo?.illuminationFraction ?: 0.5f).coerceIn(0.2f, 1f)
                    textures.drawTintedPuff(
                        canvas, puffPaint, scratchRect,
                        cx = moonX,
                        cy = farY - farAmp1 * 0.35f,
                        radiusX = width * 0.28f,
                        radiusY = height * 0.082f,
                        colorRgb = 0xFFD9E9FF.toInt(),
                        alpha = alpha * moonNearCrest * (0.28f + 0.32f * mIllum)
                    )
                }
                textures.drawTintedPuff(
                    canvas, puffPaint, scratchRect,
                    cx = sunX,
                    cy = farY - farAmp1 * 0.25f,
                    radiusX = width * 0.48f,
                    radiusY = height * 0.13f,
                    colorRgb = if (transition.isRisingToDay) 0xFFFFB27E.toInt() else 0xFFFF8F5C.toInt(),
                    alpha = alpha * glowStrength * 0.62f
                )
            }
        } else if (light.yFraction > 0.32f && (scene.kind == SceneKind.CLEAR_DAWN_DUSK ||
                scene.kind == SceneKind.CLEAR_DAY || scene.kind == SceneKind.CLEAR_NIGHT ||
                scene.kind == SceneKind.CLOUDY)
        ) {
            val lowFactor = ((light.yFraction - 0.32f) / 0.42f).coerceIn(0f, 1f)
            val haloAlpha = lowFactor * (if (light.isNight) 0.28f * light.moonIllumination else 0.52f) * alpha
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = width * light.xFraction,
                cy = farY - farAmp1 * 0.45f,
                radiusX = width * 0.38f,
                radiusY = height * 0.10f,
                colorRgb = light.glowColor,
                alpha = haloAlpha
            )
        }

        // 2. Relief lointain 100 % opaque (aucune couture ni transparence entre calques)
        val mountainSnowBoost = if (isMountain) maxOf(snowAmt, 0.16f) else snowAmt
        val farRenderedTop = if (mountainSnowBoost > 0.05f) {
            blendColor(farTopColor, 0xFFEAF3FC.toInt(), mountainSnowBoost * (if (isMountain) 0.42f else 0.30f))
        } else farTopColor
        val farWetTop = if (rainAmt > 0.06f && snowAmt < 0.25f) {
            blendColor(farRenderedTop, 0xFF132236.toInt(), (rainAmt * 0.28f).coerceAtMost(0.38f))
        } else farRenderedTop
        drawRidge(
            canvas, width, height, farY,
            amp1 = farAmp1, amp2 = farAmp2, phase = 0.6f,
            topColor = farWetTop,
            bottomColor = blendColor(farWetTop, midBaseColor, 0.55f),
            alpha = alpha,
            relief = relief
        )

        // Manteau neigeux progressif sur la crête lointaine (crêtes puis versants, zéro liseré)
        if (mountainSnowBoost > 0.05f) {
            drawRidgeSnowCap(
                canvas, width, height, farY, farAmp1, farAmp2, 0.6f,
                thickness = height * (0.010f + (if (isMountain) 0.060f else 0.042f) * mountainSnowBoost),
                snowAmount = mountainSnowBoost,
                color = blendColor(0xFFCDE1F2.toInt(), 0xFFEFF6FC.toInt(), if (light.isNight) 0.24f + light.moonIllumination * 0.35f else 0.84f),
                alpha = alpha * (0.34f + 0.52f * mountainSnowBoost),
                relief = relief
            )
        }
        if (lightningFlash > 0.04f) {
            drawLightningRidgeFlash(canvas, width, height, farY, farAmp1, farAmp2, 0.6f, lightningFlash * alpha * 0.50f, relief = relief)
        }

        // 2a. Horizon marin ou lacustre avec reflets réels du soleil et de la lune
        val showWater = isCoastal || scene.hasWaterBody
        if (showWater) {
            drawCoastalSeaBand(
                canvas, width, height,
                seaTopY = farY + height * 0.022f,
                seaBottomY = midY + height * 0.05f,
                light = light,
                time = time,
                alpha = alpha,
                scene = scene,
                isLake = scene.isLakeside && !isCoastal
            )
        }

        // 2b. Nappe de brouillard basse entre la crête lointaine et la colline intermédiaire (les sommets émergent)
        if (valleyFogAmt > 0.05f) {
            drawValleyFogBand(
                canvas, width, height,
                centerY = farY + height * 0.052f,
                time = time,
                windDir = windDir,
                color = light.cloudLitColor,
                alpha = alpha * valleyFogAmt * 0.62f,
                seedOffset = 0f
            )
        }

        // 2c. Incendie de forêt progressant sur le versant lointain/intermédiaire avec fumée
        if (wildfireAmt > 0.05f) {
            drawWildfireOnHillside(
                canvas, width, height,
                baseY = midY - height * 0.008f,
                amp1 = midAmp1, amp2 = midAmp2, phase = 2.4f,
                spread = wildfireAmt,
                windDir = windDir,
                time = time,
                alpha = alpha
            )
        }

        // 3. Silhouette de ville douce nichée dans la vallée (+ neige sur les toits)
        val skylineBaseY = midY + height * 0.012f
        if (!isCoastal) {
            drawDistantSoftSkyline(
                canvas, width, height, skylineBaseY,
                color = blendColor(farTopColor, midBaseColor, 0.62f),
                windowGlow = light.isNight || scene.timeOfDay == TimeOfDay.DUSK || (transition != null && transition.progress < 0.65f),
                alpha = alpha * (0.48f * (1f - floodAmt * 0.35f)),
                snowAmount = snowAmt
            )
        }

        // 3b. Inondation montant contre les collines et noyant la vallée en premier
        if (floodAmt > 0.04f) {
            val waterTopY = nearY + height * 0.010f - floodAmt * height * 0.14f
            drawRisingFloodWater(
                canvas, width, height,
                waterTopY = waterTopY,
                light = light,
                time = time,
                floodLevel = floodAmt,
                alpha = alpha
            )
        }

        // 4. Colline intermédiaire 100 % opaque (aucun fantôme de brouillard ni de ciel derrière)
        val midTopRendered = when {
            snowAmt > 0.05f -> blendColor(midBaseColor, 0xFFDCEBF7.toInt(), snowAmt * 0.42f)
            rainAmt > 0.06f -> blendColor(midBaseColor, 0xFF101D2E.toInt(), (rainAmt * 0.38f).coerceAtMost(0.48f))
            else -> midBaseColor
        }
        drawRidge(
            canvas, width, height, midY,
            amp1 = midAmp1, amp2 = midAmp2, phase = 2.4f,
            topColor = midTopRendered,
            bottomColor = if (rainAmt > 0.06f) {
                blendColor(nearBaseColor, 0xFF0C1522.toInt(), (rainAmt * 0.42f).coerceAtMost(0.52f))
            } else nearBaseColor,
            alpha = alpha,
            relief = relief
        )

        // Neige progressive sur crête intermédiaire et creux
        if (snowAmt > 0.05f) {
            drawRidgeSnowCap(
                canvas, width, height, midY, midAmp1, midAmp2, 2.4f,
                thickness = height * (0.012f + 0.056f * snowAmt),
                snowAmount = snowAmt,
                color = blendColor(0xFFC8DDF0.toInt(), 0xFFEEF5FC.toInt(), if (light.isNight) 0.24f + light.moonIllumination * 0.35f else 0.86f),
                alpha = alpha * (0.38f + 0.54f * snowAmt),
                relief = relief
            )
        }
        if (frostAmt > 0.06f) {
            drawFrostRim(
                canvas, width, height, midY, midAmp1, midAmp2, 2.4f,
                time = time,
                alpha = alpha * frostAmt * 0.52f,
                relief = relief
            )
        }
        if (lightningFlash > 0.04f) {
            drawLightningRidgeFlash(canvas, width, height, midY, midAmp1, midAmp2, 2.4f, lightningFlash * alpha * 0.65f, relief = relief)
        }

        // 4b. Deuxième nappe de brouillard entre la colline intermédiaire et le premier plan (les sommets dépassent)
        if (valleyFogAmt > 0.10f) {
            drawValleyFogBand(
                canvas, width, height,
                centerY = midY + height * 0.054f,
                time = time,
                windDir = windDir,
                color = light.horizonHazeColor,
                alpha = alpha * valleyFogAmt * 0.66f,
                seedOffset = 3.7f
            )
        }

        // 5. Sol premier plan 100 % opaque (assombri quand mouillé, blanchi progressivement par la neige)
        val nearTopRendered = when {
            snowAmt > 0.08f -> blendColor(nearBaseColor, 0xFFD2E4F5.toInt(), snowAmt * 0.52f)
            rainAmt > 0.05f -> blendColor(nearBaseColor, 0xFF0E1A2A.toInt(), (rainAmt * 0.48f).coerceAtMost(0.58f))
            else -> nearBaseColor
        }
        drawRidge(
            canvas, width, height, nearY,
            amp1 = nearAmp1, amp2 = nearAmp2, phase = 4.1f,
            topColor = nearTopRendered,
            bottomColor = blendColor(nearTopRendered, Color.BLACK, 0.36f),
            alpha = alpha,
            relief = relief
        )

        // Manteau neigeux et accumulation dans les creux du premier plan
        if (snowAmt > 0.08f) {
            drawRidgeSnowCap(
                canvas, width, height, nearY, nearAmp1, nearAmp2, 4.1f,
                thickness = height * (0.012f + 0.058f * snowAmt),
                snowAmount = snowAmt,
                color = blendColor(0xFFCCE0F2.toInt(), 0xFFEEF5FC.toInt(), if (light.isNight) 0.26f + light.moonIllumination * 0.38f else 0.88f),
                alpha = alpha * (0.38f + 0.56f * snowAmt),
                relief = relief
            )
        }
        if (frostAmt > 0.08f) {
            drawFrostRim(
                canvas, width, height, nearY, nearAmp1, nearAmp2, 4.1f,
                time = time,
                alpha = alpha * frostAmt * 0.48f,
                relief = relief
            )
        }

        // 5b. Craquelures de sécheresse sur la pente proche
        if (droughtAmt > 0.35f) {
            drawDroughtCracks(
                canvas, width, height, nearY, nearAmp1, nearAmp2, 4.1f,
                intensity = ((droughtAmt - 0.35f) / 0.65f).coerceIn(0f, 1f),
                alpha = alpha,
                relief = relief
            )
        }

        // 5c. Arbres (conifères + feuillus saisonniers) et herbes penchés par le vent et les rafales
        if (!isCoastal) {
            drawRidgeVegetation(
                canvas, width, height,
                baseY = nearY, amp1 = nearAmp1, amp2 = nearAmp2, phase = 4.1f,
                color = blendColor(nearBaseColor, Color.BLACK, 0.32f),
                windBend = windBend,
                windDir = windDir,
                gustPulse = engine?.gustPulse ?: 0f,
                snowAmount = snowAmt,
                time = time,
                alpha = alpha,
                relief = relief,
                seasonVisuals = scene.seasonVisuals,
                isNight = light.isNight
            )
        }

        // 5d. Flaques grandissantes au pied des collines (proportionnelles aux mm/h)
        if (rainAmt > 0.04f && snowAmt < 0.35f) {
            val puddleDrive = if (scene.precipitationRateMmH != null) {
                (precipRainParams.rivuletIntensity * 0.9f).coerceIn(0.08f, 1.35f)
            } else {
                rainAmt
            }
            drawRainPuddles(
                canvas = canvas,
                width = width,
                height = height,
                groundY = nearY + height * 0.032f,
                intensity = puddleDrive,
                time = time,
                reflectionColor = light.groundReflectionColor,
                alpha = alpha
            )
        }

        // 6. Reflets lumineux du soleil / de la lune sur le sol mouillé ou les nappes d'eau
        if (rainAmt > 0.08f || floodAmt > 0.06f || scene.kind == SceneKind.CLEAR_DAWN_DUSK || scene.kind == SceneKind.CLEAR_NIGHT) {
            val moonIllum = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
            val shimmerStrength = when {
                floodAmt > 0.1f -> 0.24f + floodAmt * 0.18f
                rainAmt > 0.08f && light.isNight -> 0.12f + 0.18f * moonIllum * rainAmt
                rainAmt > 0.08f -> 0.26f * rainAmt
                scene.kind == SceneKind.CLEAR_DAWN_DUSK -> 0.14f
                else -> 0.02f + 0.20f * moonIllum
            }
            drawGroundLightReflection(
                canvas = canvas,
                width = width,
                height = height,
                topY = nearY + height * 0.016f,
                lightXFraction = light.xFraction,
                reflectionColor = light.groundReflectionColor,
                time = time,
                alpha = alpha * shimmerStrength
            )
        }

        // 7. Filets de pluie ruisselant sur les pentes + brume d'éclaboussure proportionnels au mm/h
        if (rainAmt > 0.04f) {
            val rivuletDrive = if (scene.precipitationRateMmH != null) {
                precipRainParams.rivuletIntensity
            } else {
                rainAmt
            }
            val splashDrive = if (scene.precipitationRateMmH != null) {
                precipRainParams.splashIntensity
            } else {
                rainAmt
            }
            drawRainRivulets(
                canvas = canvas,
                width = width,
                height = height,
                midY = midY,
                midAmp1 = midAmp1,
                midAmp2 = midAmp2,
                nearY = nearY,
                time = time,
                wetness = rivuletDrive,
                color = light.groundReflectionColor,
                alpha = alpha,
                relief = relief
            )
            drawRainGroundMistAndRipples(
                canvas = canvas,
                width = width,
                height = height,
                groundY = nearY + height * 0.020f,
                time = time,
                intensity = splashDrive,
                color = light.groundReflectionColor,
                alpha = alpha
            )
        }
    }

    private fun ridgeY(
        t: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        relief: ReliefType = ReliefType.HILLS
    ): Float = sampleRidgeY(t, baseY, amp1, amp2, phase, relief)

    private fun buildRidgeClipPath(
        out: Path,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        out.reset()
        out.moveTo(-4f, height + 4f)
        val steps = if (relief == ReliefType.MOUNTAIN) 80 else 64
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = -4f + t * (width + 8f)
            val y = ridgeY(t, baseY, amp1, amp2, phase, relief)
            out.lineTo(x, y)
        }
        out.lineTo(width + 4f, height + 4f)
        out.close()
    }

    /**
     * Manteau neigeux progressif strictement découpé à l'intérieur du versant (clipPath) :
     * crêtes d'abord, puis versants, avec accumulation plus épaisse dans les creux.
     */
    private fun drawRidgeSnowCap(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        thickness: Float,
        snowAmount: Float,
        color: Int,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        buildRidgeClipPath(clipRidgePath, width, height, baseY, amp1, amp2, phase, relief)
        val save = canvas.save()
        try {
            canvas.clipPath(clipRidgePath)
            val steps = 64
            scratchPath.reset()
            scratchPath.moveTo(-4f, baseY - amp1 * 1.8f - amp2 * 1.8f - 4f)
            scratchPath.lineTo(width + 4f, baseY - amp1 * 1.8f - amp2 * 1.8f - 4f)
            for (i in steps downTo 0) {
                val t = i / steps.toFloat()
                val x = -4f + t * (width + 8f)
                val crestY = ridgeY(t, baseY, amp1, amp2, phase, relief)
                // Accumulation plus épaisse dans les creux (quand crestY > baseY)
                val hollowFactor = ((crestY - baseY) / (amp1 + amp2).coerceAtLeast(1f)).coerceIn(-0.4f, 1.0f)
                val drape = thickness * (0.76f + 0.36f * ((sin(t * 17f + phase * 2f) + 1f) * 0.5f) + hollowFactor.coerceAtLeast(0f) * 0.75f * snowAmount)
                scratchPath.lineTo(x, crestY + drape)
            }
            scratchPath.close()
            fillPaint.resetFill()
            fillPaint.isDither = true
            fillPaint.shader = LinearGradient(
                0f, baseY - amp1 * 1.4f - amp2, 0f, baseY + amp1 + thickness * 2.4f,
                intArrayOf(
                    applyAlpha(color, alpha * (0.28f + 0.18f * snowAmount)),
                    applyAlpha(color, alpha * (0.18f + 0.16f * snowAmount)),
                    applyAlpha(color, 0f)
                ),
                floatArrayOf(0f, 0.48f + snowAmount * 0.22f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(scratchPath, fillPaint)
            fillPaint.resetFill()
        } finally {
            canvas.restoreToCount(save)
        }
    }

    /**
     * Givre / gelée blanche fondus dans le haut du versant (aucun trait blanc dur sur la crête).
     */
    private fun drawFrostRim(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        time: Float,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        buildRidgeClipPath(clipRidgePath, width, height, baseY, amp1, amp2, phase, relief)
        val save = canvas.save()
        try {
            canvas.clipPath(clipRidgePath)
            val bandDepth = (height * 0.022f).coerceAtLeast(8f)
            fillPaint.resetFill()
            fillPaint.isDither = true
            fillPaint.shader = LinearGradient(
                0f, baseY - amp1 - amp2, 0f, baseY + amp1 + bandDepth,
                intArrayOf(
                    applyAlpha(0xFFD8ECFC.toInt(), alpha * 0.26f),
                    applyAlpha(0xFFC6DFF2.toInt(), alpha * 0.10f),
                    applyAlpha(0xFFC6DFF2.toInt(), 0f)
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(-4f, baseY - amp1 - amp2 - 2f, width + 4f, baseY + amp1 + bandDepth + 2f, fillPaint)
            fillPaint.resetFill()

            // Éclats discrets de gelée scintillant légèrement sous la crête
            for (i in 0 until 12) {
                val t = 0.05f + (i / 12f) * 0.90f
                val glint = 0.30f + 0.70f * ((sin(time * 2.2f + i * 2.7f) + 1f) * 0.5f)
                val gx = t * width
                val gy = ridgeY(t, baseY, amp1, amp2, phase, relief) + 8f + ((i * 13) % 9) * 1.8f
                fillPaint.color = applyAlpha(0xFFEAF6FF.toInt(), alpha * glint * 0.34f)
                canvas.drawCircle(gx, gy, 1.0f + glint * 0.65f, fillPaint)
            }
            fillPaint.resetFill()
        } finally {
            canvas.restoreToCount(save)
        }
    }

    private fun drawValleyFogBand(
        canvas: Canvas,
        width: Float,
        height: Float,
        centerY: Float,
        time: Float,
        windDir: Float,
        color: Int,
        alpha: Float,
        seedOffset: Float
    ) {
        if (alpha <= 0.01f) return
        val count = 6
        val period = 1.65f
        for (i in 0 until count) {
            val raw = (i / count.toFloat()) + (time * 0.012f * windDir) + seedOffset * 0.1f
            val norm = ((raw % period) + period) % period - 0.32f
            val cx = norm * width
            val edgeFade = when {
                norm < 0.05f -> ((norm + 0.32f) / 0.37f).coerceIn(0f, 1f)
                norm > 0.95f -> ((1.33f - norm) / 0.38f).coerceIn(0f, 1f)
                else -> 1f
            }
            if (edgeFade <= 0.02f) continue
            val ry = height * (0.028f + (i % 2) * 0.010f)
            val rx = width * (0.24f + (i % 3) * 0.06f)
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = cx,
                cy = centerY + sin(time * 0.4f + i * 1.7f) * height * 0.005f,
                radiusX = rx,
                radiusY = ry,
                colorRgb = color,
                alpha = alpha * edgeFade * 0.85f
            )
        }
    }

    private fun drawRisingFloodWater(
        canvas: Canvas,
        width: Float,
        height: Float,
        waterTopY: Float,
        light: CelestialLight,
        time: Float,
        floodLevel: Float,
        alpha: Float
    ) {
        val steps = 26
        scratchPath.reset()
        scratchPath.moveTo(0f, height)
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = t * width
            val wave = sin(t * PI.toFloat() * 4f + time * 1.9f) * height * (0.003f + 0.004f * floodLevel) +
                sin(t * PI.toFloat() * 9f - time * 1.3f) * height * 0.0018f
            scratchPath.lineTo(x, waterTopY + wave)
        }
        scratchPath.lineTo(width, height)
        scratchPath.close()

        val waterTop = blendColor(0xFF284862.toInt(), light.horizonHazeColor, 0.25f)
        val waterBot = blendColor(0xFF102030.toInt(), light.ridgeNearColor, 0.35f)
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, waterTopY, 0f, height,
            intArrayOf(applyAlpha(waterTop, alpha * 0.82f), applyAlpha(waterBot, alpha * 0.94f)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(scratchPath, fillPaint)
        fillPaint.resetFill()

        // Ligne d'écume / reflet doux sur la crête de la crue
        scratchPath.reset()
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = t * width
            val wave = sin(t * PI.toFloat() * 4f + time * 1.9f) * height * (0.003f + 0.004f * floodLevel)
            val y = waterTopY + wave
            if (i == 0) scratchPath.moveTo(x, y) else scratchPath.lineTo(x, y)
        }
        strokePaint.resetStroke(2.2f)
        strokePaint.color = applyAlpha(0xFFD6EAFA.toInt(), alpha * (0.35f + 0.35f * floodLevel))
        canvas.drawPath(scratchPath, strokePaint)
        strokePaint.resetStroke()
    }

    private fun drawWildfireOnHillside(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        spread: Float,
        windDir: Float,
        time: Float,
        alpha: Float
    ) {
        val centerT = 0.68f
        val halfSpan = 0.06f + spread * 0.16f
        val count = (4 + (spread * 7).toInt()).coerceAtMost(11)
        for (i in 0 until count) {
            val u = (i / (count - 1f).coerceAtLeast(1f)) * 2f - 1f
            val t = (centerT + u * halfSpan).coerceIn(0.08f, 0.92f)
            val x = t * width
            val y = ridgeY(t, baseY, amp1, amp2, phase) + height * 0.005f
            val flicker = 0.72f + 0.28f * sin(time * 5.2f + i * 2.1f)
            // Lueur orange rampante sur le versant
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = x, cy = y - height * 0.006f,
                radiusX = width * (0.042f + spread * 0.025f),
                radiusY = height * (0.022f + spread * 0.014f),
                colorRgb = if (i % 2 == 0) 0xFFFF6A1A.toInt() else 0xFFFFA038.toInt(),
                alpha = alpha * (0.36f + 0.36f * spread) * flicker
            )
            // Panache de fumée porté par le vent
            val drift = windDir * width * (0.04f + spread * 0.06f)
            val rise = height * (0.032f + (i % 3) * 0.016f) * (0.6f + 0.4f * spread)
            textures.drawTintedPuff(
                canvas, puffPaint, scratchRect,
                cx = x + drift * (0.5f + 0.3f * ((time * 0.3f + i * 0.2f) % 1f)),
                cy = y - rise,
                radiusX = width * (0.085f + spread * 0.05f),
                radiusY = height * (0.042f + spread * 0.022f),
                colorRgb = 0xFF3E3532.toInt(),
                alpha = alpha * (0.20f + 0.22f * spread)
            )
        }
    }

    private fun drawDroughtCracks(
        canvas: Canvas,
        width: Float,
        height: Float,
        nearY: Float,
        nearAmp1: Float,
        nearAmp2: Float,
        phase: Float,
        intensity: Float,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        if (intensity <= 0.01f) return
        strokePaint.resetStroke(1.3f)
        strokePaint.color = applyAlpha(0xFF2B1D0E.toInt(), alpha * intensity * 0.55f)
        val crackCount = (5 + (intensity * 6).toInt()).coerceAtMost(11)
        for (i in 0 until crackCount) {
            val t = 0.08f + (i / crackCount.toFloat()) * 0.84f
            val sx = t * width
            val sy = ridgeY(t, nearY, nearAmp1, nearAmp2, phase, relief) + height * 0.012f
            val h = height * (0.028f + (i % 3) * 0.014f)
            val midX = sx + (if (i % 2 == 0) 1f else -1f) * width * 0.014f
            scratchPath.reset()
            scratchPath.moveTo(sx, sy)
            scratchPath.lineTo(midX, sy + h * 0.52f)
            scratchPath.lineTo(midX + (if (i % 3 == 0) -1f else 1f) * width * 0.018f, sy + h)
            canvas.drawPath(scratchPath, strokePaint)
            canvas.drawLine(midX, sy + h * 0.52f, midX - width * 0.012f, sy + h * 0.78f, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawRidgeVegetation(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        color: Int,
        windBend: Float,
        windDir: Float,
        gustPulse: Float,
        snowAmount: Float,
        time: Float,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS,
        seasonVisuals: SeasonVisuals? = null,
        isNight: Boolean = false
    ) {
        // Arbres solidement ancrés sur les flancs latéraux (mix conifères + feuillus saisonniers)
        val trees = floatArrayOf(
            0.055f, 0.028f,
            0.095f, 0.036f,
            0.145f, 0.024f,
            0.205f, 0.030f,
            0.785f, 0.026f,
            0.835f, 0.038f,
            0.888f, 0.031f,
            0.942f, 0.025f
        )
        strokePaint.resetStroke()
        fillPaint.resetFill()
        val treeColor = if (snowAmount > 0.25f) blendColor(color, 0xFFB8CFE4.toInt(), snowAmount * 0.30f) else color
        val bareFactor = seasonVisuals?.bareBranchesFactor ?: 0f
        val deciduousColor = if (seasonVisuals != null && !isNight) {
            blendColor(color, seasonVisuals.foliageColorArgb, (0.68f - snowAmount * 0.32f).coerceIn(0.2f, 0.78f))
        } else {
            treeColor
        }
        var idx = 0
        while (idx + 1 < trees.size) {
            val treeNum = idx / 2
            val isDeciduous = treeNum % 2 == 1
            val t = trees[idx]
            val h = trees[idx + 1] * height
            val x = t * width
            val crestY = ridgeY(t, baseY, amp1, amp2, phase, relief)
            val rootY = crestY + h * 0.14f
            val flutter = sin(time * (1.8f + windBend * 4.8f) + idx * 1.4f) * (0.06f + windBend * 0.24f)
            val lean = windDir * (windBend * 0.82f + gustPulse * (0.14f + windBend * 0.34f) + flutter * 0.36f) * h
            val tipX = x + lean
            val tipY = crestY - h * (1f - windBend * 0.24f)

            // Tronc souple ancré sous la ligne de crête
            strokePaint.strokeWidth = (h * 0.095f).coerceIn(1.6f, 4.0f)
            strokePaint.color = applyAlpha(treeColor, alpha)
            scratchPath.reset()
            scratchPath.moveTo(x, rootY)
            scratchPath.quadTo(x + lean * 0.35f, crestY - h * 0.45f, tipX, tipY)
            canvas.drawPath(scratchPath, strokePaint)

            if (isDeciduous) {
                if (bareFactor >= 0.72f) {
                    // Branches nues hivernales (climat tempéré / boréal)
                    strokePaint.strokeWidth = (h * 0.048f).coerceIn(1.0f, 2.2f)
                    strokePaint.color = applyAlpha(treeColor, alpha * 0.92f)
                    val forkY = crestY - h * 0.46f
                    val forkX = x + lean * 0.38f
                    canvas.drawLine(forkX, forkY, forkX - h * 0.26f + lean * 0.35f, crestY - h * 0.84f, strokePaint)
                    canvas.drawLine(forkX, forkY, forkX + h * 0.28f + lean * 0.40f, crestY - h * 0.80f, strokePaint)
                    canvas.drawLine(forkX + lean * 0.16f, crestY - h * 0.64f, forkX - h * 0.16f + lean * 0.45f, crestY - h * 0.96f, strokePaint)
                } else {
                    // Houppier feuillu (vert printemps, sec été, orange automne)
                    val crownScale = (1f - bareFactor * 0.48f).coerceIn(0.45f, 1f)
                    val cx = x + lean * 0.56f
                    val cy = crestY - h * 0.64f
                    val rx = h * 0.36f * crownScale
                    val ry = h * 0.32f * crownScale
                    fillPaint.color = applyAlpha(deciduousColor, alpha * (0.94f - bareFactor * 0.25f))
                    scratchRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
                    canvas.drawOval(scratchRect, fillPaint)
                    scratchRect.set(cx - rx * 0.75f + lean * 0.12f, cy - ry * 1.25f, cx + rx * 0.75f + lean * 0.12f, cy + ry * 0.45f)
                    canvas.drawOval(scratchRect, fillPaint)
                    if (snowAmount > 0.25f) {
                        fillPaint.color = applyAlpha(0xFFEAF3FC.toInt(), alpha * (0.35f + snowAmount * 0.45f))
                        scratchRect.set(cx - rx * 0.62f, cy - ry * 1.15f, cx + rx * 0.62f, cy - ry * 0.25f)
                        canvas.drawOval(scratchRect, fillPaint)
                    }
                }
            } else {
                // Conifère persistant
                val crownW = h * 0.38f
                scratchPath.reset()
                scratchPath.moveTo(x + lean * 0.65f, crestY - h * 0.78f)
                scratchPath.lineTo(x + lean * 0.12f - crownW, crestY + h * 0.06f)
                scratchPath.lineTo(x + lean * 0.12f + crownW, crestY + h * 0.06f)
                scratchPath.close()
                fillPaint.color = applyAlpha(treeColor, alpha)
                canvas.drawPath(scratchPath, fillPaint)

                scratchPath.reset()
                scratchPath.moveTo(tipX, tipY - h * 0.08f)
                scratchPath.lineTo(x + lean * 0.42f - crownW * 0.76f, crestY - h * 0.38f)
                scratchPath.lineTo(x + lean * 0.42f + crownW * 0.76f, crestY - h * 0.38f)
                scratchPath.close()
                canvas.drawPath(scratchPath, fillPaint)

                if (snowAmount > 0.20f) {
                    fillPaint.color = applyAlpha(0xFFEAF3FC.toInt(), alpha * (0.42f + snowAmount * 0.48f))
                    scratchPath.reset()
                    scratchPath.moveTo(tipX, tipY - h * 0.12f)
                    scratchPath.lineTo(x + lean * 0.56f - crownW * 0.58f, crestY - h * 0.56f)
                    scratchPath.lineTo(x + lean * 0.56f + crownW * 0.58f, crestY - h * 0.56f)
                    scratchPath.close()
                    canvas.drawPath(scratchPath, fillPaint)
                }
            }
            idx += 2
        }

        // Brins d'herbe au premier plan inclinés par le vent et les rafales synchronisées
        val grassCount = 26
        val grassBaseColor = if (seasonVisuals != null && !isNight) {
            blendColor(color, seasonVisuals.hillTintArgb, 0.55f)
        } else color
        val grassColor = if (snowAmount > 0.35f) blendColor(grassBaseColor, 0xFFD9E9F7.toInt(), snowAmount * 0.5f) else grassBaseColor
        strokePaint.resetStroke((width * 0.0028f).coerceIn(1.2f, 2.6f))
        strokePaint.color = applyAlpha(grassColor, alpha * 0.65f)
        for (g in 0 until grassCount) {
            val t = (g + 0.5f) / grassCount
            val gx = t * width
            val gy = ridgeY(t, baseY, amp1, amp2, phase, relief) + height * 0.012f
            val gh = height * (0.010f + (g % 3) * 0.0045f)
            val sway = sin(time * (2.2f + windBend * 5.2f) + g * 0.9f) * (0.14f + windBend * 0.35f)
            val bend = windDir * (windBend * 1.1f + gustPulse * (0.28f + windBend * 0.55f) + sway) * gh
            scratchPath.reset()
            scratchPath.moveTo(gx, gy + gh * 0.2f)
            scratchPath.quadTo(gx + bend * 0.4f, gy - gh * 0.5f, gx + bend, gy - gh)
            canvas.drawPath(scratchPath, strokePaint)
        }

        fillPaint.resetFill()
        strokePaint.resetStroke()
    }

    /**
     * Oiseaux en vol (matin / crépuscule par beau temps, absents sous pluie battante ou vent fort).
     */
    fun drawBirds(
        canvas: Canvas,
        width: Float,
        height: Float,
        time: Float,
        windDir: Float,
        alpha: Float,
        isSilhouetteDark: Boolean
    ) {
        if (alpha <= 0.02f) return
        val dir = if (windDir >= 0f) 1f else -1f
        val birdColor = if (isSilhouetteDark) 0xFF1D2836.toInt() else 0xFFEAF2FA.toInt()
        strokePaint.resetStroke((width * 0.0032f).coerceIn(1.4f, 2.6f))
        strokePaint.color = applyAlpha(birdColor, alpha * 0.68f)

        val count = 5
        for (i in 0 until count) {
            val speed = 0.024f + (i % 3) * 0.006f
            val rawX = ((time * speed * dir) + i * 0.14f + 100f) % 1.30f - 0.15f
            val bx = rawX * width
            val by = height * (0.24f + (i % 3) * 0.045f + sin(time * 0.7f + i * 1.6f) * 0.012f)
            val span = (width * (0.012f + (i % 2) * 0.004f)).coerceIn(6f, 15f)
            val flap = sin(time * (4.6f + (i % 3) * 0.8f) + i * 2.1f) * span * 0.48f
            scratchPath.reset()
            scratchPath.moveTo(bx - span, by - flap)
            scratchPath.quadTo(bx - span * 0.35f, by - span * 0.32f, bx, by)
            scratchPath.quadTo(bx + span * 0.35f, by - span * 0.32f, bx + span, by - flap)
            canvas.drawPath(scratchPath, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawCoastalSeaBand(
        canvas: Canvas,
        width: Float,
        height: Float,
        seaTopY: Float,
        seaBottomY: Float,
        light: CelestialLight,
        time: Float,
        alpha: Float,
        scene: WeatherScene? = null,
        isLake: Boolean = false
    ) {
        val seaTop = blendColor(if (isLake) 0xFF215E78.toInt() else 0xFF1F5D88.toInt(), light.horizonHazeColor, 0.32f)
        val seaDeep = blendColor(if (isLake) 0xFF103040.toInt() else 0xFF0E2C47.toInt(), light.ridgeMidColor, 0.35f)
        fillPaint.resetFill()
        fillPaint.isDither = true
        fillPaint.shader = LinearGradient(
            0f, seaTopY, 0f, seaBottomY,
            intArrayOf(applyAlpha(seaTop, alpha), applyAlpha(seaDeep, alpha)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(-2f, seaTopY, width + 2f, seaBottomY, fillPaint)
        fillPaint.resetFill()

        strokePaint.resetStroke(1.3f)
        // Reflet solaire sur l'eau uniquement quand le soleil est au-dessus de l'horizon
        val sunAbove = scene?.sunPosition?.isAboveHorizon ?: !light.isNight
        if (sunAbove && !light.isNight) {
            val sunFade = (scene?.sunPosition?.horizonFade ?: 1f) * (1f - (scene?.cloudLayers?.effectiveOpacity ?: scene?.cloudCoverage ?: 0f) * 0.72f).coerceIn(0.15f, 1f)
            val sunReflectX = width * light.xFraction
            for (i in 0 until 8) {
                val frac = (i + 1) / 9f
                val y = seaTopY + (seaBottomY - seaTopY) * frac * 0.74f
                val shimmer = 0.35f + 0.65f * ((sin(time * 1.8f + i * 2.1f) + 1f) * 0.5f)
                val segW = width * (0.045f + frac * 0.11f)
                val cx = sunReflectX + sin(time * 0.8f + i) * width * 0.015f
                strokePaint.color = applyAlpha(light.groundReflectionColor, alpha * 0.40f * sunFade * shimmer)
                canvas.drawLine(cx - segW * 0.5f, y, cx + segW * 0.5f, y, strokePaint)
            }
        }

        // Reflet lunaire sur l'eau uniquement quand la lune est réellement au-dessus de l'horizon
        val moon = scene?.moonInfo
        if (moon != null && moon.isAboveHorizon && moon.illuminationFraction > 0.08f) {
            val moonXFrac = 0.12f + (moon.skyArcProgress ?: 0.5f).coerceIn(0f, 1f) * 0.76f
            val moonFade = moon.illuminationFraction * (1f - (scene.cloudLayers?.effectiveOpacity ?: scene.cloudCoverage) * 0.78f).coerceIn(0.1f, 1f)
            val moonReflectX = width * moonXFrac
            for (i in 0 until 6) {
                val frac = (i + 1) / 7f
                val y = seaTopY + (seaBottomY - seaTopY) * frac * 0.68f
                val shimmer = 0.3f + 0.7f * ((sin(time * 1.3f + i * 1.7f) + 1f) * 0.5f)
                val segW = width * (0.032f + frac * 0.075f)
                val cx = moonReflectX + sin(time * 0.6f + i) * width * 0.012f
                strokePaint.color = applyAlpha(0xFFDCEBFF.toInt(), alpha * 0.34f * moonFade * shimmer)
                canvas.drawLine(cx - segW * 0.5f, y, cx + segW * 0.5f, y, strokePaint)
            }
        }
        strokePaint.resetStroke()
    }

    private fun drawRainPuddles(
        canvas: Canvas,
        width: Float,
        height: Float,
        groundY: Float,
        intensity: Float,
        time: Float,
        reflectionColor: Int,
        alpha: Float
    ) {
        val grow = intensity.coerceIn(0f, 1.35f)
        val puddleSpots = floatArrayOf(0.18f, 0.42f, 0.64f, 0.82f)
        fillPaint.resetFill()
        strokePaint.resetStroke(1.0f)
        for (i in puddleSpots.indices) {
            val cx = puddleSpots[i] * width
            val cy = groundY + (height - groundY) * (0.28f + (i % 2) * 0.22f)
            val rx = width * (0.048f + grow * (0.052f + (i % 2) * 0.014f))
            val ry = height * (0.006f + grow * 0.008f)
            scratchRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            fillPaint.color = applyAlpha(0xFF172C44.toInt(), (0.26f + grow * 0.28f).coerceAtMost(0.58f) * alpha)
            canvas.drawOval(scratchRect, fillPaint)
            fillPaint.color = applyAlpha(reflectionColor, (0.10f + grow * 0.16f).coerceAtMost(0.32f) * alpha)
            scratchRect.set(cx - rx * 0.72f, cy - ry * 0.65f, cx + rx * 0.72f, cy + ry * 0.55f)
            canvas.drawOval(scratchRect, fillPaint)
            // Ride concentrique rapide proportionnelle à l'averse
            val ripplePhase = (time * (0.9f + grow * 0.6f) + i * 0.41f) % 1f
            val rrx = rx * (0.25f + ripplePhase * 0.65f)
            val rry = ry * (0.25f + ripplePhase * 0.65f)
            strokePaint.color = applyAlpha(0xFFE4F4FF.toInt(), (1f - ripplePhase) * (0.24f * grow).coerceAtMost(0.45f) * alpha)
            scratchRect.set(cx - rrx, cy - rry, cx + rrx, cy + rry)
            canvas.drawOval(scratchRect, strokePaint)
        }
        fillPaint.resetFill()
        strokePaint.resetStroke()
    }

    private fun drawLightningRidgeFlash(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseY: Float,
        amp1: Float,
        amp2: Float,
        phase: Float,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        if (alpha <= 0.01f) return
        buildRidgeClipPath(clipRidgePath, width, height, baseY, amp1, amp2, phase, relief)
        val save = canvas.save()
        try {
            canvas.clipPath(clipRidgePath)
            val depth = (height * 0.042f).coerceAtLeast(16f)
            fillPaint.resetFill()
            fillPaint.isDither = true
            fillPaint.shader = LinearGradient(
                0f, baseY - amp1 - amp2, 0f, baseY + amp1 + depth,
                intArrayOf(
                    applyAlpha(0xFFB5D8FF.toInt(), alpha * 0.26f),
                    applyAlpha(0xFF7FAEE6.toInt(), alpha * 0.11f),
                    applyAlpha(0xFF7FAEE6.toInt(), 0f)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(-4f, baseY - amp1 - amp2 - 2f, width + 4f, baseY + amp1 + depth + 2f, fillPaint)
            fillPaint.resetFill()
        } finally {
            canvas.restoreToCount(save)
        }
    }

    private fun drawRainRivulets(
        canvas: Canvas,
        width: Float,
        height: Float,
        midY: Float,
        midAmp1: Float,
        midAmp2: Float,
        nearY: Float,
        time: Float,
        wetness: Float,
        color: Int,
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        if (wetness <= 0.05f) return
        val intensity = wetness.coerceIn(0f, 1.4f)
        strokePaint.resetStroke(1.1f + intensity * 0.72f)
        val count = (4 + (intensity * 12).toInt()).coerceIn(3, 20)
        for (i in 0 until count) {
            val t = 0.05f + (i / count.toFloat()) * 0.90f
            val topX = t * width
            val topY = ridgeY(t, midY, midAmp1, midAmp2, 2.4f, relief) + height * 0.008f
            val slopeLen = (nearY - topY).coerceAtLeast(height * 0.03f)
            val cycle = (time * (0.52f + (i % 3) * 0.22f + intensity * 0.24f) + i * 0.29f) % 1f
            val segStart = (cycle - (0.20f + intensity * 0.12f)).coerceAtLeast(0f)
            val segEnd = cycle.coerceAtMost(1f)
            if (segEnd <= segStart) continue
            val drift = (if (i % 2 == 0) 1f else -1f) * width * 0.012f
            val x1 = topX + drift * segStart
            val y1 = topY + slopeLen * segStart
            val x2 = topX + drift * segEnd
            val y2 = topY + slopeLen * segEnd
            val fade = sin(cycle * PI.toFloat()).coerceIn(0f, 1f) * (intensity * 0.40f).coerceAtMost(0.62f) * alpha
            strokePaint.color = applyAlpha(color, fade)
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }
        strokePaint.resetStroke()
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
        alpha: Float,
        relief: ReliefType = ReliefType.HILLS
    ) {
        buildRidgeClipPath(scratchPath, width, height, baseY, amp1, amp2, phase, relief)
        fillPaint.resetFill()
        fillPaint.isDither = true
        fillPaint.shader = LinearGradient(
            0f, baseY - amp1 * 1.4f - amp2, 0f, height,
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
        alpha: Float,
        snowAmount: Float = 0f
    ) {
        val buildings = floatArrayOf(
            0.05f, 0.028f, 0.044f,
            0.095f, 0.032f, 0.062f,
            0.145f, 0.025f, 0.038f,
            0.21f, 0.042f, 0.072f,
            0.27f, 0.026f, 0.048f,
            0.33f, 0.030f, 0.036f,
            0.61f, 0.028f, 0.042f,
            0.66f, 0.038f, 0.064f,
            0.725f, 0.024f, 0.052f,
            0.775f, 0.040f, 0.074f,
            0.84f, 0.028f, 0.046f,
            0.90f, 0.032f, 0.036f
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
                colorRgb = color, alpha = alpha * 0.62f
            )
            fillPaint.color = applyAlpha(color, alpha * 0.56f)
            scratchRect.set(bx, baseY - bh, bx + bw, baseY + height * 0.045f)
            canvas.drawRoundRect(scratchRect, 4f, 4f, fillPaint)
            if (snowAmount > 0.12f) {
                fillPaint.color = applyAlpha(0xFFE0EDF7.toInt(), (alpha * 1.25f * snowAmount).coerceAtMost(0.76f))
                val capH = (height * (0.003f + 0.005f * snowAmount)).coerceAtLeast(2f)
                scratchRect.set(bx, baseY - bh, bx + bw, baseY - bh + capH)
                canvas.drawRoundRect(scratchRect, 2f, 2f, fillPaint)
            }
            if (windowGlow) {
                fillPaint.color = applyAlpha(0xFFFFD9A0.toInt(), alpha * 0.55f)
                canvas.drawCircle(bx + bw * 0.35f, baseY - bh * 0.65f, 1.4f, fillPaint)
                canvas.drawCircle(bx + bw * 0.68f, baseY - bh * 0.42f, 1.3f, fillPaint)
                canvas.drawCircle(bx + bw * 0.46f, baseY - bh * 0.28f, 1.1f, fillPaint)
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
        val splashAmt = intensity.coerceIn(0f, 1.35f)
        fillPaint.resetFill()
        fillPaint.isDither = true
        fillPaint.shader = LinearGradient(
            0f, groundY - height * 0.055f, 0f, height,
            intArrayOf(
                applyAlpha(color, 0f),
                applyAlpha(color, (0.14f * splashAmt * alpha).coerceAtMost(0.28f)),
                applyAlpha(color, (0.06f * splashAmt * alpha).coerceAtMost(0.14f))
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(-2f, groundY - height * 0.055f, width + 2f, height, fillPaint)
        fillPaint.resetFill()

        // Petites ondelettes elliptiques éphémères (éclaboussures au sol proportionnelles à mm/h)
        strokePaint.resetStroke(1.0f + splashAmt * 0.5f)
        val rippleCount = (3 + (splashAmt * 11).toInt()).coerceIn(2, 18)
        for (i in 0 until rippleCount) {
            val cycle = ((time * (0.90f + (i % 3) * 0.25f + splashAmt * 0.18f) + i * 0.37f) % 1f)
            val rx = width * (0.008f + cycle * (0.024f + splashAmt * 0.010f))
            val ry = rx * 0.28f
            val cx = (((i * 37 + 13) % 94) + 3) / 100f * width
            val cy = groundY + ((i * 23) % 100) / 100f * (height - groundY) * 0.85f
            val fade = (1f - cycle) * (splashAmt * 0.36f).coerceAtMost(0.56f) * alpha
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
        fillPaint.isDither = true
        fillPaint.shader = RadialGradient(
            width * 0.5f, height * 0.42f, maxR * 1.18f,
            intArrayOf(
                applyAlpha(Color.BLACK, 0f),
                applyAlpha(Color.BLACK, 0f),
                applyAlpha(Color.BLACK, vignetteAlpha)
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()

        // Grain quasi invisible anti-banding
        grainPaint.shader = textures.grainShader
        grainPaint.alpha = if (scene.timeOfDay == TimeOfDay.NIGHT) 80 else 58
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

    companion object {
        // Horizon relevé vers le tiers inférieur : reliefs affirmés et continus sans couture
        const val FAR_RIDGE_Y = 0.665f
        const val MID_RIDGE_Y = 0.742f
        const val NEAR_RIDGE_Y = 0.818f
        const val FAR_AMP1 = 0.046f
        const val FAR_AMP2 = 0.024f
        const val MID_AMP1 = 0.034f
        const val MID_AMP2 = 0.017f
        const val NEAR_AMP1 = 0.020f
        const val NEAR_AMP2 = 0.010f

        /** Formule partagée de hauteur de crête (également utilisée par la coulée d'avalanche). */
        fun sampleRidgeY(
            t: Float,
            baseY: Float,
            amp1: Float,
            amp2: Float,
            phase: Float,
            relief: ReliefType = ReliefType.HILLS
        ): Float {
            val smooth = sin(t * PI.toFloat() * 1.65f + phase) * amp1 +
                sin(t * PI.toFloat() * 3.8f + phase * 1.9f) * amp2
            return when (relief) {
                ReliefType.MOUNTAIN -> {
                    val peak = kotlin.math.abs(sin(t * PI.toFloat() * 2.5f + phase * 0.7f)) * amp1 * 0.55f
                    baseY - smooth - peak
                }
                ReliefType.COASTAL -> baseY - smooth
                ReliefType.HILLS -> baseY - smooth
            }
        }
    }
}
