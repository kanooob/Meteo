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
                0xFF0B418C.toInt(),
                0xFF1A69C4.toInt(),
                0xFF3993E2.toInt(),
                0xFF72BDF3.toInt(),
                0xFFC2E3FA.toInt()
            )
            SceneKind.CLEAR_NIGHT -> {
                val illum = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
                modulateNightSky(
                    intArrayOf(
                        0xFF040714.toInt(),
                        0xFF09132E.toInt(),
                        0xFF11214A.toInt(),
                        0xFF1B3063.toInt(),
                        0xFF283E76.toInt()
                    ),
                    illum
                )
            }
            SceneKind.CLEAR_DAWN_DUSK -> if (isDawn) {
                intArrayOf(
                    0xFF1A1F4A.toInt(),
                    0xFF4F386D.toInt(),
                    0xFFAD5D7E.toInt(),
                    0xFFEA9371.toInt(),
                    0xFFFFCFA0.toInt()
                )
            } else {
                intArrayOf(
                    0xFF121536.toInt(),
                    0xFF442A5E.toInt(),
                    0xFF9C4468.toInt(),
                    0xFFE0734C.toInt(),
                    0xFFF7B26B.toInt()
                )
            }
            SceneKind.CLOUDY -> when {
                isNight -> intArrayOf(
                    0xFF0E1626.toInt(),
                    0xFF182438.toInt(),
                    0xFF24334C.toInt(),
                    0xFF324460.toInt(),
                    0xFF425673.toInt()
                )
                isDawn -> intArrayOf(
                    0xFF2E3557.toInt(),
                    0xFF564B6E.toInt(),
                    0xFF8C667E.toInt(),
                    0xFFC28E82.toInt(),
                    0xFFE6B69C.toInt()
                )
                isDusk -> intArrayOf(
                    0xFF1E2444.toInt(),
                    0xFF44395C.toInt(),
                    0xFF78516E.toInt(),
                    0xFFAD746A.toInt(),
                    0xFFD4977E.toInt()
                )
                else -> intArrayOf(
                    0xFF314A66.toInt(),
                    0xFF476380.toInt(),
                    0xFF637F9B.toInt(),
                    0xFF859FB8.toInt(),
                    0xFFABC0D4.toInt()
                )
            }
            SceneKind.FOG -> if (isNight) {
                intArrayOf(
                    0xFF121924.toInt(),
                    0xFF1E2836.toInt(),
                    0xFF2C3848.toInt(),
                    0xFF3D4A5B.toInt(),
                    0xFF4E5C6D.toInt()
                )
            } else {
                intArrayOf(
                    0xFF4E6070.toInt(),
                    0xFF6B7D8C.toInt(),
                    0xFF8B9BA8.toInt(),
                    0xFFABB8C2.toInt(),
                    0xFFC9D3DC.toInt()
                )
            }
            SceneKind.RAIN -> if (isNight) {
                intArrayOf(
                    0xFF0A1220.toInt(),
                    0xFF132033.toInt(),
                    0xFF1E3047.toInt(),
                    0xFF2C425D.toInt(),
                    0xFF3D5571.toInt()
                )
            } else {
                intArrayOf(
                    0xFF1E3147.toInt(),
                    0xFF2C425C.toInt(),
                    0xFF3F5773.toInt(),
                    0xFF5A738F.toInt(),
                    0xFF7890A9.toInt()
                )
            }
            SceneKind.HEAVY_SHOWERS -> intArrayOf(
                0xFF101926.toInt(),
                0xFF192638.toInt(),
                0xFF25374D.toInt(),
                0xFF344A63.toInt(),
                0xFF465E79.toInt()
            )
            SceneKind.SNOW -> if (isNight) {
                intArrayOf(
                    0xFF0E1729.toInt(),
                    0xFF192840.toInt(),
                    0xFF263B59.toInt(),
                    0xFF385070.toInt(),
                    0xFF4D6686.toInt()
                )
            } else {
                intArrayOf(
                    0xFF3A5674.toInt(),
                    0xFF557391.toInt(),
                    0xFF7895B0.toInt(),
                    0xFFA1B9CE.toInt(),
                    0xFFCBDCEB.toInt()
                )
            }
            SceneKind.THUNDERSTORM -> intArrayOf(
                0xFF0A0F1D.toInt(),
                0xFF141B2F.toInt(),
                0xFF202A44.toInt(),
                0xFF2E3C59.toInt(),
                0xFF3F5070.toInt()
            )
            SceneKind.HAIL -> intArrayOf(
                0xFF0E1826.toInt(),
                0xFF1A283C.toInt(),
                0xFF283A52.toInt(),
                0xFF3A4F6A.toInt(),
                0xFF4F6682.toInt()
            )
        }
    }

    private fun modulateNightSky(base: IntArray, illumination: Float): IntArray {
        val factor = 0.52f + illumination.coerceIn(0f, 1f) * 0.85f
        return IntArray(base.size) { i ->
            val c = base[i]
            val r = (Color.red(c) * factor + 6f * illumination).toInt().coerceIn(0, 255)
            val g = (Color.green(c) * factor + 10f * illumination).toInt().coerceIn(0, 255)
            val b = (Color.blue(c) * factor + 18f * illumination).toInt().coerceIn(0, 255)
            Color.argb(255, r, g, b)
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

    private val atmosphericTextures = AtmosphericTextures()
    private val disasterRenderer = DisasterSceneRenderer(atmosphericTextures)
    private val variantRenderer = WeatherVariantRenderer()
    private val atmosphericDrawer = AtmosphericSceneDrawer(atmosphericTextures)
    private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Positions harmonisées des 5 arrêts de ciel
    private val fiveStopPositions = floatArrayOf(0f, 0.24f, 0.52f, 0.78f, 1f)

    // Cache simple des shaders de lisibilité pour éviter les allocations par image
    private var cachedScrimHeight = -1f
    private var cachedScrimWidth = -1f
    private var cachedScrimBright = false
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

        // 5. Voile de lisibilité adaptatif (plus soutenu sur ciels très clairs : plein soleil, neige, sable, brouillard)
        drawReadabilityScrim(canvas, width, height, activeScene, forWallpaper)
        // 6. Finition photographique (vignettage très léger + grain anti-banding imperceptible)
        atmosphericDrawer.drawAtmosphericFinish(canvas, width, height, activeScene, forWallpaper)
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
            if (opaqueSkyColors.size == 5) fiveStopPositions else null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.resetFill()

        val time = engine.elapsedSeconds
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        val light = SceneLightingResolver.resolve(scene)
        // En mode fond d'écran, adoucit légèrement les éléments pour préserver la lisibilité des icônes
        val wallpaperTone = if (forWallpaper) 0.80f else 1.0f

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
                atmosphericDrawer.drawSunPremium(
                    canvas = canvas,
                    cx = width * light.xFraction,
                    cy = height * light.yFraction,
                    minDim = min(width, height),
                    time = time,
                    alpha = alpha * wallpaperTone * if (v == WeatherVariant.SUNNY_BRIGHT) 1.0f else 0.90f,
                    warmColor = if (v == WeatherVariant.HEAT_WAVE || v == WeatherVariant.TORRID) 0xFFFFB24D.toInt() else 0xFFFFD873.toInt(),
                    sizeFactor = if (v == WeatherVariant.SUNNY_BRIGHT || v == WeatherVariant.TORRID) 1.15f else 1.0f,
                    showCrepuscularRays = false
                )
                if (scene.cloudCoverage > 0.14f) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage * 0.65f,
                        light, alpha * 0.42f * wallpaperTone, particleScale, isStormy = false
                    )
                }
            }

            SceneKind.CLEAR_NIGHT -> {
                val moonIllum = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
                if (scene.cloudCoverage <= 0.25f) {
                    val milkyWayFactor = ((1f - moonIllum * 0.88f) * (1f - scene.cloudCoverage * 2.2f)).coerceIn(0f, 1f)
                    if (milkyWayFactor > 0.04f) {
                        atmosphericDrawer.drawMilkyWay(canvas, width, height, alpha * wallpaperTone * milkyWayFactor * 1.25f)
                    }
                }
                val starsFactor = (1.12f - moonIllum * 0.52f).coerceIn(0.45f, 1.15f)
                atmosphericDrawer.drawStarsRich(canvas, width, height, engine, time, alpha * wallpaperTone * starsFactor)
                atmosphericDrawer.drawMoonPremium(
                    canvas = canvas,
                    cx = width * light.xFraction,
                    cy = height * light.yFraction,
                    radius = min(width, height) * 0.068f,
                    alpha = alpha * wallpaperTone,
                    moonInfo = scene.moonInfo
                )
                if (scene.cloudCoverage > 0.10f) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage,
                        light, alpha * 0.52f * wallpaperTone, particleScale, isStormy = false
                    )
                }
            }

            SceneKind.CLEAR_DAWN_DUSK -> {
                val sunX = width * light.xFraction
                val sunY = light.yFraction
                drawHorizonGlow(canvas, width, height, sunY, alpha * wallpaperTone, scene.timeOfDay == TimeOfDay.DAWN)
                atmosphericDrawer.drawSunPremium(
                    canvas = canvas,
                    cx = sunX,
                    cy = height * sunY,
                    minDim = min(width, height),
                    time = time,
                    alpha = alpha * 0.88f * wallpaperTone,
                    warmColor = if (scene.timeOfDay == TimeOfDay.DAWN) 0xFFFFB980.toInt() else 0xFFFF935C.toInt(),
                    sizeFactor = 1.22f,
                    showCrepuscularRays = true
                )
                if (scene.cloudCoverage > 0.08f) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.28f),
                        light, alpha * 0.62f * wallpaperTone, particleScale, isStormy = false
                    )
                }
            }

            SceneKind.CLOUDY -> {
                if (isNight) {
                    val moonIllum = (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
                    val starsFactor = (1.0f - moonIllum * 0.45f).coerceIn(0.4f, 1.0f)
                    atmosphericDrawer.drawStarsRich(canvas, width, height, engine, time, alpha * 0.44f * starsFactor * wallpaperTone)
                    atmosphericDrawer.drawMoonPremium(
                        canvas = canvas,
                        cx = width * light.xFraction,
                        cy = height * light.yFraction,
                        radius = min(width, height) * 0.056f,
                        alpha = alpha * 0.72f * wallpaperTone,
                        moonInfo = scene.moonInfo
                    )
                } else if (scene.cloudCoverage < 0.85f || v == WeatherVariant.VEILED || v == WeatherVariant.SUNNY_BREAKS) {
                    val sunAlpha = when (v) {
                        WeatherVariant.VEILED -> 0.48f
                        WeatherVariant.SUNNY_SLIGHT -> 0.56f
                        WeatherVariant.SUNNY_BREAKS -> 0.72f
                        else -> 0.58f
                    }
                    atmosphericDrawer.drawSunPremium(
                        canvas = canvas,
                        cx = width * light.xFraction,
                        cy = height * light.yFraction,
                        minDim = min(width, height),
                        time = time,
                        alpha = alpha * sunAlpha * wallpaperTone,
                        warmColor = 0xFFFFD975.toInt(),
                        sizeFactor = if (v == WeatherVariant.VEILED) 1.05f else 0.86f,
                        showCrepuscularRays = v == WeatherVariant.SUNNY_BREAKS
                    )
                }
                if (v != WeatherVariant.VEILED) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage,
                        light, alpha * wallpaperTone, particleScale, isStormy = v == WeatherVariant.GREY
                    )
                }
            }

            SceneKind.FOG -> {
                val fogAlpha = when (v) {
                    WeatherVariant.DENSE_FOG, WeatherVariant.FREEZING_FOG -> 1.15f
                    WeatherVariant.FOG_BANKS -> 0.72f
                    WeatherVariant.DRY_MIST, WeatherVariant.SAND_HAZE -> 0.55f
                    else -> 1.0f
                }
                drawFogLayers(canvas, width, height, engine, light, (alpha * fogAlpha).coerceAtMost(1f) * wallpaperTone, particleScale)
            }

            SceneKind.RAIN -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.82f),
                    light, alpha * 0.86f * wallpaperTone, particleScale, isStormy = true
                )
                val baseCount = when (v) {
                    WeatherVariant.DRIZZLE -> 30
                    WeatherVariant.LIGHT_RAIN, WeatherVariant.SCATTERED_RAIN -> 46
                    WeatherVariant.MODERATE_RAIN, WeatherVariant.SLEET,
                    WeatherVariant.FREEZING_SLEET, WeatherVariant.FREEZING_RAIN -> 70
                    WeatherVariant.POURING_RAIN -> 104
                    else -> when (scene.intensity) {
                        0, 1 -> 44
                        2 -> 68
                        else -> 98
                    }
                }
                val rainCount = (baseCount * particleScale).toInt().coerceIn(12, engine.rainDrops.size)
                val isIceRain = v == WeatherVariant.SLEET || v == WeatherVariant.FREEZING_SLEET || v == WeatherVariant.FREEZING_RAIN
                val rainAlpha = if (v == WeatherVariant.DRIZZLE) 0.45f else if (scene.intensity <= 1) 0.65f else 0.82f
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = scene.windSpeedKmh,
                    alpha = alpha * wallpaperTone * rainAlpha,
                    lengthScale = if (v == WeatherVariant.DRIZZLE) 0.52f else if (isIceRain) 0.70f else 0.92f,
                    thicknessScale = if (v == WeatherVariant.DRIZZLE) 0.65f else if (isIceRain) 1.25f else 0.88f
                )
            }

            SceneKind.HEAVY_SHOWERS -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, 1.0f,
                    light, alpha * 0.92f * wallpaperTone, particleScale, isStormy = true
                )
                val pulse = if (v == WeatherVariant.SHOWERS) {
                    (0.55f + 0.45f * sin(time * 0.55f)).coerceIn(0.35f, 1.0f)
                } else {
                    1.0f
                }
                val rainCount = (ParticleEngine.MAX_RAIN * 0.88f * pulse * particleScale).toInt().coerceIn(22, engine.rainDrops.size)
                val hurricaneBoost = if ((v?.hurricaneCategory ?: 0) >= 3) 2.2f else 1.0f
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 28.0) * hurricaneBoost,
                    alpha = alpha * wallpaperTone * 0.88f,
                    lengthScale = if ((v?.hurricaneCategory ?: 0) >= 2) 1.28f else 1.05f,
                    thicknessScale = if (v == WeatherVariant.POURING_RAIN) 1.10f else 0.95f
                )
            }

            SceneKind.SNOW -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.76f),
                    light, alpha * 0.78f * wallpaperTone, particleScale, isStormy = false
                )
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
                    WeatherVariant.WET_SNOW -> 1.50f
                    WeatherVariant.POWDER_SNOW -> 0.75f
                    WeatherVariant.SNOW_PELLETS -> 0.85f
                    WeatherVariant.LIGHT_SNOW -> 0.80f
                    else -> 1.0f
                }
                val snowCount = (baseCount * particleScale).toInt().coerceIn(15, engine.snowFlakes.size)
                drawSnow(canvas, width, height, engine, snowCount, alpha * wallpaperTone, radiusScale)
            }

            SceneKind.THUNDERSTORM -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, 1.0f,
                    light, alpha * 0.96f * wallpaperTone, particleScale, isStormy = true
                )
                if (v != WeatherVariant.DRY_THUNDERSTORM) {
                    val baseRain = when (v) {
                        WeatherVariant.ISOLATED_THUNDERSTORMS -> 58
                        WeatherVariant.FUNNEL_CLOUD, WeatherVariant.WATERSPOUT -> 46
                        else -> (ParticleEngine.MAX_RAIN * 0.88f).toInt()
                    }
                    val rainCount = (baseRain * particleScale).toInt().coerceIn(24, engine.rainDrops.size)
                    drawRain(canvas, width, height, engine, rainCount, maxOf(scene.windSpeedKmh, 30.0), alpha * wallpaperTone * 0.85f)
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
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, 1.0f,
                    light, alpha * 0.94f * wallpaperTone, particleScale, isStormy = true
                )
                val rainCount = (64 * particleScale).toInt().coerceIn(20, engine.rainDrops.size)
                val hailCount = (ParticleEngine.MAX_HAIL * particleScale).toInt().coerceIn(16, engine.hailStones.size)
                drawRain(canvas, width, height, engine, rainCount, maxOf(scene.windSpeedKmh, 26.0), alpha * 0.52f * wallpaperTone)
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

        // Horizon en couches (collines, ville douce, neige, givre, ruissellement, crue, feu, sécheresse, végétation)
        atmosphericDrawer.drawHorizonLandscape(
            canvas = canvas,
            width = width,
            height = height,
            scene = scene,
            light = light,
            time = time,
            alpha = alpha * wallpaperTone,
            engine = engine
        )

        // Feuilles / brins légers portés par le vent fort (incl. vigilances vent et variantes venteuses)
        if (engine.effectiveWindKmh >= 30f || engine.effectiveGustKmh >= 48f ||
            scene.windSpeedKmh >= 30.0 || scene.windGustsKmh >= 48.0 ||
            v == WeatherVariant.GUSTY || v == WeatherVariant.LAND_WIND ||
            v == WeatherVariant.WEST_WIND || v == WeatherVariant.GALE ||
            v == WeatherVariant.STRONG_WIND || v == WeatherVariant.VIOLENT_WIND ||
            v == WeatherVariant.TEMPEST
        ) {
            drawWindDebris(canvas, width, height, engine, scene, alpha * wallpaperTone, particleScale)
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

    private fun drawFogLayers(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        light: CelestialLight,
        alpha: Float,
        particleScale: Float
    ) {
        val fogColor = light.cloudLitColor
        val count = (engine.fogBands.size * particleScale).toInt().coerceIn(3, engine.fogBands.size)
        for (i in 0 until count) {
            val band = engine.fogBands[i]
            val halfPx = ParticleEngine.fogHalfWidthNorm(band) * width
            val cx = band.x * width
            if (cx + halfPx < 0f || cx - halfPx > width) continue
            val rx = width * band.widthFraction * 0.65f
            val ry = height * band.heightFraction * 0.85f
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = scratchRect,
                cx = cx,
                cy = band.y * height + ry * 0.45f,
                radiusX = rx,
                radiusY = ry,
                colorRgb = fogColor,
                alpha = (band.alpha * 1.45f * alpha).coerceAtMost(0.58f)
            )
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
        val effectiveWind = maxOf(windSpeedKmh.toFloat(), engine.effectiveWindKmh)
        val slant = ((effectiveWind / 34.0f).coerceIn(0.08f, 2.5f)) * 0.018f * engine.windDirX
        val safeCount = count.coerceIn(0, engine.rainDrops.size)
        strokePaint.resetStroke()
        for (i in 0 until safeCount) {
            val drop = engine.rainDrops[i]
            if (!drop.x.isFinite() || !drop.y.isFinite()) continue
            val startX = drop.x * width
            val startY = drop.y * height
            val endX = startX + slant * width
            val endY = startY + drop.length * lengthScale * height
            strokePaint.color = applyAlpha(0xFFD8EEFF.toInt(), drop.alpha * 0.85f * alpha)
            strokePaint.strokeWidth = (drop.thickness * thicknessScale * 0.88f).coerceAtLeast(0.9f)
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
        for (i in 0 until safeCount) {
            val flake = engine.snowFlakes[i]
            if (!flake.x.isFinite() || !flake.y.isFinite()) continue
            val r = flake.radius * radiusScale * 1.45f
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = scratchRect,
                cx = flake.x * width,
                cy = flake.y * height,
                radiusX = r,
                radiusY = r,
                colorRgb = 0xFFFFFFFF.toInt(),
                alpha = (flake.alpha * 1.1f * alpha).coerceAtMost(0.95f)
            )
        }
    }

    private fun drawWindDebris(
        canvas: Canvas,
        width: Float,
        height: Float,
        engine: ParticleEngine,
        scene: WeatherScene,
        alpha: Float,
        particleScale: Float
    ) {
        val effectiveWind = maxOf(scene.windSpeedKmh.toFloat(), engine.effectiveWindKmh, scene.windGustsKmh.toFloat() * 0.72f, engine.effectiveGustKmh * 0.72f)
        val strength = ((effectiveWind - 24.0f) / 48.0f).coerceIn(0.25f, 1.0f)
        val count = ((ParticleEngine.MAX_DEBRIS * strength) * particleScale).toInt().coerceIn(4, engine.debrisParticles.size)
        val isSand = scene.variant == WeatherVariant.SANDSTORM || scene.variant == WeatherVariant.HABOOB ||
            scene.variant == WeatherVariant.SAND_HAZE || scene.variant == WeatherVariant.DUST_CLOUD
        fillPaint.resetFill()
        for (i in 0 until count) {
            val leaf = engine.debrisParticles[i]
            if (!leaf.x.isFinite() || !leaf.y.isFinite()) continue
            val cx = leaf.x * width
            val cy = leaf.y * height
            val color = if (isSand) {
                0xFFDDB076.toInt()
            } else {
                when (leaf.tintIndex) {
                    0 -> 0xFFB8834F.toInt()
                    1 -> 0xFF8EA870.toInt()
                    else -> 0xFFCFA26E.toInt()
                }
            }
            val edgeFadeX = when {
                leaf.x < 0.02f -> ((leaf.x + 0.08f) / 0.10f).coerceIn(0f, 1f)
                leaf.x > 0.98f -> ((1.08f - leaf.x) / 0.10f).coerceIn(0f, 1f)
                else -> 1f
            }
            if (edgeFadeX <= 0.01f) continue
            val save = canvas.save()
            try {
                canvas.translate(cx, cy)
                canvas.rotate(leaf.angle)
                fillPaint.color = applyAlpha(color, leaf.alpha * strength * edgeFadeX * alpha)
                scratchRect.set(-leaf.size, -leaf.size * 0.42f, leaf.size, leaf.size * 0.42f)
                canvas.drawOval(scratchRect, fillPaint)
            } finally {
                canvas.restoreToCount(save)
            }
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
        val effectiveWind = maxOf(windSpeedKmh.toFloat(), engine.effectiveWindKmh)
        val slant = ((effectiveWind / 25.0f).coerceIn(0.2f, 1.8f)) * 10f * engine.windDirX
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
        scene: WeatherScene,
        forWallpaper: Boolean
    ) {
        val v = scene.variant
        val isBrightFullMoon = scene.timeOfDay == TimeOfDay.NIGHT &&
            (scene.moonInfo?.illuminationFraction ?: 0f) >= 0.82f &&
            scene.cloudCoverage < 0.55f
        val isBrightSky = (scene.timeOfDay == TimeOfDay.DAY && (
            scene.kind == SceneKind.CLEAR_DAY ||
                scene.kind == SceneKind.SNOW ||
                scene.kind == SceneKind.FOG
            )) || v == WeatherVariant.SAND_HAZE || v == WeatherVariant.DUST_CLOUD ||
            v == WeatherVariant.SANDSTORM || v == WeatherVariant.HABOOB ||
            v == WeatherVariant.TORRID || v == WeatherVariant.DROUGHT ||
            v == WeatherVariant.HOAR_FROST || v == WeatherVariant.HARD_FROST ||
            isBrightFullMoon

        if (cachedScrimHeight != height || cachedScrimWidth != width || cachedScrimBright != isBrightSky) {
            cachedScrimHeight = height
            cachedScrimWidth = width
            cachedScrimBright = isBrightSky
            val topBoost = if (isBrightSky) 0.08f else 0f
            val midBoost = if (isBrightSky) 0.07f else 0f
            cachedAppScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.16f + topBoost),
                    applyAlpha(Color.BLACK, 0.03f + midBoost),
                    applyAlpha(Color.BLACK, 0.20f + midBoost),
                    applyAlpha(Color.BLACK, 0.36f)
                ),
                floatArrayOf(0f, 0.30f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            // Voile homogène subtil garantissant la lisibilité des icônes sur l'écran d'accueil
            cachedWallpaperScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.22f + topBoost),
                    applyAlpha(Color.BLACK, 0.18f + midBoost),
                    applyAlpha(Color.BLACK, 0.22f + midBoost),
                    applyAlpha(Color.BLACK, 0.34f)
                ),
                floatArrayOf(0f, 0.32f, 0.72f, 1f),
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
