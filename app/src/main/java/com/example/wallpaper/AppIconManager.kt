package com.example.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import com.example.model.AppIconPalette
import com.example.model.ResolvedScenePalette
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Gère le changement d'icône adaptative via les alias d'activité Android,
 * la détection du fond d'écran animé actif et la génération d'une image statique
 * aux couleurs choisies (pour Material You et l'écran de verrouillage).
 */
object AppIconManager {

    private const val STATIC_PALETTE_FILE_PREFIX = "static_palette_wallpaper_"
    private val ALL_ALIAS_SUFFIXES = AppIconPalette.entries.map { it.aliasSuffix }

    data class StaticPaletteColors(
        val primaryArgb: Int,
        val secondaryArgb: Int,
        val tertiaryArgb: Int,
        val isDark: Boolean = WallpaperPaletteResolver.luminance(primaryArgb) < 0.26f,
        val sourceLabelFr: String = "Palette"
    )

    /**
     * Détermine les 3 couleurs utilisées pour l'image statique Material You et l'écran
     * de verrouillage à partir de la source choisie (Personnalisée, Prédéfinie, Material You,
     * Depuis la scène ou palette d'icône).
     */
    fun resolveStaticPaletteColors(
        prefs: WallpaperPreferences,
        resolvedPalette: ResolvedScenePalette? = null
    ): StaticPaletteColors {
        val opaque = 0xFF000000.toInt()
        return when (prefs.colorSource) {
            WallpaperColorSource.CUSTOM -> {
                val p = prefs.customPrimaryArgb or opaque
                val s = prefs.customSecondaryArgb or opaque
                val t = prefs.customTertiaryArgb or opaque
                StaticPaletteColors(
                    primaryArgb = p,
                    secondaryArgb = s,
                    tertiaryArgb = t,
                    isDark = WallpaperPaletteResolver.luminance(p) < 0.26f,
                    sourceLabelFr = "Personnalisée"
                )
            }
            WallpaperColorSource.MANUAL -> {
                val preset = prefs.manualPalettePreset
                val p = preset.primaryArgb or opaque
                StaticPaletteColors(
                    primaryArgb = p,
                    secondaryArgb = preset.secondaryArgb or opaque,
                    tertiaryArgb = preset.tertiaryArgb or opaque,
                    isDark = WallpaperPaletteResolver.luminance(p) < 0.26f,
                    sourceLabelFr = "Prédéfinie • ${preset.labelFr}"
                )
            }
            WallpaperColorSource.MATERIAL_YOU,
            WallpaperColorSource.SCENE_ADAPTIVE -> {
                if (resolvedPalette != null) {
                    val p = resolvedPalette.primaryArgb or opaque
                    val isDark = resolvedPalette.isDarkScene || WallpaperPaletteResolver.luminance(p) < 0.26f
                    StaticPaletteColors(
                        primaryArgb = p,
                        secondaryArgb = resolvedPalette.secondaryArgb or opaque,
                        tertiaryArgb = resolvedPalette.tertiaryArgb or opaque,
                        isDark = isDark,
                        sourceLabelFr = prefs.colorSource.labelFr
                    )
                } else {
                    val iconPalette = AppIconPalette.fromNameOrDefault(prefs.staticIconPaletteId)
                    val p = iconPalette.bgTopArgb or opaque
                    StaticPaletteColors(
                        primaryArgb = p,
                        secondaryArgb = iconPalette.bgBottomArgb or opaque,
                        tertiaryArgb = iconPalette.sunArgb or opaque,
                        isDark = iconPalette == AppIconPalette.MIDNIGHT || WallpaperPaletteResolver.luminance(p) < 0.26f,
                        sourceLabelFr = "Icône • ${iconPalette.labelFr}"
                    )
                }
            }
            WallpaperColorSource.WEATHER_DEFAULT -> {
                val iconPalette = AppIconPalette.fromNameOrDefault(prefs.staticIconPaletteId)
                val p = iconPalette.bgTopArgb or opaque
                StaticPaletteColors(
                    primaryArgb = p,
                    secondaryArgb = iconPalette.bgBottomArgb or opaque,
                    tertiaryArgb = iconPalette.sunArgb or opaque,
                    isDark = iconPalette == AppIconPalette.MIDNIGHT || WallpaperPaletteResolver.luminance(p) < 0.26f,
                    sourceLabelFr = "Icône • ${iconPalette.labelFr}"
                )
            }
        }
    }

    /** Retourne true si notre service de fond d'écran animé est actuellement défini comme fond système. */
    fun isLiveWallpaperActive(context: Context): Boolean {
        return runCatching {
            val info = WallpaperManager.getInstance(context).wallpaperInfo ?: return@runCatching false
            info.packageName == context.packageName &&
                info.serviceName == MeteoWallpaperService::class.java.name
        }.getOrDefault(false)
    }

    /** Retourne la palette d'icône adaptative actuellement activée dans le lanceur. */
    fun currentEnabledPalette(context: Context): AppIconPalette {
        val pm = context.packageManager
        val pkg = context.packageName
        return AppIconPalette.entries.firstOrNull { palette ->
            val component = ComponentName(pkg, "com.example.${palette.aliasSuffix}")
            val state = runCatching { pm.getComponentEnabledSetting(component) }.getOrDefault(
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            )
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIconPalette.OCEAN
    }

    /**
     * Active l'alias correspondant à [palette] sans réinstaller ni tuer l'application.
     * Retourne true si le gestionnaire de paquets a accepté la modification.
     */
    fun applyLauncherIconPalette(context: Context, palette: AppIconPalette): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            for (suffix in ALL_ALIAS_SUFFIXES) {
                val component = ComponentName(pkg, "com.example.$suffix")
                val targetState = if (suffix == palette.aliasSuffix) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    component,
                    targetState,
                    PackageManager.DONT_KILL_APP
                )
            }
            true
        }.getOrDefault(false)
    }

    private fun writeSnapshotFile(context: Context, bmp: Bitmap, primaryArgb: Int, secondaryArgb: Int, tertiaryArgb: Int, isDark: Boolean): File {
        val filesDir = context.filesDir
        filesDir.listFiles { _, name ->
            name == "static_palette_wallpaper.png" || name.startsWith(STATIC_PALETTE_FILE_PREFIX)
        }?.forEach { old -> runCatching { old.delete() } }
        val signature = abs((primaryArgb * 31 + secondaryArgb) * 31 + tertiaryArgb * 17 + if (isDark) 7 else 0)
        val file = File(filesDir, "${STATIC_PALETTE_FILE_PREFIX}${signature.toString(16)}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file
    }

    /**
     * Enregistre localement la dernière image statique générée dans le stockage interne privé
     * (aucune permission de stockage requise).
     */
    suspend fun saveStaticPaletteSnapshot(
        context: Context,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        isDark: Boolean = WallpaperPaletteResolver.luminance(primaryArgb) < 0.26f
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = generatePaletteWallpaperBitmap(
                widthPx = 720,
                heightPx = 1280,
                primaryArgb = primaryArgb,
                secondaryArgb = secondaryArgb,
                tertiaryArgb = tertiaryArgb,
                isDark = isDark
            )
            try {
                writeSnapshotFile(context, bmp, primaryArgb, secondaryArgb, tertiaryArgb, isDark)
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
    }

    /**
     * Génère une image statique minimaliste aux 3 couleurs fournies.
     * Respecte les palettes sombres/nocturnes (ciel sombre, étoiles, croissant lunaire discret)
     * au lieu de forcer un ciel bleu clair avec un gros soleil jaune et un nuage blanc.
     */
    fun generatePaletteWallpaperBitmap(
        widthPx: Int,
        heightPx: Int,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        isDark: Boolean = WallpaperPaletteResolver.luminance(primaryArgb) < 0.26f
    ): Bitmap {
        val w = widthPx.coerceAtLeast(200)
        val h = heightPx.coerceAtLeast(320)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val opaque = 0xFF000000.toInt()

        val p = primaryArgb or opaque
        val s = secondaryArgb or opaque
        val t = tertiaryArgb or opaque

        val topColor = if (isDark) {
            WallpaperPaletteResolver.scaleBrightness(p, 0.42f) or opaque
        } else {
            WallpaperPaletteResolver.scaleBrightness(p, 0.72f) or opaque
        }
        val midColor = if (isDark) {
            WallpaperPaletteResolver.scaleBrightness(p, 0.76f) or opaque
        } else {
            p
        }
        val lowColor = if (isDark) {
            WallpaperPaletteResolver.blendRgb(p, s, 0.45f).let { WallpaperPaletteResolver.scaleBrightness(it, 0.68f) } or opaque
        } else {
            WallpaperPaletteResolver.blendRgb(p, s, 0.65f) or opaque
        }
        val horizonColor = if (isDark) {
            WallpaperPaletteResolver.scaleBrightness(s, 0.60f) or opaque
        } else {
            s
        }

        paint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(topColor, midColor, lowColor, horizonColor),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val orbX = w * 0.72f
        val orbY = h * 0.30f
        if (isDark) {
            // Ciel nocturne sobre : étoiles discrètes + fin croissant lunaire teinté (aucun soleil jaune)
            val rng = Random(p xor s)
            for (i in 0 until 46) {
                val sx = rng.nextFloat() * w
                val sy = rng.nextFloat() * (h * 0.58f)
                val sr = w * (0.0020f + rng.nextFloat() * 0.0028f)
                val sa = (90 + rng.nextInt(130)).coerceIn(0, 255)
                paint.color = Color.argb(sa, 232, 240, 255)
                canvas.drawCircle(sx, sy, sr, paint)
            }
            val haloR = w * 0.34f
            paint.shader = RadialGradient(
                orbX, orbY, haloR,
                intArrayOf(
                    Color.argb(95, Color.red(t), Color.green(t), Color.blue(t)),
                    Color.argb(28, Color.red(s), Color.green(s), Color.blue(s)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(orbX, orbY, haloR, paint)
            paint.shader = null

            val moonR = w * 0.068f
            val moonCol = WallpaperPaletteResolver.blendRgb(t, 0xFFEAF1FF.toInt(), 0.48f) or opaque
            paint.color = moonCol
            canvas.drawCircle(orbX, orbY, moonR, paint)
            paint.color = WallpaperPaletteResolver.blendRgb(topColor, midColor, 0.55f) or opaque
            canvas.drawCircle(orbX - moonR * 0.34f, orbY - moonR * 0.14f, moonR * 0.88f, paint)
        } else {
            // Lueur solaire / atmosphérique fidèle à la couleur d'accentuation choisie
            val haloR = w * 0.50f
            paint.shader = RadialGradient(
                orbX, orbY, haloR,
                intArrayOf(
                    Color.argb(150, Color.red(t), Color.green(t), Color.blue(t)),
                    Color.argb(55, Color.red(s), Color.green(s), Color.blue(s)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(orbX, orbY, haloR, paint)
            paint.shader = null
            paint.color = WallpaperPaletteResolver.blendRgb(t, Color.WHITE, 0.25f) or opaque
            canvas.drawCircle(orbX, orbY, w * 0.070f, paint)

            // Nuage minimaliste légèrement teinté par la couleur secondaire (jamais blanc criard)
            val cloudColor = WallpaperPaletteResolver.blendRgb(s, Color.WHITE, 0.42f)
            paint.color = Color.argb(120, Color.red(cloudColor), Color.green(cloudColor), Color.blue(cloudColor))
            canvas.drawCircle(w * 0.32f, h * 0.46f, w * 0.105f, paint)
            canvas.drawCircle(w * 0.44f, h * 0.43f, w * 0.130f, paint)
            canvas.drawCircle(w * 0.56f, h * 0.47f, w * 0.095f, paint)
            canvas.drawRoundRect(
                w * 0.22f, h * 0.45f, w * 0.65f, h * 0.55f,
                w * 0.055f, w * 0.055f,
                paint
            )
        }

        // Colline arrière
        val farHill = Path().apply {
            moveTo(0f, h * 0.70f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.56f, h * 0.75f, w.toFloat(), h * 0.66f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        paint.color = WallpaperPaletteResolver.blendRgb(p, Color.BLACK, if (isDark) 0.55f else 0.35f) or opaque
        paint.alpha = 215
        canvas.drawPath(farHill, paint)

        // Colline principale au premier plan
        val nearHill = Path().apply {
            moveTo(0f, h * 0.79f)
            cubicTo(w * 0.34f, h * 0.72f, w * 0.68f, h * 0.85f, w.toFloat(), h * 0.75f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        paint.color = WallpaperPaletteResolver.scaleBrightness(p, if (isDark) 0.20f else 0.34f) or opaque
        paint.alpha = 255
        canvas.drawPath(nearHill, paint)

        return bitmap
    }

    /**
     * Applique l'image statique générée à l'écran de verrouillage et/ou d'accueil,
     * invalide le cache système de l'écran de verrouillage si ciblé seul, et conserve
     * une copie versionnée dans le stockage privé.
     */
    suspend fun applyStaticPaletteWallpaper(
        context: Context,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        targetLockOnly: Boolean,
        isDark: Boolean = WallpaperPaletteResolver.luminance(primaryArgb) < 0.26f
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val metrics = context.resources.displayMetrics
            val bmp = generatePaletteWallpaperBitmap(
                widthPx = metrics.widthPixels.coerceIn(720, 1440),
                heightPx = metrics.heightPixels.coerceIn(1280, 2560),
                primaryArgb = primaryArgb,
                secondaryArgb = secondaryArgb,
                tertiaryArgb = tertiaryArgb,
                isDark = isDark
            )
            try {
                runCatching {
                    writeSnapshotFile(context, bmp, primaryArgb, secondaryArgb, tertiaryArgb, isDark)
                }
                val wm = WallpaperManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    if (targetLockOnly) {
                        // Invalide l'éventuel cache verrouillage (One UI) sans toucher au fond d'écran animé d'accueil.
                        runCatching { wm.clear(WallpaperManager.FLAG_LOCK) }
                        wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)
                    } else {
                        wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                    }
                } else {
                    wm.setBitmap(bmp)
                }
                true
            } finally {
                bmp.recycle()
            }
        }.getOrDefault(false)
    }

    fun formatHex(argb: Int): String = String.format("#%06X", argb and 0x00FFFFFF)
}
