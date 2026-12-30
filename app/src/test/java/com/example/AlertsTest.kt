package com.example

import com.example.data.remote.AlertsParsers
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.DisasterOverlay
import com.example.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AlertsTest {

    private val pau = City.DEFAULT_PAU // 43.295492, -0.368481
    private val tokyo = City(
        id = "city_tokyo",
        name = "Tokyo",
        region = "Tokyo",
        country = "Japan",
        latitude = 35.6762,
        longitude = 139.6503
    )
    private val nowMs = Instant.parse("2026-06-15T12:00:00Z").toEpochMilli()

    @Test
    fun `parsing MeteoAlarm avec polygone et filtrage par zone et expiration`() {
        val sampleJson = """
            {
              "warnings": [
                {
                  "alert": {
                    "identifier": "FR-64-ORANGE-1",
                    "status": "Actual",
                    "msgType": "Alert",
                    "info": [
                      {
                        "language": "en-GB",
                        "event": "Thunderstorms",
                        "severity": "Severe",
                        "onset": "2026-06-15T10:00:00Z",
                        "expires": "2026-06-15T22:00:00Z",
                        "headline": "Orange warning for thunderstorms",
                        "description": "English description",
                        "parameter": [
                          {"valueName": "awareness_type", "value": "3; Thunderstorm"},
                          {"valueName": "awareness_level", "value": "3; orange; Severe"}
                        ],
                        "area": [
                          {
                            "areaDesc": "Pyrénées-Atlantiques",
                            "polygon": "42.5,-2.0 42.5,0.5 44.0,0.5 44.0,-2.0 42.5,-2.0"
                          }
                        ]
                      },
                      {
                        "language": "fr-FR",
                        "event": "Orages",
                        "severity": "Severe",
                        "onset": "2026-06-15T10:00:00Z",
                        "expires": "2026-06-15T22:00:00Z",
                        "headline": "Vigilance orange orages",
                        "description": "Orages localement forts attendus sur le Béarn.",
                        "instruction": "Évitez les sorties en montagne.",
                        "web": "https://vigilance.meteofrance.fr/",
                        "parameter": [
                          {"valueName": "awareness_type", "value": "3; Thunderstorm"},
                          {"valueName": "awareness_level", "value": "3; orange; Severe"}
                        ],
                        "area": [
                          {
                            "areaDesc": "Pyrénées-Atlantiques",
                            "polygon": "42.5,-2.0 42.5,0.5 44.0,0.5 44.0,-2.0 42.5,-2.0"
                          }
                        ]
                      }
                    ]
                  }
                },
                {
                  "alert": {
                    "identifier": "FR-EXPIRED-1",
                    "status": "Actual",
                    "msgType": "Alert",
                    "info": [
                      {
                        "language": "fr-FR",
                        "event": "Vent",
                        "severity": "Moderate",
                        "onset": "2026-06-14T08:00:00Z",
                        "expires": "2026-06-15T11:00:00Z",
                        "area": [{"areaDesc": "Pau"}]
                      }
                    ]
                  }
                },
                {
                  "alert": {
                    "identifier": "FR-CORSE-FAR",
                    "status": "Actual",
                    "msgType": "Alert",
                    "info": [
                      {
                        "language": "fr-FR",
                        "event": "Canicule",
                        "severity": "Extreme",
                        "onset": "2026-06-15T08:00:00Z",
                        "expires": "2026-06-16T08:00:00Z",
                        "parameter": [{"valueName": "awareness_level", "value": "4; red; Extreme"}],
                        "area": [
                          {
                            "areaDesc": "Corse-du-Sud",
                            "polygon": "41.3,8.5 41.3,9.6 42.4,9.6 42.4,8.5 41.3,8.5"
                          }
                        ]
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val alerts = AlertsParsers.parseMeteoAlarmJson(sampleJson, pau, nowMs, nowMs)
        assertEquals(1, alerts.size)
        val alert = alerts.first()
        assertEquals(AlertSource.METEO_ALARM, alert.source)
        assertEquals(AlertPhenomenon.SEVERE_THUNDERSTORM, alert.phenomenon)
        assertEquals(AlertSeverity.ORANGE, alert.severity)
        assertEquals("Vigilance orange orages", alert.title)
        assertEquals("Pyrénées-Atlantiques", alert.area)
        assertEquals("Évitez les sorties en montagne.", alert.instruction)
    }

    @Test
    fun `parsing NWS filtre alertes expirees et annulations`() {
        val sampleJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "id": "https://api.weather.gov/alerts/NWS-1",
                  "properties": {
                    "@id": "https://api.weather.gov/alerts/NWS-1",
                    "id": "NWS-1",
                    "status": "Actual",
                    "messageType": "Alert",
                    "event": "Tornado Warning",
                    "severity": "Extreme",
                    "areaDesc": "Dallas County, TX",
                    "onset": "2026-06-15T11:45:00Z",
                    "expires": "2026-06-15T13:00:00Z",
                    "headline": "Tornado Warning issued for Dallas County",
                    "description": "Radar indicated rotation."
                  }
                },
                {
                  "id": "https://api.weather.gov/alerts/NWS-2",
                  "properties": {
                    "id": "NWS-2",
                    "status": "Actual",
                    "messageType": "Cancel",
                    "event": "Flash Flood Warning",
                    "severity": "Severe",
                    "areaDesc": "Dallas County, TX",
                    "onset": "2026-06-15T10:00:00Z",
                    "expires": "2026-06-15T18:00:00Z"
                  }
                }
              ]
            }
        """.trimIndent()

        val alerts = AlertsParsers.parseNwsJson(sampleJson, nowMs, nowMs)
        assertEquals(1, alerts.size)
        assertEquals(AlertPhenomenon.TORNADO, alerts.first().phenomenon)
        assertEquals(AlertSeverity.RED, alerts.first().severity)
        assertEquals(AlertSource.NWS, alerts.first().source)
    }

    @Test
    fun `parsing GDACS filtre par distance raisonnable`() {
        val sampleJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": {"type": "Point", "coordinates": [140.0, 35.8]},
                  "properties": {
                    "eventid": 1001,
                    "eventtype": "EQ",
                    "alertlevel": "Orange",
                    "name": "Earthquake in Japan",
                    "country": "Japan",
                    "fromdate": "2026-06-15T09:00:00",
                    "todate": "2026-06-15T11:00:00",
                    "description": "Earthquake M 6.1 near Tokyo",
                    "url": {"report": "https://www.gdacs.org/report.aspx?eventid=1001&eventtype=EQ"}
                  }
                },
                {
                  "type": "Feature",
                  "geometry": {"type": "Point", "coordinates": [-70.0, -33.0]},
                  "properties": {
                    "eventid": 1002,
                    "eventtype": "EQ",
                    "alertlevel": "Red",
                    "name": "Earthquake in Chile",
                    "country": "Chile",
                    "fromdate": "2026-06-15T09:00:00",
                    "todate": "2026-06-15T11:00:00"
                  }
                }
              ]
            }
        """.trimIndent()

        val alerts = AlertsParsers.parseGdacsJson(sampleJson, tokyo, nowMs, nowMs)
        assertEquals(1, alerts.size)
        assertEquals("Earthquake in Japan", alerts.first().title)
        assertEquals(AlertSeverity.ORANGE, alerts.first().severity)
        assertTrue((alerts.first().distanceKm ?: 9999.0) < 60.0)
    }

    @Test
    fun `parsing USGS et deduplication avec GDACS conservent la plus detaillee et les deux sources`() {
        val eqTimeMs = Instant.parse("2026-06-15T09:05:00Z").toEpochMilli()
        val usgsJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "id": "us7000abc",
                  "geometry": {"type": "Point", "coordinates": [140.05, 35.82, 24.0]},
                  "properties": {
                    "mag": 6.1,
                    "place": "38 km ENE of Tokyo, Japan",
                    "time": $eqTimeMs,
                    "tsunami": 0,
                    "alert": "orange",
                    "url": "https://earthquake.usgs.gov/earthquakes/eventpage/us7000abc/executive"
                  }
                }
              ]
            }
        """.trimIndent()

        val gdacsAlert = WeatherAlert(
            id = "gdacs_EQ_1001",
            phenomenon = AlertPhenomenon.EARTHQUAKE,
            severity = AlertSeverity.YELLOW,
            title = "Earthquake in Japan",
            summary = "Séisme (GDACS Vert)",
            area = "Japan",
            startsAtEpochMillis = eqTimeMs - 120_000L,
            endsAtEpochMillis = nowMs + 86_400_000L,
            source = AlertSource.GDACS,
            fetchedAtEpochMillis = nowMs,
            eventLat = 35.80,
            eventLon = 140.00
        )

        val usgsAlerts = AlertsParsers.parseUsgsJson(usgsJson, tokyo, nowMs, nowMs)
        assertEquals(1, usgsAlerts.size)
        assertEquals(6.1, usgsAlerts.first().magnitude ?: 0.0, 0.01)

        val merged = AlertUtils.filterAndSort(usgsAlerts + gdacsAlert, nowMs)
        assertEquals(1, merged.size)
        val combined = merged.first()
        assertEquals(AlertSeverity.ORANGE, combined.severity)
        assertTrue(combined.allSourcesLabel().contains("USGS"))
        assertTrue(combined.allSourcesLabel().contains("GDACS"))
    }

    @Test
    fun `tri par gravite decroissante puis debut croissant`() {
        val yellowEarly = WeatherAlert(
            id = "y1",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vent",
            summary = "Vent fort",
            area = "Pau",
            startsAtEpochMillis = nowMs - 3600_000L,
            endsAtEpochMillis = nowMs + 3600_000L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = nowMs
        )
        val redLate = yellowEarly.copy(id = "r2", severity = AlertSeverity.RED, startsAtEpochMillis = nowMs + 600_000L)
        val redEarly = yellowEarly.copy(id = "r1", severity = AlertSeverity.RED, startsAtEpochMillis = nowMs - 600_000L)
        val violet = yellowEarly.copy(id = "v1", severity = AlertSeverity.VIOLET, startsAtEpochMillis = nowMs + 1200_000L)
        val expired = yellowEarly.copy(id = "exp", severity = AlertSeverity.VIOLET, endsAtEpochMillis = nowMs - 1000L)

        val sorted = AlertUtils.filterAndSort(listOf(yellowEarly, redLate, expired, violet, redEarly), nowMs)
        assertEquals(listOf("v1", "r1", "r2", "y1"), sorted.map { it.id })
    }

    @Test
    fun `parsing ReliefWeb filtre par pays, statut actif et date recente`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "51901",
                  "fields": {
                    "name": "Japan: Floods - Jun 2026",
                    "status": "alert",
                    "description": "<p>Heavy monsoon rainfall caused local flooding.</p>",
                    "url_alias": "https://reliefweb.int/disaster/fl-2026-000101-jpn",
                    "date": {
                      "event": "2026-06-12T00:00:00+00:00"
                    },
                    "primary_country": {"name": "Japan", "iso3": "JPN"},
                    "country": [{"name": "Japan", "iso3": "JPN"}],
                    "type": [{"name": "Flood", "code": "FL"}]
                  }
                },
                {
                  "id": "51902",
                  "fields": {
                    "name": "Japan: Old Flood - Jan 2026",
                    "status": "ongoing",
                    "date": {"event": "2026-01-10T00:00:00+00:00"},
                    "primary_country": {"name": "Japan", "iso3": "JPN"},
                    "type": [{"name": "Flood", "code": "FL"}]
                  }
                },
                {
                  "id": "51903",
                  "fields": {
                    "name": "Japan: Past Cyclone",
                    "status": "past",
                    "date": {"event": "2026-06-14T00:00:00+00:00"},
                    "primary_country": {"name": "Japan", "iso3": "JPN"},
                    "type": [{"name": "Tropical Cyclone", "code": "TC"}]
                  }
                },
                {
                  "id": "51904",
                  "fields": {
                    "name": "Brazil: Floods - Jun 2026",
                    "status": "alert",
                    "date": {"event": "2026-06-14T00:00:00+00:00"},
                    "primary_country": {"name": "Brazil", "iso3": "BRA"},
                    "type": [{"name": "Flood", "code": "FL"}]
                  }
                }
              ]
            }
        """.trimIndent()

        // Vérifie aussi l'alias français « Japon » -> « Japan »
        val tokyoFr = tokyo.copy(country = "Japon")
        val alerts = AlertsParsers.parseReliefWebJson(sampleJson, tokyoFr, nowMs, nowMs)
        assertEquals(1, alerts.size)
        val alert = alerts.first()
        assertEquals(AlertSource.RELIEFWEB, alert.source)
        assertEquals(AlertPhenomenon.FLOOD, alert.phenomenon)
        assertEquals(AlertSeverity.ORANGE, alert.severity)
        assertTrue(alert.summary.contains("12/06/2026"))
        assertEquals("Heavy monsoon rainfall caused local flooding.", alert.officialDescription)

        // Déduplication avec une alerte GDACS du même pays et phénomène
        val gdacsFlood = WeatherAlert(
            id = "gdacs_FL_99",
            phenomenon = AlertPhenomenon.FLOOD,
            severity = AlertSeverity.RED,
            title = "Flood in Japan",
            summary = "Inondation (GDACS Rouge)",
            area = "Japan",
            startsAtEpochMillis = Instant.parse("2026-06-13T00:00:00Z").toEpochMilli(),
            endsAtEpochMillis = nowMs + 86_400_000L,
            source = AlertSource.GDACS,
            fetchedAtEpochMillis = nowMs
        )
        val merged = AlertUtils.filterAndSort(alerts + gdacsFlood, nowMs)
        assertEquals(1, merged.size)
        assertEquals(AlertSeverity.RED, merged.first().severity)
        assertTrue(merged.first().allSourcesLabel().contains("ReliefWeb"))
        assertTrue(merged.first().allSourcesLabel().contains("GDACS"))
    }

    @Test
    fun `selection DisasterOverlay respecte le reglage et la gravite`() {
        val floodYellow = WeatherAlert(
            id = "f1",
            phenomenon = AlertPhenomenon.FLOOD,
            severity = AlertSeverity.YELLOW,
            title = "Crues",
            summary = "Inondation jaune",
            area = "Pau",
            startsAtEpochMillis = nowMs - 3600_000L,
            endsAtEpochMillis = nowMs + 3600_000L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = nowMs
        )
        val quakeRed = floodYellow.copy(id = "q1", phenomenon = AlertPhenomenon.EARTHQUAKE, severity = AlertSeverity.RED)

        assertNull(DisasterOverlay.fromAlerts(listOf(quakeRed, floodYellow), enabled = false))
        assertNull(DisasterOverlay.fromAlerts(emptyList(), enabled = true))

        val yellowOverlay = DisasterOverlay.fromAlerts(listOf(floodYellow), enabled = true)
        val redOverlay = DisasterOverlay.fromAlerts(listOf(quakeRed, floodYellow), enabled = true)
        assertEquals(AlertPhenomenon.EARTHQUAKE, redOverlay?.phenomenon)
        assertTrue((redOverlay?.intensityFactor ?: 0f) > (yellowOverlay?.intensityFactor ?: 1f))
    }
}
