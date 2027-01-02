package com.example

import com.example.model.MoonCalculator
import com.example.model.MoonPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Tests unitaires du calcul local des phases de la lune (LOT 1).
 */
class MoonCalculatorTest {

    @Test
    fun `nouvelle lune de reference 2000-01-06 est bien a 0 pourcent`() {
        val epoch = Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()
        val info = MoonCalculator.compute(epochMillis = epoch, latitude = 43.3, zoneId = ZoneOffset.UTC)

        assertEquals(MoonPhase.NEW_MOON, info.phase)
        assertEquals(0, info.illuminationPercent)
        assertTrue(info.ageDays < 0.05)
        assertFalse(info.isDemo)
    }

    @Test
    fun `nouvelle lune connue du 11 janvier 2024`() {
        val epoch = Instant.parse("2024-01-11T11:57:00Z").toEpochMilli()
        val info = MoonCalculator.compute(epochMillis = epoch, latitude = 48.85, zoneId = ZoneOffset.UTC)

        assertEquals(MoonPhase.NEW_MOON, info.phase)
        assertTrue("Illumination attendue < 3 %, reçu ${info.illuminationPercent}", info.illuminationPercent <= 3)
    }

    @Test
    fun `pleine lune connue du 25 janvier 2024`() {
        val epoch = Instant.parse("2024-01-25T17:54:00Z").toEpochMilli()
        val info = MoonCalculator.compute(epochMillis = epoch, latitude = 43.3, zoneId = ZoneOffset.UTC)

        assertEquals(MoonPhase.FULL_MOON, info.phase)
        assertTrue("Illumination attendue >= 98 %, reçu ${info.illuminationPercent}", info.illuminationPercent >= 98)
        assertEquals(14.76, info.ageDays, 0.8)
    }

    @Test
    fun `pleine lune connue du 13 janvier 2025`() {
        val epoch = Instant.parse("2025-01-13T22:27:00Z").toEpochMilli()
        val info = MoonCalculator.compute(epochMillis = epoch, latitude = 43.3, zoneId = ZoneOffset.UTC)

        assertEquals(MoonPhase.FULL_MOON, info.phase)
        assertTrue("Illumination attendue >= 98 %, reçu ${info.illuminationPercent}", info.illuminationPercent >= 98)
    }

    @Test
    fun `premier et dernier quartier ont une illumination proche de 50 pourcent`() {
        val ref = MoonCalculator.REFERENCE_NEW_MOON_EPOCH_MS
        val msPerDay = 86_400_000.0
        val q1 = MoonCalculator.compute(ref + (MoonCalculator.SYNODIC_MONTH_DAYS * 0.25 * msPerDay).toLong())
        val q3 = MoonCalculator.compute(ref + (MoonCalculator.SYNODIC_MONTH_DAYS * 0.75 * msPerDay).toLong())

        assertEquals(MoonPhase.FIRST_QUARTER, q1.phase)
        assertEquals(50, q1.illuminationPercent)
        assertTrue(q1.isWaxing)

        assertEquals(MoonPhase.LAST_QUARTER, q3.phase)
        assertEquals(50, q3.illuminationPercent)
        assertFalse(q3.isWaxing)
    }

    @Test
    fun `terminateur inverse entre hemisphere nord et hemisphere sud`() {
        val ref = MoonCalculator.REFERENCE_NEW_MOON_EPOCH_MS
        val waxingMillis = ref + (MoonCalculator.SYNODIC_MONTH_DAYS * 0.25 * 86_400_000.0).toLong()

        val north = MoonCalculator.compute(waxingMillis, latitude = 43.3)
        val south = MoonCalculator.compute(waxingMillis, latitude = -33.86) // Sydney

        assertFalse(north.isSouthernHemisphere)
        assertTrue(north.litOnRight)

        assertTrue(south.isSouthernHemisphere)
        assertFalse(south.litOnRight)
    }

    @Test
    fun `dates des prochaines pleine et nouvelle lune toujours futures`() {
        val epoch = Instant.parse("2025-05-10T12:00:00Z").toEpochMilli()
        val info = MoonCalculator.compute(epochMillis = epoch, latitude = 43.3, zoneId = ZoneOffset.UTC)
        val nowInstant = Instant.ofEpochMilli(epoch)

        assertTrue(info.nextFullMoonInstant.isAfter(nowInstant))
        assertTrue(info.nextNewMoonInstant.isAfter(nowInstant))
    }

    @Test
    fun `mode demo force chaque phase de facon coherente`() {
        for (phase in MoonPhase.entries) {
            val demo = MoonCalculator.forDemoPhase(phase, latitude = 43.3)
            assertEquals(phase, demo.phase)
            assertTrue(demo.isDemo)
            assertTrue(demo.illuminationPercent in 0..100)
        }
        assertEquals(0, MoonCalculator.forDemoPhase(MoonPhase.NEW_MOON).illuminationPercent)
        assertEquals(100, MoonCalculator.forDemoPhase(MoonPhase.FULL_MOON).illuminationPercent)
        assertEquals(50, MoonCalculator.forDemoPhase(MoonPhase.FIRST_QUARTER).illuminationPercent)
    }

    @Test
    fun `dates avant l epoque de reference fonctionnent correctement`() {
        val pastEpoch = Instant.parse("1999-07-28T11:25:00Z").toEpochMilli() // pleine lune connue
        val info = MoonCalculator.compute(epochMillis = pastEpoch, latitude = 48.85, zoneId = ZoneOffset.UTC)

        assertTrue(info.normalizedPhase in 0f..1f)
        assertTrue(info.ageDays >= 0.0 && info.ageDays < MoonCalculator.SYNODIC_MONTH_DAYS)
        assertEquals(MoonPhase.FULL_MOON, info.phase)
    }

    @Test
    fun `lever et coucher de la lune calcules localement pour Pau`() {
        val zone = java.time.ZoneId.of("Europe/Paris")
        // 1er janvier 2027 à 19h16 heure de Paris
        val epoch = java.time.ZonedDateTime.of(2027, 1, 1, 19, 16, 0, 0, zone).toInstant().toEpochMilli()
        val info = MoonCalculator.compute(
            epochMillis = epoch,
            latitude = 43.2951,
            longitude = -0.3708,
            zoneId = zone
        )

        assertTrue("Lever attendu pour Pau le 01/01/2027", info.moonriseEpochMillis != null)
        assertTrue("Coucher attendu pour Pau le 01/01/2027", info.moonsetEpochMillis != null)
        assertTrue(info.formatMoonrise(zone).matches(Regex("\\d{2}:\\d{2}")))
        assertTrue(info.formatMoonset(zone).matches(Regex("\\d{2}:\\d{2}")))
        assertTrue(info.azimuthDeg in 0.0..360.0)
        assertTrue(info.altitudeDeg in -90.0..90.0)
        if (info.isAboveHorizon) {
            val arc = info.skyArcProgress
            assertTrue("skyArcProgress attendu dans [0, 1]", arc != null && arc in 0f..1f)
            assertTrue(info.horizonStatusFr.startsWith("Visible"))
        } else {
            assertTrue(info.skyArcProgress == null)
            assertTrue(info.horizonStatusFr.startsWith("Sous l'horizon"))
        }
    }

    @Test
    fun `la mode demo ne modifie ni le lever ni le coucher ni la position reelle`() {
        val zone = java.time.ZoneId.of("Europe/Paris")
        val epoch = java.time.ZonedDateTime.of(2027, 1, 1, 19, 16, 0, 0, zone).toInstant().toEpochMilli()
        val real = MoonCalculator.compute(epoch, latitude = 43.2951, longitude = -0.3708, zoneId = zone)
        val demo = MoonCalculator.forDemoPhase(
            phase = MoonPhase.FULL_MOON,
            latitude = 43.2951,
            epochMillis = epoch,
            zoneId = zone,
            longitude = -0.3708
        )

        assertTrue(demo.isDemo)
        assertEquals(MoonPhase.FULL_MOON, demo.phase)
        assertEquals(real.moonriseEpochMillis, demo.moonriseEpochMillis)
        assertEquals(real.moonsetEpochMillis, demo.moonsetEpochMillis)
        assertEquals(real.altitudeDeg, demo.altitudeDeg, 0.001)
        assertEquals(real.isAboveHorizon, demo.isAboveHorizon)
    }

    @Test
    fun `formatage lever et coucher respecte le fuseau de la ville`() {
        val paris = java.time.ZoneId.of("Europe/Paris")
        val tokyo = java.time.ZoneId.of("Asia/Tokyo")
        val epoch = Instant.parse("2027-01-01T12:00:00Z").toEpochMilli()
        val infoParis = MoonCalculator.compute(epoch, latitude = 48.8566, longitude = 2.3522, zoneId = paris)
        val infoTokyo = MoonCalculator.compute(epoch, latitude = 35.6762, longitude = 139.6503, zoneId = tokyo)

        assertTrue(infoParis.formatMoonrise(paris) != infoTokyo.formatMoonrise(tokyo))
    }
}
