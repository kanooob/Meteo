package com.example

import com.example.model.AppIconPalette
import com.example.model.ManualPalettePreset
import com.example.model.ResolvedScenePalette
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPreferences
import com.example.wallpaper.AppIconManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests unitaires ciblés pour les correctifs 0.16.0 (couleurs statiques écran de verrouillage).
 */
class RamusFixes016Test {

    @Test
    fun `resolveStaticPaletteColors respecte la palette manuelle choisie`() {
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.MANUAL,
            manualPalettePreset = ManualPalettePreset.FOREST,
            staticIconPaletteId = AppIconPalette.OCEAN.name
        )
        val resolved = AppIconManager.resolveStaticPaletteColors(prefs)
        assertEquals(ManualPalettePreset.FOREST.primaryArgb, resolved.primaryArgb)
        assertEquals(ManualPalettePreset.FOREST.secondaryArgb, resolved.secondaryArgb)
        assertTrue(resolved.sourceLabelFr.contains("Forêt"))
    }

    @Test
    fun `resolveStaticPaletteColors respecte les couleurs personnalisees sombres`() {
        val darkBlue = 0xFF0B1426.toInt()
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.CUSTOM,
            customPrimaryArgb = darkBlue,
            customSecondaryArgb = 0xFF1A2945.toInt(),
            customTertiaryArgb = 0xFF33496E.toInt()
        )
        val resolved = AppIconManager.resolveStaticPaletteColors(prefs)
        assertEquals(darkBlue, resolved.primaryArgb)
        assertTrue("La palette personnalisée sombre doit être marquée isDark", resolved.isDark)
        assertEquals("Personnalisée", resolved.sourceLabelFr)
    }

    @Test
    fun `resolveStaticPaletteColors utilise la scene active sombre sans revenir a bleu ciel`() {
        val nightPrimary = 0xFF0E1A30.toInt()
        val scenePalette = ResolvedScenePalette(
            primaryArgb = nightPrimary,
            secondaryArgb = 0xFF1E3254.toInt(),
            tertiaryArgb = 0xFF4C658C.toInt(),
            tintIntensity = 0.5f,
            isDarkScene = true,
            source = WallpaperColorSource.SCENE_ADAPTIVE
        )
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.SCENE_ADAPTIVE,
            staticIconPaletteId = AppIconPalette.OCEAN.name
        )
        val resolved = AppIconManager.resolveStaticPaletteColors(prefs, scenePalette)
        assertEquals(nightPrimary, resolved.primaryArgb)
        assertTrue(resolved.isDark)
    }

    @Test
    fun `resolveStaticPaletteColors detecte palette icone nuit sombre en WEATHER_DEFAULT`() {
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.WEATHER_DEFAULT,
            staticIconPaletteId = AppIconPalette.MIDNIGHT.name
        )
        val resolved = AppIconManager.resolveStaticPaletteColors(prefs)
        assertEquals(AppIconPalette.MIDNIGHT.bgTopArgb, resolved.primaryArgb)
        assertTrue(resolved.isDark)
    }

    @Test
    fun `resolveStaticPaletteColors palette ambre claire nest pas sombre`() {
        val prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.MANUAL,
            manualPalettePreset = ManualPalettePreset.AMBER
        )
        val resolved = AppIconManager.resolveStaticPaletteColors(prefs)
        assertFalse(resolved.isDark)
    }
}
