package com.example.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Source de couleur utilisée pour teinter le fond d'écran animé, l'app et le widget
 * tout en préservant la lisibilité et la vérité météo (neige blanche, nuit sombre, alertes rouges).
 */
enum class WallpaperColorSource(val labelFr: String, val descFr: String) {
    WEATHER_DEFAULT("Météo", "Couleurs naturelles de la scène météo en cours"),
    SCENE_ADAPTIVE("Depuis la scène", "Extrait la palette dominante de la scène pour le système, l'app et le widget"),
    MATERIAL_YOU("Material You", "Utilise la palette dynamique du téléphone (Android 12+)"),
    MANUAL("Manuelle", "Applique l'une des palettes harmonisées proposées")
}

/**
 * Palettes manuelles sobres et équilibrées, lisibles de jour comme de nuit.
 */
enum class ManualPalettePreset(
    val labelFr: String,
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val tertiaryArgb: Int
) {
    OCEAN("Océan", 0xFF2E7FD3.toInt(), 0xFF63C2E8.toInt(), 0xFF8AA8D6.toInt()),
    FOREST("Forêt", 0xFF2E8566.toInt(), 0xFF6CCBA0.toInt(), 0xFF93B39A.toInt()),
    AMBER("Ambre", 0xFFD4812F.toInt(), 0xFFF2BE68.toInt(), 0xFFC27B63.toInt()),
    LAVENDER("Lavande", 0xFF7B67C7.toInt(), 0xFFB69CEB.toInt(), 0xFF8DA5DE.toInt()),
    SLATE("Ardoise", 0xFF4F6B88.toInt(), 0xFF8FAAC4.toInt(), 0xFF6F849C.toInt()),
    CORAL("Corail", 0xFFCF5D6A.toInt(), 0xFFEF978C.toInt(), 0xFFB57894.toInt())
}

/**
 * Palette effectivement résolue et prête à être transmise :
 * - au système Android (`WallpaperColors` dans `MeteoWallpaperService.onComputeColors()`)
 * - au moteur de rendu (`NativeSceneRenderer` + `AtmosphericSceneDrawer`)
 * - aux cartes de l'application (`Theme.kt` / `GlassCard`) et au widget.
 */
data class ResolvedScenePalette(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val tertiaryArgb: Int,
    val tintIntensity: Float,
    val isDarkScene: Boolean,
    val source: WallpaperColorSource
) {
    /** Vrai si le moteur de rendu doit teinter ciel, nuages et collines. */
    val shouldTintScene: Boolean
        get() = tintIntensity > 0.01f &&
            (source == WallpaperColorSource.MATERIAL_YOU || source == WallpaperColorSource.MANUAL)

    /** Couleur de surface de carte subtilement accordée à la palette active. */
    fun cardSurfaceArgb(baseAlpha: Float = 0.50f): Int {
        val baseDark = 0xFF0B1324.toInt()
        val strength = when (source) {
            WallpaperColorSource.WEATHER_DEFAULT -> 0f
            WallpaperColorSource.SCENE_ADAPTIVE -> 0.22f
            WallpaperColorSource.MATERIAL_YOU,
            WallpaperColorSource.MANUAL -> (0.14f + tintIntensity * 0.24f).coerceIn(0.14f, 0.38f)
        }
        val blended = WallpaperPaletteResolver.blendRgb(baseDark, WallpaperPaletteResolver.scaleBrightness(primaryArgb, 0.42f), strength)
        val a = (baseAlpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (blended and 0x00FFFFFF)
    }

    /** Couleur de bordure fine subtilement accordée à la palette active. */
    fun cardBorderArgb(baseAlpha: Float = 0.24f): Int {
        val strength = if (source == WallpaperColorSource.WEATHER_DEFAULT) 0f else (0.28f + tintIntensity * 0.25f).coerceIn(0.28f, 0.55f)
        val blended = WallpaperPaletteResolver.blendRgb(0xFFFFFFFF.toInt(), secondaryArgb, strength)
        val a = (baseAlpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (blended and 0x00FFFFFF)
    }
}

/**
 * Calcul pur (sans dépendance Android `Color`, testable en JUnit) des palettes Material You / scène
 * et des teintes respectueuses de la vérité météo :
 * - une alerte rouge reste rouge (aucune teinte imposée sur les badges ni sur les alertes graves)
 * - la neige reste blanche (protection des hautes lumières peu saturées)
 * - la nuit reste nuit (plafond de luminance préservé).
 */
object WallpaperPaletteResolver {

    /**
     * Calcule la palette dominante à partir d'un tableau de couleurs de ciel (5 arrêts du haut vers l'horizon).
     */
    fun extractFromSky(
        skyColors: IntArray,
        scene: WeatherScene,
        hasSevereAlert: Boolean = false
    ): ResolvedScenePalette {
        val isDark = scene.timeOfDay == TimeOfDay.NIGHT ||
            scene.forcedNightStyle != null ||
            scene.kind == SceneKind.THUNDERSTORM ||
            scene.kind == SceneKind.HEAVY_SHOWERS
        if (skyColors.isEmpty()) {
            return ResolvedScenePalette(
                primaryArgb = 0xFF2E82D8.toInt(),
                secondaryArgb = 0xFF7FD4FF.toInt(),
                tertiaryArgb = 0xFF5678A8.toInt(),
                tintIntensity = 0f,
                isDarkScene = isDark,
                source = WallpaperColorSource.SCENE_ADAPTIVE
            )
        }
        val top = skyColors.first()
        val mid = skyColors[skyColors.size / 2]
        val horizon = skyColors.last()
        val primaryRaw = if (hasSevereAlert) {
            blendRgb(mid, 0xFFD9363E.toInt(), 0.45f)
        } else {
            mid
        }
        val primary = ensureVibrantEnough(primaryRaw, minSat = 0.22f, minLum = if (isDark) 0.28f else 0.36f, maxLum = 0.72f)
        val secondary = ensureVibrantEnough(
            blendRgb(horizon, top, 0.35f),
            minSat = 0.20f,
            minLum = 0.42f,
            maxLum = 0.80f
        )
        val tertiary = when (scene.kind) {
            SceneKind.SNOW -> 0xFFDBE8F5.toInt()
            SceneKind.CLEAR_DAWN_DUSK -> 0xFFFFB285.toInt()
            SceneKind.CLEAR_NIGHT -> 0xFF8EA8D8.toInt()
            else -> ensureVibrantEnough(top, minSat = 0.18f, minLum = 0.26f, maxLum = 0.65f)
        }
        return ResolvedScenePalette(
            primaryArgb = primary or 0xFF000000.toInt(),
            secondaryArgb = secondary or 0xFF000000.toInt(),
            tertiaryArgb = tertiary or 0xFF000000.toInt(),
            tintIntensity = 0f,
            isDarkScene = isDark,
            source = WallpaperColorSource.SCENE_ADAPTIVE
        )
    }

    /**
     * Résout la palette finale selon les préférences utilisateur, la scène active et la palette système.
     */
    fun resolve(
        prefs: WallpaperPreferences,
        scene: WeatherScene,
        skyColors: IntArray,
        systemPrimaryArgb: Int? = null,
        systemSecondaryArgb: Int? = null,
        systemTertiaryArgb: Int? = null,
        hasSevereAlert: Boolean = false
    ): ResolvedScenePalette {
        val isDark = scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null
        val clampedIntensity = prefs.paletteIntensity.coerceIn(0f, 1f)
        return when (prefs.colorSource) {
            WallpaperColorSource.WEATHER_DEFAULT -> {
                extractFromSky(skyColors, scene, hasSevereAlert).copy(
                    tintIntensity = 0f,
                    source = WallpaperColorSource.WEATHER_DEFAULT
                )
            }
            WallpaperColorSource.SCENE_ADAPTIVE -> {
                extractFromSky(skyColors, scene, hasSevereAlert).copy(
                    tintIntensity = 0f,
                    source = WallpaperColorSource.SCENE_ADAPTIVE
                )
            }
            WallpaperColorSource.MATERIAL_YOU -> {
                val p = systemPrimaryArgb ?: ManualPalettePreset.OCEAN.primaryArgb
                val s = systemSecondaryArgb ?: blendRgb(p, 0xFFFFFFFF.toInt(), 0.28f)
                val t = systemTertiaryArgb ?: blendRgb(p, 0xFF567099.toInt(), 0.40f)
                ResolvedScenePalette(
                    primaryArgb = p or 0xFF000000.toInt(),
                    secondaryArgb = s or 0xFF000000.toInt(),
                    tertiaryArgb = t or 0xFF000000.toInt(),
                    tintIntensity = clampedIntensity,
                    isDarkScene = isDark,
                    source = WallpaperColorSource.MATERIAL_YOU
                )
            }
            WallpaperColorSource.MANUAL -> {
                val preset = prefs.manualPalettePreset
                ResolvedScenePalette(
                    primaryArgb = preset.primaryArgb,
                    secondaryArgb = preset.secondaryArgb,
                    tertiaryArgb = preset.tertiaryArgb,
                    tintIntensity = clampedIntensity,
                    isDarkScene = isDark,
                    source = WallpaperColorSource.MANUAL
                )
            }
        }
    }

    /**
     * Teinte une couleur de ciel en conservant sa luminance (la nuit reste nuit, le jour reste lisible).
     */
    fun tintSkyColor(baseArgb: Int, palette: ResolvedScenePalette?, isNight: Boolean, positionFactor: Float): Int {
        if (palette == null || !palette.shouldTintScene) return baseArgb
        val target = when {
            positionFactor < 0.35f -> palette.primaryArgb
            positionFactor < 0.72f -> blendRgb(palette.primaryArgb, palette.tertiaryArgb, 0.45f)
            else -> blendRgb(palette.primaryArgb, palette.secondaryArgb, 0.60f)
        }
        val baseStrength = (palette.tintIntensity * if (isNight) 0.52f else 0.78f).coerceIn(0f, 0.82f)
        return tintPreservingLuminance(baseArgb, target, baseStrength, maxNightLum = if (isNight) 0.34f else 1f)
    }

    /**
     * Teinte une couleur de colline/crête en préservant la hiérarchie de profondeur et l'obscurité nocturne.
     */
    fun tintRidgeColor(baseArgb: Int, palette: ResolvedScenePalette?, isNight: Boolean): Int {
        if (palette == null || !palette.shouldTintScene) return baseArgb
        val strength = (palette.tintIntensity * if (isNight) 0.45f else 0.68f).coerceIn(0f, 0.72f)
        return tintPreservingLuminance(baseArgb, palette.primaryArgb, strength, maxNightLum = if (isNight) 0.28f else 1f)
    }

    /**
     * Teinte un nuage en protégeant strictement les hautes lumières blanches (neige / sommets éclairés).
     */
    fun tintCloudColor(baseArgb: Int, palette: ResolvedScenePalette?, isNight: Boolean, isSnowScene: Boolean): Int {
        if (palette == null || !palette.shouldTintScene) return baseArgb
        val baseLum = luminance(baseArgb)
        val snowProtection = if (isSnowScene) 0.28f else 1f
        val highlightProtection = ((0.96f - baseLum) / 0.55f).coerceIn(0.20f, 1f)
        val strength = (palette.tintIntensity * 0.48f * snowProtection * highlightProtection).coerceIn(0f, 0.50f)
        return tintPreservingLuminance(baseArgb, palette.secondaryArgb, strength, maxNightLum = if (isNight) 0.55f else 1f)
    }

    /**
     * Applique la teinte de [targetArgb] sur [baseArgb] en préservant la luminance de [baseArgb].
     * Garantit que la nuit ne s'éclaircit jamais artificiellement et que le blanc pur (neige) reste blanc.
     */
    fun tintPreservingLuminance(
        baseArgb: Int,
        targetArgb: Int,
        strength: Float,
        maxNightLum: Float = 1f
    ): Int {
        val f = strength.coerceIn(0f, 1f)
        if (f <= 0.005f) return baseArgb
        val a = (baseArgb ushr 24) and 0xFF
        val baseHsl = argbToHsl(baseArgb)
        val targetHsl = argbToHsl(targetArgb)
        val baseLum = baseHsl[2]
        // Protège le blanc quasi pur (neige, reflets blancs).
        if (baseLum > 0.93f && baseHsl[1] < 0.12f) return baseArgb

        val hue = lerpHue(baseHsl[0], targetHsl[0], f)
        val targetSat = (targetHsl[1] * 0.92f).coerceIn(0.10f, 0.78f)
        val sat = baseHsl[1] + (targetSat - baseHsl[1]) * f
        // Conserve la luminance d'origine avec un plafond optionnel pour la nuit.
        val lum = min(baseLum, maxNightLum).coerceIn(0.02f, 0.98f)
        return (a shl 24) or (hslToRgb(hue, sat, lum) and 0x00FFFFFF)
    }

    fun blendRgb(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * f).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * f).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    fun scaleBrightness(argb: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 2f)
        val a = (argb ushr 24) and 0xFF
        val r = (((argb ushr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun luminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
    }

    private fun ensureVibrantEnough(argb: Int, minSat: Float, minLum: Float, maxLum: Float): Int {
        val hsl = argbToHsl(argb)
        val s = hsl[1].coerceAtLeast(minSat).coerceAtMost(0.85f)
        val l = hsl[2].coerceIn(minLum, maxLum)
        return hslToRgb(hsl[0], s, l)
    }

    private fun lerpHue(h1: Float, h2: Float, t: Float): Float {
        var diff = h2 - h1
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        var res = h1 + diff * t
        while (res < 0f) res += 360f
        while (res >= 360f) res -= 360f
        return res
    }

    private fun argbToHsl(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val d = maxC - minC
        val l = (maxC + minC) * 0.5f
        var h = 0f
        val s = if (d < 1e-5f) {
            0f
        } else {
            val denom = 1f - kotlin.math.abs(2f * l - 1f)
            if (denom < 1e-5f) 0f else (d / denom).coerceIn(0f, 1f)
        }
        if (d >= 1e-5f) {
            h = when (maxC) {
                r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
                g -> ((b - r) / d + 2f) * 60f
                else -> ((r - g) / d + 4f) * 60f
            }
        }
        return floatArrayOf(h, s, l)
    }

    private fun hslToRgb(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
