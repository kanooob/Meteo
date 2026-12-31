package com.example.data.remote

import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.WeatherAlert
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import kotlin.math.abs

/**
 * Parseurs JSON purs (basés sur Moshi, 100 % testables en JUnit sans Android/Robolectric)
 * pour les 4 sources publiques sans clé API :
 * - MeteoAlarm (EUMETNET)
 * - National Weather Service (api.weather.gov)
 * - GDACS (ONU / Commission européenne)
 * - USGS Earthquakes
 */
object AlertsParsers {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)

    // --- 1. METEOALARM (EUMETNET CAP-JSON) ---

    fun parseMeteoAlarmJson(
        rawJson: String,
        city: City,
        fetchedAtEpochMillis: Long,
        nowEpochMillis: Long = fetchedAtEpochMillis
    ): List<WeatherAlert> {
        val root = parseRootMap(rawJson) ?: return emptyList()
        val warnings = asListOfMaps(root["warnings"])
        val parsed = mutableListOf<WeatherAlert>()

        for (wrapper in warnings) {
            val alert = asMap(wrapper["alert"]) ?: wrapper
            val status = asString(alert["status"])
            if (status != null && !status.equals("Actual", ignoreCase = true)) continue
            val msgType = asString(alert["msgType"]) ?: asString(alert["message_type"])
            if (msgType != null && msgType.equals("Cancel", ignoreCase = true)) continue

            val identifier = asString(alert["identifier"]) ?: continue
            val infos = asListOfMaps(alert["info"])
            if (infos.isEmpty()) continue

            // Privilégie la langue française, sinon anglaise, sinon la première disponible
            val selectedInfo = infos.firstOrNull {
                asString(it["language"]).orEmpty().startsWith("fr", ignoreCase = true)
            } ?: infos.firstOrNull {
                asString(it["language"]).orEmpty().startsWith("en", ignoreCase = true)
            } ?: infos.first()

            val expiresMs = AlertUtils.parseIsoToEpochMillis(asString(selectedInfo["expires"]))
            if (expiresMs != null && expiresMs <= nowEpochMillis) continue

            val onsetMs = AlertUtils.parseIsoToEpochMillis(asString(selectedInfo["onset"]))
                ?: AlertUtils.parseIsoToEpochMillis(asString(selectedInfo["effective"]))
                ?: AlertUtils.parseIsoToEpochMillis(asString(alert["sent"]))
                ?: fetchedAtEpochMillis

            val areas = asListOfMaps(selectedInfo["area"])
            val matchingArea = findMatchingMeteoAlarmArea(areas, city) ?: continue
            val areaDesc = asString(matchingArea["areaDesc"]) ?: city.name

            val parameters = asListOfMaps(selectedInfo["parameter"])
            val awarenessType = findParameterValue(parameters, "awareness_type")
            val awarenessLevel = findParameterValue(parameters, "awareness_level")
            val rawSeverity = asString(selectedInfo["severity"])

            val severity = mapMeteoAlarmSeverity(awarenessLevel, rawSeverity) ?: continue
            val eventText = asString(selectedInfo["event"]).orEmpty()
            val headline = asString(selectedInfo["headline"])?.takeIf { it.isNotBlank() }
            val description = asString(selectedInfo["description"])?.takeIf { it.isNotBlank() }
            val instruction = asString(selectedInfo["instruction"])?.takeIf { it.isNotBlank() }
            val phenomenon = mapPhenomenonFromText(awarenessType, eventText, headline)

            val webUrl = asString(selectedInfo["web"])?.takeIf { AlertUtils.isSafeHttpUrl(it) }
                ?: "https://meteoalarm.org/"

            val title = headline ?: eventText.ifBlank { phenomenon.labelFr }
            val summary = headline ?: description?.lineSequence()?.firstOrNull().orEmpty()
                .ifBlank { "${phenomenon.labelFr} — $areaDesc" }

            parsed.add(
                WeatherAlert(
                    id = "ma_$identifier",
                    phenomenon = phenomenon,
                    severity = severity,
                    title = title.trim(),
                    summary = summary.trim(),
                    officialDescription = description?.trim(),
                    instruction = instruction?.trim(),
                    area = areaDesc.trim(),
                    startsAtEpochMillis = onsetMs,
                    endsAtEpochMillis = expiresMs,
                    source = AlertSource.METEO_ALARM,
                    sourceUrl = webUrl,
                    fetchedAtEpochMillis = fetchedAtEpochMillis,
                    rawLevelLabel = translateRawLevelLabel(awarenessLevel ?: rawSeverity)
                )
            )
        }

        return AlertUtils.filterAndSort(parsed, nowEpochMillis)
    }

    private fun findMatchingMeteoAlarmArea(
        areas: List<Map<String, Any?>>,
        city: City
    ): Map<String, Any?>? {
        if (areas.isEmpty()) return null
        val normCity = AlertUtils.normalizeText(city.name)
        val normCountry = AlertUtils.normalizeText(city.country)
        val exactAdminCandidates = listOfNotNull(city.admin2, city.admin3, city.region)
            .map(::normalizeAdminZone)
            .filter { it.length >= 2 }
            .toSet()

        var hasAnyPolygon = false
        // 1) Correspondance géométrique précise par polygone / cercle si disponible
        for (area in areas) {
            val polygons = asStringListOrSingle(area["polygon"])
            if (polygons.isNotEmpty()) {
                hasAnyPolygon = true
                for (polyStr in polygons) {
                    val ring = parseCapPolygon(polyStr)
                    if (AlertUtils.isPointInPolygon(city.latitude, city.longitude, ring)) {
                        return area
                    }
                }
            }
            val circles = asStringListOrSingle(area["circle"])
            if (circles.isNotEmpty()) {
                hasAnyPolygon = true
                for (circleStr in circles) {
                    val match = parseCapCircleMatches(circleStr, city.latitude, city.longitude)
                    if (match) return area
                }
            }
        }
        // Si des géométries existent mais qu'aucune ne contient la ville, ne pas afficher à tort
        if (hasAnyPolygon) return null

        // 2) Correspondance exacte normalisée sur les subdivisions administratives (admin2, admin3, admin1)
        //    pour éviter tout faux positif flou (ex. « Alpes » != « Hautes-Alpes », « Corse » != « Corse-du-Sud »).
        for (area in areas) {
            val rawDesc = asString(area["areaDesc"]) ?: continue
            val descTokens = splitAreaDescTokens(rawDesc).map(::normalizeAdminZone).filter { it.isNotEmpty() }
            if (descTokens.isEmpty()) continue
            if (exactAdminCandidates.isNotEmpty() && descTokens.any { it in exactAdminCandidates }) {
                return area
            }
        }

        // 3) Repli textuel prudent sur le nom de la ville (migration douce) ou alerte nationale explicite
        for (area in areas) {
            val rawDesc = asString(area["areaDesc"]) ?: continue
            val desc = AlertUtils.normalizeText(rawDesc)
            if (desc.isEmpty()) continue
            if (normCity.length >= 3 && (
                    desc == normCity ||
                        desc.contains(" $normCity ") ||
                        desc.startsWith("$normCity ") ||
                        desc.endsWith(" $normCity")
                    )
            ) {
                return area
            }
            // Alerte nationale explicitement étendue à tout le pays
            if (normCountry.length >= 4 && (desc == normCountry || desc == "all $normCountry")) {
                return area
            }
        }
        return null
    }

    /**
     * Normalise un nom de zone administrative (accents, tirets, apostrophes, casse)
     * et retire uniquement le préfixe générique « Département du/de la/des/d'/de ».
     */
    internal fun normalizeAdminZone(raw: String?): String {
        val norm = AlertUtils.normalizeText(raw)
        if (norm.isEmpty()) return ""
        val prefixes = listOf(
            "departement de la ",
            "departement de l ",
            "departement des ",
            "departement du ",
            "departement d ",
            "departement de "
        )
        for (prefix in prefixes) {
            if (norm.startsWith(prefix)) {
                return norm.removePrefix(prefix).trim()
            }
        }
        return norm
    }

    private fun splitAreaDescTokens(rawAreaDesc: String): List<String> {
        val parts = rawAreaDesc.split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (parts.size > 1) parts + rawAreaDesc.trim() else listOf(rawAreaDesc.trim())
    }

    private fun parseCapPolygon(raw: String): List<Pair<Double, Double>> {
        return raw.trim()
            .split(Regex("\\s+"))
            .mapNotNull { token ->
                val parts = token.split(',')
                if (parts.size != 2) return@mapNotNull null
                val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                val lon = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                lat to lon
            }
    }

    private fun parseCapCircleMatches(raw: String, cityLat: Double, cityLon: Double): Boolean {
        val parts = raw.trim().split(Regex("\\s+"))
        if (parts.size != 2) return false
        val coords = parts[0].split(',')
        if (coords.size != 2) return false
        val lat = coords[0].toDoubleOrNull() ?: return false
        val lon = coords[1].toDoubleOrNull() ?: return false
        val radiusKm = parts[1].toDoubleOrNull() ?: return false
        return AlertUtils.distanceKm(cityLat, cityLon, lat, lon) <= radiusKm
    }

    private fun mapMeteoAlarmSeverity(awarenessLevel: String?, capSeverity: String?): AlertSeverity? {
        val level = awarenessLevel?.lowercase(Locale.ROOT).orEmpty()
        when {
            level.contains("4") || level.contains("red") || level.contains("rouge") -> return AlertSeverity.RED
            level.contains("3") || level.contains("orange") -> return AlertSeverity.ORANGE
            level.contains("2") || level.contains("yellow") || level.contains("jaune") -> return AlertSeverity.YELLOW
            level.contains("1") || level.contains("green") || level.contains("vert") -> return null
        }
        return when (capSeverity?.lowercase(Locale.ROOT)) {
            "extreme" -> AlertSeverity.RED
            "severe" -> AlertSeverity.ORANGE
            "moderate" -> AlertSeverity.YELLOW
            else -> null
        }
    }

    // --- 2. NATIONAL WEATHER SERVICE (api.weather.gov) ---

    fun parseNwsJson(
        rawJson: String,
        fetchedAtEpochMillis: Long,
        nowEpochMillis: Long = fetchedAtEpochMillis
    ): List<WeatherAlert> {
        val root = parseRootMap(rawJson) ?: return emptyList()
        val features = asListOfMaps(root["features"])
        val parsed = mutableListOf<WeatherAlert>()

        for (feature in features) {
            val props = asMap(feature["properties"]) ?: continue
            val status = asString(props["status"])
            if (status != null && !status.equals("Actual", ignoreCase = true)) continue
            val msgType = asString(props["messageType"])
            if (msgType != null && msgType.equals("Cancel", ignoreCase = true)) continue

            val id = asString(props["id"]) ?: asString(feature["id"]) ?: continue
            val event = asString(props["event"])?.takeIf { it.isNotBlank() } ?: "Weather Alert"
            val expiresMs = AlertUtils.parseIsoToEpochMillis(asString(props["ends"]))
                ?: AlertUtils.parseIsoToEpochMillis(asString(props["expires"]))
            if (expiresMs != null && expiresMs <= nowEpochMillis) continue

            val onsetMs = AlertUtils.parseIsoToEpochMillis(asString(props["onset"]))
                ?: AlertUtils.parseIsoToEpochMillis(asString(props["effective"]))
                ?: AlertUtils.parseIsoToEpochMillis(asString(props["sent"]))
                ?: fetchedAtEpochMillis

            val rawSeverity = asString(props["severity"])
            val severity = when (rawSeverity?.lowercase(Locale.ROOT)) {
                "extreme" -> AlertSeverity.RED
                "severe" -> AlertSeverity.ORANGE
                "moderate" -> AlertSeverity.YELLOW
                "minor" -> AlertSeverity.YELLOW
                else -> AlertSeverity.YELLOW
            }

            val areaDesc = asString(props["areaDesc"]).orEmpty().ifBlank { "Zone concernée" }
            val headline = asString(props["headline"])?.takeIf { it.isNotBlank() }
            val description = asString(props["description"])?.takeIf { it.isNotBlank() }
            val instruction = asString(props["instruction"])?.takeIf { it.isNotBlank() }
            val rawUrl = asString(props["@id"]) ?: asString(feature["id"])
            val url = rawUrl?.takeIf { AlertUtils.isSafeHttpUrl(it) }

            val phenomenon = mapPhenomenonFromText(event, headline, null)
            val sustainedWind = extractSustainedWindKmh(
                headline, description, event,
                props = props
            )
            parsed.add(
                WeatherAlert(
                    id = "nws_$id",
                    phenomenon = phenomenon,
                    severity = severity,
                    title = event.trim(),
                    summary = (headline ?: event).trim(),
                    officialDescription = description?.trim(),
                    instruction = instruction?.trim(),
                    area = areaDesc.trim(),
                    startsAtEpochMillis = onsetMs,
                    endsAtEpochMillis = expiresMs,
                    source = AlertSource.NWS,
                    sourceUrl = url,
                    fetchedAtEpochMillis = fetchedAtEpochMillis,
                    rawLevelLabel = translateRawLevelLabel(rawSeverity),
                    sustainedWindKmh = sustainedWind
                )
            )
        }

        return AlertUtils.filterAndSort(parsed, nowEpochMillis)
    }

    // --- 3. GDACS (ONU / Commission européenne) ---

    fun parseGdacsJson(
        rawJson: String,
        city: City,
        fetchedAtEpochMillis: Long,
        nowEpochMillis: Long = fetchedAtEpochMillis
    ): List<WeatherAlert> {
        val root = parseRootMap(rawJson) ?: return emptyList()
        val features = asListOfMaps(root["features"])
        val parsed = mutableListOf<WeatherAlert>()

        for (feature in features) {
            val props = asMap(feature["properties"]) ?: continue
            val eventType = asString(props["eventtype"])?.uppercase(Locale.ROOT) ?: continue
            val alertLevel = asString(props["alertlevel"])?.lowercase(Locale.ROOT).orEmpty()

            val severity = when (alertLevel) {
                "red" -> AlertSeverity.RED
                "orange" -> AlertSeverity.ORANGE
                "green" -> AlertSeverity.YELLOW
                else -> continue
            }

            val phenomenon = when (eventType) {
                "EQ" -> AlertPhenomenon.EARTHQUAKE
                "TC" -> AlertPhenomenon.TROPICAL_CYCLONE
                "FL" -> AlertPhenomenon.FLOOD
                "VO" -> AlertPhenomenon.VOLCANO
                "WF" -> AlertPhenomenon.WILDFIRE
                "DR" -> AlertPhenomenon.DROUGHT
                "TS" -> AlertPhenomenon.TSUNAMI
                "HT" -> AlertPhenomenon.HEAT_WAVE
                "CW" -> AlertPhenomenon.EXTREME_COLD
                "ST" -> AlertPhenomenon.STORM
                else -> mapPhenomenonFromText(asString(props["name"]), asString(props["description"]), null)
            }

            val coords = extractGeoJsonPoint(feature["geometry"], feature["bbox"]) ?: continue
            val (eventLat, eventLon) = coords
            val distKm = AlertUtils.distanceKm(city.latitude, city.longitude, eventLat, eventLon)
            val maxRadiusKm = maxGdacsRadiusKm(phenomenon, severity)
            if (distKm > maxRadiusKm) continue

            val fromMs = AlertUtils.parseIsoToEpochMillis(asString(props["fromdate"])) ?: fetchedAtEpochMillis
            val toMs = AlertUtils.parseIsoToEpochMillis(asString(props["todate"]))
            // Garde l'événement actif 72h après la dernière mise à jour `todate` si c'est un événement récent
            val effectiveEndMs = when {
                toMs == null -> fromMs + 72L * 3600_000L
                toMs > nowEpochMillis -> toMs
                else -> toMs + 48L * 3600_000L
            }
            if (effectiveEndMs <= nowEpochMillis) continue

            val eventId = asString(props["eventid"]) ?: props["eventid"]?.toString() ?: continue
            val name = asString(props["name"]) ?: asString(props["eventname"]) ?: phenomenon.labelFr
            val description = asString(props["description"])?.takeIf { it.isNotBlank() }
            val country = asString(props["country"])?.takeIf { it.isNotBlank() } ?: "Zone GDACS"
            val urlMap = asMap(props["url"])
            val reportUrl = (asString(urlMap?.get("report")) ?: asString(props["url"]))
                ?.takeIf { AlertUtils.isSafeHttpUrl(it) }

            val rawLevelFr = when (alertLevel) {
                "red" -> "GDACS Rouge"
                "orange" -> "GDACS Orange"
                else -> "GDACS Vert"
            }

            val sustainedWind = extractSustainedWindKmh(
                description, name, asString(props["severitytext"]),
                props = props,
                isGdacsTc = phenomenon == AlertPhenomenon.TROPICAL_CYCLONE
            )
            parsed.add(
                WeatherAlert(
                    id = "gdacs_${eventType}_$eventId",
                    phenomenon = phenomenon,
                    severity = severity,
                    title = name.trim(),
                    summary = "${phenomenon.labelFr} ($rawLevelFr) • ${AlertUtils.formatDistance(distKm)}",
                    officialDescription = description?.trim(),
                    area = country.trim(),
                    distanceKm = distKm,
                    startsAtEpochMillis = fromMs,
                    endsAtEpochMillis = effectiveEndMs,
                    source = AlertSource.GDACS,
                    sourceUrl = reportUrl,
                    fetchedAtEpochMillis = fetchedAtEpochMillis,
                    rawLevelLabel = rawLevelFr,
                    eventLat = eventLat,
                    eventLon = eventLon,
                    sustainedWindKmh = sustainedWind
                )
            )
        }

        return AlertUtils.filterAndSort(parsed, nowEpochMillis)
    }

    fun maxGdacsRadiusKm(phenomenon: AlertPhenomenon, severity: AlertSeverity): Double {
        val base = when (phenomenon) {
            AlertPhenomenon.TROPICAL_CYCLONE -> 600.0
            AlertPhenomenon.EARTHQUAKE -> 350.0
            AlertPhenomenon.VOLCANO -> 300.0
            AlertPhenomenon.DROUGHT -> 300.0
            AlertPhenomenon.FLOOD -> 200.0
            AlertPhenomenon.WILDFIRE -> 150.0
            else -> 250.0
        }
        return if (severity == AlertSeverity.RED) base * 1.35 else base
    }

    // --- 4. USGS EARTHQUAKES ---

    fun parseUsgsJson(
        rawJson: String,
        city: City,
        fetchedAtEpochMillis: Long,
        nowEpochMillis: Long = fetchedAtEpochMillis,
        maxRadiusKm: Double = 350.0,
        minMagnitude: Double = 4.0,
        maxAgeMillis: Long = 72L * 3600_000L
    ): List<WeatherAlert> {
        val root = parseRootMap(rawJson) ?: return emptyList()
        val features = asListOfMaps(root["features"])
        val parsed = mutableListOf<WeatherAlert>()

        for (feature in features) {
            val props = asMap(feature["properties"]) ?: continue
            val mag = asDouble(props["mag"]) ?: continue
            if (mag < minMagnitude) continue

            val eventTimeMs = asLong(props["time"]) ?: continue
            val expiresMs = eventTimeMs + maxAgeMillis
            if (expiresMs <= nowEpochMillis) continue

            val coords = extractGeoJsonPoint(feature["geometry"], null) ?: continue
            val (eqLat, eqLon) = coords
            val distKm = AlertUtils.distanceKm(city.latitude, city.longitude, eqLat, eqLon)
            if (distKm > maxRadiusKm) continue

            val usgsAlert = asString(props["alert"])?.lowercase(Locale.ROOT)
            val severity = when {
                mag >= 8.0 -> AlertSeverity.VIOLET
                mag >= 7.0 || usgsAlert == "red" -> AlertSeverity.RED
                mag >= 5.5 || usgsAlert == "orange" -> AlertSeverity.ORANGE
                else -> AlertSeverity.YELLOW
            }

            val place = asString(props["place"])?.takeIf { it.isNotBlank() } ?: "Proximité de ${city.name}"
            val tsunamiFlag = asLong(props["tsunami"]) == 1L
            val magFormatted = String.format(Locale.FRANCE, "%.1f", mag)
            val id = asString(feature["id"]) ?: "eq_$eventTimeMs"
            val url = asString(props["url"])?.takeIf { AlertUtils.isSafeHttpUrl(it) }
            val depthKm = extractGeoJsonDepth(feature["geometry"])

            val detailParts = buildList {
                add("Magnitude M $magFormatted")
                add("Distance : ${AlertUtils.formatDistance(distKm)}")
                if (depthKm != null) add(String.format(Locale.FRANCE, "Profondeur : %.0f km", abs(depthKm)))
                if (tsunamiFlag) add("Indicateur de tsunami signalé par l'USGS — vérifiez les consignes locales.")
            }

            parsed.add(
                WeatherAlert(
                    id = "usgs_$id",
                    phenomenon = if (tsunamiFlag) AlertPhenomenon.TSUNAMI else AlertPhenomenon.EARTHQUAKE,
                    severity = severity,
                    title = if (tsunamiFlag) "Séisme M $magFormatted (risque tsunami)" else "Séisme M $magFormatted",
                    summary = "$place • ${AlertUtils.formatDistance(distKm)}",
                    officialDescription = detailParts.joinToString("\n"),
                    area = place,
                    distanceKm = distKm,
                    magnitude = mag,
                    startsAtEpochMillis = eventTimeMs,
                    endsAtEpochMillis = expiresMs,
                    source = AlertSource.USGS,
                    sourceUrl = url,
                    fetchedAtEpochMillis = fetchedAtEpochMillis,
                    rawLevelLabel = "M $magFormatted",
                    eventLat = eqLat,
                    eventLon = eqLon
                )
            )
        }

        return AlertUtils.filterAndSort(parsed, nowEpochMillis)
    }

    // --- 5. RELIEFWEB (OCHA) ---

    fun parseReliefWebJson(
        rawJson: String,
        city: City,
        fetchedAtEpochMillis: Long,
        nowEpochMillis: Long = fetchedAtEpochMillis,
        maxAgeDays: Long = 30L
    ): List<WeatherAlert> {
        val normCityCountry = normalizeCountryAlias(city.country)
        if (normCityCountry.isEmpty()) return emptyList()

        val root = parseRootMap(rawJson) ?: return emptyList()
        val dataItems = asListOfMaps(root["data"])
        val parsed = mutableListOf<WeatherAlert>()
        val maxAgeMs = maxAgeDays * 24L * 3600_000L
        val dateDisplayFmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE)
            .withZone(java.time.ZoneOffset.UTC)

        for (item in dataItems) {
            val id = item["id"]?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val fields = asMap(item["fields"]) ?: continue

            val status = asString(fields["status"])?.lowercase(Locale.ROOT).orEmpty()
            // Ne garder que les événements encore actifs ou en alerte
            if (status != "ongoing" && status != "alert") continue

            // Filtrage strict par pays de la ville
            val primaryCountry = asMap(fields["primary_country"])
            val countryList = asListOfMaps(fields["country"])
            val matchedCountryName = findMatchingCountryName(normCityCountry, primaryCountry, countryList)
                ?: continue

            // Filtrage par date récente (event -> changed -> created)
            val dateObj = asMap(fields["date"])
            val eventDateMs = AlertUtils.parseIsoToEpochMillis(asString(dateObj?.get("event")))
                ?: AlertUtils.parseIsoToEpochMillis(asString(dateObj?.get("changed")))
                ?: AlertUtils.parseIsoToEpochMillis(asString(dateObj?.get("created")))
                ?: continue

            if (nowEpochMillis - eventDateMs > maxAgeMs) continue
            // Considère l'événement actif jusqu'à maxAgeDays après sa dernière date connue
            val effectiveEndMs = eventDateMs + maxAgeMs
            if (effectiveEndMs <= nowEpochMillis) continue

            val name = asString(fields["name"])?.takeIf { it.isNotBlank() } ?: continue
            val description = asString(fields["description"])?.takeIf { it.isNotBlank() }
                ?.let { stripSimpleHtml(it) }
                ?.takeIf { it.isNotBlank() }

            val types = asListOfMaps(fields["type"])
            val primaryType = types.firstOrNull()
            val typeName = asString(primaryType?.get("name"))
            val typeCode = asString(primaryType?.get("code"))
            val phenomenon = mapReliefWebPhenomenon(typeCode, typeName, name)

            val severity = when (status) {
                "alert" -> AlertSeverity.ORANGE
                else -> AlertSeverity.YELLOW
            }
            val rawLevel = if (status == "alert") "OCHA Alerte" else "OCHA En cours"
            val formattedEventDate = dateDisplayFmt.format(java.time.Instant.ofEpochMilli(eventDateMs))

            val rawUrl = asString(fields["url_alias"]) ?: asString(fields["url"])
            val url = rawUrl?.takeIf { AlertUtils.isSafeHttpUrl(it) }

            val summary = "${phenomenon.labelFr} ($rawLevel) • $matchedCountryName • $formattedEventDate"

            parsed.add(
                WeatherAlert(
                    id = "rw_$id",
                    phenomenon = phenomenon,
                    severity = severity,
                    title = name.trim(),
                    summary = summary,
                    officialDescription = description ?: summary,
                    area = matchedCountryName,
                    startsAtEpochMillis = eventDateMs,
                    endsAtEpochMillis = effectiveEndMs,
                    source = AlertSource.RELIEFWEB,
                    sourceUrl = url,
                    fetchedAtEpochMillis = fetchedAtEpochMillis,
                    rawLevelLabel = rawLevel
                )
            )
        }

        return AlertUtils.filterAndSort(parsed, nowEpochMillis)
    }

    private fun mapReliefWebPhenomenon(code: String?, typeName: String?, title: String?): AlertPhenomenon {
        return when (code?.uppercase(Locale.ROOT)) {
            "FL" -> AlertPhenomenon.FLOOD
            "FF" -> AlertPhenomenon.FLASH_FLOOD
            "TC" -> AlertPhenomenon.TROPICAL_CYCLONE
            "ST", "SS" -> AlertPhenomenon.STORM
            "EQ" -> AlertPhenomenon.EARTHQUAKE
            "TS" -> AlertPhenomenon.TSUNAMI
            "VO" -> AlertPhenomenon.VOLCANO
            "DR" -> AlertPhenomenon.DROUGHT
            "WF", "FR" -> AlertPhenomenon.WILDFIRE
            "CW" -> AlertPhenomenon.EXTREME_COLD
            "HT" -> AlertPhenomenon.HEAT_WAVE
            "AV" -> AlertPhenomenon.AVALANCHE
            else -> mapPhenomenonFromText(typeName, title, null)
        }
    }

    private fun findMatchingCountryName(
        normalizedTargetCountry: String,
        primaryCountry: Map<String, Any?>?,
        countries: List<Map<String, Any?>>
    ): String? {
        val candidates = buildList {
            if (primaryCountry != null) add(primaryCountry)
            addAll(countries)
        }
        for (entry in candidates) {
            val rawName = asString(entry["name"]) ?: continue
            val normEntry = normalizeCountryAlias(rawName)
            if (normEntry.isNotEmpty() && (
                    normEntry == normalizedTargetCountry ||
                        normEntry.contains(normalizedTargetCountry) ||
                        normalizedTargetCountry.contains(normEntry)
                    )
            ) {
                return rawName.trim()
            }
        }
        return null
    }

    fun normalizeCountryAlias(rawCountry: String?): String {
        val norm = AlertUtils.normalizeText(rawCountry)
        if (norm.isEmpty()) return ""
        return COUNTRY_ALIASES_FR_TO_EN[norm] ?: norm
    }

    private fun stripSimpleHtml(text: String): String {
        return text
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private val COUNTRY_ALIASES_FR_TO_EN: Map<String, String> = mapOf(
        "france" to "france",
        "espagne" to "spain", "spain" to "spain",
        "italie" to "italy", "italy" to "italy",
        "allemagne" to "germany", "germany" to "germany",
        "belgique" to "belgium", "belgium" to "belgium",
        "suisse" to "switzerland", "switzerland" to "switzerland",
        "portugal" to "portugal",
        "royaume uni" to "united kingdom", "uk" to "united kingdom",
        "irlande" to "ireland", "ireland" to "ireland",
        "pays bas" to "netherlands", "netherlands" to "netherlands",
        "etats unis" to "united states of america", "united states" to "united states of america", "usa" to "united states of america",
        "canada" to "canada",
        "mexique" to "mexico", "mexico" to "mexico",
        "bresil" to "brazil", "brazil" to "brazil",
        "argentine" to "argentina", "argentina" to "argentina",
        "chili" to "chile", "chile" to "chile",
        "japon" to "japan", "japan" to "japan",
        "chine" to "china", "china" to "china",
        "inde" to "india", "india" to "india",
        "indonesie" to "indonesia", "indonesia" to "indonesia",
        "philippines" to "philippines",
        "australie" to "australia", "australia" to "australia",
        "nouvelle zelande" to "new zealand", "new zealand" to "new zealand",
        "maroc" to "morocco", "morocco" to "morocco",
        "algerie" to "algeria", "algeria" to "algeria",
        "tunisie" to "tunisia", "tunisia" to "tunisia",
        "turquie" to "turkiye", "turkey" to "turkiye", "turkiye" to "turkiye",
        "grece" to "greece", "greece" to "greece",
        "pologne" to "poland", "poland" to "poland",
        "norvege" to "norway", "norway" to "norway",
        "suede" to "sweden", "sweden" to "sweden",
        "finlande" to "finland", "finland" to "finland",
        "autriche" to "austria", "austria" to "austria",
        "haiti" to "haiti",
        "pakistan" to "pakistan",
        "bangladesh" to "bangladesh",
        "vietnam" to "viet nam", "viet nam" to "viet nam",
        "thailande" to "thailand", "thailand" to "thailand",
        "kenya" to "kenya",
        "afrique du sud" to "south africa", "south africa" to "south africa"
    )

    // --- Mapping générique de phénomènes ---

    fun mapPhenomenonFromText(primary: String?, secondary: String?, tertiary: String?): AlertPhenomenon {
        val combined = AlertUtils.normalizeText(listOfNotNull(primary, secondary, tertiary).joinToString(" "))
        val textMatch = when {
            combined.containsAny("tornado", "tornade") -> AlertPhenomenon.TORNADO
            combined.containsAny("tsunami") -> AlertPhenomenon.TSUNAMI
            combined.containsAny("earthquake", "seisme", "tremblement") -> AlertPhenomenon.EARTHQUAKE
            combined.containsAny("volcan", "eruption", "ashfall") -> AlertPhenomenon.VOLCANO
            combined.containsAny("hurricane", "cyclone", "typhoon", "typhon", "ouragan", "tropical storm") -> AlertPhenomenon.TROPICAL_CYCLONE
            combined.containsAny("avalanche") -> AlertPhenomenon.AVALANCHE
            combined.containsAny("wildfire", "forest fire", "feu de foret", "incendie", "red flag", "fire weather") -> AlertPhenomenon.WILDFIRE
            combined.containsAny("coastal flood", "coastal event", "vagues", "submersion", "storm surge", "high surf") -> AlertPhenomenon.COASTAL_FLOOD
            combined.containsAny("flash flood", "crue eclair", "crues") -> AlertPhenomenon.FLASH_FLOOD
            combined.containsAny("rain-flood", "flood", "inondation", "pluie inondation") -> AlertPhenomenon.FLOOD
            combined.containsAny("hail", "grele", "hailstone") -> AlertPhenomenon.HAIL
            combined.containsAny("thunderstorm", "orage", "lightning") -> AlertPhenomenon.SEVERE_THUNDERSTORM
            combined.containsAny("blizzard", "snow", "neige") -> AlertPhenomenon.SNOW
            combined.containsAny("ice", "freezing", "verglas", "sleet", "snow-ice") -> AlertPhenomenon.ICE
            combined.containsAny("heat", "canicule", "chaleur", "high temperature") -> AlertPhenomenon.HEAT_WAVE
            combined.containsAny("cold", "grand froid", "wind chill", "frost", "low temperature", "freeze") -> AlertPhenomenon.EXTREME_COLD
            combined.containsAny("drought", "secheresse") -> AlertPhenomenon.DROUGHT
            combined.containsAny("fog", "brouillard") -> AlertPhenomenon.DENSE_FOG
            combined.containsAny("air quality", "qualite de l air", "smoke", "dust storm") -> AlertPhenomenon.AIR_QUALITY
            combined.containsAny("storm", "tempete", "gale") -> AlertPhenomenon.STORM
            combined.containsAny("rain", "pluie") -> AlertPhenomenon.FLOOD
            combined.containsAny("wind", "vent") -> AlertPhenomenon.HIGH_WIND
            else -> null
        }
        if (textMatch != null) return textMatch

        // Repli sur le code numérique officiel MeteoAlarm awareness_type ("1; ...", "9; ...", etc.)
        val codePrefix = primary?.trim()?.substringBefore(';')?.trim()?.toIntOrNull()
        return when (codePrefix) {
            1 -> AlertPhenomenon.HIGH_WIND
            2 -> AlertPhenomenon.SNOW
            3 -> AlertPhenomenon.SEVERE_THUNDERSTORM
            4 -> AlertPhenomenon.DENSE_FOG
            5 -> AlertPhenomenon.HEAT_WAVE
            6 -> AlertPhenomenon.EXTREME_COLD
            7 -> AlertPhenomenon.COASTAL_FLOOD
            8 -> AlertPhenomenon.WILDFIRE
            9 -> AlertPhenomenon.AVALANCHE
            10, 12, 13 -> AlertPhenomenon.FLOOD
            else -> AlertPhenomenon.OTHER
        }
    }

    /**
     * Traduit et nettoie un libellé brut MeteoAlarm/NWS (ex. « 2; yellow; Moderate » -> « Modéré »)
     * pour éviter toute fuite technique en anglais dans l'interface française.
     */
    fun translateRawLevelLabel(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.contains("extreme") -> "Extrême"
            lower.contains("severe") -> "Sévère"
            lower.contains("moderate") -> "Modéré"
            lower.contains("minor") -> "Mineur"
            lower.contains("unknown") -> null
            // Ne jamais exposer de chaîne brute séparée par des points-virgules (« 2; yellow; ... »)
            trimmed.contains(';') -> null
            else -> trimmed
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean = keywords.any { this.contains(it) }

    /**
     * Extrait une vitesse de vent soutenue (en km/h) depuis les métadonnées GDACS/NWS
     * ou le texte officiel de l'alerte (km/h, mph, kt/knots/nœuds).
     * Retourne `null` si aucune vitesse explicite n'est fournie — jamais d'invention.
     */
    fun extractSustainedWindKmh(
        vararg texts: String?,
        props: Map<String, Any?>? = null,
        isGdacsTc: Boolean = false
    ): Double? {
        // 1) GDACS severitydata pour les cyclones tropicaux (contient souvent la vitesse + unité)
        if (isGdacsTc && props != null) {
            val sevData = asMap(props["severitydata"])
            val rawSev = asDouble(sevData?.get("severity"))
            val unit = asString(sevData?.get("severityunit"))?.lowercase(Locale.ROOT).orEmpty()
            if (rawSev != null && rawSev > 0.0) {
                val converted = when {
                    unit.contains("km") -> rawSev
                    unit.contains("mph") -> rawSev * 1.60934
                    unit.contains("kt") || unit.contains("knot") -> rawSev * 1.852
                    else -> null
                }
                if (converted != null && converted in 30.0..420.0) return converted
            }
        }

        // 2) Paramètres NWS explicites (max sustained winds / wind speed)
        if (props != null) {
            val params = asMap(props["parameters"])
            if (params != null) {
                val maxWindList = asStringListOrSingle(params["maxWindSpeed"]) +
                    asStringListOrSingle(params["windSpeed"])
                for (entry in maxWindList) {
                    parseWindFromText(entry)?.let { return it }
                }
            }
        }

        // 3) Extraction textuelle prudente (priorité aux mentions explicites "maximum sustained winds")
        val combined = texts.filterNotNull().filter { it.isNotBlank() }.joinToString(" | ")
        if (combined.isBlank()) return null

        val sustainedRegex = Regex(
            """(?i)(?:maximum\s+sustained\s+winds?|sustained\s+winds?|winds?\s+(?:of|up\s+to|around|near|reaching|at)|vents?\s+soutenus?|vents?\s+jusqu['’]à|max\s+wind\s+speed)[^0-9]{0,22}(\d{2,3}(?:[.,]\d+)?)\s*(km/h|kmh|kph|mph|knots?|kts?|kt|n[oœ]euds?)"""
        )
        sustainedRegex.find(combined)?.let { match ->
            convertWind(match.groupValues[1], match.groupValues[2])?.let { return it }
        }

        // 4) Repli : première vitesse explicite accompagnée d'une unité dans le texte
        return parseWindFromText(combined)
    }

    private fun parseWindFromText(text: String): Double? {
        val genericRegex = Regex(
            """(?i)\b(\d{2,3}(?:[.,]\d+)?)\s*(km/h|kmh|kph|mph|knots?|kts?|kt|n[oœ]euds?)\b"""
        )
        val candidates = genericRegex.findAll(text)
            .mapNotNull { m -> convertWind(m.groupValues[1], m.groupValues[2]) }
            .filter { it in 30.0..420.0 }
            .toList()
        return candidates.maxOrNull()
    }

    private fun convertWind(rawValue: String, rawUnit: String): Double? {
        val value = rawValue.replace(',', '.').toDoubleOrNull() ?: return null
        val unit = rawUnit.lowercase(Locale.ROOT)
        val kmh = when {
            unit.startsWith("km") || unit == "kph" -> value
            unit == "mph" -> value * 1.60934
            unit.startsWith("kt") || unit.startsWith("knot") || unit.startsWith("n") -> value * 1.852
            else -> return null
        }
        return kmh.takeIf { it in 30.0..420.0 }
    }

    // --- Helpers de lecture JSON Moshi ---

    private fun parseRootMap(rawJson: String): Map<String, Any?>? {
        if (rawJson.isBlank()) return null
        return runCatching { mapAdapter.fromJson(rawJson) }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun asMap(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun asListOfMaps(value: Any?): List<Map<String, Any?>> {
        val list = value as? List<*> ?: return emptyList()
        return list.mapNotNull { it as? Map<String, Any?> }
    }

    private fun asString(value: Any?): String? = value as? String

    private fun asStringListOrSingle(value: Any?): List<String> = when (value) {
        is String -> listOf(value)
        is List<*> -> value.filterIsInstance<String>()
        else -> emptyList()
    }

    private fun asDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }

    private fun asLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }

    private fun findParameterValue(params: List<Map<String, Any?>>, targetKey: String): String? {
        for (p in params) {
            val name = asString(p["valueName"]) ?: asString(p["name"]) ?: continue
            if (name.equals(targetKey, ignoreCase = true)) {
                return asString(p["value"])
            }
        }
        return null
    }

    private fun extractGeoJsonPoint(geometryObj: Any?, bboxObj: Any?): Pair<Double, Double>? {
        val geometry = asMap(geometryObj)
        val type = asString(geometry?.get("type"))
        val coords = geometry?.get("coordinates") as? List<*>
        if (type.equals("Point", ignoreCase = true) && coords != null && coords.size >= 2) {
            val lon = asDouble(coords[0])
            val lat = asDouble(coords[1])
            if (lat != null && lon != null) return lat to lon
        }
        val bbox = bboxObj as? List<*>
        if (bbox != null && bbox.size >= 4) {
            val minLon = asDouble(bbox[0])
            val minLat = asDouble(bbox[1])
            val maxLon = asDouble(bbox[2])
            val maxLat = asDouble(bbox[3])
            if (minLon != null && minLat != null && maxLon != null && maxLat != null) {
                return ((minLat + maxLat) / 2.0) to ((minLon + maxLon) / 2.0)
            }
        }
        return null
    }

    private fun extractGeoJsonDepth(geometryObj: Any?): Double? {
        val geometry = asMap(geometryObj) ?: return null
        val coords = geometry["coordinates"] as? List<*> ?: return null
        return if (coords.size >= 3) asDouble(coords[2]) else null
    }
}
