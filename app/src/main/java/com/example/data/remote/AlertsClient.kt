package com.example.data.remote

import com.example.BuildConfig
import com.example.model.AlertSource
import com.example.model.AlertSourceOutcome
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.SourceFetchStatus
import com.example.model.WeatherAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Client réseau public sans clé API interrogeant en parallèle les sources officielles
 * pertinentes pour la ville :
 * - MeteoAlarm (EUMETNET) pour l'Europe
 * - NWS (api.weather.gov) pour les États-Unis
 * - GDACS (ONU / CE) pour les catastrophes mondiales
 * - USGS pour les séismes récents significatifs (M4+, 350 km, 72 h)
 */
class AlertsClient {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val userAgent = "MeteoAndroid/${BuildConfig.VERSION_NAME} (https://github.com/kanooob)"

    suspend fun fetchAlertsForCity(
        city: City,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): CityAlertsCache = coroutineScope {
        val euSlug = resolveMeteoAlarmCountrySlug(city)
        val isUs = isLikelyInUnitedStates(city)

        val meteoAlarmDeferred = async(Dispatchers.IO) {
            if (euSlug == null) {
                SourceResult(AlertSource.METEO_ALARM, AlertSourceOutcome.SKIPPED_OUT_OF_AREA, emptyList())
            } else {
                val url = "https://feeds.meteoalarm.org/api/v1/warnings/feeds-$euSlug"
                fetchJson(url)?.let { json ->
                    val alerts = AlertsParsers.parseMeteoAlarmJson(json, city, nowEpochMillis, nowEpochMillis)
                    SourceResult(
                        source = AlertSource.METEO_ALARM,
                        outcome = if (alerts.isEmpty()) AlertSourceOutcome.EMPTY else AlertSourceOutcome.OK,
                        alerts = alerts
                    )
                } ?: SourceResult(AlertSource.METEO_ALARM, AlertSourceOutcome.UNREACHABLE, emptyList())
            }
        }

        val nwsDeferred = async(Dispatchers.IO) {
            if (!isUs) {
                SourceResult(AlertSource.NWS, AlertSourceOutcome.SKIPPED_OUT_OF_AREA, emptyList())
            } else {
                val lat = String.format(Locale.US, "%.4f", city.latitude)
                val lon = String.format(Locale.US, "%.4f", city.longitude)
                val url = "https://api.weather.gov/alerts/active?point=$lat,$lon"
                fetchJson(url, accept = "application/geo+json")?.let { json ->
                    val alerts = AlertsParsers.parseNwsJson(json, nowEpochMillis, nowEpochMillis)
                    SourceResult(
                        source = AlertSource.NWS,
                        outcome = if (alerts.isEmpty()) AlertSourceOutcome.EMPTY else AlertSourceOutcome.OK,
                        alerts = alerts
                    )
                } ?: SourceResult(AlertSource.NWS, AlertSourceOutcome.UNREACHABLE, emptyList())
            }
        }

        val gdacsDeferred = async(Dispatchers.IO) {
            val today = LocalDate.ofInstant(Instant.ofEpochMilli(nowEpochMillis), ZoneOffset.UTC)
            val fromDate = today.minusDays(7)
            val url = "https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH" +
                "?eventlist=EQ;TC;FL;VO;WF;DR&fromdate=$fromDate&todate=$today" +
                "&alertlevel=green;orange;red&pagesize=100"
            fetchJson(url)?.let { json ->
                val alerts = AlertsParsers.parseGdacsJson(json, city, nowEpochMillis, nowEpochMillis)
                SourceResult(
                    source = AlertSource.GDACS,
                    outcome = if (alerts.isEmpty()) AlertSourceOutcome.EMPTY else AlertSourceOutcome.OK,
                    alerts = alerts
                )
            } ?: SourceResult(AlertSource.GDACS, AlertSourceOutcome.UNREACHABLE, emptyList())
        }

        val usgsDeferred = async(Dispatchers.IO) {
            val startIso = DateTimeFormatter.ISO_INSTANT.format(
                Instant.ofEpochMilli(nowEpochMillis - 72L * 3600_000L)
            )
            val lat = String.format(Locale.US, "%.4f", city.latitude)
            val lon = String.format(Locale.US, "%.4f", city.longitude)
            val url = "https://earthquake.usgs.gov/fdsnws/event/1/query" +
                "?format=geojson&latitude=$lat&longitude=$lon&maxradiuskm=350" +
                "&starttime=$startIso&minmagnitude=4.0&orderby=time&limit=20"
            fetchJson(url)?.let { json ->
                val alerts = AlertsParsers.parseUsgsJson(json, city, nowEpochMillis, nowEpochMillis)
                SourceResult(
                    source = AlertSource.USGS,
                    outcome = if (alerts.isEmpty()) AlertSourceOutcome.EMPTY else AlertSourceOutcome.OK,
                    alerts = alerts
                )
            } ?: SourceResult(AlertSource.USGS, AlertSourceOutcome.UNREACHABLE, emptyList())
        }

        val reliefWebDeferred = async(Dispatchers.IO) {
            val countryQuery = AlertsParsers.normalizeCountryAlias(city.country)
            if (countryQuery.isEmpty()) {
                SourceResult(AlertSource.RELIEFWEB, AlertSourceOutcome.SKIPPED_OUT_OF_AREA, emptyList())
            } else {
                val encodedCountry = java.net.URLEncoder.encode(countryQuery, "UTF-8")
                // Note : depuis nov. 2025, ReliefWeb API v2 exige un paramètre `appname` pré-approuvé.
                // Si l'API renvoie 400/403, fetchJson retourne null -> statut UNREACHABLE honnête.
                val url = "https://api.reliefweb.int/v2/disasters" +
                    "?appname=meteo-android-app&profile=list&preset=latest&limit=20" +
                    "&filter[field]=country.name&filter[value]=$encodedCountry" +
                    "&fields[include][]=status&fields[include][]=description" +
                    "&fields[include][]=type&fields[include][]=country" +
                    "&fields[include][]=primary_country&fields[include][]=date&fields[include][]=url_alias"
                fetchJson(url)?.let { json ->
                    val alerts = AlertsParsers.parseReliefWebJson(json, city, nowEpochMillis, nowEpochMillis)
                    SourceResult(
                        source = AlertSource.RELIEFWEB,
                        outcome = if (alerts.isEmpty()) AlertSourceOutcome.EMPTY else AlertSourceOutcome.OK,
                        alerts = alerts
                    )
                } ?: SourceResult(AlertSource.RELIEFWEB, AlertSourceOutcome.UNREACHABLE, emptyList())
            }
        }

        val results = listOf(
            meteoAlarmDeferred.await(),
            nwsDeferred.await(),
            gdacsDeferred.await(),
            reliefWebDeferred.await(),
            usgsDeferred.await()
        )

        val mergedAlerts = AlertUtils.filterAndSort(
            alerts = results.flatMap { it.alerts },
            nowEpochMillis = nowEpochMillis
        )
        val statuses = results.map {
            SourceFetchStatus(source = it.source, outcome = it.outcome, count = it.alerts.size)
        }
        val anyReached = results.any {
            it.outcome == AlertSourceOutcome.OK || it.outcome == AlertSourceOutcome.EMPTY
        }

        CityAlertsCache(
            cityId = city.id,
            alerts = mergedAlerts,
            fetchedAtEpochMillis = nowEpochMillis,
            sourceStatuses = statuses,
            anySourceReached = anyReached
        )
    }

    private suspend fun fetchJson(url: String, accept: String = "application/json"): String? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", accept)
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string() ?: return@use null
                    body.takeIf { it.isNotBlank() }
                }
            }.getOrNull()
        }
    }

    private data class SourceResult(
        val source: AlertSource,
        val outcome: AlertSourceOutcome,
        val alerts: List<WeatherAlert>
    )

    companion object {
        private val COUNTRY_TO_METEOALARM_SLUG: Map<String, String> = mapOf(
            "france" to "france",
            "espagne" to "spain", "spain" to "spain",
            "italie" to "italy", "italy" to "italy",
            "allemagne" to "germany", "germany" to "germany",
            "belgique" to "belgium", "belgium" to "belgium",
            "suisse" to "switzerland", "switzerland" to "switzerland",
            "portugal" to "portugal",
            "royaume uni" to "united-kingdom", "united kingdom" to "united-kingdom", "uk" to "united-kingdom",
            "irlande" to "ireland", "ireland" to "ireland",
            "pays bas" to "netherlands", "netherlands" to "netherlands",
            "autriche" to "austria", "austria" to "austria",
            "pologne" to "poland", "poland" to "poland",
            "suede" to "sweden", "sweden" to "sweden",
            "norvege" to "norway", "norway" to "norway",
            "finlande" to "finland", "finland" to "finland",
            "danemark" to "denmark", "denmark" to "denmark",
            "grece" to "greece", "greece" to "greece",
            "croatie" to "croatia", "croatia" to "croatia",
            "tchequie" to "czechia", "republique tcheque" to "czechia", "czechia" to "czechia", "czech republic" to "czechia",
            "hongrie" to "hungary", "hungary" to "hungary",
            "roumanie" to "romania", "romania" to "romania",
            "bulgarie" to "bulgaria", "bulgaria" to "bulgaria",
            "slovaquie" to "slovakia", "slovakia" to "slovakia",
            "slovenie" to "slovenia", "slovenia" to "slovenia",
            "serbie" to "serbia", "serbia" to "serbia",
            "bosnie herzegovine" to "bosnia-herzegovina", "bosnia and herzegovina" to "bosnia-herzegovina",
            "montenegro" to "montenegro",
            "luxembourg" to "luxembourg",
            "islande" to "iceland", "iceland" to "iceland",
            "estonie" to "estonia", "estonia" to "estonia",
            "lettonie" to "latvia", "latvia" to "latvia",
            "lituanie" to "lithuania", "lithuania" to "lithuania",
            "chypre" to "cyprus", "cyprus" to "cyprus",
            "malte" to "malta", "malta" to "malta",
            "israel" to "israel"
        )

        fun resolveMeteoAlarmCountrySlug(city: City): String? {
            val normCountry = AlertUtils.normalizeText(city.country)
            if (normCountry.isNotEmpty()) {
                COUNTRY_TO_METEOALARM_SLUG[normCountry]?.let { return it }
                // Si un pays hors Europe est explicitement connu, évite un appel MeteoAlarm inutile
                if (!isLikelyInEurope(city.latitude, city.longitude)) return null
            }
            // Repli par coordonnées uniquement si l'on n'a pas de nom de pays (ex. point GPS brut)
            if (normCountry.isEmpty() && isLikelyInEurope(city.latitude, city.longitude)) {
                val lat = city.latitude
                val lon = city.longitude
                if (lat in 41.3..51.2 && lon in -5.3..9.6) return "france"
            }
            return null
        }

        private fun isLikelyInEurope(lat: Double, lon: Double): Boolean =
            lat in 34.0..72.0 && lon in -25.0..45.0

        fun isLikelyInUnitedStates(city: City): Boolean {
            val normCountry = AlertUtils.normalizeText(city.country)
            if (normCountry.contains("united states") || normCountry.contains("etats unis") || normCountry == "usa" || normCountry == "us") {
                return true
            }
            if (normCountry.isNotEmpty()) return false
            val lat = city.latitude
            val lon = city.longitude
            val contiguous = lat in 24.3..49.4 && lon in -125.0..-66.9
            val alaska = lat in 51.0..71.5 && lon in -179.9..-129.9
            val hawaii = lat in 18.8..22.4 && lon in -160.5..-154.6
            val puertoRico = lat in 17.8..18.6 && lon in -67.4..-65.2
            return contiguous || alaska || hawaii || puertoRico
        }
    }
}
