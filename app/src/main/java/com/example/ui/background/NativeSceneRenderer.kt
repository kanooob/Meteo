package com.example.ui.background

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.AlertPhenomenon
import com.example.model.DisasterOverlay
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Palette céleste partagée (app Compose + Live Wallpaper) calculée selon la scène,
 * la variante fine et le moment de la journée.
 */
object WeatherScenePalette {

    private val variantHelper = WeatherVariantRenderer()

    fun skyColors(scene: WeatherScene): IntArray {
        variantHelper.skyColorsOverride(scene)?.let { return it }
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        val isDawn = scene.timeOfDay == TimeOfDay.DAWN
        val isDusk = scene.timeOfDay == TimeOfDay.DUSK

        return when (scene.kind) {
            SceneKind.CLEAR_DAY -> intArrayOf(
                0xFF1760B8.toInt(),
                0xFF2D87DC.toInt(),
                0xFF5FB0F0.toInt()
            )
            SceneKind.CLEAR_NIGHT -> intArrayOf(
                0xFF070D21.toInt(),
                0xFF101C3B.toInt(),
                0xFF1A2952.toInt()
            )
            SceneKind.CLEAR_DAWN_DUSK -> if (isDawn) {
                intArrayOf(0xFF2B2D5C.toInt(), 0xFF9C517A.toInt(), 0xFFF09A6A.toInt())
            } else {
                intArrayOf(0xFF1D1B44.toInt(), 0xFF7B3E6D.toInt(), 0xFFE07D5B.toInt())
            }
            SceneKind.CLOUDY -> when {
                isNight -> intArrayOf(0xFF151E30.toInt(), 0xFF243045.toInt(), 0xFF33425A.toInt())
                isDawn -> intArrayOf(0xFF3E4566.toInt(), 0xFF7D637A.toInt(), 0xFFBD8D7E.toInt())
                isDusk -> intArrayOf(0xFF2B3152.toInt(), 0xFF634E6E.toInt(), 0xFFA9756B.toInt())
                else -> intArrayOf(0xFF425973.toInt(), 0xFF5C748F.toInt(), 0xFF7E96AE.toInt())
            }
            SceneKind.FOG -> if (isNight) {
                intArrayOf(0xFF1A222C.toInt(), 0xFF2B3540.toInt(), 0xFF3F4B57.toInt())
            } else {
                intArrayOf(0xFF607180.toInt(), 0xFF8393A0.toInt(), 0xFFA2AFB9.toInt())
            }
            SceneKind.RAIN -> if (isNight) {
                intArrayOf(0xFF101926.toInt(), 0xFF1E2D40.toInt(), 0xFF2C3F56.toInt())
            } else {
                intArrayOf(0xFF2C3F57.toInt(), 0xFF3C536E.toInt(), 0xFF546D8A.toInt())
            }
            SceneKind.HEAVY_SHOWERS -> intArrayOf(
                0xFF1B2838.toInt(),
                0xFF2A3B4F.toInt(),
                0xFF3D5066.toInt()
            )
            SceneKind.SNOW -> if (isNight) {
                intArrayOf(0xFF141E30.toInt(), 0xFF223048.toInt(), 0xFF364863.toInt())
            } else {
                intArrayOf(0xFF4D6885.toInt(), 0xFF6F8BA6.toInt(), 0xFF9DB4CA.toInt())
            }
            SceneKind.THUNDERSTORM -> intArrayOf(
                0xFF111624.toInt(),
                0xFF1F273B.toInt(),
                0xFF2D3852.toInt()
            )
            SceneKind.HAIL -> intArrayOf(
                0xFF172233.toInt(),
                0xFF27364B.toInt(),
                0xFF3A4D66.toInt()
            )
        }
    }
}

/**
 * Moteur de rendu unique basé sur [android.graphics.Canvas].
 * Utilisé à la fois par :
 * - l'application Jetpack Compose ([DynamicWeatherBackground]) via `nativeCanvas`
 * - le fond d'écran animé Android ([com.example.wallpaper.MeteoWallpaperService])
 *
 * Aucune duplication de la logique graphique ni des particules.
 */
class NativeSceneRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val overlayTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val overlaySubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = applyAlpha(Color.WHITE, 0.86f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val scratchPath = Path()
    private val scratchRect = RectF()
    private val dstOutXfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val titleTypeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val subTypeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val badgeTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val disasterRenderer = DisasterSceneRenderer()
    private val variantRenderer = WeatherVariantRenderer()

    // Cache simple des shaders de ciel pour éviter les allocations par image
    private var cachedScrimHeight = -1f
    private var cachedScrimWidth = -1f
    private var cachedAppScrimShader: LinearGradient? = null
    private var cachedWallpaperScrimShader: LinearGradient? = null

    /**
     * Rend une frame complète avec crossfade optionnel entre [previousScene] et [activeScene],
     * et surimpression indépendante et fluide de l'effet catastrophe ([activeDisaster]).
     */
    fun renderFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        activeScene: WeatherScene,
        previousScene: WeatherScene?,
        transitionProgress: Float,
        engine: ParticleEngine,
        particleScale: Float = 1f,
        forWallpaper: Boolean = false,
        activeDisaster: DisasterOverlay? = null,
        previousDisaster: DisasterOverlay? = null,
        disasterTransitionProgress: Float = 1f
    ) {
        if (width <= 0f || height <= 0f) return

        val clampedProgress = transitionProgress.coerceIn(0f, 1f)
        val clampedDisasterProgress = disasterTransitionProgress.coerceIn(0f, 1f)
        val clampedScale = particleScale.coerceIn(0.35f, 1.5f)

        // 1. Repeint systématiquement 100 % du buffer en opaque AVANT tout dessin
        // (supprime toute trace résiduelle des buffers double/triple du Live Wallpaper).
        val baseSkyColor = (WeatherScenePalette.skyColors(
            if (previousScene != null && clampedProgress < 1f) previousScene else activeScene
        ).firstOrNull() ?: 0xFF101C3B.toInt()) or 0xFF000000.toInt()
        if (forWallpaper) {
            canvas.drawColor(baseSkyColor, PorterDuff.Mode.SRC)
        }
        fillPaint.resetFill()
        fillPaint.color = baseSkyColor
        canvas.drawRect(0f, 0f, width, height, fillPaint)

        // 2. Secousse sismique brève avec léger overscan pour ne jamais découvrir les bords
        val quakeIntensity = if (activeDisaster?.phenomenon == AlertPhenomenon.EARTHQUAKE) {
            activeDisaster.intensityFactor * clampedDisasterProgress
        } else if (previousDisaster?.phenomenon == AlertPhenomenon.EARTHQUAKE && clampedDisasterProgress < 1f) {
            previousDisaster.intensityFactor * (1f - clampedDisasterProgress)
        } else {
            0f
        }.coerceIn(0f, 1f)

        val tremorAmp = if (forWallpaper) 3.5f else 6.0f
        val tx = engine.tremorOffsetX.coerceIn(-1f, 1f) * tremorAmp * quakeIntensity
        val ty = engine.tremorOffsetY.coerceIn(-1f, 1f) * tremorAmp * quakeIntensity
        val overscanMargin = (tremorAmp + 2f) * quakeIntensity
        val overscanScale = if (overscanMargin > 0f) {
            maxOf((width + overscanMargin * 2f) / width, (height + overscanMargin * 2f) / height)
        } else {
            1f
        }
        val sceneSaveCount = if (tx != 0f || ty != 0f || overscanScale > 1f) {
            canvas.save().also {
                canvas.translate(tx, ty)
                if (overscanScale > 1f) {
                    canvas.scale(overscanScale, overscanScale, width * 0.5f, height * 0.5f)
                }
            }
        } else {
            -1
        }

        try {
            // 3. Crossfade opaque : ancienne scène à 100 % opaque, puis nouvelle en calque hors écran
            if (previousScene != null && clampedProgress < 1f) {
                drawScene(
                    canvas = canvas,
                    width = width,
                    height = height,
                    scene = previousScene,
                    engine = engine,
                    alpha = 1f,
                    particleScale = clampedScale,
                    forWallpaper = forWallpaper
                )
                if (clampedProgress > 0.005f) {
                    val layerAlpha = (clampedProgress * 255f).toInt().coerceIn(0, 255)
                    if (layerAlpha >= 254) {
                        drawScene(
                            canvas = canvas,
                            width = width,
                            height = height,
                            scene = activeScene,
                            engine = engine,
                            alpha = 1f,
                            particleScale = clampedScale,
                            forWallpaper = forWallpaper
                        )
                    } else {
                        val layerSave = canvas.saveLayerAlpha(0f, 0f, width, height, layerAlpha)
                        try {
                            drawScene(
                                canvas = canvas,
                                width = width,
                                height = height,
                                scene = activeScene,
                                engine = engine,
                                alpha = 1f,
                                particleScale = clampedScale,
                                forWallpaper = forWallpaper
                            )
                        } finally {
                            canvas.restoreToCount(layerSave)
                        }
                    }
                }
            } else {
                drawScene(
                    canvas = canvas,
                    width = width,
                    height = height,
                    scene = activeScene,
                    engine = engine,
                    alpha = 1f,
                    particleScale = clampedScale,
                    forWallpaper = forWallpaper
                )
            }

            // 4. Effets catastrophe avec composition hors écran pendant le fondu pour éviter les coutures
            if (previousDisaster != null && clampedDisasterProgress < 1f) {
                val prevAlpha = (1f - clampedDisasterProgress).coerceIn(0f, 1f)
                drawDisasterLayer(
                    canvas = canvas,
                    width = width,
                    height = height,
                    overlay = previousDisaster,
                    weatherScene = activeScene,
                    engine = engine,
                    alpha = prevAlpha,
                    forWallpaper = forWallpaper
                )
            }
            if (activeDisaster != null) {
                drawDisasterLayer(
                    canvas = canvas,
                    width = width,
                    height = height,
                    overlay = activeDisaster,
                    weatherScene = activeScene,
                    engine = engine,
                    alpha = clampedDisasterProgress,
                    forWallpaper = forWallpaper
                )
            }
        } finally {
            if (sceneSaveCount != -1) {
                canvas.restoreToCount(sceneSaveCount)
            }
            fillPaint.resetFill()
            strokePaint.resetStroke()
        }

        // 5. Voile de lisibilité posé sur le fond déjà 100 % opaque de la même frame
        drawReadabilityScrim(canvas, width, height, forWallpaper)
    }

    private fun drawDisasterLayer(
        canvas: Canvas,
        width: Float,
        height: Float,
        overlay: DisasterOverlay,
        weatherScene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float,
        forWallpaper: Boolean
    ) {
        if (alpha <= 0.005f) return
        if (alpha >= 0.995f) {
            disasterRenderer.drawOverlay(
                canvas = canvas,
                width = width,
                height = height,
                overlay = overlay,
                weatherScene = weatherScene,
                engine = engine,
                alpha = 1f,
                forWallpaper = forWallpaper
            )
            return
        }
        val layerAlpha = (alpha * 255f).toInt().coerceIn(0, 255)
        val layerSave = canvas.saveLayerAlpha(0f, 0f, width, height, layerAlpha)
        try {
            disasterRenderer.drawOverlay(
                canvas = canvas,
                width = width,
                height = height,
                overlay = overlay,
                weatherScene = weatherScene,
                engine = engine,
                alpha = 1f,
                forWallpaper = forWallpaper
            )
        } finally {
            canvas.restoreToCount(layerSave)
        }
    }

    /**
     * Affiche un discret résumé météo (température + condition) pour le mode fond d'écran animé.
     * Positionné en haut hors zone centrale pour préserver la lisibilité des icônes du lanceur.
     */
    fun drawDiscreetWeatherOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        temperatureText: String,
        conditionText: String,
        cityText: String
    ) {
        val density = min(width, height) / 360f
        val topY = height * 0.145f

        overlayTitlePaint.resetOverlayText(Paint.Align.CENTER, titleTypeface)
        overlayTitlePaint.color = Color.WHITE
        overlayTitlePaint.textSize = (54f * density).coerceIn(48f, 180f)
        overlayTitlePaint.setShadowLayer(12f * density, 0f, 3f * density, applyAlpha(Color.BLACK, 0.35f))

        overlaySubPaint.resetOverlayText(Paint.Align.CENTER, subTypeface)
        overlaySubPaint.color = applyAlpha(Color.WHITE, 0.86f)
        overlaySubPaint.textSize = (15f * density).coerceIn(18f, 52f)
        overlaySubPaint.setShadowLayer(8f * density, 0f, 2f * density, applyAlpha(Color.BLACK, 0.38f))

        try {
            canvas.drawText(temperatureText, width * 0.5f, topY, overlayTitlePaint)
            val subText = if (cityText.isNotBlank()) "$cityText  •  $conditionText" else conditionText
            canvas.drawText(subText, width * 0.5f, topY + 26f * density, overlaySubPaint)
        } finally {
            overlayTitlePaint.resetOverlayText(Paint.Align.CENTER, titleTypeface)
            overlaySubPaint.resetOverlayText(Paint.Align.CENTER, subTypeface)
        }
    }

    /**
     * Dessine une pastille d'alerte discrète (couleur du niveau + phénomène en petit)
     * sur le fond d'écran animé sans gêner les icônes de l'écran d'accueil.
     */
    fun drawDiscreetAlertBadge(
        canvas: Canvas,
        width: Float,
        height: Float,
        severityColorArgb: Int,
        labelText: String,
        belowDiscreetInfo: Boolean
    ) {
        if (width <= 0f || height <= 0f || labelText.isBlank()) return
        val density = min(width, height) / 360f
        val textSize = (11.5f * density).coerceIn(13f, 38f)

        overlaySubPaint.resetOverlayText(Paint.Align.LEFT, badgeTypeface)
        overlaySubPaint.textSize = textSize

        try {
            val textWidth = overlaySubPaint.measureText(labelText)
            val dotRadius = textSize * 0.34f
            val hPad = textSize * 0.95f
            val gap = textSize * 0.55f
            val pillWidth = hPad + dotRadius * 2f + gap + textWidth + hPad
            val pillHeight = textSize * 2.0f

            val centerY = if (belowDiscreetInfo) {
                height * 0.145f + 56f * density
            } else {
                height * 0.092f
            }
            val left = (width - pillWidth) * 0.5f
            val top = centerY - pillHeight * 0.5f
            val cornerRadius = pillHeight * 0.5f

            scratchRect.set(left, top, left + pillWidth, top + pillHeight)

            // Fond sombre translucide discret
            fillPaint.resetFill()
            fillPaint.color = applyAlpha(0xFF0A101E.toInt(), 0.58f)
            canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, fillPaint)

            // Fin contour coloré au niveau de gravité
            strokePaint.resetStroke((1.1f * density).coerceIn(1.5f, 4f))
            strokePaint.color = applyAlpha(severityColorArgb, 0.85f)
            canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, strokePaint)

            // Pastille de gravité
            val dotCx = left + hPad + dotRadius
            val dotCy = centerY
            fillPaint.resetFill()
            fillPaint.color = severityColorArgb
            canvas.drawCircle(dotCx, dotCy, dotRadius, fillPaint)

            // Libellé court
            val textX = dotCx + dotRadius + gap
            val fm = overlaySubPaint.fontMetrics
            val textBaseline = centerY - (fm.ascent + fm.descent) * 0.5f
            overlaySubPaint.color = applyAlpha(Color.WHITE, 0.94f)
            canvas.drawText(labelText, textX, textBaseline, overlaySubPaint)
        } finally {
            fillPaint.resetFill()
            strokePaint.resetStroke()
            overlaySubPaint.resetOverlayText(Paint.Align.CENTER, subTypeface)
        }
    }

    private fun drawScene(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float,
        particleScale: Float,
        forWallpaper: Boolean
    ) {
        if (alpha <= 0.005f) return

        // Fond dégradé céleste 100 % opaque (fillPaint.resetFill() garantit alpha = 255 avant shader)
        val baseColors = WeatherScenePalette.skyColors(scene)
        val opaqueSkyColors = IntArray(baseColors.size) { idx ->
            (baseColors[idx] or 0xFF000000.toInt()).let { col ->
                if (alpha >= 0.999f) col else applyAlpha(col, alpha)
            }
        }
        fillPaint.resetFill()
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height,
            opaqueSkyColors,
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()

        val time = engine.elapsedSeconds
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        // En mode fond d'écran, adoucit légèrement les éléments pour préserver la lisibilité des icônes
        val wallpaperTone = if (forWallpaper) 0.78f else 1.0f

        // Effets atmosphériques d'arrière-plan (aurores, étoiles filantes, cirrus, halo, arc-en-ciel, fumée)
        variantRenderer.drawAtmosphericPreEffects(
            canvas = canvas,
            width = width,
            height = height,
            scene = scene,
            engine = engine,
            alpha = alpha * wallpaperTone
        )

        val v = scene.variant
        when (scene.kind) {
            SceneKind.CLEAR_DAY -> {
                drawSunWithHalo(
                    canvas = canvas,
                    cx = width * 0.80f,
                    cy = height * 0.16f,
                    minDim = min(width, height),
                    time = time,
                    alpha = alpha * wallpaperTone * if (v == WeatherVariant.SUNNY_BRIGHT) 1.0f else 0.90f,
                    warmColor = if (v == WeatherVariant.HEAT_WAVE || v == WeatherVariant.TORRID) 0xFFFFB24D.toInt() else 0xFFFFD86B.toInt(),
                    sizeFactor = if (v == WeatherVariant.SUNNY_BRIGHT || v == WeatherVariant.TORRID) 1.18f else 1.0f
                )
            }

            SceneKind.CLEAR_NIGHT -> {
                drawStars(canvas, width, height, engine, time, alpha * wallpaperTone)
                drawCrescentMoon(
                    canvas = canvas,
                    cx = width * 0.78f,
                    cy = height * 0.16f,
                    radius = min(width, height) * 0.068f,
                    alpha = alpha * wallpaperTone
                )
                if (scene.cloudCoverage > 0.1f) {
                    drawClouds(canvas, width, height, engine, scene.cloudCoverage, true, false, alpha * 0.50f * wallpaperTone, particleScale)
                }
            }

            SceneKind.CLEAR_DAWN_DUSK -> {
                val sunY = if (forWallpaper) 0.28f else if (scene.timeOfDay == TimeOfDay.DAWN) 0.44f else 0.48f
                drawHorizonGlow(canvas, width, height, sunY, alpha * wallpaperTone, scene.timeOfDay == TimeOfDay.DAWN)
                drawSunWithHalo(
                    canvas = canvas,
                    cx = width * 0.50f,
                    cy = height * sunY,
                    minDim = min(width, height),
                    time = time,
                    alpha = alpha * 0.82f * wallpaperTone,
                    warmColor = 0xFFFFB26B.toInt(),
                    sizeFactor = 1.2f
                )
                if (scene.cloudCoverage > 0.1f) {
                    drawClouds(canvas, width, height, engine, scene.cloudCoverage, false, false, alpha * 0.42f * wallpaperTone, particleScale)
                }
            }

            SceneKind.CLOUDY -> {
                if (isNight) {
                    drawStars(canvas, width, height, engine, time, alpha * 0.42f * wallpaperTone)
                } else if (scene.cloudCoverage < 0.85f || v == WeatherVariant.VEILED || v == WeatherVariant.SUNNY_BREAKS) {
                    val sunAlpha = when (v) {
                        WeatherVariant.VEILED -> 0.42f
                        WeatherVariant.SUNNY_SLIGHT -> 0.48f
                        WeatherVariant.SUNNY_BREAKS -> 0.65f
                        else -> 0.52f
                    }
                    drawSunWithHalo(
                        canvas = canvas,
                        cx = width * 0.82f,
                        cy = height * 0.14f,
                        minDim = min(width, height),
                        time = time,
                        alpha = alpha * sunAlpha * wallpaperTone,
                        warmColor = 0xFFFFD86B.toInt(),
                        sizeFactor = if (v == WeatherVariant.VEILED) 1.05f else 0.8f
                    )
                }
                if (v != WeatherVariant.VEILED) {
                    drawClouds(canvas, width, height, engine, scene.cloudCoverage, isNight, false, alpha * wallpaperTone, particleScale)
                }
            }

            SceneKind.FOG -> {
                val fogAlpha = when (v) {
                    WeatherVariant.DENSE_FOG, WeatherVariant.FREEZING_FOG -> 1.15f
                    WeatherVariant.FOG_BANKS -> 0.72f
                    WeatherVariant.DRY_MIST, WeatherVariant.SAND_HAZE -> 0.55f
                    else -> 1.0f
                }
                drawFogLayers(canvas, width, height, engine, isNight, (alpha * fogAlpha).coerceAtMost(1f) * wallpaperTone, particleScale)
            }

            SceneKind.RAIN -> {
                drawClouds(canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.8f), isNight, true, alpha * 0.72f * wallpaperTone, particleScale)
                val baseCount = when (v) {
                    WeatherVariant.DRIZZLE -> 30
                    WeatherVariant.LIGHT_RAIN, WeatherVariant.SCATTERED_RAIN -> 48
                    WeatherVariant.MODERATE_RAIN, WeatherVariant.SLEET,
                    WeatherVariant.FREEZING_SLEET, WeatherVariant.FREEZING_RAIN -> 78
                    WeatherVariant.POURING_RAIN -> 114
                    else -> when (scene.intensity) {
                        0, 1 -> 44
                        2 -> 76
                        else -> 108
                    }
                }
                val rainCount = (baseCount * particleScale).toInt().coerceIn(12, engine.rainDrops.size)
                val isIceRain = v == WeatherVariant.SLEET || v == WeatherVariant.FREEZING_SLEET || v == WeatherVariant.FREEZING_RAIN
                val rainAlpha = if (v == WeatherVariant.DRIZZLE) 0.52f else if (scene.intensity <= 1) 0.75f else 0.92f
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = scene.windSpeedKmh,
                    alpha = alpha * wallpaperTone * rainAlpha,
                    lengthScale = if (v == WeatherVariant.DRIZZLE) 0.55f else if (isIceRain) 0.72f else 1.0f,
                    thicknessScale = if (v == WeatherVariant.DRIZZLE) 0.72f else if (isIceRain) 1.35f else 1.0f
                )
                fillPaint.resetFill()
                fillPaint.color = applyAlpha(0xFFCADAE8.toInt(), 0.05f * alpha)
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
            }

            SceneKind.HEAVY_SHOWERS -> {
                drawClouds(canvas, width, height, engine, 1.0f, true, true, alpha * 0.82f * wallpaperTone, particleScale)
                val pulse = if (v == WeatherVariant.SHOWERS) {
                    (0.55f + 0.45f * sin(time * 0.55f)).coerceIn(0.35f, 1.0f)
                } else {
                    1.0f
                }
                val rainCount = (ParticleEngine.MAX_RAIN * pulse * particleScale).toInt().coerceIn(22, engine.rainDrops.size)
                val hurricaneBoost = if ((v?.hurricaneCategory ?: 0) >= 3) 2.4f else 1.0f
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 28.0) * hurricaneBoost,
                    alpha = alpha * wallpaperTone,
                    lengthScale = if ((v?.hurricaneCategory ?: 0) >= 2) 1.35f else 1.1f,
                    thicknessScale = if (v == WeatherVariant.POURING_RAIN) 1.25f else 1.05f
                )
                fillPaint.resetFill()
                fillPaint.color = applyAlpha(0xFF1A2636.toInt(), 0.14f * alpha)
                canvas.drawRect(0f, 0f, width, height, fillPaint)
                fillPaint.resetFill()
            }

            SceneKind.SNOW -> {
                drawClouds(canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.75f), isNight, false, alpha * 0.62f * wallpaperTone, particleScale)
                val baseCount = when (v) {
                    WeatherVariant.LIGHT_SNOW -> 36
                    WeatherVariant.WET_SNOW -> 58
                    WeatherVariant.SNOW_PELLETS -> 62
                    WeatherVariant.POWDER_SNOW -> 72
                    WeatherVariant.SNOW_DRIFTS, WeatherVariant.WINTER_STORM, WeatherVariant.BLIZZARD -> ParticleEngine.MAX_SNOW
                    else -> when (scene.intensity) {
                        0, 1 -> 40
                        2 -> 64
                        else -> ParticleEngine.MAX_SNOW
                    }
                }
                val radiusScale = when (v) {
                    WeatherVariant.WET_SNOW -> 1.55f
                    WeatherVariant.POWDER_SNOW -> 0.72f
                    WeatherVariant.SNOW_PELLETS -> 0.85f
                    WeatherVariant.LIGHT_SNOW -> 0.80f
                    else -> 1.0f
                }
                val snowCount = (baseCount * particleScale).toInt().coerceIn(15, engine.snowFlakes.size)
                drawSnow(canvas, width, height, engine, snowCount, alpha * wallpaperTone, radiusScale)
            }

            SceneKind.THUNDERSTORM -> {
                drawClouds(canvas, width, height, engine, 1.0f, true, true, alpha * 0.88f * wallpaperTone, particleScale)
                if (v != WeatherVariant.DRY_THUNDERSTORM) {
                    val baseRain = when (v) {
                        WeatherVariant.ISOLATED_THUNDERSTORMS -> 62
                        WeatherVariant.FUNNEL_CLOUD, WeatherVariant.WATERSPOUT -> 50
                        else -> ParticleEngine.MAX_RAIN
                    }
                    val rainCount = (baseRain * particleScale).toInt().coerceIn(24, engine.rainDrops.size)
                    drawRain(canvas, width, height, engine, rainCount, maxOf(scene.windSpeedKmh, 30.0), alpha * wallpaperTone)
                }
                if (engine.lightningAlpha > 0.02f) {
                    val flashScale = if (forWallpaper) 0.55f else 1.0f
                    drawLightning(
                        canvas = canvas,
                        width = width,
                        height = height,
                        xFraction = engine.lightningBoltX,
                        seed = engine.lightningBoltSeed,
                        flashAlpha = engine.lightningAlpha * alpha * flashScale
                    )
                }
            }

            SceneKind.HAIL -> {
                drawClouds(canvas, width, height, engine, 1.0f, true, true, alpha * 0.88f * wallpaperTone, particleScale)
                val rainCount = (72 * particleScale).toInt().coerceIn(20, engine.rainDrops.size)
                val hailCount = (ParticleEngine.MAX_HAIL * particleScale).toInt().coerceIn(16, engine.hailStones.size)
                drawRain(canvas, width, height, engine, rainCount, maxOf(scene.windSpeedKmh, 26.0), alpha * 0.62f * wallpaperTone)
                drawHail(canvas, width, height, engine, hailCount, maxOf(scene.windSpeedKmh, 24.0), alpha * wallpaperTone)
                if (engine.lightningAlpha > 0.04f) {
                    val flashScale = if (forWallpaper) 0.35f else 1.0f
                    fillPaint.resetFill()
                    fillPaint.color = applyAlpha(Color.WHITE, engine.lightningAlpha * 0.25f * alpha * flashScale)
                    canvas.drawRect(0f, 0f, width, height, fillPaint)
                    fillPaint.resetFill()
                }
            }
        }

        // Effets de variante au-dessus (sol, givre, verglas noir, haboob, spirales tropicales, tornades, voiles)
        variantRenderer.drawVariantEffects(
            canvas = canvas,
            width = width,
            height = height,
            scene = scene,
            engine = engine,
            alpha = alpha * wallpaperTone,
            particleScale = particleScale
        )
    }

    private fun drawSunWithHalo(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        minDim: Float,
        time: Float,
        alpha: Float,
        warmColor: Int,
        sizeFactor: Float
    ) {
        val pulse = 1f + sin(time * 0.85f) * 0.06f
        val baseRadius = minDim * 0.095f * sizeFactor

        // Halo atmosphérique large
        val haloRadius = baseRadius * 4.4f * pulse
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            cx, cy, haloRadius,
            intArrayOf(
                applyAlpha(warmColor, 0.42f * alpha),
                applyAlpha(warmColor, 0.14f * alpha),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, haloRadius, fillPaint)
        fillPaint.resetFill()

        // Rayons solaires très doux
        strokePaint.resetStroke(10f * sizeFactor)
        strokePaint.color = applyAlpha(warmColor, 0.14f * alpha)
        val rayCount = 8
        for (i in 0 until rayCount) {
            val angle = (i * (2f * PI / rayCount)) + time * 0.04f
            val inner = baseRadius * 1.15f
            val outer = baseRadius * (2.35f + sin(time * 0.6f + i) * 0.22f)
            canvas.drawLine(
                cx + cos(angle).toFloat() * inner,
                cy + sin(angle).toFloat() * inner,
                cx + cos(angle).toFloat() * outer,
                cy + sin(angle).toFloat() * outer,
                strokePaint
            )
        }
        strokePaint.resetStroke()

        // Disque solaire lumineux
        val discRadius = baseRadius * 1.4f
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            cx, cy, discRadius,
            intArrayOf(
                applyAlpha(0xFFFFF8DC.toInt(), 0.96f * alpha),
                applyAlpha(warmColor, 0.82f * alpha),
                applyAlpha(warmColor, 0f)
            ),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, discRadius, fillPaint)
        fillPaint.resetFill()
    }

    private fun drawHorizonGlow(
        canvas: Canvas,
        width: Float,
        height: Float,
        yFraction: Float,
        alpha: Float,
        isDawn: Boolean
    ) {
        val glowColor = if (isDawn) 0xFFFFB07A.toInt() else 0xFFFF7F5E.toInt()
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            width * 0.5f,
            height * yFraction,
            width * 0.9f,
            intArrayOf(
                applyAlpha(glowColor, 0.52f * alpha),
                applyAlpha(glowColor, 0.15f * alpha),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()
    }

    private fun drawCrescentMoon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Float
    ) {
        val haloRadius = radius * 3.8f
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            cx, cy, haloRadius,
            intArrayOf(
                applyAlpha(0xFFF0F4FF.toInt(), 0.24f * alpha),
                applyAlpha(0xFFF0F4FF.toInt(), 0.06f * alpha),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, haloRadius, fillPaint)
        fillPaint.resetFill()

        // Découpe propre du croissant en calque local DST_OUT (aucun disque parasite visible sur l'aurore)
        val pad = radius * 1.35f
        val moonLayer = canvas.saveLayer(cx - pad, cy - pad, cx + pad, cy + pad, null)
        try {
            fillPaint.color = applyAlpha(0xFFF0F4FF.toInt(), 0.92f * alpha)
            canvas.drawCircle(cx, cy, radius, fillPaint)

            fillPaint.xfermode = dstOutXfermode
            fillPaint.color = Color.BLACK
            canvas.drawCircle(cx + radius * 0.36f, cy - radius * 0.22f, radius * 0.88f, fillPaint)
        } finally {
            fillPaint.resetFill()
            canvas.restoreToCount(moonLayer)
        }
    }

    private fun drawStars(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        time: Float,
        alpha: Float
    ) {
        fillPaint.resetFill()
        for (star in engine.stars) {
            val twinkle = 0.35f + 0.65f * ((sin(time * star.speed + star.phase) + 1f) * 0.5f)
            fillPaint.color = applyAlpha(Color.WHITE, twinkle * alpha * 0.85f)
            canvas.drawCircle(star.x * width, star.y * height, star.radius, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawClouds(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        coverage: Float,
        isNight: Boolean,
        isStormy: Boolean,
        alpha: Float,
        particleScale: Float
    ) {
        val scaledCoverage = (coverage * (0.65f + particleScale * 0.35f)).coerceIn(0.25f, 1f)
        val activeClouds = (engine.clouds.size * scaledCoverage).toInt().coerceAtLeast(3)
        val baseColor = when {
            isStormy -> 0xFF283447.toInt()
            isNight -> 0xFF4B5E7A.toInt()
            else -> 0xFFEAF2FA.toInt()
        }

        fillPaint.resetFill()
        for (i in 0 until activeClouds) {
            val cloud = engine.clouds[i]
            val cx = cloud.x * width
            val cy = cloud.y * height
            val w = width * 0.34f * cloud.scale
            val h = w * 0.32f
            val layerAlpha = when (cloud.layer) {
                0 -> 0.14f
                1 -> 0.20f
                else -> 0.26f
            } * cloud.alphaFactor * alpha

            fillPaint.color = applyAlpha(baseColor, layerAlpha)
            scratchRect.set(cx - w * 0.5f, cy - h * 0.15f, cx + w * 0.5f, cy - h * 0.15f + h * 0.72f)
            canvas.drawOval(scratchRect, fillPaint)
            canvas.drawCircle(cx - w * 0.18f, cy - h * 0.08f, h * 0.48f, fillPaint)
            canvas.drawCircle(cx + w * 0.06f, cy - h * 0.20f, h * 0.58f, fillPaint)
            canvas.drawCircle(cx + w * 0.26f, cy - h * 0.02f, h * 0.40f, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawFogLayers(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        isNight: Boolean,
        alpha: Float,
        particleScale: Float
    ) {
        val fogColor = if (isNight) 0xFF8EA0B5.toInt() else 0xFFF0F4F8.toInt()
        val count = (engine.fogBands.size * particleScale).toInt().coerceIn(3, engine.fogBands.size)
        for (i in 0 until count) {
            val band = engine.fogBands[i]
            val w = width * band.widthFraction
            val h = height * band.heightFraction
            val left = band.x * width - w * 0.5f
            val top = band.y * height
            fillPaint.resetFill()
            fillPaint.shader = LinearGradient(
                0f, top, 0f, top + h,
                intArrayOf(
                    Color.TRANSPARENT,
                    applyAlpha(fogColor, band.alpha * alpha),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            scratchRect.set(left, top, left + w, top + h)
            canvas.drawOval(scratchRect, fillPaint)
            fillPaint.resetFill()
        }
    }

    private fun drawRain(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        count: Int,
        windSpeedKmh: Double,
        alpha: Float,
        lengthScale: Float = 1.0f,
        thicknessScale: Float = 1.0f
    ) {
        val slant = ((windSpeedKmh / 28.0).toFloat().coerceIn(0.10f, 2.6f)) * 0.018f * engine.windDirX
        val safeCount = count.coerceIn(0, engine.rainDrops.size)
        strokePaint.resetStroke()
        for (i in 0 until safeCount) {
            val drop = engine.rainDrops[i]
            if (!drop.x.isFinite() || !drop.y.isFinite()) continue
            val startX = drop.x * width
            val startY = drop.y * height
            val endX = startX + slant * width
            val endY = startY + drop.length * lengthScale * height
            strokePaint.color = applyAlpha(0xFFD5ECFF.toInt(), drop.alpha * alpha)
            strokePaint.strokeWidth = drop.thickness * thicknessScale
            canvas.drawLine(startX, startY, endX, endY, strokePaint)
        }
        strokePaint.resetStroke()
    }

    private fun drawSnow(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        count: Int,
        alpha: Float,
        radiusScale: Float = 1.0f
    ) {
        val safeCount = count.coerceIn(0, engine.snowFlakes.size)
        fillPaint.resetFill()
        for (i in 0 until safeCount) {
            val flake = engine.snowFlakes[i]
            if (!flake.x.isFinite() || !flake.y.isFinite()) continue
            fillPaint.color = applyAlpha(Color.WHITE, flake.alpha * alpha)
            canvas.drawCircle(flake.x * width, flake.y * height, flake.radius * radiusScale, fillPaint)
        }
        fillPaint.resetFill()
    }

    private fun drawHail(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        count: Int,
        windSpeedKmh: Double,
        alpha: Float
    ) {
        val slant = ((windSpeedKmh / 25.0).toFloat().coerceIn(0.2f, 1.2f)) * 10f
        val safeCount = count.coerceIn(0, engine.hailStones.size)
        fillPaint.resetFill()
        strokePaint.resetStroke()
        for (i in 0 until safeCount) {
            val hail = engine.hailStones[i]
            if (!hail.x.isFinite() || !hail.y.isFinite()) continue
            val cx = hail.x * width
            val cy = hail.y * height
            strokePaint.color = applyAlpha(0xFFEAF7FF.toInt(), hail.alpha * 0.55f * alpha)
            strokePaint.strokeWidth = hail.size * 0.65f
            canvas.drawLine(cx - slant * 0.5f, cy - hail.size * 3f, cx, cy, strokePaint)

            fillPaint.color = applyAlpha(Color.WHITE, hail.alpha * alpha)
            canvas.drawCircle(cx, cy, hail.size, fillPaint)
        }
        fillPaint.resetFill()
        strokePaint.resetStroke()
    }

    private fun drawLightning(
        canvas: Canvas,
        width: Float,
        height: Float,
        xFraction: Float,
        seed: Int,
        flashAlpha: Float
    ) {
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFFEAF2FF.toInt(), flashAlpha * 0.34f)
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()

        val rng = Random(seed)
        scratchPath.reset()
        var currentX = xFraction * width
        var currentY = height * 0.04f
        scratchPath.moveTo(currentX, currentY)
        repeat(7) {
            currentX += (rng.nextFloat() - 0.5f) * width * 0.11f
            currentY += height * (0.04f + rng.nextFloat() * 0.04f)
            scratchPath.lineTo(currentX, currentY)
        }

        strokePaint.resetStroke(3.5f)
        strokePaint.color = applyAlpha(0xFFF3F8FF.toInt(), flashAlpha * 0.85f)
        canvas.drawPath(scratchPath, strokePaint)

        strokePaint.strokeWidth = 12f
        strokePaint.color = applyAlpha(0xFFB5D8FF.toInt(), flashAlpha * 0.38f)
        canvas.drawPath(scratchPath, strokePaint)
        strokePaint.resetStroke()
    }

    private fun drawReadabilityScrim(
        canvas: Canvas,
        width: Float,
        height: Float,
        forWallpaper: Boolean
    ) {
        if (cachedScrimHeight != height || cachedScrimWidth != width) {
            cachedScrimHeight = height
            cachedScrimWidth = width
            cachedAppScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.14f),
                    Color.TRANSPARENT,
                    applyAlpha(Color.BLACK, 0.18f),
                    applyAlpha(Color.BLACK, 0.34f)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            // Voile homogène léger pour garantir la lisibilité des icônes sur l'écran d'accueil et de verrouillage
            cachedWallpaperScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.20f),
                    applyAlpha(Color.BLACK, 0.18f),
                    applyAlpha(Color.BLACK, 0.22f),
                    applyAlpha(Color.BLACK, 0.32f)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        fillPaint.resetFill()
        fillPaint.shader = if (forWallpaper) cachedWallpaperScrimShader else cachedAppScrimShader
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()
    }

    companion object {
        fun applyAlpha(color: Int, factor: Float): Int {
            val baseAlpha = Color.alpha(color)
            val newAlpha = (baseAlpha * factor.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
            return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
        }

        internal fun Paint.resetFill() {
            shader = null
            colorFilter = null
            maskFilter = null
            pathEffect = null
            xfermode = null
            clearShadowLayer()
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        internal fun Paint.resetStroke(width: Float = 1f) {
            shader = null
            colorFilter = null
            maskFilter = null
            pathEffect = null
            xfermode = null
            clearShadowLayer()
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = width
            color = Color.WHITE
        }

        internal fun Paint.resetOverlayText(align: Paint.Align, face: Typeface?) {
            shader = null
            colorFilter = null
            maskFilter = null
            pathEffect = null
            xfermode = null
            clearShadowLayer()
            isAntiAlias = true
            style = Paint.Style.FILL
            textAlign = align
            typeface = face
            color = Color.WHITE
        }
    }
}
