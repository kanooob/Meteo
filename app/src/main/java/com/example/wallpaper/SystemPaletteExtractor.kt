package com.example.wallpaper

import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ManualPalettePreset
import com.example.model.ResolvedScenePalette
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import com.example.ui.background.WeatherScenePalette

/**
 * Pont Android léger entre la palette système Material You (Android 12+) et le moteur pur Kotlin
 * [WallpaperPaletteResolver].
 */
object SystemPaletteExtractor {

    data class SystemColors(
        val primaryArgb: Int,
        val secondaryArgb: Int,
        val tertiaryArgb: Int,
        val isDynamicAvailable: Boolean
    )

    fun readSystemMaterialYouColors(context: Context): SystemColors {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val primary = ContextCompat.getColor(context, android.R.color.system_accent1_400)
                val secondary = ContextCompat.getColor(context, android.R.color.system_accent2_300)
                val tertiary = ContextCompat.getColor(context, android.R.color.system_accent3_400)
                SystemColors(primary, secondary, tertiary, isDynamicAvailable = true)
            }.getOrElse {
                SystemColors(
                    ManualPalettePreset.OCEAN.primaryArgb,
                    ManualPalettePreset.OCEAN.secondaryArgb,
                    ManualPalettePreset.OCEAN.tertiaryArgb,
                    isDynamicAvailable = false
                )
            }
        } else {
            SystemColors(
                ManualPalettePreset.OCEAN.primaryArgb,
                ManualPalettePreset.OCEAN.secondaryArgb,
                ManualPalettePreset.OCEAN.tertiaryArgb,
                isDynamicAvailable = false
            )
        }
    }

    fun resolveForScene(
        context: Context,
        prefs: WallpaperPreferences,
        scene: WeatherScene,
        hasSevereAlert: Boolean = false
    ): ResolvedScenePalette {
        val rawSky = WeatherScenePalette.skyColors(scene)
        val systemColors = if (prefs.colorSource == WallpaperColorSource.MATERIAL_YOU) {
            readSystemMaterialYouColors(context)
        } else {
            null
        }
        return WallpaperPaletteResolver.resolve(
            prefs = prefs,
            scene = scene,
            skyColors = rawSky,
            systemPrimaryArgb = systemColors?.primaryArgb,
            systemSecondaryArgb = systemColors?.secondaryArgb,
            systemTertiaryArgb = systemColors?.tertiaryArgb,
            hasSevereAlert = hasSevereAlert
        )
    }
}
