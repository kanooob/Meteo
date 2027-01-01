package com.example.model

import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * Catégories paramétrables des animations discrètes de fêtes et d'événements astronomiques.
 */
enum class FestiveCategory(val labelFr: String, val descFr: String) {
    HOLIDAYS("Fêtes calendaires", "Jour de l'An, fête nationale, Noël, Halloween, Saint-Valentin, Pâques"),
    BIRTHDAY("Anniversaire", "Confettis discrets le jour renseigné (local uniquement)"),
    METEOR_SHOWERS("Pluies de météores", "Étoiles filantes renforcées la nuit (Perséides, Géminides…)"),
    ECLIPSES("Éclipses", "Éclipse solaire ou lunaire visible depuis la ville (calcul local)")
}

/**
 * Événement festif ou astronomique affichable en surimpression légère sur la vraie scène météo.
 */
enum class FestiveEvent(
    val labelFr: String,
    val category: FestiveCategory,
    val nightOnly: Boolean = false
) {
    NEW_YEAR("Jour de l'An", FestiveCategory.HOLIDAYS, false),
    NATIONAL_DAY("Fête nationale", FestiveCategory.HOLIDAYS, false),
    CHRISTMAS("Noël", FestiveCategory.HOLIDAYS, false),
    HALLOWEEN("Halloween", FestiveCategory.HOLIDAYS, false),
    VALENTINES("Saint-Valentin", FestiveCategory.HOLIDAYS, false),
    EASTER("Pâques", FestiveCategory.HOLIDAYS, false),
    BIRTHDAY("Anniversaire", FestiveCategory.BIRTHDAY, false),
    PERSEIDS("Perséides", FestiveCategory.METEOR_SHOWERS, true),
    GEMINIDS("Géminides", FestiveCategory.METEOR_SHOWERS, true),
    QUADRANTIDS("Quadrantides", FestiveCategory.METEOR_SHOWERS, true),
    LYRIDS("Lyrides", FestiveCategory.METEOR_SHOWERS, true),
    SOLAR_ECLIPSE("Éclipse solaire", FestiveCategory.ECLIPSES, false),
    LUNAR_ECLIPSE("Éclipse lunaire", FestiveCategory.ECLIPSES, true)
}

/**
 * Éphéméride locale d'éclipse (2024–2030, UTC) avec zone géographique de visibilité.
 * Aucun appel réseau et aucune éclipse inventée.
 */
data class LocalEclipseRecord(
    val peakUtcIso: String,
    val halfWindowMinutes: Long,
    val isSolar: Boolean,
    val isTotal: Boolean,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val labelFr: String
)

/**
 * Calendrier 100 % local (aucun appel réseau) des fêtes selon le pays de la ville,
 * du calcul astronomique de Pâques, des pluies de météores majeures et des éclipses 2024–2030.
 */
object HolidayCalendar {

    /**
     * Éphémérides vérifiées d'éclipses solaires et lunaires majeures (2024–2030).
     */
    val KNOWN_ECLIPSES: List<LocalEclipseRecord> = listOf(
        // 2024
        LocalEclipseRecord("2024-04-08T18:17:00Z", 120, isSolar = true, isTotal = true, minLat = 15.0, maxLat = 56.0, minLon = -125.0, maxLon = -50.0, labelFr = "Éclipse solaire totale"),
        LocalEclipseRecord("2024-09-18T02:44:00Z", 120, isSolar = false, isTotal = false, minLat = -60.0, maxLat = 70.0, minLon = -110.0, maxLon = 55.0, labelFr = "Éclipse lunaire partielle"),
        // 2025
        LocalEclipseRecord("2025-03-14T06:58:00Z", 120, isSolar = false, isTotal = true, minLat = -60.0, maxLat = 75.0, minLon = -165.0, maxLon = 25.0, labelFr = "Éclipse lunaire totale"),
        LocalEclipseRecord("2025-03-29T10:47:00Z", 100, isSolar = true, isTotal = false, minLat = 20.0, maxLat = 75.0, minLon = -70.0, maxLon = 40.0, labelFr = "Éclipse solaire partielle"),
        LocalEclipseRecord("2025-09-07T18:11:00Z", 120, isSolar = false, isTotal = true, minLat = -55.0, maxLat = 72.0, minLon = -15.0, maxLon = 155.0, labelFr = "Éclipse lunaire totale"),
        // 2026
        LocalEclipseRecord("2026-03-03T11:33:00Z", 120, isSolar = false, isTotal = true, minLat = -55.0, maxLat = 70.0, minLon = 100.0, maxLon = 180.0, labelFr = "Éclipse lunaire totale"),
        LocalEclipseRecord("2026-08-12T17:46:00Z", 120, isSolar = true, isTotal = true, minLat = 34.0, maxLat = 80.0, minLon = -65.0, maxLon = 15.0, labelFr = "Éclipse solaire totale"),
        LocalEclipseRecord("2026-08-28T04:13:00Z", 120, isSolar = false, isTotal = false, minLat = -58.0, maxLat = 70.0, minLon = -115.0, maxLon = 30.0, labelFr = "Éclipse lunaire partielle"),
        // 2027
        LocalEclipseRecord("2027-08-02T10:07:00Z", 120, isSolar = true, isTotal = true, minLat = 15.0, maxLat = 55.0, minLon = -20.0, maxLon = 60.0, labelFr = "Éclipse solaire totale"),
        // 2028
        LocalEclipseRecord("2028-01-12T04:13:00Z", 100, isSolar = false, isTotal = false, minLat = -55.0, maxLat = 70.0, minLon = -110.0, maxLon = 30.0, labelFr = "Éclipse lunaire partielle"),
        LocalEclipseRecord("2028-07-06T18:19:00Z", 120, isSolar = false, isTotal = false, minLat = -55.0, maxLat = 65.0, minLon = -40.0, maxLon = 135.0, labelFr = "Éclipse lunaire partielle"),
        LocalEclipseRecord("2028-12-31T16:52:00Z", 120, isSolar = false, isTotal = true, minLat = -55.0, maxLat = 72.0, minLon = -20.0, maxLon = 150.0, labelFr = "Éclipse lunaire totale"),
        // 2029
        LocalEclipseRecord("2029-06-26T03:22:00Z", 120, isSolar = false, isTotal = true, minLat = -55.0, maxLat = 68.0, minLon = -120.0, maxLon = 25.0, labelFr = "Éclipse lunaire totale"),
        LocalEclipseRecord("2029-12-20T22:42:00Z", 120, isSolar = false, isTotal = true, minLat = -55.0, maxLat = 75.0, minLon = -95.0, maxLon = 70.0, labelFr = "Éclipse lunaire totale"),
        // 2030
        LocalEclipseRecord("2030-06-01T06:28:00Z", 120, isSolar = true, isTotal = false, minLat = 15.0, maxLat = 65.0, minLon = -10.0, maxLon = 120.0, labelFr = "Éclipse solaire annulaire")
    )

    /**
     * Calcul exact du dimanche de Pâques (algorithme grégorien de Meeus / Butcher).
     */
    fun computeEasterDate(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    /**
     * Retourne la date de la fête nationale selon le pays de la ville (aucune date inventée).
     */
    fun nationalDayForCountry(country: String?): MonthDay? {
        if (country.isNullOrBlank()) return null
        val c = country.lowercase(Locale.ROOT)
        return when {
            "france" in c || c == "fr" -> MonthDay.of(7, 14)
            "united states" in c || "états-unis" in c || "etats-unis" in c || c == "usa" || c == "us" -> MonthDay.of(7, 4)
            "belgi" in c || c == "be" -> MonthDay.of(7, 21)
            "suisse" in c || "switzerland" in c || "schweiz" in c || c == "ch" -> MonthDay.of(8, 1)
            "canada" in c || c == "ca" -> MonthDay.of(7, 1)
            "deutschland" in c || "allemagne" in c || "germany" in c || c == "de" -> MonthDay.of(10, 3)
            "espagne" in c || "spain" in c || "españa" in c || c == "es" -> MonthDay.of(10, 12)
            "ital" in c || c == "it" -> MonthDay.of(6, 2)
            "portugal" in c || c == "pt" -> MonthDay.of(6, 10)
            "pays-bas" in c || "netherlands" in c || "nederland" in c || c == "nl" -> MonthDay.of(4, 27)
            "norv" in c || "norway" in c || c == "no" -> MonthDay.of(5, 17)
            "suède" in c || "suede" in c || "sweden" in c || c == "se" -> MonthDay.of(6, 6)
            "irlande" in c || "ireland" in c || c == "ie" -> MonthDay.of(3, 17)
            "austral" in c || c == "au" -> MonthDay.of(1, 26)
            "mexi" in c || c == "mx" -> MonthDay.of(9, 16)
            "brésil" in c || "bresil" in c || "brazil" in c || c == "br" -> MonthDay.of(9, 7)
            "japon" in c || "japan" in c || c == "jp" -> MonthDay.of(2, 11)
            "luxembourg" in c || c == "lu" -> MonthDay.of(6, 23)
            else -> null
        }
    }

    /**
     * Retourne une éclipse réelle visible depuis la ville à l'instant [epochMillis], ou `null`.
     */
    fun findVisibleEclipse(
        epochMillis: Long,
        latitude: Double,
        longitude: Double,
        isNight: Boolean
    ): LocalEclipseRecord? {
        for (rec in KNOWN_ECLIPSES) {
            val peakMs = Instant.parse(rec.peakUtcIso).toEpochMilli()
            val diffMin = abs(epochMillis - peakMs) / 60_000L
            if (diffMin > rec.halfWindowMinutes) continue
            if (latitude !in rec.minLat..rec.maxLat) continue
            if (longitude !in rec.minLon..rec.maxLon) continue
            if (rec.isSolar && isNight) continue
            if (!rec.isSolar && !isNight) continue
            return rec
        }
        return null
    }

    /**
     * Résout l'animation festive ou astronomique active pour la ville et la date données.
     *
     * Règles strictes :
     * - Désactivée pendant toute alerte grave (`RED` / `VIOLET`) pour ne jamais masquer un danger.
     * - En mode démo, l'événement choisi s'affiche quelle que soit la date (sauf alerte grave réelle).
     */
    fun resolveActiveEvent(
        epochMillis: Long,
        zoneId: ZoneId,
        cityCountry: String?,
        cityLatitude: Double,
        cityLongitude: Double,
        isNight: Boolean,
        prefs: WallpaperPreferences,
        hasSevereAlert: Boolean
    ): FestiveEvent? {
        if (hasSevereAlert) return null

        // Mode démo : permet de tester chaque animation quelle que soit la date.
        prefs.demoFestiveEvent?.let { return it }

        if (!prefs.festiveEnabled || prefs.enabledFestiveCategories.isEmpty()) return null

        val date = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        val monthDay = MonthDay.from(date)
        val categories = prefs.enabledFestiveCategories

        // 1. Éclipse locale visible (priorité astronomique rare)
        if (FestiveCategory.ECLIPSES in categories) {
            val eclipse = findVisibleEclipse(epochMillis, cityLatitude, cityLongitude, isNight)
            if (eclipse != null) {
                return if (eclipse.isSolar) FestiveEvent.SOLAR_ECLIPSE else FestiveEvent.LUNAR_ECLIPSE
            }
        }

        // 2. Anniversaire utilisateur (uniquement si renseigné localement)
        if (FestiveCategory.BIRTHDAY in categories &&
            prefs.birthdayMonth != null && prefs.birthdayDay != null &&
            monthDay.monthValue == prefs.birthdayMonth && monthDay.dayOfMonth == prefs.birthdayDay
        ) {
            return FestiveEvent.BIRTHDAY
        }

        // 3. Fêtes calendaires selon le pays de la ville
        if (FestiveCategory.HOLIDAYS in categories) {
            if (monthDay == MonthDay.of(1, 1) || (monthDay == MonthDay.of(12, 31) && isNight)) {
                return FestiveEvent.NEW_YEAR
            }
            val natDay = nationalDayForCountry(cityCountry)
            if (natDay != null && monthDay == natDay) {
                return FestiveEvent.NATIONAL_DAY
            }
            if (monthDay.monthValue == 12 && monthDay.dayOfMonth in 24..26) {
                return FestiveEvent.CHRISTMAS
            }
            if (monthDay == MonthDay.of(10, 31)) {
                return FestiveEvent.HALLOWEEN
            }
            if (monthDay == MonthDay.of(2, 14)) {
                return FestiveEvent.VALENTINES
            }
            val easter = computeEasterDate(date.year)
            if (date == easter || date == easter.plusDays(1)) {
                return FestiveEvent.EASTER
            }
        }

        // 4. Pluies de météores connues (la nuit uniquement)
        if (FestiveCategory.METEOR_SHOWERS in categories && isNight) {
            return when {
                monthDay.monthValue == 8 && monthDay.dayOfMonth in 11..14 -> FestiveEvent.PERSEIDS
                monthDay.monthValue == 12 && monthDay.dayOfMonth in 12..15 -> FestiveEvent.GEMINIDS
                monthDay.monthValue == 1 && monthDay.dayOfMonth in 3..4 -> FestiveEvent.QUADRANTIDS
                monthDay.monthValue == 4 && monthDay.dayOfMonth in 21..23 -> FestiveEvent.LYRIDS
                else -> null
            }
        }

        return null
    }

    /** Retourne une brève description française pour l'interface des réglages. */
    fun describeUpcomingInfo(cityCountry: String?, year: Int = LocalDate.now().year): String {
        val natDay = nationalDayForCountry(cityCountry)
        val easter = computeEasterDate(year)
        val easterLabel = "${easter.dayOfMonth}/${easter.monthValue}"
        return buildList {
            add("Nouvel An 1/1")
            if (natDay != null) {
                add("Fête nat. ${natDay.dayOfMonth}/${natDay.monthValue}")
            }
            add("Pâques $easterLabel")
            add("Noël 24-26/12")
        }.joinToString(" • ")
    }
}
