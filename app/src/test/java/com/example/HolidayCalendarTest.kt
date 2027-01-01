package com.example

import com.example.model.FestiveCategory
import com.example.model.FestiveEvent
import com.example.model.HolidayCalendar
import com.example.model.WallpaperPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class HolidayCalendarTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val defaultPrefs = WallpaperPreferences()

    @Test
    fun easterDatesMatchGregorianCalendar() {
        assertEquals(LocalDate.of(2024, 3, 31), HolidayCalendar.computeEasterDate(2024))
        assertEquals(LocalDate.of(2025, 4, 20), HolidayCalendar.computeEasterDate(2025))
        assertEquals(LocalDate.of(2026, 4, 5), HolidayCalendar.computeEasterDate(2026))
        assertEquals(LocalDate.of(2027, 3, 28), HolidayCalendar.computeEasterDate(2027))
        assertEquals(LocalDate.of(2028, 4, 16), HolidayCalendar.computeEasterDate(2028))
    }

    @Test
    fun nationalDayDependsOnCityCountry() {
        val july14 = ZonedDateTime.of(2026, 7, 14, 22, 0, 0, 0, paris).toInstant().toEpochMilli()
        val fr = HolidayCalendar.resolveActiveEvent(
            epochMillis = july14, zoneId = paris, cityCountry = "France",
            cityLatitude = 43.3, cityLongitude = -0.37, isNight = true,
            prefs = defaultPrefs, hasSevereAlert = false
        )
        val us = HolidayCalendar.resolveActiveEvent(
            epochMillis = july14, zoneId = ZoneId.of("America/New_York"), cityCountry = "United States",
            cityLatitude = 40.7, cityLongitude = -74.0, isNight = true,
            prefs = defaultPrefs, hasSevereAlert = false
        )
        assertEquals(FestiveEvent.NATIONAL_DAY, fr)
        assertNull(us)
    }

    @Test
    fun coreHolidaysResolveCorrectly() {
        val newYear = ZonedDateTime.of(2027, 1, 1, 10, 0, 0, 0, paris).toInstant().toEpochMilli()
        val valentines = ZonedDateTime.of(2027, 2, 14, 12, 0, 0, 0, paris).toInstant().toEpochMilli()
        val easter = ZonedDateTime.of(2027, 3, 28, 12, 0, 0, 0, paris).toInstant().toEpochMilli()
        val halloween = ZonedDateTime.of(2027, 10, 31, 20, 0, 0, 0, paris).toInstant().toEpochMilli()
        val christmas = ZonedDateTime.of(2027, 12, 25, 10, 0, 0, 0, paris).toInstant().toEpochMilli()

        fun resolve(ms: Long, night: Boolean = false) = HolidayCalendar.resolveActiveEvent(
            ms, paris, "France", 43.3, -0.37, night, defaultPrefs, false
        )
        assertEquals(FestiveEvent.NEW_YEAR, resolve(newYear))
        assertEquals(FestiveEvent.VALENTINES, resolve(valentines))
        assertEquals(FestiveEvent.EASTER, resolve(easter))
        assertEquals(FestiveEvent.HALLOWEEN, resolve(halloween, night = true))
        assertEquals(FestiveEvent.CHRISTMAS, resolve(christmas))
    }

    @Test
    fun meteorShowersOnlyTriggerAtNight() {
        val aug12 = ZonedDateTime.of(2027, 8, 12, 23, 0, 0, 0, paris).toInstant().toEpochMilli()
        val day = HolidayCalendar.resolveActiveEvent(
            aug12, paris, "France", 43.3, -0.37, false, defaultPrefs, false
        )
        val night = HolidayCalendar.resolveActiveEvent(
            aug12, paris, "France", 43.3, -0.37, true, defaultPrefs, false
        )
        assertNull(day)
        assertEquals(FestiveEvent.PERSEIDS, night)

        val dec14 = ZonedDateTime.of(2027, 12, 14, 23, 0, 0, 0, paris).toInstant().toEpochMilli()
        val geminids = HolidayCalendar.resolveActiveEvent(
            dec14, paris, "France", 43.3, -0.37, true, defaultPrefs, false
        )
        assertEquals(FestiveEvent.GEMINIDS, geminids)
    }

    @Test
    fun birthdayTriggersOnlyWhenConfigured() {
        val march5 = ZonedDateTime.of(2027, 3, 5, 12, 0, 0, 0, paris).toInstant().toEpochMilli()
        val withoutBirthday = HolidayCalendar.resolveActiveEvent(
            march5, paris, "France", 43.3, -0.37, false, defaultPrefs, false
        )
        val withBirthday = HolidayCalendar.resolveActiveEvent(
            march5, paris, "France", 43.3, -0.37, false,
            defaultPrefs.copy(birthdayDay = 5, birthdayMonth = 3), false
        )
        assertNull(withoutBirthday)
        assertEquals(FestiveEvent.BIRTHDAY, withBirthday)
    }

    @Test
    fun severeAlertDisablesEvenDemoFestiveEvent() {
        val ordinaryDay = ZonedDateTime.of(2027, 5, 10, 14, 0, 0, 0, paris).toInstant().toEpochMilli()
        val demoPrefs = defaultPrefs.copy(demoFestiveEvent = FestiveEvent.NEW_YEAR)
        assertEquals(
            FestiveEvent.NEW_YEAR,
            HolidayCalendar.resolveActiveEvent(ordinaryDay, paris, "France", 43.3, -0.37, false, demoPrefs, false)
        )
        assertNull(
            HolidayCalendar.resolveActiveEvent(ordinaryDay, paris, "France", 43.3, -0.37, false, demoPrefs, true)
        )
    }

    @Test
    fun localEclipseVisibilityChecksRegionAndDayNight() {
        val solar2026 = Instant.parse("2026-08-12T17:46:00Z").toEpochMilli()
        val visibleInPau = HolidayCalendar.resolveActiveEvent(
            solar2026, paris, "France", 43.3, -0.37, isNight = false,
            prefs = defaultPrefs, hasSevereAlert = false
        )
        val notVisibleAtNight = HolidayCalendar.resolveActiveEvent(
            solar2026, paris, "France", 43.3, -0.37, isNight = true,
            prefs = defaultPrefs, hasSevereAlert = false
        )
        val notVisibleInTokyo = HolidayCalendar.resolveActiveEvent(
            solar2026, ZoneId.of("Asia/Tokyo"), "Japan", 35.68, 139.76, isNight = false,
            prefs = defaultPrefs, hasSevereAlert = false
        )
        assertEquals(FestiveEvent.SOLAR_ECLIPSE, visibleInPau)
        // Le 12 août la nuit, l'éclipse solaire est invisible mais les Perséides prennent le relais
        assertEquals(FestiveEvent.PERSEIDS, notVisibleAtNight)
        val noMeteorsAtNight = HolidayCalendar.resolveActiveEvent(
            solar2026, paris, "France", 43.3, -0.37, isNight = true,
            prefs = defaultPrefs.copy(
                enabledFestiveCategories = FestiveCategory.entries.toSet() - FestiveCategory.METEOR_SHOWERS
            ),
            hasSevereAlert = false
        )
        assertNull(noMeteorsAtNight)
        assertNull(notVisibleInTokyo)

        val disabledCat = defaultPrefs.copy(
            enabledFestiveCategories = FestiveCategory.entries.toSet() - FestiveCategory.ECLIPSES
        )
        assertNull(
            HolidayCalendar.resolveActiveEvent(
                solar2026, paris, "France", 43.3, -0.37, isNight = false,
                prefs = disabledCat, hasSevereAlert = false
            )
        )
    }
}
