package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.DisasterOverlay
import com.example.model.SceneKind
import com.example.model.ScenePhenomenon
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import com.example.ui.WeatherViewModel
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import com.example.wallpaper.WallpaperWeatherWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NativeSceneRendererTest {

    private fun renderAndAssertFullyOpaque(
        renderer: NativeSceneRenderer,
        engine: ParticleEngine,
        activeScene: WeatherScene,
        previousScene: WeatherScene? = null,
        transitionProgress: Float = 1f,
        forWallpaper: Boolean = true,
        activeDisaster: DisasterOverlay? = null,
        previousDisaster: DisasterOverlay? = null,
        disasterTransitionProgress: Float = 1f,
        label: String
    ) {
        val width = 180
        val height = 320
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)

        renderer.renderFrame(
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            activeScene = activeScene,
            previousScene = previousScene,
            transitionProgress = transitionProgress,
            engine = engine,
            particleScale = 1f,
            forWallpaper = forWallpaper,
            activeDisaster = activeDisaster,
            previousDisaster = previousDisaster,
            disasterTransitionProgress = disasterTransitionProgress
        )

        // Vérifie chaque bord, les 4 coins et une grille intérieure pour garantir 0 pixel semi-transparent
        for (y in 0 until height step 16) {
            for (x in 0 until width step 15) {
                val alpha = Color.alpha(bitmap.getPixel(x, y))
                assertEquals("Alpha non opaque à ($x,$y) pour $label", 255, alpha)
            }
        }
        val edgePoints = listOf(
            0 to 0, width - 1 to 0, 0 to height - 1, width - 1 to height - 1,
            width / 2 to 0, width / 2 to height - 1, 0 to height / 2, width - 1 to height / 2
        )
        for ((x, y) in edgePoints) {
            val alpha = Color.alpha(bitmap.getPixel(x, y))
            assertEquals("Bord non opaque à ($x,$y) pour $label", 255, alpha)
        }
        bitmap.recycle()
    }

    @Test
    fun `every scene kind renders 100 percent opaque across repeated frames`() {
        val renderer = NativeSceneRenderer()
        val engine = ParticleEngine(seed = 2026)

        for (forWallpaper in listOf(false, true)) {
            for (kind in SceneKind.entries) {
                val tod = when (kind) {
                    SceneKind.CLEAR_NIGHT -> TimeOfDay.NIGHT
                    SceneKind.CLEAR_DAWN_DUSK -> TimeOfDay.DUSK
                    else -> TimeOfDay.DAY
                }
                val scene = WeatherScene(
                    kind = kind,
                    timeOfDay = tod,
                    intensity = 3,
                    windSpeedKmh = 42.0,
                    windDirectionDeg = 250.0,
                    cloudCoverage = 0.9f
                )
                repeat(2) { frame ->
                    engine.step(0.032f, scene.windSpeedKmh, scene.windDirectionDeg, 60.0)
                    renderAndAssertFullyOpaque(
                        renderer = renderer,
                        engine = engine,
                        activeScene = scene,
                        forWallpaper = forWallpaper,
                        label = "${kind.name}_wp=${forWallpaper}_f=$frame"
                    )
                }
            }
        }
    }

    @Test
    fun `scene and disaster crossfades never expose transparent pixels`() {
        val renderer = NativeSceneRenderer()
        val engine = ParticleEngine(seed = 99)
        val prevScene = WeatherScene(
            kind = SceneKind.HEAVY_SHOWERS,
            timeOfDay = TimeOfDay.DAY,
            intensity = 3,
            windSpeedKmh = 35.0,
            windDirectionDeg = 230.0,
            cloudCoverage = 1f
        )
        val nextScene = WeatherScene(
            kind = SceneKind.CLEAR_NIGHT,
            timeOfDay = TimeOfDay.NIGHT,
            intensity = 0,
            windSpeedKmh = 6.0,
            windDirectionDeg = 90.0,
            cloudCoverage = 0.1f,
            phenomena = setOf(ScenePhenomenon.AURORA, ScenePhenomenon.SHOOTING_STARS)
        )
        val prevDisaster = DisasterOverlay(AlertPhenomenon.FLOOD, AlertSeverity.RED)
        val nextDisaster = DisasterOverlay(AlertPhenomenon.EARTHQUAKE, AlertSeverity.RED)

        for (p in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            engine.step(0.04f, 40.0, 260.0, 70.0)
            renderAndAssertFullyOpaque(
                renderer = renderer,
                engine = engine,
                activeScene = nextScene,
                previousScene = if (p < 1f) prevScene else null,
                transitionProgress = p,
                forWallpaper = true,
                activeDisaster = nextDisaster,
                previousDisaster = if (p < 1f) prevDisaster else null,
                disasterTransitionProgress = p,
                label = "crossfade_p=$p"
            )
        }
    }

    @Test
    fun `all weather variants and disaster overlays remain opaque including earthquake tremor`() {
        val renderer = NativeSceneRenderer()
        val engine = ParticleEngine(seed = 1234)
        val baseTime = TimeOfDay.DAY

        for (variant in WeatherVariant.entries) {
            val scene = variant.toDemoScene(fallbackTimeOfDay = baseTime)
            engine.step(0.025f, scene.windSpeedKmh, scene.windDirectionDeg, scene.windGustsKmh)
            renderAndAssertFullyOpaque(
                renderer = renderer,
                engine = engine,
                activeScene = scene,
                forWallpaper = true,
                label = "variant_${variant.name}"
            )
        }

        val rainScene = WeatherScene(
            kind = SceneKind.RAIN,
            timeOfDay = TimeOfDay.DUSK,
            intensity = 2,
            windSpeedKmh = 30.0,
            windDirectionDeg = 220.0,
            cloudCoverage = 0.9f
        )
        val testedPhenomena = listOf(
            AlertPhenomenon.FLOOD,
            AlertPhenomenon.TSUNAMI,
            AlertPhenomenon.TORNADO,
            AlertPhenomenon.EARTHQUAKE,
            AlertPhenomenon.WILDFIRE,
            AlertPhenomenon.TROPICAL_CYCLONE,
            AlertPhenomenon.VOLCANO,
            AlertPhenomenon.ICE,
            AlertPhenomenon.SNOW,
            AlertPhenomenon.DENSE_FOG,
            AlertPhenomenon.SEVERE_THUNDERSTORM
        )
        for (pheno in testedPhenomena) {
            repeat(3) { step ->
                engine.step(0.05f, 55.0, 240.0, 90.0)
                renderAndAssertFullyOpaque(
                    renderer = renderer,
                    engine = engine,
                    activeScene = rainScene,
                    activeDisaster = DisasterOverlay(pheno, AlertSeverity.RED),
                    forWallpaper = true,
                    label = "disaster_${pheno.name}_step=$step"
                )
            }
        }
    }

    @Test
    fun `particle engine recycles cleanly with finite bounded coordinates under extreme wind`() {
        val engine = ParticleEngine(seed = 77)
        repeat(240) {
            engine.step(0.05f, windSpeedKmh = 140.0, windDirectionDeg = 270.0, windGustsKmh = 190.0)
        }
        assertTrue(engine.rainDrops.all { it.x.isFinite() && it.y.isFinite() && it.x in -0.35f..1.35f && it.y in -0.25f..1.30f })
        assertTrue(engine.snowFlakes.all { it.x.isFinite() && it.y.isFinite() && it.x in -0.35f..1.35f && it.y in -0.25f..1.30f })
        assertTrue(engine.hailStones.all { it.x.isFinite() && it.y.isFinite() && it.x in -0.35f..1.35f && it.y in -0.25f..1.30f })
        assertTrue(engine.clouds.all { it.x.isFinite() && it.y.isFinite() })
        assertTrue(engine.fogBands.all { it.x.isFinite() && it.y.isFinite() })
        assertTrue(engine.dustParticles.all { it.x.isFinite() && it.y.isFinite() })
        assertTrue(engine.embers.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun `auto refresh intervals target 30 minutes with aligned freshness threshold`() {
        assertEquals(30L, WallpaperWeatherWorker.PERIODIC_INTERVAL_MINUTES)
        assertEquals(20L * 60L * 1000L, WallpaperWeatherWorker.FRESH_CACHE_MAX_AGE_MS)
        assertEquals(WallpaperWeatherWorker.FRESH_CACHE_MAX_AGE_MS, WeatherViewModel.AUTO_REFRESH_MAX_AGE_MS)
    }

    @Test
    fun `softPuff texture has transparent outer margins and smooth radial falloff`() {
        val textures = com.example.ui.background.AtmosphericTextures()
        val bmp = textures.softPuff
        val size = bmp.width
        assertEquals(size, bmp.height)

        // Marges strictement transparentes sur les 4 bords (zéro contour rectangulaire ou d'ellipse)
        for (i in 0 until size) {
            assertEquals("Bord haut non transparent à x=$i", 0, Color.alpha(bmp.getPixel(i, 0)))
            assertEquals("Bord bas non transparent à x=$i", 0, Color.alpha(bmp.getPixel(i, size - 1)))
            assertEquals("Bord gauche non transparent à y=$i", 0, Color.alpha(bmp.getPixel(0, i)))
            assertEquals("Bord droit non transparent à y=$i", 0, Color.alpha(bmp.getPixel(size - 1, i)))
        }

        // Décroissance radiale douce (aucune marche nette)
        val center = size / 2
        var prevAlpha = Color.alpha(bmp.getPixel(center, center))
        assertTrue("Centre doit être opaque ($prevAlpha)", prevAlpha >= 245)
        for (r in 1 until center) {
            val a = Color.alpha(bmp.getPixel(center + r, center))
            assertTrue("Saut d'alpha trop brutal à r=$r ($prevAlpha -> $a)", prevAlpha - a <= 18)
            prevAlpha = a
        }
        assertEquals("Bord extrême strictement nul", 0, prevAlpha)
        bmp.recycle()
    }

    @Test
    fun `strong wind and storm demo scenes stay opaque and bounded over 60 seconds`() {
        val renderer = NativeSceneRenderer()
        val scenes = listOf(
            WeatherVariant.STRONG_WIND.toDemoScene(fallbackTimeOfDay = TimeOfDay.DAY) to DisasterOverlay(AlertPhenomenon.HIGH_WIND, AlertSeverity.ORANGE),
            WeatherVariant.TEMPEST.toDemoScene(fallbackTimeOfDay = TimeOfDay.DUSK) to DisasterOverlay(AlertPhenomenon.STORM, AlertSeverity.RED),
            WeatherVariant.DENSE_FOG.toDemoScene(fallbackTimeOfDay = TimeOfDay.DAY) to DisasterOverlay(AlertPhenomenon.DENSE_FOG, AlertSeverity.ORANGE)
        )
        for ((scene, disaster) in scenes) {
            val engine = ParticleEngine(seed = 2026)
            repeat(1200) { idx ->
                engine.step(
                    dtSeconds = 0.05f,
                    windSpeedKmh = scene.windSpeedKmh,
                    windDirectionDeg = if (idx < 600) 270.0 else 90.0,
                    windGustsKmh = scene.windGustsKmh,
                    variant = scene.variant
                )
                if (idx % 200 == 0) {
                    for (wp in listOf(false, true)) {
                        renderAndAssertFullyOpaque(
                            renderer = renderer,
                            engine = engine,
                            activeScene = scene,
                            forWallpaper = wp,
                            activeDisaster = disaster,
                            label = "${scene.variant?.name}_wp=${wp}_step=$idx"
                        )
                    }
                }
            }
        }
    }
}
