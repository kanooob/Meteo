package com.example.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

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
 * Informations complètes sur la phase de la lune calculées localement (aucun appel réseau).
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
    /** Indique si la phase est forcée via le mode démo. */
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

    fun formatNextFullMoon(locale: Locale = Locale.FRANCE): String =
        formatShortDate(nextFullMoonDate, locale)

    fun formatNextNewMoon(locale: Locale = Locale.FRANCE): String =
        formatShortDate(nextNewMoonDate, locale)

    fun formatAgeDays(locale: Locale = Locale.FRANCE): String =
        String.format(locale, "%.1f j", ageDays)

    companion object {
        private val SHORT_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)

        fun formatShortDate(date: LocalDate, locale: Locale = Locale.FRANCE): String {
            val fmt = if (locale == Locale.FRANCE) SHORT_DATE_FORMAT
            else DateTimeFormatter.ofPattern("d MMM", locale)
            return date.format(fmt)
        }
    }
}

/**
 * Calcul astronomique local (pur et sans réseau) des phases de la lune
 * basé sur le mois synodique moyen de 29,530588853 jours depuis la nouvelle lune
 * de référence du 6 janvier 2000 à 18:14 UTC.
 */
object MoonCalculator {

    const val SYNODIC_MONTH_DAYS: Double = 29.530588853
    private const val MILLIS_PER_DAY: Double = 86_400_000.0
    private const val SYNODIC_MONTH_MS: Double = SYNODIC_MONTH_DAYS * MILLIS_PER_DAY

    /** Nouvelle lune astronomique de référence : 2000-01-06T18:14:00Z. */
    val REFERENCE_NEW_MOON_EPOCH_MS: Long =
        Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()

    /**
     * Calcule la phase lunaire réelle à l'instant [epochMillis] pour la latitude et le fuseau horaire donnés.
     */
    fun compute(
        epochMillis: Long = System.currentTimeMillis(),
        latitude: Double = 43.3,
        zoneId: ZoneId = ZoneOffset.UTC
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
            isDemo = false
        )
    }

    /**
     * Construit un [MoonInfo] forcé pour le mode démo afin de tester chaque phase visuellement.
     */
    fun forDemoPhase(
        phase: MoonPhase,
        latitude: Double = 43.3,
        epochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneOffset.UTC
    ): MoonInfo {
        val norm = phase.demoNormalizedPhase.toDouble()
        val ageDays = norm * SYNODIC_MONTH_DAYS
        val illumination = ((1.0 - cos(2.0 * PI * norm)) * 0.5).coerceIn(0.0, 1.0)
        val illuminationPercent = (illumination * 100.0).roundToInt().coerceIn(0, 100)
        val isWaxing = norm < 0.5
        val southern = latitude < 0.0
        val litOnRight = if (southern) !isWaxing else isWaxing

        val real = compute(epochMillis, latitude, zoneId)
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
            isDemo = true
        )
    }

    /**
     * Résout la lune effective (démo si sélectionnée, sinon calcul réel pour la ville).
     */
    fun resolve(
        demoPhase: MoonPhase?,
        epochMillis: Long = System.currentTimeMillis(),
        latitude: Double = 43.3,
        zoneId: ZoneId = ZoneOffset.UTC
    ): MoonInfo {
        return if (demoPhase != null) {
            forDemoPhase(demoPhase, latitude, epochMillis, zoneId)
        } else {
            compute(epochMillis, latitude, zoneId)
        }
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
