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
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Gère le changement d'icône adaptative via les alias d'activité Android,
 * la détection du fond d'écran animé actif et la génération d'une image statique
 * aux couleurs choisies (pour Material You et l'écran de verrouillage).
 */
object AppIconManager {

    private const val STATIC_PALETTE_FILE_NAME = "static_palette_wallpaper.png"
    private val ALL_ALIAS_SUFFIXES = AppIconPalette.entries.map { it.aliasSuffix }

    data class StaticPaletteColors(
        val primaryArgb: Int,
        val secondaryArgb: Int,
        val tertiaryArgb: Int
    )

    /**
     * Détermine les 3 couleurs utilisées pour l'image statique Material You et l'écran
     * de verrouillage à partir des préférences utilisateur (palette personnalisée, prédéfinie
     * ou palette d'icône sélectionnée).
     */
    fun resolveStaticPaletteColors(prefs: WallpaperPreferences): StaticPaletteColors {
        return when (prefs.colorSource) {
            WallpaperColorSource.CUSTOM -> StaticPaletteColors(
                primaryArgb = prefs.customPrimaryArgb or 0xFF000000.toInt(),
                secondaryArgb = prefs.customSecondaryArgb or 0xFF000000.toInt(),
                tertiaryArgb = prefs.customTertiaryArgb or 0xFF000000.toInt()
            )
            else -> {
                val palette = AppIconPalette.fromNameOrDefault(prefs.staticIconPaletteId)
                StaticPaletteColors(
                    primaryArgb = palette.bgTopArgb,
                    secondaryArgb = palette.bgBottomArgb,
                    tertiaryArgb = palette.sunArgb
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

    /**
     * Enregistre localement la dernière image statique générée dans le stockage interne privé
     * (aucune permission de stockage requise).
     */
    suspend fun saveStaticPaletteSnapshot(
        context: Context,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = generatePaletteWallpaperBitmap(
                widthPx = 720,
                heightPx = 1280,
                primaryArgb = primaryArgb,
                secondaryArgb = secondaryArgb,
                tertiaryArgb = tertiaryArgb
            )
            val file = File(context.filesDir, STATIC_PALETTE_FILE_NAME)
            try {
                FileOutputStream(file).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                file
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
    }

    /**
     * Génère une image statique minimaliste aux 3 couleurs fournies (ciel, soleil/lueur, colline)
     * afin que Material You et l'écran de verrouillage extraient exactement cette palette.
     */
    fun generatePaletteWallpaperBitmap(
        widthPx: Int,
        heightPx: Int,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int
    ): Bitmap {
        val w = widthPx.coerceAtLeast(200)
        val h = heightPx.coerceAtLeast(320)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val topColor = WallpaperPaletteResolver.scaleBrightness(primaryArgb, 0.72f) or 0xFF000000.toInt()
        val midColor = primaryArgb or 0xFF000000.toInt()
        val lowColor = WallpaperPaletteResolver.blendRgb(primaryArgb, secondaryArgb, 0.65f) or 0xFF000000.toInt()
        val horizonColor = secondaryArgb or 0xFF000000.toInt()

        paint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(topColor, midColor, lowColor, horizonColor),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

        // Lueur solaire / céleste douce
        val sunX = w * 0.72f
        val sunY = h * 0.30f
        val haloR = w * 0.52f
        paint.shader = RadialGradient(
            sunX, sunY, haloR,
            intArrayOf(
                Color.argb(180, Color.red(tertiaryArgb), Color.green(tertiaryArgb), Color.blue(tertiaryArgb)),
                Color.argb(65, Color.red(secondaryArgb), Color.green(secondaryArgb), Color.blue(secondaryArgb)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(sunX, sunY, haloR, paint)

        paint.shader = null
        paint.color = WallpaperPaletteResolver.blendRgb(tertiaryArgb, Color.WHITE, 0.35f) or 0xFF000000.toInt()
        canvas.drawCircle(sunX, sunY, w * 0.085f, paint)

        // Colline arrière
        val farHill = Path().apply {
            moveTo(0f, h * 0.70f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.56f, h * 0.75f, w.toFloat(), h * 0.66f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        paint.color = WallpaperPaletteResolver.blendRgb(primaryArgb, Color.BLACK, 0.35f) or 0xFF000000.toInt()
        paint.alpha = 210
        canvas.drawPath(farHill, paint)

        // Colline principale au premier plan
        val nearHill = Path().apply {
            moveTo(0f, h * 0.79f)
            cubicTo(w * 0.34f, h * 0.72f, w * 0.68f, h * 0.85f, w.toFloat(), h * 0.75f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        paint.color = WallpaperPaletteResolver.scaleBrightness(primaryArgb, 0.34f) or 0xFF000000.toInt()
        paint.alpha = 255
        canvas.drawPath(nearHill, paint)

        // Nuage doux minimaliste
        val cloudColor = WallpaperPaletteResolver.blendRgb(secondaryArgb, Color.WHITE, 0.72f)
        paint.color = Color.argb(175, Color.red(cloudColor), Color.green(cloudColor), Color.blue(cloudColor))
        canvas.drawCircle(w * 0.32f, h * 0.44f, w * 0.11f, paint)
        canvas.drawCircle(w * 0.45f, h * 0.41f, w * 0.14f, paint)
        canvas.drawCircle(w * 0.57f, h * 0.45f, w * 0.10f, paint)
        canvas.drawRoundRect(
            w * 0.22f, h * 0.43f, w * 0.66f, h * 0.54f,
            w * 0.06f, w * 0.06f,
            paint
        )

        return bitmap
    }

    /**
     * Applique l'image statique générée à l'écran de verrouillage et/ou d'accueil,
     * et conserve une copie dans le stockage privé de l'application.
     */
    suspend fun applyStaticPaletteWallpaper(
        context: Context,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        targetLockOnly: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val metrics = context.resources.displayMetrics
            val bmp = generatePaletteWallpaperBitmap(
                widthPx = metrics.widthPixels.coerceIn(720, 1440),
                heightPx = metrics.heightPixels.coerceIn(1280, 2560),
                primaryArgb = primaryArgb,
                secondaryArgb = secondaryArgb,
                tertiaryArgb = tertiaryArgb
            )
            try {
                runCatching {
                    val file = File(context.filesDir, STATIC_PALETTE_FILE_NAME)
                    FileOutputStream(file).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                }
                val wm = WallpaperManager.getInstance(context)
                val flags = if (targetLockOnly) {
                    WallpaperManager.FLAG_LOCK
                } else {
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    wm.setBitmap(bmp, null, true, flags)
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
