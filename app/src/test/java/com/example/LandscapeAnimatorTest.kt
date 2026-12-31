package com.example

import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.DisasterOverlay
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.model.WeatherVariant
import com.example.ui.background.LandscapeAnimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests unitaires vérifiant l'accumulation et la fonte progressives des effets
 * paysage (LOT 3) sans jamais sauter brutalement d'un état à l'autre.
 */
class LandscapeAnimatorTest {

    private fun scene(
        kind: SceneKind,
        variant: WeatherVariant? = null,
        timeOfDay: TimeOfDay = TimeOfDay.DAY,
        intensity: Int = 2,
        dryIntensity: Float = 0f
    ) = WeatherScene(
        kind = kind,
        timeOfDay = timeOfDay,
        intensity = intensity,
        windSpeedKmh = 12.0,
        windDirectionDeg = 270.0,
        cloudCoverage = 0.6f,
        variant = variant,
        dryIntensity = dryIntensity
    )

    @Test
    fun `neige s accumule progressivement puis fond doucement sans saut`() {
        val animator = LandscapeAnimator()
        val clear = scene(SceneKind.CLEAR_DAY)
        val blizzard = scene(SceneKind.SNOW, variant = WeatherVariant.BLIZZARD)

        // Premier frame aligné instantanément sur ciel clair
        animator.step(0.016f, clear, null, windStretchFactor = 0f, lightningAlpha = 0f)
        assertEquals(0f, animator.snowAccumulation, 0.001f)

        // Passage au blizzard : 1 frame ne doit PAS sauter à 1.0
        animator.step(0.032f, blizzard, null, windStretchFactor = 0.8f, lightningAlpha = 0f)
        assertTrue("Accumulation initiale trop brusque: ${animator.snowAccumulation}", animator.snowAccumulation in 0.001f..0.05f)

        // Après ~10 secondes, accumulation marquée
        repeat(300) {
            animator.step(0.033f, blizzard, null, windStretchFactor = 0.8f, lightningAlpha = 0f)
        }
        assertTrue("Neige devrait être nettement accumulée: ${animator.snowAccumulation}", animator.snowAccumulation > 0.80f)

        // Retour au soleil : la neige fond progressivement (toujours présente après 1 s)
        repeat(30) {
            animator.step(0.033f, clear, null, windStretchFactor = 0f, lightningAlpha = 0f)
        }
        assertTrue("La neige doit fondre progressivement, pas disparaître d'un coup: ${animator.snowAccumulation}", animator.snowAccumulation > 0.50f)
    }

    @Test
    fun `inondation monte progressivement et redescend doucement`() {
        val animator = LandscapeAnimator()
        val rain = scene(SceneKind.RAIN)
        val flood = DisasterOverlay(AlertPhenomenon.FLASH_FLOOD, AlertSeverity.RED)

        animator.step(0.016f, rain, null, windStretchFactor = 0.1f, lightningAlpha = 0f)
        assertEquals(0f, animator.floodLevel, 0.001f)

        animator.step(0.032f, rain, flood, windStretchFactor = 0.2f, lightningAlpha = 0f)
        assertTrue(animator.floodLevel > 0f && animator.floodLevel < 0.05f)

        repeat(400) {
            animator.step(0.033f, rain, flood, windStretchFactor = 0.2f, lightningAlpha = 0f)
        }
        assertTrue("Niveau d'inondation attendu élevé: ${animator.floodLevel}", animator.floodLevel > 0.85f)
    }

    @Test
    fun `flash eclair monte immediatement puis decroit progressivement`() {
        val animator = LandscapeAnimator()
        val storm = scene(SceneKind.THUNDERSTORM)
        animator.step(0.016f, storm, null, windStretchFactor = 0.5f, lightningAlpha = 0f)
        animator.step(0.016f, storm, null, windStretchFactor = 0.5f, lightningAlpha = 0.9f)
        assertEquals(0.9f, animator.lightningHillFlash, 0.001f)

        animator.step(0.033f, storm, null, windStretchFactor = 0.5f, lightningAlpha = 0f)
        assertTrue("Flash sur la colline doit décroître doucement: ${animator.lightningHillFlash}", animator.lightningHillFlash in 0.4f..0.89f)
    }

    @Test
    fun `secheresse et feu de foret restent bornes entre 0 et 1`() {
        val animator = LandscapeAnimator()
        val drought = scene(SceneKind.CLEAR_DAY, variant = WeatherVariant.DROUGHT, dryIntensity = 1.0f)
        val fire = DisasterOverlay(AlertPhenomenon.WILDFIRE, AlertSeverity.VIOLET)

        repeat(500) {
            animator.step(0.05f, drought, fire, windStretchFactor = 1.0f, lightningAlpha = 1.0f)
        }
        assertTrue(animator.droughtLevel in 0.9f..1f)
        assertTrue(animator.wildfireSpread in 0.9f..1f)
        assertTrue(animator.windBend in 0.9f..1f)
    }
}
