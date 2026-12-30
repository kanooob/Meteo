package com.example

import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.SceneWindResolver
import com.example.model.WeatherAlert
import com.example.model.WeatherVariant
import com.example.ui.background.ParticleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindSyncTest {

    @Test
    fun `wind speed curve is strictly readable between 10, 40 and 90 kmh`() {
        val v10 = ParticleEngine.windSpeedToBaseNorm(10f)
        val v40 = ParticleEngine.windSpeedToBaseNorm(40f)
        val v90 = ParticleEngine.windSpeedToBaseNorm(90f)
        val v130 = ParticleEngine.windSpeedToBaseNorm(130f)

        assertTrue("10 km/h doit être lent ($v10)", v10 in 0.01f..0.04f)
        assertTrue("40 km/h doit être nettement plus rapide que 10 km/h ($v40 vs $v10)", v40 > v10 * 4f)
        assertTrue("90 km/h doit traverser en quelques secondes ($v90 vs $v40)", v90 > v40 * 2.5f && v90 in 0.30f..0.55f)
        assertTrue("130 km/h doit être rapide mais borné ($v130)", v130 > v90 && v130 <= ParticleEngine.MAX_BASE_WIND_SPEED_NORM)
    }

    @Test
    fun `clouds and wind streaks share credible tight parallax ratios`() {
        assertTrue(ParticleEngine.PARALLAX_CLOUD_FAR < ParticleEngine.PARALLAX_CLOUD_MID)
        assertTrue(ParticleEngine.PARALLAX_CLOUD_MID < ParticleEngine.PARALLAX_CLOUD_NEAR)
        assertTrue(ParticleEngine.PARALLAX_CLOUD_NEAR < ParticleEngine.PARALLAX_STREAK_FAR)
        assertTrue(ParticleEngine.PARALLAX_STREAK_FAR < ParticleEngine.PARALLAX_STREAK_NEAR)

        // Aucun écart facteur 10 entre les nuages et les traits de vent
        val maxRatio = ParticleEngine.PARALLAX_STREAK_NEAR / ParticleEngine.PARALLAX_CLOUD_FAR
        assertTrue("Ratio max nuages lointains / traits trop grand: $maxRatio", maxRatio < 2.5f)
        val nearRatio = ParticleEngine.PARALLAX_STREAK_NEAR / ParticleEngine.PARALLAX_CLOUD_NEAR
        assertTrue("Ratio nuages proches / traits trop grand: $nearRatio", nearRatio < 1.5f)
    }

    @Test
    fun `west wind pushes every wind driven layer east and east wind pushes west`() {
        val westEngine = ParticleEngine(seed = 11)
        val wCloudBefore = westEngine.clouds.map { it.x }
        val wFogBefore = westEngine.fogBands.map { it.x }
        val wDustBefore = westEngine.dustParticles.map { it.x }
        val wDebrisBefore = westEngine.debrisParticles.map { it.x }
        val wStreakBefore = westEngine.windStreakPhaseNear
        val wCirrusBefore = westEngine.windCirrusPhase
        val wShadowBefore = westEngine.windShadowPhase
        val wSmokeBefore = westEngine.windSmokePhase

        westEngine.step(0.02f, windSpeedKmh = 60.0, windDirectionDeg = 270.0, windGustsKmh = 60.0)
        assertTrue("Vent d'ouest -> windDirX > 0", westEngine.windDirX > 0.9f)
        assertTrue("Vent d'ouest -> windVelocityX > 0", westEngine.windVelocityX > 0f)
        westEngine.clouds.forEachIndexed { i, c ->
            if (wCloudBefore[i] in 0.1f..0.9f) assertTrue("Nuage $i vers l'est", c.x > wCloudBefore[i])
        }
        westEngine.fogBands.forEachIndexed { i, f ->
            if (wFogBefore[i] in 0.1f..0.9f) assertTrue("Brouillard $i vers l'est", f.x > wFogBefore[i])
        }
        westEngine.dustParticles.forEachIndexed { i, d ->
            if (wDustBefore[i] in 0.1f..0.9f) assertTrue("Poussière $i vers l'est", d.x > wDustBefore[i])
        }
        westEngine.debrisParticles.forEachIndexed { i, d ->
            if (wDebrisBefore[i] in 0.1f..0.9f) assertTrue("Débris $i vers l'est", d.x > wDebrisBefore[i])
        }
        assertTrue("Traits vers l'est", westEngine.windStreakPhaseNear > wStreakBefore)
        assertTrue("Cirrus vers l'est", westEngine.windCirrusPhase > wCirrusBefore)
        assertTrue("Ombres vers l'est", westEngine.windShadowPhase > wShadowBefore)
        assertTrue("Fumée vers l'est", westEngine.windSmokePhase > wSmokeBefore)

        val eastEngine = ParticleEngine(seed = 11)
        val eCloudBefore = eastEngine.clouds.map { it.x }
        val eFogBefore = eastEngine.fogBands.map { it.x }
        eastEngine.step(0.02f, windSpeedKmh = 60.0, windDirectionDeg = 90.0, windGustsKmh = 60.0)
        assertTrue("Vent d'est -> windDirX < 0", eastEngine.windDirX < -0.9f)
        assertTrue("Vent d'est -> windVelocityX < 0", eastEngine.windVelocityX < 0f)
        eastEngine.clouds.forEachIndexed { i, c ->
            if (eCloudBefore[i] in 0.1f..0.9f) assertTrue("Nuage $i vers l'ouest", c.x < eCloudBefore[i])
        }
        eastEngine.fogBands.forEachIndexed { i, f ->
            if (eFogBefore[i] in 0.1f..0.9f) assertTrue("Brouillard $i vers l'ouest", f.x < eFogBefore[i])
        }
        assertTrue("Traits vers l'ouest", eastEngine.windStreakPhaseNear > 1f)
    }

    @Test
    fun `gusts accelerate clouds and wind streaks in exact lockstep`() {
        val engine = ParticleEngine(seed = 5)
        val cloudIdx = engine.clouds.indexOfFirst { it.layer == 2 }
        assertTrue(cloudIdx >= 0)
        val cloudParallax = engine.clouds[cloudIdx].speed

        var minDelta = Float.MAX_VALUE
        var maxDelta = 0f

        repeat(180) {
            val prevCloudX = engine.clouds[cloudIdx].x
            val prevStreak = engine.windStreakPhaseNear
            engine.step(0.03f, windSpeedKmh = 35.0, windDirectionDeg = 270.0, windGustsKmh = 85.0)
            val dCloud = engine.clouds[cloudIdx].x - prevCloudX
            val dStreak = ParticleEngine.wrapPositive(
                engine.windStreakPhaseNear - prevStreak,
                ParticleEngine.STREAK_WRAP_PERIOD
            )
            // Ignore les rebonds de bord
            if (dCloud > 0f && dCloud < 0.2f && dStreak > 0f && dStreak < 0.2f) {
                val expectedRatio = ParticleEngine.PARALLAX_STREAK_NEAR / cloudParallax
                assertEquals(expectedRatio, dStreak / dCloud, 0.01f)
                if (dCloud < minDelta) minDelta = dCloud
                if (dCloud > maxDelta) maxDelta = dCloud
            }
        }
        assertTrue("Les rafales doivent créer une accélération nette ($maxDelta vs $minDelta)", maxDelta > minDelta * 1.8f)
    }

    @Test
    fun `wind alert floors escalate by severity and fade smoothly up and down`() {
        val yellow = SceneWindResolver.floorForAlert(AlertPhenomenon.HIGH_WIND, AlertSeverity.YELLOW)
        val orange = SceneWindResolver.floorForAlert(AlertPhenomenon.HIGH_WIND, AlertSeverity.ORANGE)
        val red = SceneWindResolver.floorForAlert(AlertPhenomenon.HIGH_WIND, AlertSeverity.RED)
        assertNotNull(yellow)
        assertNotNull(orange)
        assertNotNull(red)
        assertTrue(yellow!!.speedKmh < orange!!.speedKmh && orange.speedKmh < red!!.speedKmh)

        val engine = ParticleEngine(seed = 21)
        // Vent mesuré faible (8 km/h)
        engine.step(0.02f, windSpeedKmh = 8.0, windDirectionDeg = 270.0, windGustsKmh = 12.0)
        assertEquals(8f, engine.effectiveMeanWindKmh, 0.5f)

        // Une alerte vent rouge apparaît -> montée en fondu (pas un saut brutal sur 1 frame)
        engine.step(0.04f, windSpeedKmh = 8.0, windDirectionDeg = 270.0, windGustsKmh = 12.0, windFloor = red)
        assertTrue("Début du fondu montant", engine.effectiveMeanWindKmh > 10f && engine.effectiveMeanWindKmh < 40f)

        repeat(80) {
            engine.step(0.04f, windSpeedKmh = 8.0, windDirectionDeg = 270.0, windGustsKmh = 12.0, windFloor = red)
        }
        assertTrue("Atteint le niveau rouge (${engine.effectiveMeanWindKmh})", engine.effectiveMeanWindKmh >= 98f)

        // L'alerte disparaît -> descente en fondu vers 8 km/h
        engine.step(0.04f, windSpeedKmh = 8.0, windDirectionDeg = 270.0, windGustsKmh = 12.0, windFloor = null)
        assertTrue("Début du fondu descendant", engine.effectiveMeanWindKmh < 98f && engine.effectiveMeanWindKmh > 50f)

        repeat(100) {
            engine.step(0.04f, windSpeedKmh = 8.0, windDirectionDeg = 270.0, windGustsKmh = 12.0, windFloor = null)
        }
        assertTrue("Redescend vers le vent mesuré (${engine.effectiveMeanWindKmh})", engine.effectiveMeanWindKmh < 12f)
    }

    @Test
    fun `wind alert and variants never slow down stronger measured wind`() {
        val alert = WeatherAlert(
            id = "w1",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vigilance vent",
            summary = "Vent fort",
            area = "Pau",
            startsAtEpochMillis = 0L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = 0L
        )
        val floor = SceneWindResolver.floorFromAlerts(listOf(alert))
        val target = SceneWindResolver.resolveTarget(
            measuredSpeedKmh = 110.0,
            measuredGustsKmh = 145.0,
            variant = WeatherVariant.STRONG_WIND,
            alertFloor = floor
        )
        assertEquals(110.0, target.speedKmh, 0.01)
        assertEquals(145.0, target.gustsKmh, 0.01)

        val variantTarget = SceneWindResolver.resolveTarget(
            measuredSpeedKmh = 6.0,
            measuredGustsKmh = 10.0,
            variant = WeatherVariant.TEMPEST
        )
        assertTrue(variantTarget.speedKmh >= 90.0)
        assertTrue(variantTarget.gustsKmh >= 130.0)
    }

    @Test
    fun `cloud stretch factor increases sharply from calm to storm`() {
        val calm = ParticleEngine(seed = 3)
        calm.step(0.02f, windSpeedKmh = 10.0, windDirectionDeg = 270.0, windGustsKmh = 10.0)

        val moderate = ParticleEngine(seed = 3)
        moderate.step(0.02f, windSpeedKmh = 45.0, windDirectionDeg = 270.0, windGustsKmh = 45.0)

        val storm = ParticleEngine(seed = 3)
        storm.step(0.02f, windSpeedKmh = 95.0, windDirectionDeg = 270.0, windGustsKmh = 120.0)

        assertTrue("Nuages calmes non étirés (${calm.windStretchFactor})", calm.windStretchFactor < 0.05f)
        assertTrue("Nuages modérés étirés (${moderate.windStretchFactor})", moderate.windStretchFactor > 0.30f)
        assertTrue("Nuages tempête très étirés (${storm.windStretchFactor})", storm.windStretchFactor >= 0.90f)
    }

    @Test
    fun `clouds and fog recycle strictly offscreen over 60 seconds in strong wind and storm both directions`() {
        val configs = listOf(
            Triple(75.0, 105.0, 270.0), // vent fort ouest -> est
            Triple(75.0, 105.0, 90.0),  // vent fort est -> ouest
            Triple(110.0, 150.0, 270.0), // tempête ouest -> est
            Triple(110.0, 150.0, 90.0)   // tempête est -> ouest
        )
        for ((speed, gusts, dir) in configs) {
            val engine = ParticleEngine(seed = 42)
            val prevCloudX = engine.clouds.map { it.x }.toFloatArray()
            val prevFogX = engine.fogBands.map { it.x }.toFloatArray()
            val prevLeafY = engine.debrisParticles.map { it.y }.toFloatArray()
            var cloudWraps = 0
            var fogWraps = 0

            // 60 s à ~30 fps
            repeat(1800) {
                engine.step(
                    dtSeconds = 1f / 30f,
                    windSpeedKmh = speed,
                    windDirectionDeg = dir,
                    windGustsKmh = gusts
                )
                for (i in engine.clouds.indices) {
                    val cloud = engine.clouds[i]
                    val halfW = ParticleEngine.cloudHalfWidthNorm(
                        cloud,
                        engine.windStretchFactor,
                        engine.gustFactor
                    )
                    val dx = cloud.x - prevCloudX[i]
                    if (kotlin.math.abs(dx) > 0.5f) {
                        cloudWraps++
                        // Avant le recyclage ET après le recyclage, le nuage entier doit être hors [0..1]
                        val oldOutside = (prevCloudX[i] - halfW >= 0.95f) || (prevCloudX[i] + halfW <= 0.05f)
                        val newOutside = (cloud.x + halfW <= 0.06f) || (cloud.x - halfW >= 0.94f)
                        assertTrue(
                            "Nuage $i recyclé alors que visible (old=${prevCloudX[i]}, halfW=$halfW, dir=$dir)",
                            oldOutside
                        )
                        assertTrue(
                            "Nuage $i réapparu déjà à l'écran (new=${cloud.x}, halfW=$halfW, dir=$dir)",
                            newOutside
                        )
                    }
                    prevCloudX[i] = cloud.x
                }
                for (i in engine.fogBands.indices) {
                    val band = engine.fogBands[i]
                    val halfW = ParticleEngine.fogHalfWidthNorm(band)
                    val dx = band.x - prevFogX[i]
                    if (kotlin.math.abs(dx) > 0.5f) {
                        fogWraps++
                        val oldOutside = (prevFogX[i] - halfW >= 0.95f) || (prevFogX[i] + halfW <= 0.05f)
                        val newOutside = (band.x + halfW <= 0.06f) || (band.x - halfW >= 0.94f)
                        assertTrue("Brouillard $i recyclé visible (old=${prevFogX[i]}, halfW=$halfW)", oldOutside)
                        assertTrue("Brouillard $i réapparu visible (new=${band.x}, halfW=$halfW)", newOutside)
                    }
                    prevFogX[i] = band.x
                }
                for (i in engine.debrisParticles.indices) {
                    val leaf = engine.debrisParticles[i]
                    // Hors recyclage horizontal (hors écran), aucun saut vertical brusque
                    if (leaf.x in 0f..1f) {
                        val dy = kotlin.math.abs(leaf.y - prevLeafY[i])
                        assertTrue("Saut vertical de feuille $i: dy=$dy à x=${leaf.x}", dy < 0.05f)
                    }
                    prevLeafY[i] = leaf.y
                }
            }
            assertTrue("Des nuages doivent avoir bouclé sur 60 s (dir=$dir, speed=$speed)", cloudWraps > 0)
            assertTrue("Du brouillard doit avoir bouclé sur 60 s (dir=$dir, speed=$speed)", fogWraps > 0)
        }
    }

    @Test
    fun `wind streaks cirrus and shadows clear both screen edges before wrapping`() {
        val streakMin = ParticleEngine.STREAK_WRAP_ORIGIN
        val streakMax = streakMin + ParticleEngine.STREAK_WRAP_PERIOD
        val maxStreakLen = 0.17f + 0.09f + 0.09f
        assertTrue("Trait ouest entre hors écran", streakMin + maxStreakLen < 0f)
        assertTrue("Trait est sort hors écran", streakMax - maxStreakLen > 1f)

        val cirrusMin = ParticleEngine.CIRRUS_WRAP_ORIGIN
        val cirrusMax = cirrusMin + ParticleEngine.CIRRUS_WRAP_PERIOD
        assertTrue("Cirrus entre hors écran", cirrusMin + 0.62f < 0f)
        assertTrue("Cirrus sort hors écran", cirrusMax - 0.30f > 1f)

        val shadowMin = ParticleEngine.SHADOW_WRAP_ORIGIN
        val shadowMax = shadowMin + ParticleEngine.SHADOW_WRAP_PERIOD
        assertTrue("Ombre entre hors écran", shadowMin + 0.55f < 0f)
        assertTrue("Ombre sort hors écran", shadowMax - 0.55f > 1f)
    }
}
