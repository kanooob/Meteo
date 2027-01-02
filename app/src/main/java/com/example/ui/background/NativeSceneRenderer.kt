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
import com.example.model.AlertSeverity
import com.example.model.DisasterOverlay
import com.example.model.FestiveEvent
import com.example.model.ForcedNightStyle
import com.example.model.PrecipitationScale
import com.example.model.ResolvedScenePalette
import com.example.model.SceneBrightnessResolver
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WallpaperPaletteResolver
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

    fun skyColors(scene: WeatherScene, activePalette: ResolvedScenePalette? = null): IntArray {
        val base = rawSkyColors(scene)
        val styled = applyForcedNightStyleToSky(base, scene)
        val transition = scene.celestialTransition
        val afterTransition = if (transition == null) {
            styled
        } else {
            val p = transition.progress.coerceIn(0f, 1f)
            // Conserve la vraie météo nocturne (pluie, neige, brouillard, orage, nuages) pendant la transition.
            val realNightScene = scene.copy(
                kind = when (scene.kind) {
                    SceneKind.CLEAR_DAY, SceneKind.CLEAR_DAWN_DUSK -> SceneKind.CLEAR_NIGHT
                    else -> scene.kind
                },
                timeOfDay = TimeOfDay.NIGHT,
                celestialTransition = null
            )
            val nightSky = applyForcedNightStyleToSky(rawSkyColors(realNightScene), realNightScene)
            val twilightSky = if (transition.isRisingToDay) {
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
            if (p < 0.5f) {
                blendPalettes(nightSky, twilightSky, p * 2f)
            } else {
                blendPalettes(twilightSky, base, (p - 0.5f) * 2f)
            }
        }
        val brightnessAdjusted = applySolarBrightnessToSky(afterTransition, scene)
        if (activePalette == null || !activePalette.shouldTintScene) return brightnessAdjusted
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null
        return IntArray(brightnessAdjusted.size) { i ->
            val pos = if (brightnessAdjusted.size <= 1) 0f else i.toFloat() / (brightnessAdjusted.size - 1f)
            WallpaperPaletteResolver.tintSkyColor(brightnessAdjusted[i], activePalette, isNight, pos)
        }
    }

    private fun applySolarBrightnessToSky(colors: IntArray, scene: WeatherScene): IntArray {
        if (scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null) return colors
        val transition = scene.celestialTransition
        if (transition != null) return colors
        val brightness = SceneBrightnessResolver.resolve(scene)
        // Neutral point at ~0.72f so daylight stays luminous without washing out midday blue or darkening rain
        val targetFactor = when {
            scene.kind == SceneKind.THUNDERSTORM || scene.kind == SceneKind.HAIL ->
                (0.86f + brightness.ambient * 0.24f).coerceIn(0.86f, 1.04f)
            scene.timeOfDay == TimeOfDay.DAWN || scene.timeOfDay == TimeOfDay.DUSK ->
                (0.86f + brightness.ambient * 0.30f).coerceIn(0.86f, 1.08f)
            brightness.fromRadiationData -> {
                // Direct solar radiation response: bright clear midday lifts slightly; low radiation softens gently
                val delta = (brightness.ambient - 0.72f) * 0.42f
                (1f + delta).coerceIn(0.84f, 1.14f)
            }
            else -> {
                val delta = (brightness.ambient - 0.72f) * 0.26f
                (1f + delta).coerceIn(0.90f, 1.08f)
            }
        }
        if (kotlin.math.abs(targetFactor - 1f) < 0.015f) return colors
        return IntArray(colors.size) { i ->
            WallpaperPaletteResolver.scaleBrightness(colors[i], targetFactor)
        }
    }

    private fun applyForcedNightStyleToSky(colors: IntArray, scene: WeatherScene): IntArray {
        return when (scene.forcedNightStyle) {
            ForcedNightStyle.DEEP_DARK -> IntArray(colors.size) { i ->
                WallpaperPaletteResolver.scaleBrightness(colors[i], 0.36f)
            }
            ForcedNightStyle.SOFT_DEEP_BLUE -> IntArray(colors.size) { i ->
                val target = when {
                    i <= 1 -> 0xFF0A1633.toInt()
                    i <= 3 -> 0xFF172D5C.toInt()
                    else -> 0xFF24417A.toInt()
                }
                WallpaperPaletteResolver.blendRgb(colors[i], target, 0.52f)
            }
            else -> colors
        }
    }

    private fun blendPalettes(from: IntArray, to: IntArray, t: Float): IntArray {
        val clamped = t.coerceIn(0f, 1f)
        val count = min(from.size, to.size)
        return IntArray(count) { i ->
            val a = from[i]
            val b = to[i]
            val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * clamped).toInt().coerceIn(0, 255)
            val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * clamped).toInt().coerceIn(0, 255)
            val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * clamped).toInt().coerceIn(0, 255)
            Color.argb(255, r, g, bl)
        }
    }

    private fun rawSkyColors(scene: WeatherScene): IntArray {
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
                    0xFF5A7796.toInt(),
                    0xFF728FA9.toInt(),
                    0xFF8FA9C0.toInt(),
                    0xFFAEBFD0.toInt(),
                    0xFFCCD9E6.toInt()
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
                    0xFF718393.toInt(),
                    0xFF8A9CA9.toInt(),
                    0xFFA4B3BE.toInt(),
                    0xFFBECBD4.toInt(),
                    0xFFD8E1E8.toInt()
                )
            }
            SceneKind.RAIN -> when {
                isNight -> intArrayOf(
                    0xFF0A1220.toInt(),
                    0xFF132033.toInt(),
                    0xFF1E3047.toInt(),
                    0xFF2C425D.toInt(),
                    0xFF3D5571.toInt()
                )
                isDawn || isDusk -> intArrayOf(
                    0xFF38465C.toInt(),
                    0xFF525F74.toInt(),
                    0xFF707A8C.toInt(),
                    0xFF93929E.toInt(),
                    0xFFB4A9AD.toInt()
                )
                else -> intArrayOf(
                    // Lumière diffuse grise claire de jour pluvieux (jamais de quasi-nuit en pleine journée)
                    0xFF5C6F82.toInt(),
                    0xFF738799.toInt(),
                    0xFF8C9FAE.toInt(),
                    0xFFA8B9C7.toInt(),
                    0xFFC5D2DC.toInt()
                )
            }
            SceneKind.HEAVY_SHOWERS -> when {
                isNight -> intArrayOf(
                    0xFF101926.toInt(),
                    0xFF192638.toInt(),
                    0xFF25374D.toInt(),
                    0xFF344A63.toInt(),
                    0xFF465E79.toInt()
                )
                isDawn || isDusk -> intArrayOf(
                    0xFF333D52.toInt(),
                    0xFF4C556A.toInt(),
                    0xFF6A7080.toInt(),
                    0xFF898B96.toInt(),
                    0xFFA8A6AE.toInt()
                )
                else -> intArrayOf(
                    // Averses soutenues de jour : ciel chargé gris ardoise mais clairement diurne
                    0xFF44586B.toInt(),
                    0xFF596E82.toInt(),
                    0xFF72879A.toInt(),
                    0xFF8FA2B3.toInt(),
                    0xFFAFBECB.toInt()
                )
            }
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
                    0xFF66829E.toInt(),
                    0xFF809CB5.toInt(),
                    0xFF9EB6CA.toInt(),
                    0xFFBDD0DF.toInt(),
                    0xFFDCE8F2.toInt()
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
data class AlertBadgeSpec(
    val severityColorArgb: Int,
    val labelText: String
)

class NativeSceneRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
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
    private val variantRenderer = WeatherVariantRenderer(atmosphericTextures)
    private val atmosphericDrawer = AtmosphericSceneDrawer(atmosphericTextures)
    private val festiveRenderer = FestiveOverlayRenderer()
    private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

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
        disasterTransitionProgress: Float = 1f,
        activePalette: ResolvedScenePalette? = null,
        activeFestiveEvent: FestiveEvent? = null
    ) {
        if (width <= 0f || height <= 0f) return

        val clampedProgress = transitionProgress.coerceIn(0f, 1f)
        val clampedDisasterProgress = disasterTransitionProgress.coerceIn(0f, 1f)
        val clampedScale = particleScale.coerceIn(0.35f, 1.5f)

        // 1. Repeint systématiquement 100 % du buffer en opaque AVANT tout dessin
        // (supprime toute trace résiduelle des buffers double/triple du Live Wallpaper).
        val baseSkyColor = (WeatherScenePalette.skyColors(
            if (previousScene != null && clampedProgress < 1f) previousScene else activeScene,
            activePalette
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
                    forWallpaper = forWallpaper,
                    activePalette = activePalette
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
                            forWallpaper = forWallpaper,
                            activePalette = activePalette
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
                                forWallpaper = forWallpaper,
                                activePalette = activePalette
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
                    forWallpaper = forWallpaper,
                    activePalette = activePalette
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

        // 4b. Animation discrète de fête / événement (automatiquement coupée en cas d'alerte grave)
        val hasSevereDisaster = activeDisaster?.severity == AlertSeverity.RED ||
            activeDisaster?.severity == AlertSeverity.VIOLET
        if (activeFestiveEvent != null && !hasSevereDisaster) {
            festiveRenderer.drawOverlay(
                canvas = canvas,
                width = width,
                height = height,
                event = activeFestiveEvent,
                scene = activeScene,
                engine = engine,
                forWallpaper = forWallpaper,
                alpha = 1f
            )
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
        if (labelText.isBlank()) return
        drawDiscreetAlertBadges(
            canvas = canvas,
            width = width,
            height = height,
            badges = listOf(AlertBadgeSpec(severityColorArgb, labelText)),
            belowDiscreetInfo = belowDiscreetInfo
        )
    }

    /**
     * Dessine toutes les alertes actives (la plus grave en premier, suivie des autres)
     * sous forme de pastilles empilées compactes afin qu'aucun danger ne disparaisse.
     */
    fun drawDiscreetAlertBadges(
        canvas: Canvas,
        width: Float,
        height: Float,
        badges: List<AlertBadgeSpec>,
        belowDiscreetInfo: Boolean
    ) {
        val visible = badges.filter { it.labelText.isNotBlank() }
        if (width <= 0f || height <= 0f || visible.isEmpty()) return
        val density = min(width, height) / 360f
        val baseTextSize = (11.2f * density).coerceIn(13f, 36f)
        val safeTopMargin = (12f * density).coerceAtLeast(10f)
        val safeBottomMargin = (28f * density).coerceAtLeast(24f)
        val minFirstCenterY = safeTopMargin + (baseTextSize * 1.92f) * 0.5f
        val rawFirstCenterY = if (belowDiscreetInfo) {
            height * 0.145f + 54f * density
        } else {
            height * 0.105f
        }
        val firstCenterY = rawFirstCenterY.coerceAtLeast(minFirstCenterY)
        val maxRows = if (height < 620f) 2 else 3
        val renderList = if (visible.size <= maxRows) {
            visible
        } else {
            val extra = visible.size - (maxRows - 1)
            visible.take(maxRows - 1) + AlertBadgeSpec(
                severityColorArgb = visible[maxRows - 1].severityColorArgb,
                labelText = if (extra == 1) "+1 autre alerte" else "+$extra autres alertes"
            )
        }

        try {
            var currentCenterY = firstCenterY
            renderList.forEachIndexed { idx, spec ->
                val textSize = if (idx == 0) baseTextSize else baseTextSize * 0.90f
                val pillHeightCheck = textSize * 1.92f
                if (currentCenterY + pillHeightCheck * 0.5f > height - safeBottomMargin && idx > 0) return@forEachIndexed
                overlaySubPaint.resetOverlayText(Paint.Align.LEFT, badgeTypeface)
                overlaySubPaint.textSize = textSize

                val dotRadius = textSize * 0.33f
                val hPad = textSize * 0.90f
                val gap = textSize * 0.52f
                val maxAllowedWidth = width * 0.90f
                val maxTextWidth = (maxAllowedWidth - hPad - dotRadius * 2f - gap - hPad).coerceAtLeast(24f)
                val ellipsized = android.text.TextUtils.ellipsize(
                    spec.labelText,
                    android.text.TextPaint(overlaySubPaint),
                    maxTextWidth,
                    android.text.TextUtils.TruncateAt.END
                ).toString()
                val textWidth = overlaySubPaint.measureText(ellipsized)
                val pillWidth = (hPad + dotRadius * 2f + gap + textWidth + hPad).coerceAtMost(maxAllowedWidth)
                val pillHeight = textSize * 1.92f

                val left = (width - pillWidth) * 0.5f
                val top = currentCenterY - pillHeight * 0.5f
                val cornerRadius = pillHeight * 0.5f

                scratchRect.set(left, top, left + pillWidth, top + pillHeight)

                fillPaint.resetFill()
                fillPaint.color = applyAlpha(0xFF0A101E.toInt(), if (idx == 0) 0.62f else 0.52f)
                canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, fillPaint)

                strokePaint.resetStroke((1.1f * density).coerceIn(1.4f, 3.8f))
                strokePaint.color = applyAlpha(spec.severityColorArgb, if (idx == 0) 0.88f else 0.72f)
                canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, strokePaint)

                val dotCx = left + hPad + dotRadius
                val dotCy = currentCenterY
                fillPaint.resetFill()
                fillPaint.color = spec.severityColorArgb
                canvas.drawCircle(dotCx, dotCy, dotRadius, fillPaint)

                val textX = dotCx + dotRadius + gap
                val fm = overlaySubPaint.fontMetrics
                val textBaseline = currentCenterY - (fm.ascent + fm.descent) * 0.5f
                overlaySubPaint.color = applyAlpha(Color.WHITE, if (idx == 0) 0.95f else 0.88f)
                canvas.drawText(ellipsized, textX, textBaseline, overlaySubPaint)

                currentCenterY += pillHeight + 6f * density
            }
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
        forWallpaper: Boolean,
        activePalette: ResolvedScenePalette? = null
    ) {
        if (alpha <= 0.005f) return

        // Fond dégradé céleste 100 % opaque (fillPaint.resetFill() garantit alpha = 255 avant shader)
        val baseColors = WeatherScenePalette.skyColors(scene, activePalette)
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
        val light = SceneLightingResolver.resolve(scene, activePalette)
        // En mode fond d'écran, adoucit légèrement les éléments pour préserver la lisibilité des icônes
        val wallpaperTone = if (forWallpaper) 0.80f else 1.0f

        // Effets atmosphériques d'arrière-plan (aurores, étoiles filantes, cirrus, halo, arc-en-ciel, fumée)
        variantRenderer.drawAtmosphericPreEffects(
            canvas = canvas,
            width = width,
            height = height,
            scene = scene,
            engine = engine,
            alpha = alpha * wallpaperTone,
            light = light
        )

        val celestialTransition = scene.celestialTransition
        if (celestialTransition != null) {
            drawCelestialTransitionBodies(
                canvas = canvas,
                width = width,
                height = height,
                scene = scene,
                light = light,
                engine = engine,
                time = time,
                alpha = alpha * wallpaperTone,
                transition = celestialTransition
            )
        }

        val effectiveCloudOpacity = scene.cloudLayers?.effectiveOpacity ?: scene.cloudCoverage
        val hasAnyCloudLayer = scene.cloudLayers?.let { it.low > 0.06f || it.mid > 0.06f || it.high > 0.06f }
            ?: (scene.cloudCoverage > 0.12f)
        val sunVisible = scene.sunPosition?.isAboveHorizon ?: (scene.timeOfDay != TimeOfDay.NIGHT)
        val sunHorizonFade = scene.sunPosition?.horizonFade ?: 1f
        val isLowWarmSun = (scene.sunPosition?.altitudeDeg ?: 30.0) < 14.0

        val v = scene.variant
        when (scene.kind) {
            SceneKind.CLEAR_DAY -> {
                if (celestialTransition == null && sunVisible) {
                    atmosphericDrawer.drawSunPremium(
                        canvas = canvas,
                        cx = width * light.xFraction,
                        cy = height * light.yFraction,
                        minDim = min(width, height),
                        time = time,
                        alpha = alpha * wallpaperTone * sunHorizonFade * if (v == WeatherVariant.SUNNY_BRIGHT) 1.0f else 0.90f,
                        warmColor = when {
                            v == WeatherVariant.HEAT_WAVE || v == WeatherVariant.TORRID -> 0xFFFFB24D.toInt()
                            isLowWarmSun -> 0xFFFFB673.toInt()
                            else -> 0xFFFFD873.toInt()
                        },
                        sizeFactor = if (v == WeatherVariant.SUNNY_BRIGHT || v == WeatherVariant.TORRID) 1.15f else 1.0f,
                        showCrepuscularRays = isLowWarmSun
                    )
                }
                val dayMoon = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
                val dayMoonIllum = scene.moonInfo?.illuminationFraction ?: 0f
                if (celestialTransition == null && dayMoon != null && dayMoonIllum > 0.08f) {
                    val dayMoonAlpha = alpha * wallpaperTone * dayMoon.horizonAlpha *
                        (0.24f + 0.22f * dayMoonIllum) * (1f - effectiveCloudOpacity * 0.65f).coerceIn(0.2f, 1f)
                    atmosphericDrawer.drawMoonPremium(
                        canvas = canvas,
                        cx = dayMoon.cx,
                        cy = dayMoon.cy,
                        radius = min(width, height) * 0.052f,
                        alpha = dayMoonAlpha,
                        moonInfo = scene.moonInfo
                    )
                }
                if (hasAnyCloudLayer) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage * 0.65f,
                        light, alpha * 0.48f * wallpaperTone, particleScale, isStormy = false,
                        cloudLayers = scene.cloudLayers
                    )
                }
            }

            SceneKind.CLEAR_NIGHT -> {
                if (celestialTransition == null) {
                    val moonPlacement = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
                    val moonAbove = moonPlacement != null
                    val moonIllum = if (moonAbove) {
                        (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val milkyWayFactor = com.example.model.NightSkyResolver.milkyWayVisibility(
                        moonIllumination = moonIllum,
                        moonAboveHorizon = moonAbove,
                        effectiveCloudOpacity = effectiveCloudOpacity
                    )
                    if (milkyWayFactor > 0.03f) {
                        atmosphericDrawer.drawMilkyWay(canvas, width, height, alpha * wallpaperTone * milkyWayFactor * 1.25f)
                    }
                    val starsFactor = com.example.model.NightSkyResolver.starVisibility(
                        moonIllumination = moonIllum,
                        moonAboveHorizon = moonAbove,
                        effectiveCloudOpacity = effectiveCloudOpacity
                    )
                    atmosphericDrawer.drawStarsRich(canvas, width, height, engine, time, alpha * wallpaperTone * starsFactor)
                    if (moonPlacement != null) {
                        atmosphericDrawer.drawMoonPremium(
                            canvas = canvas,
                            cx = moonPlacement.cx,
                            cy = moonPlacement.cy,
                            radius = min(width, height) * 0.068f,
                            alpha = alpha * wallpaperTone * moonPlacement.horizonAlpha,
                            moonInfo = scene.moonInfo
                        )
                    }
                }
                if (hasAnyCloudLayer) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage,
                        light, alpha * 0.52f * wallpaperTone, particleScale, isStormy = false,
                        cloudLayers = scene.cloudLayers
                    )
                }
            }

            SceneKind.CLEAR_DAWN_DUSK -> {
                if (celestialTransition == null) {
                    val sunX = width * light.xFraction
                    val sunY = light.yFraction
                    drawHorizonGlow(
                        canvas, width, height, sunY, alpha * wallpaperTone,
                        scene.timeOfDay == TimeOfDay.DAWN, xFraction = light.xFraction
                    )
                    if (sunVisible) {
                        atmosphericDrawer.drawSunPremium(
                            canvas = canvas,
                            cx = sunX,
                            cy = height * sunY,
                            minDim = min(width, height),
                            time = time,
                            alpha = alpha * 0.88f * wallpaperTone * sunHorizonFade,
                            warmColor = if (scene.timeOfDay == TimeOfDay.DAWN) 0xFFFFB980.toInt() else 0xFFFF935C.toInt(),
                            sizeFactor = 1.22f,
                            showCrepuscularRays = true
                        )
                    }
                }
                if (hasAnyCloudLayer) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.28f),
                        light, alpha * 0.62f * wallpaperTone, particleScale, isStormy = false,
                        cloudLayers = scene.cloudLayers
                    )
                }
            }

            SceneKind.CLOUDY -> {
                if (celestialTransition == null) {
                    if (isNight) {
                        val moonPlacement = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
                        val moonAbove = moonPlacement != null
                        val moonIllum = if (moonAbove) {
                            (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val starsFactor = com.example.model.NightSkyResolver.starVisibility(
                            moonIllumination = moonIllum,
                            moonAboveHorizon = moonAbove,
                            effectiveCloudOpacity = effectiveCloudOpacity
                        )
                        if (starsFactor > 0.04f) {
                            atmosphericDrawer.drawStarsRich(canvas, width, height, engine, time, alpha * 0.65f * starsFactor * wallpaperTone)
                        }
                        if (moonPlacement != null) {
                            atmosphericDrawer.drawMoonPremium(
                                canvas = canvas,
                                cx = moonPlacement.cx,
                                cy = moonPlacement.cy,
                                radius = min(width, height) * 0.056f,
                                alpha = alpha * 0.72f * wallpaperTone * moonPlacement.horizonAlpha,
                                moonInfo = scene.moonInfo
                            )
                        }
                    } else if (sunVisible && (effectiveCloudOpacity < 0.85f || v == WeatherVariant.VEILED || v == WeatherVariant.SUNNY_BREAKS)) {
                        val sunAlpha = when (v) {
                            WeatherVariant.VEILED -> 0.48f
                            WeatherVariant.SUNNY_SLIGHT -> 0.56f
                            WeatherVariant.SUNNY_BREAKS -> 0.72f
                            else -> 0.58f
                        } * sunHorizonFade
                        atmosphericDrawer.drawSunPremium(
                            canvas = canvas,
                            cx = width * light.xFraction,
                            cy = height * light.yFraction,
                            minDim = min(width, height),
                            time = time,
                            alpha = alpha * sunAlpha * wallpaperTone,
                            warmColor = if (isLowWarmSun) 0xFFFFBA73.toInt() else 0xFFFFD975.toInt(),
                            sizeFactor = if (v == WeatherVariant.VEILED) 1.05f else 0.86f,
                            showCrepuscularRays = v == WeatherVariant.SUNNY_BREAKS
                        )
                        val dayMoon = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
                        val dayMoonIllum = scene.moonInfo?.illuminationFraction ?: 0f
                        if (effectiveCloudOpacity < 0.72f && dayMoon != null && dayMoonIllum > 0.08f) {
                            val dayMoonAlpha = alpha * wallpaperTone * dayMoon.horizonAlpha *
                                (0.20f + 0.18f * dayMoonIllum) * (1f - effectiveCloudOpacity * 0.70f).coerceIn(0.15f, 1f)
                            atmosphericDrawer.drawMoonPremium(
                                canvas = canvas,
                                cx = dayMoon.cx,
                                cy = dayMoon.cy,
                                radius = min(width, height) * 0.048f,
                                alpha = dayMoonAlpha,
                                moonInfo = scene.moonInfo
                            )
                        }
                    }
                }
                if (v != WeatherVariant.VEILED) {
                    atmosphericDrawer.drawVolumetricClouds(
                        canvas, width, height, engine, scene.cloudCoverage,
                        light, alpha * wallpaperTone, particleScale, isStormy = v == WeatherVariant.GREY,
                        cloudLayers = scene.cloudLayers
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
                    light, alpha * 0.86f * wallpaperTone, particleScale, isStormy = true,
                    cloudLayers = scene.cloudLayers
                )
                val isIceRain = v == WeatherVariant.SLEET || v == WeatherVariant.FREEZING_SLEET || v == WeatherVariant.FREEZING_RAIN
                if (isIceRain && scene.precipitationRateMmH != null) {
                    val sleet = PrecipitationScale.sleetParams(scene.precipitationRateMmH, v, scene.intensity)
                    val rainCount = (sleet.rainCount * particleScale).toInt().coerceIn(4, engine.rainDrops.size)
                    val snowCount = (sleet.snowCount * particleScale).toInt().coerceIn(4, engine.snowFlakes.size)
                    drawRain(
                        canvas = canvas,
                        width = width,
                        height = height,
                        engine = engine,
                        count = rainCount,
                        windSpeedKmh = scene.windSpeedKmh,
                        alpha = alpha * wallpaperTone * sleet.alphaScale * 0.88f,
                        lengthScale = sleet.lengthScale * 0.82f,
                        thicknessScale = sleet.thicknessScale * 1.15f
                    )
                    drawSnow(canvas, width, height, engine, snowCount, alpha * wallpaperTone * sleet.alphaScale * 0.72f, 0.76f)
                } else {
                    val rain = PrecipitationScale.rainParams(
                        precipitationMmH = scene.precipitationRateMmH,
                        variant = v,
                        intensity = scene.intensity,
                        isPouringOrStorm = false
                    )
                    val minDrops = if (scene.precipitationRateMmH != null) 4 else 12
                    val rainCount = (rain.dropCount * particleScale).toInt().coerceIn(minDrops, engine.rainDrops.size)
                    drawRain(
                        canvas = canvas,
                        width = width,
                        height = height,
                        engine = engine,
                        count = rainCount,
                        windSpeedKmh = scene.windSpeedKmh,
                        alpha = alpha * wallpaperTone * rain.alphaScale,
                        lengthScale = if (isIceRain) rain.lengthScale * 0.80f else rain.lengthScale,
                        thicknessScale = if (isIceRain) rain.thicknessScale * 1.25f else rain.thicknessScale
                    )
                }
            }

            SceneKind.HEAVY_SHOWERS -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, 1.0f,
                    light, alpha * 0.92f * wallpaperTone, particleScale, isStormy = true,
                    cloudLayers = scene.cloudLayers
                )
                val pulse = if (v == WeatherVariant.SHOWERS) {
                    (0.65f + 0.35f * sin(time * 0.55f)).coerceIn(0.45f, 1.0f)
                } else {
                    1.0f
                }
                val rain = PrecipitationScale.rainParams(
                    precipitationMmH = scene.precipitationRateMmH,
                    variant = v,
                    intensity = scene.intensity,
                    isPouringOrStorm = true
                )
                val minDrops = if (scene.precipitationRateMmH != null) 6 else 22
                val rainCount = (rain.dropCount * pulse * particleScale).toInt().coerceIn(minDrops, engine.rainDrops.size)
                val hurricaneBoost = if ((v?.hurricaneCategory ?: 0) >= 3) 2.2f else 1.0f
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 28.0) * hurricaneBoost,
                    alpha = alpha * wallpaperTone * (0.90f * rain.alphaScale).coerceIn(0.35f, 1.0f),
                    lengthScale = rain.lengthScale * (if ((v?.hurricaneCategory ?: 0) >= 2) 1.22f else 1.0f),
                    thicknessScale = rain.thicknessScale
                )
            }

            SceneKind.SNOW -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, scene.cloudCoverage.coerceAtLeast(0.76f),
                    light, alpha * 0.78f * wallpaperTone, particleScale, isStormy = false,
                    cloudLayers = scene.cloudLayers
                )
                val snow = PrecipitationScale.snowParams(
                    snowfallCmH = scene.snowfallRateCmH,
                    variant = v,
                    intensity = scene.intensity
                )
                val variantRadiusBoost = when (v) {
                    WeatherVariant.WET_SNOW -> 1.28f
                    WeatherVariant.POWDER_SNOW -> 0.82f
                    WeatherVariant.SNOW_PELLETS -> 0.88f
                    else -> 1.0f
                }
                val minFlakes = if (scene.snowfallRateCmH != null) 8 else 15
                val snowCount = (snow.flakeCount * particleScale).toInt().coerceIn(minFlakes, engine.snowFlakes.size)
                drawSnow(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = snowCount,
                    alpha = alpha * wallpaperTone * snow.alphaScale,
                    radiusScale = snow.sizeScale * variantRadiusBoost
                )
            }

            SceneKind.THUNDERSTORM -> {
                atmosphericDrawer.drawVolumetricClouds(
                    canvas, width, height, engine, 1.0f,
                    light, alpha * 0.96f * wallpaperTone, particleScale, isStormy = true,
                    cloudLayers = scene.cloudLayers
                )
                if (v != WeatherVariant.DRY_THUNDERSTORM) {
                    val rain = PrecipitationScale.rainParams(
                        precipitationMmH = scene.precipitationRateMmH,
                        variant = v,
                        intensity = scene.intensity,
                        isPouringOrStorm = v != WeatherVariant.ISOLATED_THUNDERSTORMS &&
                            v != WeatherVariant.FUNNEL_CLOUD &&
                            v != WeatherVariant.WATERSPOUT
                    )
                    val minDrops = if (scene.precipitationRateMmH != null) 6 else 24
                    val rainCount = (rain.dropCount * particleScale).toInt().coerceIn(minDrops, engine.rainDrops.size)
                    drawRain(
                        canvas = canvas,
                        width = width,
                        height = height,
                        engine = engine,
                        count = rainCount,
                        windSpeedKmh = maxOf(scene.windSpeedKmh, 30.0),
                        alpha = alpha * wallpaperTone * rain.alphaScale * 0.92f,
                        lengthScale = rain.lengthScale,
                        thicknessScale = rain.thicknessScale
                    )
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
                    light, alpha * 0.94f * wallpaperTone, particleScale, isStormy = true,
                    cloudLayers = scene.cloudLayers
                )
                val rain = PrecipitationScale.rainParams(
                    precipitationMmH = scene.precipitationRateMmH,
                    variant = v,
                    intensity = scene.intensity,
                    isPouringOrStorm = false
                )
                val hail = PrecipitationScale.hailParams(
                    precipitationMmH = scene.precipitationRateMmH,
                    intensity = scene.intensity
                )
                val rainCount = (rain.dropCount * particleScale).toInt().coerceIn(8, engine.rainDrops.size)
                val hailCount = (hail.stoneCount * particleScale).toInt().coerceIn(8, engine.hailStones.size)
                drawRain(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 26.0),
                    alpha = alpha * 0.56f * rain.alphaScale * wallpaperTone,
                    lengthScale = rain.lengthScale,
                    thicknessScale = rain.thicknessScale
                )
                drawHail(
                    canvas = canvas,
                    width = width,
                    height = height,
                    engine = engine,
                    count = hailCount,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 24.0),
                    alpha = alpha * hail.alphaScale * wallpaperTone,
                    sizeScale = hail.sizeScale
                )
                if (engine.lightningAlpha > 0.04f) {
                    val flashScale = if (forWallpaper) 0.35f else 1.0f
                    fillPaint.resetFill()
                    fillPaint.color = applyAlpha(Color.WHITE, engine.lightningAlpha * 0.25f * alpha * flashScale)
                    canvas.drawRect(0f, 0f, width, height, fillPaint)
                    fillPaint.resetFill()
                }
            }
        }

        // Oiseaux en vol (matin / crépuscule par beau temps uniquement)
        if (scene.showBirds) {
            atmosphericDrawer.drawBirds(
                canvas = canvas,
                width = width,
                height = height,
                time = time,
                windDir = engine.windDirX,
                alpha = alpha * wallpaperTone,
                isSilhouetteDark = scene.timeOfDay != TimeOfDay.NIGHT
            )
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

    /**
     * Chorégraphie lune ↔ soleil pendant la transition de 10 min autour du lever ou de l'entrée en nuit forcée :
     * les deux astres passent proprement DERRIÈRE la crête lointaine relevée (FAR_RIDGE_Y).
     */
    private fun drawCelestialTransitionBodies(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: WeatherScene,
        light: CelestialLight,
        engine: ParticleEngine,
        time: Float,
        alpha: Float,
        transition: com.example.model.CelestialTransition
    ) {
        val starVis = transition.starVisibility * alpha
        if (starVis > 0.01f) {
            val moonPlacement = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
            val moonAbove = moonPlacement != null && transition.moonElevation > 0.005f
            val moonIllum = if (moonAbove) (scene.moonInfo?.illuminationFraction ?: 0.35f).coerceIn(0f, 1f) else 0f
            val effCloud = scene.cloudLayers?.effectiveOpacity ?: scene.cloudCoverage
            val milkyWayFactor = com.example.model.NightSkyResolver.milkyWayVisibility(
                moonIllumination = moonIllum,
                moonAboveHorizon = moonAbove,
                effectiveCloudOpacity = effCloud
            )
            if (milkyWayFactor > 0.03f) {
                atmosphericDrawer.drawMilkyWay(canvas, width, height, starVis * milkyWayFactor * 1.15f)
            }
            val starsFactor = com.example.model.NightSkyResolver.starVisibility(
                moonIllumination = moonIllum,
                moonAboveHorizon = moonAbove,
                effectiveCloudOpacity = effCloud
            )
            atmosphericDrawer.drawStarsRich(canvas, width, height, engine, time, starVis * starsFactor)
        }

        val ridgeHideY = AtmosphericSceneDrawer.FAR_RIDGE_Y + 0.085f
        val twilight = transition.twilightGlow
        if (twilight > 0.01f) {
            drawHorizonGlow(
                canvas = canvas,
                width = width,
                height = height,
                yFraction = AtmosphericSceneDrawer.FAR_RIDGE_Y - 0.02f,
                alpha = alpha * twilight * 0.92f,
                isDawn = transition.isRisingToDay
            )
        }

        // Lune affichée uniquement lorsqu'elle est réellement au-dessus de l'horizon
        val moonElev = transition.moonElevation
        val moonPlacement = resolveVisibleMoonPlacement(width, height, scene.moonInfo)
        if (moonElev > 0.005f && moonPlacement != null) {
            val moonAlpha = alpha * (moonElev * 1.35f).coerceIn(0f, 1f) * moonPlacement.horizonAlpha
            atmosphericDrawer.drawMoonPremium(
                canvas = canvas,
                cx = moonPlacement.cx,
                cy = moonPlacement.cy,
                radius = min(width, height) * 0.068f,
                alpha = moonAlpha,
                moonInfo = scene.moonInfo
            )
        }

        // Soleil qui monte de l'autre côté de la colline
        val sunElev = transition.sunElevation
        val sunX = width * (if (transition.isRisingToDay) 0.74f else 0.25f)
        val targetSunY = light.yFraction.coerceIn(0.16f, 0.48f)
        val sunYFrac = ridgeHideY - sunElev * (ridgeHideY - targetSunY)
        if (sunElev > 0.005f) {
            val sunAlpha = alpha * (sunElev * 1.30f).coerceIn(0f, 1f)
            val warmCol = if (sunElev < 0.55f) 0xFFFFA970.toInt() else 0xFFFFD873.toInt()
            atmosphericDrawer.drawSunPremium(
                canvas = canvas,
                cx = sunX,
                cy = height * sunYFrac,
                minDim = min(width, height),
                time = time,
                alpha = sunAlpha * 0.94f,
                warmColor = warmCol,
                sizeFactor = 1.18f - sunElev * 0.14f,
                showCrepuscularRays = sunElev in 0.15f..0.85f
            )
        }
    }

    private data class MoonPlacement(val cx: Float, val cy: Float, val horizonAlpha: Float)

    private fun resolveVisibleMoonPlacement(
        width: Float,
        height: Float,
        moonInfo: com.example.model.MoonInfo?
    ): MoonPlacement? {
        if (moonInfo == null || !moonInfo.isAboveHorizon) return null
        val xFrac = 0.14f + (moonInfo.skyArcProgress ?: 0.5f).coerceIn(0f, 1f) * 0.72f
        val altFrac = (moonInfo.altitudeDeg / 68.0).coerceIn(0.0, 1.0).toFloat()
        val yFrac = (0.68f - altFrac * 0.50f).coerceIn(0.16f, 0.68f)
        val horizonAlpha = (moonInfo.altitudeDeg / 6.0).coerceIn(0.0, 1.0).toFloat()
        if (horizonAlpha <= 0.01f) return null
        return MoonPlacement(cx = width * xFrac, cy = height * yFrac, horizonAlpha = horizonAlpha)
    }

    private fun drawHorizonGlow(
        canvas: Canvas,
        width: Float,
        height: Float,
        yFraction: Float,
        alpha: Float,
        isDawn: Boolean,
        xFraction: Float = 0.5f
    ) {
        val glowColor = if (isDawn) 0xFFFFB07A.toInt() else 0xFFFF7F5E.toInt()
        fillPaint.resetFill()
        fillPaint.shader = RadialGradient(
            width * xFraction.coerceIn(0.12f, 0.88f),
            height * yFraction,
            width * 0.9f,
            intArrayOf(
                applyAlpha(glowColor, 0.52f * alpha),
                applyAlpha(glowColor, 0.15f * alpha),
                applyAlpha(glowColor, 0f)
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
            val rx = width * band.widthFraction * 0.62f
            val ry = height * band.heightFraction * 0.68f
            // Garde la partie haute légèrement plus ouverte afin que les sommets émergent dans les nappes
            val yFrac = (0.34f + band.y * 0.42f).coerceIn(0.32f, 0.72f)
            atmosphericTextures.drawTintedPuff(
                canvas = canvas,
                paint = puffPaint,
                dst = scratchRect,
                cx = cx,
                cy = yFrac * height,
                radiusX = rx,
                radiusY = ry,
                colorRgb = fogColor,
                alpha = (band.alpha * 1.15f * alpha).coerceAtMost(0.42f)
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
        alpha: Float,
        sizeScale: Float = 1.0f
    ) {
        // Voile blanc granuleux léger pour suggérer le rideau de grêle sans points à traînée météore
        fillPaint.resetFill()
        fillPaint.color = applyAlpha(0xFFEAF3FA.toInt(), (0.14f * alpha).coerceIn(0f, 0.22f))
        canvas.drawRect(0f, 0f, width, height, fillPaint)

        val safeCount = count.coerceIn(0, engine.hailStones.size)
        val groundY = height * AtmosphericSceneDrawer.NEAR_RIDGE_Y + height * 0.05f
        for (i in 0 until safeCount) {
            val hail = engine.hailStones[i]
            if (!hail.x.isFinite() || !hail.y.isFinite()) continue
            val cx = hail.x * width
            val cy = hail.y * height
            val r = (hail.size * sizeScale).coerceIn(2.0f, 7.2f)
            // Grêlon facetté blanc glacé avec cœur brillant et ombre bleutée discrète
            fillPaint.color = applyAlpha(Color.WHITE, hail.alpha * 0.92f * alpha)
            canvas.drawCircle(cx, cy, r, fillPaint)
            fillPaint.color = applyAlpha(0xFF9AC2E6.toInt(), hail.alpha * 0.50f * alpha)
            canvas.drawCircle(cx + r * 0.22f, cy + r * 0.22f, r * 0.50f, fillPaint)
            fillPaint.color = applyAlpha(Color.WHITE, hail.alpha * 0.95f * alpha)
            canvas.drawCircle(cx - r * 0.20f, cy - r * 0.20f, r * 0.30f, fillPaint)
        }

        // Rebonds visibles au sol le long du pied des collines
        val bounceCount = min(safeCount, 22)
        for (i in 0 until bounceCount) {
            val h = engine.hailStones[i]
            if (!h.x.isFinite()) continue
            val phase = (engine.elapsedSeconds * (3.8f + (i % 3) * 0.6f) + i * 0.49f) % 1f
            val arc = kotlin.math.abs(sin(phase * PI.toFloat())) * height * 0.032f
            val bx = h.x * width
            val by = groundY + (i % 4) * height * 0.015f - arc
            val br = (h.size * sizeScale * 0.85f).coerceIn(1.8f, 5.5f)
            fillPaint.color = applyAlpha(Color.WHITE, h.alpha * 0.85f * alpha)
            canvas.drawCircle(bx, by, br, fillPaint)
        }
        fillPaint.resetFill()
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
        val isBrightSky = SceneBrightnessResolver.isVisuallyBright(scene) ||
            (scene.timeOfDay == TimeOfDay.DAY && (
                scene.kind == SceneKind.CLEAR_DAY ||
                    scene.kind == SceneKind.SNOW ||
                    scene.kind == SceneKind.FOG ||
                    scene.kind == SceneKind.CLOUDY ||
                    scene.kind == SceneKind.RAIN
                )) || v == WeatherVariant.SAND_HAZE || v == WeatherVariant.DUST_CLOUD ||
            v == WeatherVariant.SANDSTORM || v == WeatherVariant.HABOOB ||
            v == WeatherVariant.TORRID || v == WeatherVariant.DROUGHT ||
            v == WeatherVariant.HOAR_FROST || v == WeatherVariant.HARD_FROST ||
            v == WeatherVariant.GREY

        if (cachedScrimHeight != height || cachedScrimWidth != width || cachedScrimBright != isBrightSky) {
            cachedScrimHeight = height
            cachedScrimWidth = width
            cachedScrimBright = isBrightSky
            val topBoost = if (isBrightSky) 0.16f else 0.02f
            val midBoost = if (isBrightSky) 0.15f else 0.02f
            cachedAppScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.18f + topBoost),
                    applyAlpha(Color.BLACK, 0.05f + midBoost),
                    applyAlpha(Color.BLACK, 0.22f + midBoost),
                    applyAlpha(Color.BLACK, 0.40f)
                ),
                floatArrayOf(0f, 0.30f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            // Voile homogène garantissant la lisibilité des icônes sur l'écran d'accueil
            cachedWallpaperScrimShader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(
                    applyAlpha(Color.BLACK, 0.24f + topBoost),
                    applyAlpha(Color.BLACK, 0.20f + midBoost),
                    applyAlpha(Color.BLACK, 0.24f + midBoost),
                    applyAlpha(Color.BLACK, 0.38f)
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
            isDither = true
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
            isDither = true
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
