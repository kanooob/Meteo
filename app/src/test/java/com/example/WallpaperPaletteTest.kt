package com.example

import com.example.model.ForcedNightStyle
import com.example.model.ManualPalettePreset
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperPaletteTest {

    private val clearDay = WeatherScene(
        kind = SceneKind.CLEAR_DAY,
        timeOfDay = TimeOfDay.DAY,
        intensity = 0,
        windSpeedKmh = 8.0,
        windDirectionDeg = 270.0,
        cloudCoverage = 0.1f
    )

    private val clearNight = WeatherScene(
        kind = SceneKind.CLEAR_NIGHT,
        timeOfDay = TimeOfDay.NIGHT,
        intensity = 0,
        windSpeedKmh = 8.0,
        windDirectionDeg = 270.0,
        cloudCoverage = 0.1f
    )

    private val daySky = intArrayOf(
        0xFF0B418C.toInt(),
        0xFF1A69C4.toInt(),
        0xFF3993E2.toInt(),
        0xFF72BDF3.toInt(),
        0xFFC2E3FA.toInt()
    )

    private val nightSky = intArrayOf(
        0xFF040714.toInt(),
        0xFF09132E.toInt(),
        0xFF11214A.toInt(),
        0xFF1B3063.toInt(),
        0xFF283E76.toInt()
    )

    @Test
    fun snowWhiteRemainsWhiteUnderTint() {
        val pureSnow = 0xFFFFFFFF.toInt()
        val tinted = WallpaperPaletteResolver.tintPreservingLuminance(
            baseArgb = pureSnow,
            targetArgb = ManualPalettePreset.CORAL.primaryArgb,
            strength = 1.0f
        )
        assertEquals(pureSnow, tinted)
    }

    @Test
    fun nightRemainsDarkUnderBrightTint() {
        val nightBase = 0xFF09132E.toInt()
        val tinted = WallpaperPaletteResolver.tintPreservingLuminance(
            baseArgb = nightBase,
            targetArgb = ManualPalettePreset.AMBER.primaryArgb,
            strength = 0.9f,
            maxNightLum = 0.30f
        )
        assertTrue(
            "La luminance nocturne doit rester basse",
            WallpaperPaletteResolver.luminance(tinted) <= 0.30f
        )
    }

    @Test
    fun sceneAdaptiveExtractsPaletteWithoutTintingScene() {
        val prefs = WallpaperPreferences(colorSource = WallpaperColorSource.SCENE_ADAPTIVE)
        val res = WallpaperPaletteResolver.resolve(prefs, clearDay, daySky)
        assertEquals(WallpaperColorSource.SCENE_ADAPTIVE, res.source)
        assertFalse(res.shouldTintScene)
        assertFalse(res.isDarkScene)
    }

    @Test
    fun manualAndMaterialYouTintSceneWhenIntensityPositive() {
        val manualPrefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.MANUAL,
            manualPalettePreset = ManualPalettePreset.FOREST,
            paletteIntensity = 0.6f
        )
        val manual = WallpaperPaletteResolver.resolve(manualPrefs, clearDay, daySky)
        assertTrue(manual.shouldTintScene)
        assertEquals(ManualPalettePreset.FOREST.primaryArgb, manual.primaryArgb)

        val m3Prefs = WallpaperPreferences(
            colorSource = WallpaperColorSource.MATERIAL_YOU,
            paletteIntensity = 0.5f
        )
        val m3 = WallpaperPaletteResolver.resolve(
            prefs = m3Prefs,
            scene = clearNight,
            skyColors = nightSky,
            systemPrimaryArgb = 0xFF6B5B95.toInt(),
            systemSecondaryArgb = 0xFF9C89B8.toInt(),
            systemTertiaryArgb = 0xFFF0A6CA.toInt()
        )
        assertTrue(m3.shouldTintScene)
        assertTrue(m3.isDarkScene)
        assertEquals(0xFF6B5B95.toInt(), m3.primaryArgb)
    }

    @Test
    fun severeAlertShiftsAdaptivePrimaryTowardRed() {
        val normal = WallpaperPaletteResolver.extractFromSky(daySky, clearDay, hasSevereAlert = false)
        val alert = WallpaperPaletteResolver.extractFromSky(daySky, clearDay, hasSevereAlert = true)
        val normalRed = (normal.primaryArgb ushr 16) and 0xFF
        val alertRed = (alert.primaryArgb ushr 16) and 0xFF
        assertTrue("L'alerte grave doit tirer la dominante vers le rouge", alertRed > normalRed)
    }

    @Test
    fun deepDarkForcedNightIsMarkedDark() {
        val scene = clearDay.copy(timeOfDay = TimeOfDay.NIGHT, forcedNightStyle = ForcedNightStyle.DEEP_DARK)
        val extracted = WallpaperPaletteResolver.extractFromSky(nightSky, scene)
        assertTrue(extracted.isDarkScene)
    }
}
