package com.example

import com.example.model.NightHoldResolver
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NightHoldResolverTest {

    private val zone = ZoneId.of("Europe/Paris")
    private val clearDay = WeatherScene(
        kind = SceneKind.CLEAR_DAY,
        timeOfDay = TimeOfDay.DAY,
        intensity = 0,
        windSpeedKmh = 10.0,
        windDirectionDeg = 270.0,
        cloudCoverage = 0.1f
    )
    private val rainyDay = WeatherScene(
        kind = SceneKind.RAIN,
        timeOfDay = TimeOfDay.DAY,
        intensity = 2,
        windSpeedKmh = 20.0,
        windDirectionDeg = 250.0,
        cloudCoverage = 0.9f
    )

    @Test
    fun disabledByDefaultDoesNotHoldNight() {
        val prefs = WallpaperPreferences()
        val now = ZonedDateTime.of(2025, 6, 10, 5, 30, 0, 0, zone)
        val res = NightHoldResolver.resolve(clearDay, prefs, now, hasSevereAlert = false)
        assertFalse(res.isHeldInNight)
        assertEquals(1f, res.fadeToRealProgress, 0.001f)
    }

    @Test
    fun holdsNightBeforeWeekdayWakeAndPreservesWeatherKind() {
        val prefs = WallpaperPreferences(holdNightUntilWake = true, wakeHourWeekday = 7, wakeMinuteWeekday = 30)
        // Mardi 06:45
        val now = ZonedDateTime.of(2025, 6, 10, 6, 45, 0, 0, zone)
        val clearRes = NightHoldResolver.resolve(clearDay, prefs, now, hasSevereAlert = false)
        assertTrue(clearRes.isHeldInNight)
        assertEquals(0f, clearRes.fadeToRealProgress, 0.001f)
        assertEquals(SceneKind.CLEAR_NIGHT, clearRes.nightScene?.kind)
        assertEquals(TimeOfDay.NIGHT, clearRes.nightScene?.timeOfDay)

        val rainRes = NightHoldResolver.resolve(rainyDay, prefs, now, hasSevereAlert = false)
        assertTrue(rainRes.isHeldInNight)
        assertEquals(SceneKind.RAIN, rainRes.nightScene?.kind)
        assertEquals(TimeOfDay.NIGHT, rainRes.nightScene?.timeOfDay)
    }

    @Test
    fun usesWeekendWakeTimeWhenEnabled() {
        val prefs = WallpaperPreferences(
            holdNightUntilWake = true,
            wakeHourWeekday = 7,
            wakeMinuteWeekday = 0,
            wakeDifferentWeekend = true,
            wakeHourWeekend = 9,
            wakeMinuteWeekend = 30
        )
        // Samedi 08:15 : encore en nuit car réveil week-end à 09:30
        val saturday = ZonedDateTime.of(2025, 6, 14, 8, 15, 0, 0, zone)
        val satRes = NightHoldResolver.resolve(clearDay, prefs, saturday, hasSevereAlert = false)
        assertTrue(satRes.isHeldInNight)

        // Lundi 08:15 : déjà réveillé car réveil semaine à 07:00
        val monday = ZonedDateTime.of(2025, 6, 16, 8, 15, 0, 0, zone)
        val monRes = NightHoldResolver.resolve(clearDay, prefs, monday, hasSevereAlert = false)
        assertFalse(monRes.isHeldInNight)
    }

    @Test
    fun fadesSmoothlyAtWakeUpTime() {
        val prefs = WallpaperPreferences(holdNightUntilWake = true, wakeHourWeekday = 7, wakeMinuteWeekday = 0)
        // 07:05 = milieu du fondu de 10 min
        val midFade = ZonedDateTime.of(2025, 6, 10, 7, 5, 0, 0, zone)
        val res = NightHoldResolver.resolve(clearDay, prefs, midFade, hasSevereAlert = false)
        assertTrue(res.isHeldInNight)
        assertNotNull(res.nightScene)
        assertEquals(0.5f, res.fadeToRealProgress, 0.05f)

        // 07:10 = fin du fondu
        val endFade = ZonedDateTime.of(2025, 6, 10, 7, 10, 0, 0, zone)
        val afterRes = NightHoldResolver.resolve(clearDay, prefs, endFade, hasSevereAlert = false)
        assertFalse(afterRes.isHeldInNight)
        assertEquals(1f, afterRes.fadeToRealProgress, 0.001f)
    }

    @Test
    fun severeAlertBypassesNightHoldImmediately() {
        val prefs = WallpaperPreferences(holdNightUntilWake = true, wakeHourWeekday = 8, wakeMinuteWeekday = 0)
        val now = ZonedDateTime.of(2025, 6, 10, 6, 0, 0, 0, zone)
        val res = NightHoldResolver.resolve(clearDay, prefs, now, hasSevereAlert = true)
        assertFalse(res.isHeldInNight)
        assertEquals(1f, res.fadeToRealProgress, 0.001f)
    }

    @Test
    fun forcedNightOnQuietModeHoldsUntilTurnedOffAndBypassesOnSevereAlert() {
        val prefs = WallpaperPreferences(
            holdNightUntilWake = false,
            forceNightOnDndOrBedtime = true
        )
        val afternoon = ZonedDateTime.of(2025, 6, 10, 14, 0, 0, 0, zone)
        val epoch = afternoon.toInstant().toEpochMilli()

        // Sans mode Sommeil / NpD -> jour normal
        val normal = NightHoldResolver.resolve(
            realScene = clearDay,
            prefs = prefs,
            cityNow = afternoon,
            hasSevereAlert = false,
            isQuietModeActive = false,
            nowEpochMillis = epoch
        )
        assertFalse(normal.isHeldInNight)

        // Mode Sommeil / NpD démarré il y a 5 min -> transition d'entrée descendante
        val midEntry = NightHoldResolver.resolve(
            realScene = clearDay,
            prefs = prefs,
            cityNow = afternoon,
            hasSevereAlert = false,
            isQuietModeActive = true,
            quietModeChangedAtEpochMillis = epoch - 5 * 60_000L,
            nowEpochMillis = epoch
        )
        assertTrue(midEntry.isHeldInNight)
        assertTrue(midEntry.isTransitioning)
        assertEquals(0.5f, midEntry.fadeToRealProgress, 0.05f)
        assertFalse(midEntry.celestialTransition?.isRisingToDay ?: true)

        // Mode Sommeil / NpD actif depuis 20 min -> nuit maintenue
        val settled = NightHoldResolver.resolve(
            realScene = clearDay,
            prefs = prefs,
            cityNow = afternoon,
            hasSevereAlert = false,
            isQuietModeActive = true,
            quietModeChangedAtEpochMillis = epoch - 20 * 60_000L,
            nowEpochMillis = epoch
        )
        assertTrue(settled.isHeldInNight)
        assertFalse(settled.isTransitioning)
        assertEquals(0f, settled.fadeToRealProgress, 0.001f)

        // Coupure du mode -> fondu de sortie doux vers la vraie météo
        val exiting = NightHoldResolver.resolve(
            realScene = clearDay,
            prefs = prefs,
            cityNow = afternoon,
            hasSevereAlert = false,
            isQuietModeActive = false,
            quietModeWasActive = true,
            quietModeChangedAtEpochMillis = epoch - (NightHoldResolver.QUIET_EXIT_FADE_MS / 2L),
            nowEpochMillis = epoch
        )
        assertTrue(exiting.isHeldInNight)
        assertTrue(exiting.isTransitioning)
        assertEquals(0.5f, exiting.fadeToRealProgress, 0.05f)

        // Alerte grave -> contournement immédiat même en mode Sommeil / NpD
        val alertBypass = NightHoldResolver.resolve(
            realScene = clearDay,
            prefs = prefs,
            cityNow = afternoon,
            hasSevereAlert = true,
            isQuietModeActive = true,
            quietModeChangedAtEpochMillis = epoch - 20 * 60_000L,
            nowEpochMillis = epoch
        )
        assertFalse(alertBypass.isHeldInNight)
        assertEquals(1f, alertBypass.fadeToRealProgress, 0.001f)
    }

    @Test
    fun celestialTransitionChoreographsMoonsetSunriseAndStars() {
        val start = NightHoldResolver.previewTransition(0f, isRisingToDay = true)
        val mid = NightHoldResolver.previewTransition(0.5f, isRisingToDay = true)
        val end = NightHoldResolver.previewTransition(1f, isRisingToDay = true)

        assertTrue(start.starVisibility > mid.starVisibility)
        assertTrue(mid.starVisibility > end.starVisibility)
        assertTrue(start.moonElevation > end.moonElevation)
        assertTrue(start.sunElevation < end.sunElevation)
        assertTrue("L'aube doit culminer au milieu de la transition", mid.twilightGlow > start.twilightGlow && mid.twilightGlow > end.twilightGlow)
    }
}
