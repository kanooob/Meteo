package com.example.model

import com.squareup.moshi.JsonClass
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Liste large et extensible des types de phénomènes météorologiques ou catastrophes naturelles.
 */
enum class AlertPhenomenon(val labelFr: String, val shortLabelFr: String) {
    TORNADO("Tornade", "Tornade"),
    SEVERE_THUNDERSTORM("Orage violent", "Orage"),
    FLOOD("Inondation", "Inondation"),
    FLASH_FLOOD("Crue éclair", "Crue"),
    TSUNAMI("Tsunami", "Tsunami"),
    EARTHQUAKE("Séisme", "Séisme"),
    VOLCANO("Éruption volcanique", "Volcan"),
    TROPICAL_CYCLONE("Cyclone / Ouragan / Typhon", "Cyclone"),
    STORM("Tempête", "Tempête"),
    HIGH_WIND("Vent violent", "Vent"),
    SNOW("Neige", "Neige"),
    HAIL("Grêle", "Grêle"),
    ICE("Verglas", "Verglas"),
    HEAT_WAVE("Canicule", "Canicule"),
    EXTREME_COLD("Grand froid", "Grand froid"),
    DROUGHT("Sécheresse", "Sécheresse"),
    WILDFIRE("Feu de forêt", "Incendie"),
    AVALANCHE("Avalanche", "Avalanche"),
    COASTAL_FLOOD("Vagues-submersion", "Submersion"),
    DENSE_FOG("Brouillard dense", "Brouillard"),
    AIR_QUALITY("Qualité de l'air", "Air"),
    OTHER("Alerte météo", "Alerte")
}

/**
 * Niveau de gravité normalisé (du moins sévère au plus sévère).
 */
enum class AlertSeverity(
    val rank: Int,
    val labelFr: String,
    val accentColorArgb: Long,
    val containerColorArgb: Long,
    val onAccentColorArgb: Long
) {
    YELLOW(
        rank = 1,
        labelFr = "Jaune",
        accentColorArgb = 0xFFF2C94CL,
        containerColorArgb = 0xCC3B3008L,
        onAccentColorArgb = 0xFF1A1400L
    ),
    ORANGE(
        rank = 2,
        labelFr = "Orange",
        accentColorArgb = 0xFFF28C28L,
        containerColorArgb = 0xCC4A2204L,
        onAccentColorArgb = 0xFFFFFFFFL
    ),
    RED(
        rank = 3,
        labelFr = "Rouge",
        accentColorArgb = 0xFFE53935L,
        containerColorArgb = 0xCC4A0A0AL,
        onAccentColorArgb = 0xFFFFFFFFL
    ),
    VIOLET(
        rank = 4,
        labelFr = "Violet",
        accentColorArgb = 0xFFAB47BCL,
        containerColorArgb = 0xCC330D3DL,
        onAccentColorArgb = 0xFFFFFFFFL
    )
}

/**
 * Sources officielles publiques (sans clé API).
 */
enum class AlertSource(val displayName: String, val shortName: String) {
    METEO_ALARM("MeteoAlarm (EUMETNET)", "MeteoAlarm"),
    NWS("National Weather Service (USA)", "NWS"),
    GDACS("GDACS (ONU / CE)", "GDACS"),
    RELIEFWEB("ReliefWeb (OCHA)", "ReliefWeb"),
    USGS("USGS Earthquakes", "USGS"),
    DEMO("Mode Démo (local)", "Démo")
}

enum class AlertSourceOutcome {
    OK,
    EMPTY,
    SKIPPED_OUT_OF_AREA,
    UNREACHABLE
}

@JsonClass(generateAdapter = true)
data class SourceFetchStatus(
    val source: AlertSource,
    val outcome: AlertSourceOutcome,
    val count: Int = 0
)

/**
 * Modèle d'alerte unifié, indépendant de la source, sérialisable pour le cache local.
 */
@JsonClass(generateAdapter = true)
data class WeatherAlert(
    val id: String,
    val phenomenon: AlertPhenomenon,
    val severity: AlertSeverity,
    val title: String,
    val summary: String,
    val officialDescription: String? = null,
    val instruction: String? = null,
    val area: String,
    val distanceKm: Double? = null,
    val magnitude: Double? = null,
    val startsAtEpochMillis: Long,
    val endsAtEpochMillis: Long? = null,
    val source: AlertSource,
    val secondarySources: List<String> = emptyList(),
    val sourceUrl: String? = null,
    val fetchedAtEpochMillis: Long,
    val rawLevelLabel: String? = null,
    val eventLat: Double? = null,
    val eventLon: Double? = null,
    val isDemo: Boolean = false,
    val sustainedWindKmh: Double? = null
) {
    fun isActiveAt(nowEpochMillis: Long): Boolean {
        val end = endsAtEpochMillis ?: return true
        return end > nowEpochMillis
    }

    fun allSourcesLabel(): String {
        val all = buildList {
            add(source.displayName)
            addAll(secondarySources.filter { it.isNotBlank() && it != source.displayName })
        }
        return all.joinToString(" • ")
    }

    fun detailRichnessScore(): Int {
        var score = 0
        score += (officialDescription?.length ?: 0).coerceAtMost(800)
        score += (instruction?.length ?: 0).coerceAtMost(400)
        score += (summary.length).coerceAtMost(200)
        if (!sourceUrl.isNullOrBlank()) score += 80
        if (endsAtEpochMillis != null) score += 60
        if (magnitude != null) score += 120
        if (distanceKm != null) score += 40
        return score
    }
}

/**
 * Cache local des alertes pour une ville, conservant la date réelle de récupération
 * et le statut honnête de chaque source.
 */
@JsonClass(generateAdapter = true)
data class CityAlertsCache(
    val cityId: String,
    val alerts: List<WeatherAlert> = emptyList(),
    val fetchedAtEpochMillis: Long = 0L,
    val sourceStatuses: List<SourceFetchStatus> = emptyList(),
    val anySourceReached: Boolean = false
) {
    fun activeAlerts(nowEpochMillis: Long = System.currentTimeMillis()): List<WeatherAlert> {
        return AlertUtils.filterAndSort(alerts, nowEpochMillis)
    }

    val unreachableSources: List<AlertSource>
        get() = sourceStatuses
            .filter { it.outcome == AlertSourceOutcome.UNREACHABLE }
            .map { it.source }

    val allApplicableSourcesUnreachable: Boolean
        get() {
            val applicable = sourceStatuses.filter { it.outcome != AlertSourceOutcome.SKIPPED_OUT_OF_AREA }
            return applicable.isNotEmpty() && applicable.all { it.outcome == AlertSourceOutcome.UNREACHABLE }
        }
}

/**
 * Utilitaires purs (testables en JUnit) : distance Haversine, point-dans-polygone,
 * filtrage d'expiration, déduplication inter-sources et tri par gravité.
 */
object AlertUtils {

    private const val EARTH_RADIUS_KM = 6371.0
    private val PERIOD_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
    private val PERIOD_DAY_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM 'à' HH:mm", Locale.FRANCE)

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2)
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Test géométrique ray-casting (point `[lat, lon]` dans un polygone `[(lat, lon), ...]`).
     */
    fun isPointInPolygon(lat: Double, lon: Double, polygon: List<Pair<Double, Double>>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val (latI, lonI) = polygon[i]
            val (latJ, lonJ) = polygon[j]
            val intersects = ((latI > lat) != (latJ > lat)) &&
                (lon < (lonJ - lonI) * (lat - latI) / ((latJ - latI).takeIf { it != 0.0 } ?: 1e-12) + lonI)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    fun normalizeText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim().lowercase(Locale.ROOT)
        return trimmed.startsWith("https://") || trimmed.startsWith("http://")
    }

    /**
     * Parse une date ISO (UTC, offset, date simple ou `yyyy-MM-dd'T'HH:mm:ss`) en epoch ms.
     */
    fun parseIsoToEpochMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        runCatching { return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(trimmed).toEpochMilli() }
        runCatching {
            val normalized = if (trimmed.length >= 19) trimmed.substring(0, 19)
            else if (trimmed.length >= 16) "${trimmed.substring(0, 16)}:00"
            else return@runCatching null
            return LocalDateTime.parse(normalized).toInstant(ZoneOffset.UTC).toEpochMilli()
        }
        runCatching {
            return LocalDate.parse(trimmed.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        }
        return null
    }

    /**
     * Déduplique les alertes provenant de sources multiples (ex. GDACS + USGS sur le même séisme,
     * ou MeteoAlarm + GDACS sur la même inondation). Conserve la plus détaillée en citant toutes les sources.
     */
    fun deduplicate(alerts: List<WeatherAlert>): List<WeatherAlert> {
        if (alerts.size <= 1) return alerts
        val result = mutableListOf<WeatherAlert>()

        for (candidate in alerts) {
            val existingIdx = result.indexOfFirst { isSameEvent(it, candidate) }
            if (existingIdx < 0) {
                result.add(candidate)
            } else {
                val existing = result[existingIdx]
                val winner: WeatherAlert
                val loser: WeatherAlert
                if (candidate.detailRichnessScore() > existing.detailRichnessScore()) {
                    winner = candidate
                    loser = existing
                } else {
                    winner = existing
                    loser = candidate
                }
                val mergedSeverity = if (loser.severity.rank > winner.severity.rank) loser.severity else winner.severity
                val mergedSources = buildList {
                    addAll(winner.secondarySources)
                    if (loser.source != winner.source) add(loser.source.displayName)
                    addAll(loser.secondarySources)
                }.distinct().filter { it != winner.source.displayName }

                result[existingIdx] = winner.copy(
                    severity = mergedSeverity,
                    secondarySources = mergedSources,
                    magnitude = winner.magnitude ?: loser.magnitude,
                    distanceKm = winner.distanceKm ?: loser.distanceKm,
                    instruction = winner.instruction ?: loser.instruction,
                    sourceUrl = winner.sourceUrl ?: loser.sourceUrl,
                    endsAtEpochMillis = winner.endsAtEpochMillis ?: loser.endsAtEpochMillis,
                    sustainedWindKmh = maxOfNullable(winner.sustainedWindKmh, loser.sustainedWindKmh)
                )
            }
        }
        return result
    }

    private fun maxOfNullable(a: Double?, b: Double?): Double? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    private fun isSameEvent(a: WeatherAlert, b: WeatherAlert): Boolean {
        if (a.id == b.id && a.source == b.source) return true
        if (!arePhenomenaCompatible(a.phenomenon, b.phenomenon)) return false

        // Deux alertes d'une même source avec des IDs distincts ne sont fusionnées que si
        // elles décrivent strictement le même créneau, le même niveau et la même zone.
        if (a.source == b.source) {
            val areaA = normalizeText(a.area)
            val areaB = normalizeText(b.area)
            val sameArea = areaA.isNotEmpty() && areaA == areaB
            val sameSeverity = a.severity == b.severity
            val sameStart = kotlin.math.abs(a.startsAtEpochMillis - b.startsAtEpochMillis) <= 5L * 60L * 1000L
            val sameTitle = normalizeText(a.title) == normalizeText(b.title)
            return sameArea && sameSeverity && sameStart && sameTitle
        }

        // Déduplication inter-sources pour les catastrophes ponctuelles avec coordonnées
        if (a.eventLat != null && a.eventLon != null && b.eventLat != null && b.eventLon != null) {
            val dist = distanceKm(a.eventLat, a.eventLon, b.eventLat, b.eventLon)
            val timeDiffMs = kotlin.math.abs(a.startsAtEpochMillis - b.startsAtEpochMillis)
            val maxDistKm = when (a.phenomenon) {
                AlertPhenomenon.TROPICAL_CYCLONE -> 350.0
                AlertPhenomenon.EARTHQUAKE, AlertPhenomenon.TSUNAMI -> 120.0
                else -> 100.0
            }
            val maxTimeDiffMs = when (a.phenomenon) {
                AlertPhenomenon.EARTHQUAKE -> 30L * 60L * 1000L // 30 min
                else -> 24L * 60L * 60L * 1000L
            }
            if (dist <= maxDistKm && timeDiffMs <= maxTimeDiffMs) return true
        }

        // Déduplication inter-sources spécifique ReliefWeb (niveau pays, sans coordonnées précises)
        if (a.source == AlertSource.RELIEFWEB || b.source == AlertSource.RELIEFWEB) {
            val startDiffMs = kotlin.math.abs(a.startsAtEpochMillis - b.startsAtEpochMillis)
            val areaA = normalizeText(a.area)
            val areaB = normalizeText(b.area)
            val countryMatch = areaA.isNotEmpty() && areaB.isNotEmpty() &&
                (areaA == areaB || areaA.contains(areaB) || areaB.contains(areaA))
            if (countryMatch && (timesOverlap(a, b) || startDiffMs <= 7L * 24L * 3600_000L)) {
                return true
            }
        }

        // Chevauchement temporel inter-sources et zone/titre très similaires
        val timeOverlap = timesOverlap(a, b)
        if (!timeOverlap) return false

        val areaA = normalizeText(a.area)
        val areaB = normalizeText(b.area)
        val sameArea = areaA.isNotEmpty() && areaB.isNotEmpty() &&
            (areaA == areaB || areaA.contains(areaB) || areaB.contains(areaA))
        val titleA = normalizeText(a.title)
        val titleB = normalizeText(b.title)
        return sameArea && titleA.isNotEmpty() && titleA == titleB
    }

    private fun arePhenomenaCompatible(a: AlertPhenomenon, b: AlertPhenomenon): Boolean {
        if (a == b) return true
        val pair = setOf(a, b)
        return pair == setOf(AlertPhenomenon.FLOOD, AlertPhenomenon.FLASH_FLOOD) ||
            pair == setOf(AlertPhenomenon.FLOOD, AlertPhenomenon.COASTAL_FLOOD) ||
            pair == setOf(AlertPhenomenon.STORM, AlertPhenomenon.HIGH_WIND) ||
            pair == setOf(AlertPhenomenon.SNOW, AlertPhenomenon.ICE)
    }

    private fun timesOverlap(a: WeatherAlert, b: WeatherAlert): Boolean {
        val aEnd = a.endsAtEpochMillis ?: (a.startsAtEpochMillis + 24L * 3600_000L)
        val bEnd = b.endsAtEpochMillis ?: (b.startsAtEpochMillis + 24L * 3600_000L)
        return a.startsAtEpochMillis <= bEnd && b.startsAtEpochMillis <= aEnd
    }

    /**
     * Filtre les alertes expirées, déduplique et trie par gravité décroissante puis début croissant.
     */
    fun filterAndSort(alerts: List<WeatherAlert>, nowEpochMillis: Long): List<WeatherAlert> {
        val active = alerts.filter { it.isActiveAt(nowEpochMillis) }
        val unique = deduplicate(active)
        return unique.sortedWith(
            compareByDescending<WeatherAlert> { it.severity.rank }
                .thenBy { it.startsAtEpochMillis }
                .thenBy { it.distanceKm ?: Double.MAX_VALUE }
        )
    }

    /**
     * Combine les vraies alertes actives avec une alerte de démonstration locale.
     * Les vraies alertes restent toujours placées en premier : la démo ne les remplace jamais.
     */
    fun mergeWithDemo(
        realAlerts: List<WeatherAlert>,
        demoAlert: WeatherAlert?
    ): List<WeatherAlert> {
        if (demoAlert == null) return realAlerts
        return realAlerts + demoAlert
    }

    /**
     * Formate la période de validité d'une alerte dans le fuseau de la ville.
     */
    fun formatPeriod(
        alert: WeatherAlert,
        timezoneId: String?,
        utcOffsetSeconds: Int? = null
    ): String {
        val zone = SunCalculator.resolveZoneId(timezoneId, utcOffsetSeconds)
        val start = Instant.ofEpochMilli(alert.startsAtEpochMillis).atZone(zone)
        val end = alert.endsAtEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone) }

        return if (end == null) {
            "Depuis ${start.format(PERIOD_DAY_TIME_FORMAT)}"
        } else if (start.toLocalDate() == end.toLocalDate()) {
            "${start.format(PERIOD_TIME_FORMAT)} – ${end.format(PERIOD_TIME_FORMAT)}"
        } else {
            "${start.format(PERIOD_DAY_TIME_FORMAT)} – ${end.format(PERIOD_DAY_TIME_FORMAT)}"
        }
    }

    fun formatDistance(distanceKm: Double): String {
        return if (distanceKm < 10.0) {
            String.format(Locale.FRANCE, "à %.1f km", distanceKm)
        } else {
            "à ${distanceKm.toInt()} km"
        }
    }
}
