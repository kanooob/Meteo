package com.example.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Les 8 phases lunaires principales, avec libellé français et phase normalisée de référence
 * utilisée pour l'aperçu en mode démo.
 */
enum class MoonPhase(
    val labelFr: String,
    val shortLabelFr: String,
    val demoNormalizedPhase: Float
) {
    NEW_MOON("Nouvelle lune", "Nouvelle", 0.0f),
    WAXING_CRESCENT("Premier croissant", "1er croissant", 0.125f),
    FIRST_QUARTER("Premier quartier", "1er quartier", 0.25f),
    WAXING_GIBBOUS("Gibbeuse croissante", "Gib. croissante", 0.375f),
    FULL_MOON("Pleine lune", "Pleine lune", 0.5f),
    WANING_GIBBOUS("Gibbeuse décroissante", "Gib. décroiss.", 0.625f),
    LAST_QUARTER("Dernier quartier", "Der. quartier", 0.75f),
    WANING_CRESCENT("Dernier croissant", "Der. croissant", 0.875f)
}

/**
 * Informations complètes sur la phase et la position locale de la lune calculées localement
 * depuis les coordonnées géographiques de la ville (aucun appel réseau, aucune heure inventée).
 */
data class MoonInfo(
    val phase: MoonPhase,
    /** Phase normalisée dans `[0f, 1f)` : 0 = nouvelle lune, 0.25 = 1er quartier, 0.5 = pleine lune, 0.75 = dernier quartier. */
    val normalizedPhase: Float,
    /** Âge en jours depuis la dernière nouvelle lune `[0, 29.53)`. */
    val ageDays: Double,
    /** Fraction éclairée `[0f, 1f]`. */
    val illuminationFraction: Float,
    /** Pourcentage éclairé `[0, 100]`. */
    val illuminationPercent: Int,
    /** Vrai pendant la phase croissante (de nouvelle lune à pleine lune). */
    val isWaxing: Boolean,
    /** Vrai si la ville est dans l'hémisphère sud (terminateur inversé horizontalement). */
    val isSouthernHemisphere: Boolean,
    /** Vrai si la moitié éclairée est située à droite du disque lunaire tel que vu depuis la ville. */
    val litOnRight: Boolean,
    /** Date locale de la prochaine pleine lune. */
    val nextFullMoonDate: LocalDate,
    /** Date locale de la prochaine nouvelle lune. */
    val nextNewMoonDate: LocalDate,
    /** Instant UTC exact de la prochaine pleine lune. */
    val nextFullMoonInstant: Instant,
    /** Instant UTC exact de la prochaine nouvelle lune. */
    val nextNewMoonInstant: Instant,
    /** Hauteur angulaire géocentrique de la lune au-dessus de l'horizon (degrés, négative si couchée). */
    val altitudeDeg: Double = 0.0,
    /** Azimut astronomique de la lune (0° = Nord, 90° = Est, 180° = Sud, 270° = Ouest). */
    val azimuthDeg: Double = 180.0,
    /** Vrai si le centre apparent du disque lunaire est actuellement au-dessus de l'horizon local. */
    val isAboveHorizon: Boolean = true,
    /** Progression le long de l'arc céleste `[0f = lever, 0.5f = méridien, 1f = coucher]` quand visible, null si sous l'horizon. */
    val skyArcProgress: Float? = null,
    /** Instant du lever de la lune pour la journée locale de la ville (null si aucun lever ce jour-là). */
    val moonriseEpochMillis: Long? = null,
    /** Instant du coucher de la lune pour la journée locale de la ville (null si aucun coucher ce jour-là). */
    val moonsetEpochMillis: Long? = null,
    /** Indique si la phase est forcée via le mode démo (les heures de lever/coucher et la position restent réelles). */
    val isDemo: Boolean = false
) {
    /** Explication courte de l'aspect lumineux et de l'influence sur la nuit. */
    val skyEffectDescriptionFr: String
        get() = when (phase) {
            MoonPhase.NEW_MOON -> "Nuit très sombre, étoiles et voie lactée au maximum."
            MoonPhase.WAXING_CRESCENT, MoonPhase.WANING_CRESCENT -> "Fin croissant nacré avec légère lumière cendrée."
            MoonPhase.FIRST_QUARTER, MoonPhase.LAST_QUARTER -> "Moitié du disque éclairée, ciel nocturne modérément clair."
            MoonPhase.WAXING_GIBBOUS, MoonPhase.WANING_GIBBOUS -> "Lune très lumineuse atténuant les étoiles les plus faibles."
            MoonPhase.FULL_MOON -> "Nuit claire et reflets lunaires marqués sur l'horizon."
        }

    /** Statut lisible de visibilité par rapport à l'horizon local. */
    val horizonStatusFr: String
        get() = if (isAboveHorizon) {
            "Visible dans le ciel (${altitudeDeg.roundToInt()}°)"
        } else {
            "Sous l'horizon (${altitudeDeg.roundToInt()}°)"
        }

    fun formatMoonrise(zoneId: ZoneId): String =
        moonriseEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(zoneId).format(TIME_FORMAT)
        } ?: "Ne se lève pas"

    fun formatMoonset(zoneId: ZoneId): String =
        moonsetEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(zoneId).format(TIME_FORMAT)
        } ?: "Ne se couche pas"

    fun formatNextFullMoon(locale: Locale = Locale.FRANCE): String =
        formatShortDate(nextFullMoonDate, locale)

    fun formatNextNewMoon(locale: Locale = Locale.FRANCE): String =
        formatShortDate(nextNewMoonDate, locale)

    fun formatAgeDays(locale: Locale = Locale.FRANCE): String =
        String.format(locale, "%.1f j", ageDays)

    companion object {
        private val SHORT_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)
        private val TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

        fun formatShortDate(date: LocalDate, locale: Locale = Locale.FRANCE): String {
            val fmt = if (locale == Locale.FRANCE) SHORT_DATE_FORMAT
            else DateTimeFormatter.ofPattern("d MMM", locale)
            return date.format(fmt)
        }
    }
}

/**
 * Calcul astronomique local (pur et sans réseau) :
 * - Phase lunaire basée sur le mois synodique moyen depuis le 6 janvier 2000 à 18:14 UTC.
 * - Position locale (hauteur, azimut, progression d'arc) et heures exactes de lever/coucher
 *   calculées d'après les éphémérides simplifiées de Meeus (chapitres 12, 25 et 47).
 */
object MoonCalculator {

    const val SYNODIC_MONTH_DAYS: Double = 29.530588853
    /** Altitude géocentrique apparente du centre de la lune au lever/coucher (réfraction -0,57° - demi-diamètre 0,26° + parallaxe ~0,95°). */
    const val MOON_HORIZON_ALTITUDE_DEG: Double = 0.125

    private const val MILLIS_PER_DAY: Double = 86_400_000.0
    private const val SYNODIC_MONTH_MS: Double = SYNODIC_MONTH_DAYS * MILLIS_PER_DAY
    private const val DEG_TO_RAD: Double = PI / 180.0
    private const val RAD_TO_DEG: Double = 180.0 / PI
    private const val SCAN_STEP_MS: Long = 20L * 60L * 1000L
    private const val BISECTION_STEPS: Int = 12

    /** Nouvelle lune astronomique de référence : 2000-01-06T18:14:00Z. */
    val REFERENCE_NEW_MOON_EPOCH_MS: Long =
        Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()

    internal data class MoonHorizontalPosition(
        val altitudeDeg: Double,
        val azimuthDeg: Double,
        val hourAngleDeg: Double,
        val declinationDeg: Double
    )

    internal data class MoonRiseSet(
        val moonriseEpochMillis: Long?,
        val moonsetEpochMillis: Long?
    )

    /**
     * Calcule la phase et la position lunaire réelles à l'instant [epochMillis]
     * pour la position géographique et le fuseau horaire donnés.
     */
    fun compute(
        epochMillis: Long = System.currentTimeMillis(),
        latitude: Double = 43.3,
        zoneId: ZoneId = ZoneOffset.UTC,
        longitude: Double = -0.37
    ): MoonInfo {
        val elapsedMs = (epochMillis - REFERENCE_NEW_MOON_EPOCH_MS).toDouble()
        val rawCycles = elapsedMs / SYNODIC_MONTH_MS
        var norm = rawCycles % 1.0
        if (norm < 0.0) norm += 1.0

        val ageDays = norm * SYNODIC_MONTH_DAYS
        val illumination = ((1.0 - cos(2.0 * PI * norm)) * 0.5).coerceIn(0.0, 1.0)
        val illuminationPercent = (illumination * 100.0).roundToInt().coerceIn(0, 100)
        val phase = classifyPhase(norm)
        val isWaxing = norm < 0.5
        val southern = latitude < 0.0
        // Hémisphère nord : croissant / quartier éclairé à droite.
        // Hémisphère sud : vue inversée -> éclairé à gauche quand elle croît.
        val litOnRight = if (southern) !isWaxing else isWaxing

        val daysUntilFull = if (norm < 0.5 - 1e-4) {
            (0.5 - norm) * SYNODIC_MONTH_DAYS
        } else {
            (1.5 - norm) * SYNODIC_MONTH_DAYS
        }
        val daysUntilNew = if (norm < 1e-4) {
            SYNODIC_MONTH_DAYS
        } else {
            (1.0 - norm) * SYNODIC_MONTH_DAYS
        }

        val nextFullInstant = Instant.ofEpochMilli(epochMillis + (daysUntilFull * MILLIS_PER_DAY).toLong())
        val nextNewInstant = Instant.ofEpochMilli(epochMillis + (daysUntilNew * MILLIS_PER_DAY).toLong())

        val pos = computePosition(epochMillis, latitude, longitude)
        val isAbove = pos.altitudeDeg > MOON_HORIZON_ALTITUDE_DEG
        val skyArcProgress = if (isAbove) {
            computeSkyArcProgress(pos, latitude)
        } else {
            null
        }
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        val riseSet = computeRiseSetForDay(localDate, latitude, longitude, zoneId)

        return MoonInfo(
            phase = phase,
            normalizedPhase = norm.toFloat(),
            ageDays = ageDays,
            illuminationFraction = illumination.toFloat(),
            illuminationPercent = illuminationPercent,
            isWaxing = isWaxing,
            isSouthernHemisphere = southern,
            litOnRight = litOnRight,
            nextFullMoonDate = nextFullInstant.atZone(zoneId).toLocalDate(),
            nextNewMoonDate = nextNewInstant.atZone(zoneId).toLocalDate(),
            nextFullMoonInstant = nextFullInstant,
            nextNewMoonInstant = nextNewInstant,
            altitudeDeg = pos.altitudeDeg,
            azimuthDeg = pos.azimuthDeg,
            isAboveHorizon = isAbove,
            skyArcProgress = skyArcProgress,
            moonriseEpochMillis = riseSet.moonriseEpochMillis,
            moonsetEpochMillis = riseSet.moonsetEpochMillis,
            isDemo = false
        )
    }

    /**
     * Construit un [MoonInfo] dont seule la phase est forcée pour le mode démo.
     * La position dans le ciel et les heures de lever/coucher restent celles de la ville réelle.
     */
    fun forDemoPhase(
        phase: MoonPhase,
        latitude: Double = 43.3,
        epochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneOffset.UTC,
        longitude: Double = -0.37
    ): MoonInfo {
        val norm = phase.demoNormalizedPhase.toDouble()
        val ageDays = norm * SYNODIC_MONTH_DAYS
        val illumination = ((1.0 - cos(2.0 * PI * norm)) * 0.5).coerceIn(0.0, 1.0)
        val illuminationPercent = (illumination * 100.0).roundToInt().coerceIn(0, 100)
        val isWaxing = norm < 0.5
        val southern = latitude < 0.0
        val litOnRight = if (southern) !isWaxing else isWaxing

        val real = compute(epochMillis, latitude, zoneId, longitude)
        return MoonInfo(
            phase = phase,
            normalizedPhase = norm.toFloat(),
            ageDays = ageDays,
            illuminationFraction = illumination.toFloat(),
            illuminationPercent = illuminationPercent,
            isWaxing = isWaxing,
            isSouthernHemisphere = southern,
            litOnRight = litOnRight,
            nextFullMoonDate = real.nextFullMoonDate,
            nextNewMoonDate = real.nextNewMoonDate,
            nextFullMoonInstant = real.nextFullMoonInstant,
            nextNewMoonInstant = real.nextNewMoonInstant,
            altitudeDeg = real.altitudeDeg,
            azimuthDeg = real.azimuthDeg,
            isAboveHorizon = real.isAboveHorizon,
            skyArcProgress = real.skyArcProgress,
            moonriseEpochMillis = real.moonriseEpochMillis,
            moonsetEpochMillis = real.moonsetEpochMillis,
            isDemo = true
        )
    }

    /**
     * Résout la lune effective (phase démo si sélectionnée, sinon calcul réel complet pour la ville).
     */
    fun resolve(
        demoPhase: MoonPhase?,
        epochMillis: Long = System.currentTimeMillis(),
        latitude: Double = 43.3,
        zoneId: ZoneId = ZoneOffset.UTC,
        longitude: Double = -0.37
    ): MoonInfo {
        return if (demoPhase != null) {
            forDemoPhase(demoPhase, latitude, epochMillis, zoneId, longitude)
        } else {
            compute(epochMillis, latitude, zoneId, longitude)
        }
    }

    /**
     * Calcule la hauteur et l'azimut de la lune (degrés) à l'instant [epochMillis].
     */
    internal fun computePosition(
        epochMillis: Long,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): MoonHorizontalPosition {
        val jd = epochMillis / MILLIS_PER_DAY + 2440587.5
        val d = jd - 2451545.0
        val t = d / 36525.0

        // Éléments moyens lunaires (Meeus ch. 47)
        val l0 = normalize360(218.3164477 + 481267.88123421 * t)
        val bigD = normalize360(297.8501921 + 445267.1114034 * t) * DEG_TO_RAD
        val mSun = normalize360(357.5291092 + 35999.0502909 * t) * DEG_TO_RAD
        val mMoon = normalize360(134.9633964 + 477198.8675055 * t) * DEG_TO_RAD
        val f = normalize360(93.2720950 + 483202.0175233 * t) * DEG_TO_RAD

        // Longitude écliptique géocentrique (degrés)
        val lambdaDeg = l0 +
            6.288774 * sin(mMoon) +
            1.274027 * sin(2.0 * bigD - mMoon) +
            0.658314 * sin(2.0 * bigD) +
            0.213618 * sin(2.0 * mMoon) -
            0.185116 * sin(mSun) -
            0.114332 * sin(2.0 * f) +
            0.058793 * sin(2.0 * bigD - 2.0 * mMoon) +
            0.057066 * sin(2.0 * bigD - mSun - mMoon) +
            0.053322 * sin(2.0 * bigD + mMoon) +
            0.045758 * sin(2.0 * bigD - mSun) -
            0.040923 * sin(mSun - mMoon) -
            0.034720 * sin(bigD) -
            0.030383 * sin(mSun + mMoon)

        // Latitude écliptique géocentrique (degrés)
        val betaDeg = 5.128122 * sin(f) +
            0.280602 * sin(mMoon + f) +
            0.277693 * sin(mMoon - f) +
            0.173237 * sin(2.0 * bigD - f) +
            0.055413 * sin(2.0 * bigD - mMoon + f) +
            0.046271 * sin(2.0 * bigD - mMoon - f) +
            0.032573 * sin(2.0 * bigD + f)

        val epsRad = (23.439291 - 0.0130042 * t) * DEG_TO_RAD
        val lambdaRad = lambdaDeg * DEG_TO_RAD
        val betaRad = betaDeg * DEG_TO_RAD

        // Coordonnées équatoriales (RA, Dec)
        val sinDec = (sin(betaRad) * cos(epsRad) + cos(betaRad) * sin(epsRad) * sin(lambdaRad)).coerceIn(-1.0, 1.0)
        val decRad = asin(sinDec)
        val raRad = atan2(
            sin(lambdaRad) * cos(epsRad) - tan(betaRad) * sin(epsRad),
            cos(lambdaRad)
        )
        val raDeg = normalize360(raRad * RAD_TO_DEG)

        // Temps sidéral moyen de Greenwich et local (Meeus eq. 12.4)
        val gmstDeg = normalize360(280.46061837 + 360.98564736629 * d + 0.000387933 * t * t)
        val lstDeg = normalize360(gmstDeg + longitudeDeg)
        val hourAngleDeg = normalize180(lstDeg - raDeg)
        val hRad = hourAngleDeg * DEG_TO_RAD

        // Coordonnées horizontales (hauteur & azimut : 0=N, 90=E, 180=S, 270=O)
        val latRad = latitudeDeg.coerceIn(-89.9, 89.9) * DEG_TO_RAD
        val sinAlt = (sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(hRad)).coerceIn(-1.0, 1.0)
        val altRad = asin(sinAlt)
        val cosAlt = cos(altRad).coerceAtLeast(1e-6)
        val cosAz = (sin(decRad) - sin(latRad) * sinAlt) / (cos(latRad).coerceAtLeast(1e-6) * cosAlt)
        val sinAz = (-sin(hRad) * cos(decRad)) / cosAlt
        val azDeg = normalize360(atan2(sinAz, cosAz.coerceIn(-1.0, 1.0)) * RAD_TO_DEG)

        return MoonHorizontalPosition(
            altitudeDeg = altRad * RAD_TO_DEG,
            azimuthDeg = azDeg,
            hourAngleDeg = hourAngleDeg,
            declinationDeg = decRad * RAD_TO_DEG
        )
    }

    /**
     * Calcule la progression `[0..1]` le long de l'arc diurne lunaire
     * (0 = lever à l'Est, 0.5 = passage au méridien, 1 = coucher à l'Ouest).
     */
    private fun computeSkyArcProgress(pos: MoonHorizontalPosition, latitudeDeg: Double): Float {
        val latRad = latitudeDeg.coerceIn(-89.9, 89.9) * DEG_TO_RAD
        val decRad = pos.declinationDeg * DEG_TO_RAD
        val h0Rad = sin(MOON_HORIZON_ALTITUDE_DEG * DEG_TO_RAD)
        val denom = (cos(latRad) * cos(decRad)).coerceAtLeast(1e-6)
        val cosH0 = (h0Rad - sin(latRad) * sin(decRad)) / denom
        return if (cosH0 in -1.0..1.0) {
            val h0Deg = acos(cosH0) * RAD_TO_DEG
            val safeHalfSpan = h0Deg.coerceAtLeast(1.0)
            ((pos.hourAngleDeg + safeHalfSpan) / (2.0 * safeHalfSpan)).coerceIn(0.0, 1.0).toFloat()
        } else {
            // Lune circumpolaire : reste au-dessus de l'horizon toute la journée
            ((pos.hourAngleDeg + 180.0) / 360.0).coerceIn(0.0, 1.0).toFloat()
        }
    }

    /**
     * Recherche localement le lever et le coucher de la lune sur la journée civile [date]
     * dans le fuseau [zoneId] par balayage horaire puis bissection.
     */
    internal fun computeRiseSetForDay(
        date: LocalDate,
        latitudeDeg: Double,
        longitudeDeg: Double,
        zoneId: ZoneId
    ): MoonRiseSet {
        val startMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        var riseMs: Long? = null
        var setMs: Long? = null

        var t0 = startMs
        var prevDelta = computePosition(t0, latitudeDeg, longitudeDeg).altitudeDeg - MOON_HORIZON_ALTITUDE_DEG
        while (t0 < endMs) {
            val t1 = (t0 + SCAN_STEP_MS).coerceAtMost(endMs)
            val currDelta = computePosition(t1, latitudeDeg, longitudeDeg).altitudeDeg - MOON_HORIZON_ALTITUDE_DEG
            if (prevDelta < 0.0 && currDelta >= 0.0 && riseMs == null) {
                riseMs = refineCrossing(t0, t1, latitudeDeg, longitudeDeg, rising = true)
            } else if (prevDelta >= 0.0 && currDelta < 0.0 && setMs == null) {
                setMs = refineCrossing(t0, t1, latitudeDeg, longitudeDeg, rising = false)
            }
            if (riseMs != null && setMs != null) break
            t0 = t1
            prevDelta = currDelta
        }
        return MoonRiseSet(moonriseEpochMillis = riseMs, moonsetEpochMillis = setMs)
    }

    private fun refineCrossing(
        lowStart: Long,
        highEnd: Long,
        latitudeDeg: Double,
        longitudeDeg: Double,
        rising: Boolean
    ): Long {
        var lo = lowStart
        var hi = highEnd
        repeat(BISECTION_STEPS) {
            val mid = (lo + hi) / 2L
            val delta = computePosition(mid, latitudeDeg, longitudeDeg).altitudeDeg - MOON_HORIZON_ALTITUDE_DEG
            val goRight = if (rising) delta < 0.0 else delta >= 0.0
            if (goRight) lo = mid else hi = mid
        }
        return (lo + hi) / 2L
    }

    private fun normalize360(deg: Double): Double {
        var r = deg % 360.0
        if (r < 0.0) r += 360.0
        return r
    }

    private fun normalize180(deg: Double): Double {
        var r = normalize360(deg)
        if (r > 180.0) r -= 360.0
        return r
    }

    fun classifyPhase(normalizedPhase: Double): MoonPhase {
        var n = normalizedPhase % 1.0
        if (n < 0.0) n += 1.0
        return when {
            n < 0.034 || n >= 0.966 -> MoonPhase.NEW_MOON
            n < 0.216 -> MoonPhase.WAXING_CRESCENT
            n < 0.284 -> MoonPhase.FIRST_QUARTER
            n < 0.466 -> MoonPhase.WAXING_GIBBOUS
            n < 0.534 -> MoonPhase.FULL_MOON
            n < 0.716 -> MoonPhase.WANING_GIBBOUS
            n < 0.784 -> MoonPhase.LAST_QUARTER
            else -> MoonPhase.WANING_CRESCENT
        }
    }
}
