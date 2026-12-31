package com.example

import com.example.data.remote.AlertsParsers
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertSource
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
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

    private fun buildMeteoAlarmNoPolygonJson(identifier: String, areaDesc: String, event: String = "Vent"): String = """
        {
          "warnings": [
            {
              "alert": {
                "identifier": "$identifier",
                "status": "Actual",
                "msgType": "Alert",
                "info": [
                  {
                    "language": "fr-FR",
                    "event": "$event",
                    "severity": "Severe",
                    "onset": "2026-06-15T10:00:00Z",
                    "expires": "2026-06-16T10:00:00Z",
                    "headline": "Vigilance orange $event",
                    "parameter": [
                      {"valueName": "awareness_level", "value": "3; orange; Severe"}
                    ],
                    "area": [
                      { "areaDesc": "$areaDesc" }
                    ]
                  }
                ]
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `matching MeteoAlarm sans polygone fonctionne pour Brest Lyon et Calais par departement`() {
        val brest = City(
            id = "brest",
            name = "Brest",
            region = "Bretagne",
            admin2 = "Finistère",
            country = "France",
            latitude = 48.3904,
            longitude = -4.4861
        )
        val lyon = City(
            id = "lyon",
            name = "Lyon",
            region = "Auvergne-Rhône-Alpes",
            admin2 = "Rhône",
            country = "France",
            latitude = 45.7640,
            longitude = 4.8357
        )
        val calais = City(
            id = "calais",
            name = "Calais",
            region = "Hauts-de-France",
            admin2 = "Pas-de-Calais",
            country = "France",
            latitude = 50.9513,
            longitude = 1.8587
        )
        val legacyCalais = calais.copy(admin2 = null)

        val finistereJson = buildMeteoAlarmNoPolygonJson("FR-29", "Finistère")
        val rhoneJson = buildMeteoAlarmNoPolygonJson("FR-69", "Rhône")
        val pasDeCalaisJson = buildMeteoAlarmNoPolygonJson("FR-62", "Pas-de-Calais")

        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(finistereJson, brest, nowMs, nowMs).size)
        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(rhoneJson, lyon, nowMs, nowMs).size)
        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(pasDeCalaisJson, calais, nowMs, nowMs).size)
        // Migration douce : Calais sauvegardé sans admin2 continue de matcher
        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(pasDeCalaisJson, legacyCalais, nowMs, nowMs).size)

        // Une ville hors département en alerte ne doit jamais matcher
        assertTrue(AlertsParsers.parseMeteoAlarmJson(finistereJson, lyon, nowMs, nowMs).isEmpty())
        assertTrue(AlertsParsers.parseMeteoAlarmJson(rhoneJson, brest, nowMs, nowMs).isEmpty())
        assertTrue(AlertsParsers.parseMeteoAlarmJson(pasDeCalaisJson, brest, nowMs, nowMs).isEmpty())
        assertTrue(AlertsParsers.parseMeteoAlarmJson(finistereJson, calais, nowMs, nowMs).isEmpty())
    }

    @Test
    fun `matching MeteoAlarm gere accents tirets apostrophes prefixes et autres pays sans flou`() {
        val saintBrieuc = City(
            id = "sb",
            name = "Saint-Brieuc",
            region = "Bretagne",
            admin2 = "Côtes-d'Armor",
            country = "France",
            latitude = 48.5141,
            longitude = -2.7658
        )
        val gap = City(
            id = "gap",
            name = "Gap",
            region = "Provence-Alpes-Côte d'Azur",
            admin2 = "Hautes Alpes",
            country = "France",
            latitude = 44.5596,
            longitude = 6.0798
        )
        val brestPrefix = City(
            id = "brest_pref",
            name = "Brest",
            region = "Bretagne",
            admin2 = "Département du Finistère",
            country = "France",
            latitude = 48.3904,
            longitude = -4.4861
        )
        val alpesOnly = City(
            id = "alpes",
            name = "ZoneTest",
            region = "Alpes",
            admin2 = "Savoie",
            country = "France",
            latitude = 45.5,
            longitude = 6.0
        )

        val cotesArmorAlert = buildMeteoAlarmNoPolygonJson("FR-22", "cotes d'armor")
        val hautesAlpesAlert = buildMeteoAlarmNoPolygonJson("FR-05", "Hautes-Alpes")
        val finistereAlert = buildMeteoAlarmNoPolygonJson("FR-29", "Finistère")
        val hauteSavoieAlert = buildMeteoAlarmNoPolygonJson("FR-74", "Haute-Savoie")
        val corseDuSudAlert = buildMeteoAlarmNoPolygonJson("FR-2A", "Corse-du-Sud")

        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(cotesArmorAlert, saintBrieuc, nowMs, nowMs).size)
        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(hautesAlpesAlert, gap, nowMs, nowMs).size)
        assertEquals(1, AlertsParsers.parseMeteoAlarmJson(finistereAlert, brestPrefix, nowMs, nowMs).size)

        // Pas de correspondance floue (sous-chaîne partielle)
        assertTrue(AlertsParsers.parseMeteoAlarmJson(hautesAlpesAlert, alpesOnly, nowMs, nowMs).isEmpty())
        assertTrue(AlertsParsers.parseMeteoAlarmJson(hauteSavoieAlert, alpesOnly, nowMs, nowMs).isEmpty())

        val corseCity = City(
            id = "corse_city",
            name = "Bastia",
            region = "Corse",
            admin2 = "Haute-Corse",
            country = "France",
            latitude = 42.6973,
            longitude = 9.4509
        )
        assertTrue(AlertsParsers.parseMeteoAlarmJson(corseDuSudAlert, corseCity, nowMs, nowMs).isEmpty())

        // Autres pays MeteoAlarm : correspondance exacte sur admin1, admin2 ou admin3
        val munich = City(
            id = "de_munich",
            name = "Garching",
            region = "Bavaria",
            admin2 = "Upper Bavaria",
            admin3 = "Landkreis München",
            country = "Germany",
            latitude = 48.2489,
            longitude = 11.6510
        )
        assertEquals(
            1,
            AlertsParsers.parseMeteoAlarmJson(
                buildMeteoAlarmNoPolygonJson("DE-1", "Bavaria"), munich, nowMs, nowMs
            ).size
        )
        assertEquals(
            1,
            AlertsParsers.parseMeteoAlarmJson(
                buildMeteoAlarmNoPolygonJson("DE-2", "Upper Bavaria"), munich, nowMs, nowMs
            ).size
        )
        assertEquals(
            1,
            AlertsParsers.parseMeteoAlarmJson(
                buildMeteoAlarmNoPolygonJson("DE-3", "Landkreis Munchen"), munich, nowMs, nowMs
            ).size
        )
        assertTrue(
            AlertsParsers.parseMeteoAlarmJson(
                buildMeteoAlarmNoPolygonJson("DE-4", "Lower Bavaria"), munich, nowMs, nowMs
            ).isEmpty()
        )
    }

    @Test
    fun `mode demo genere les 14 types et 3 niveaux et ne remplace jamais une vraie alerte`() {
        assertEquals(14, DemoAlertFactory.SUPPORTED_PHENOMENA.size)
        assertTrue(DemoAlertFactory.SUPPORTED_PHENOMENA.any { it.phenomenon == AlertPhenomenon.AVALANCHE })
        assertTrue(DemoAlertFactory.SUPPORTED_PHENOMENA.any { it.phenomenon == AlertPhenomenon.HAIL })
        assertEquals(
            listOf(AlertSeverity.YELLOW, AlertSeverity.ORANGE, AlertSeverity.RED),
            DemoAlertFactory.SUPPORTED_SEVERITIES
        )

        for (option in DemoAlertFactory.SUPPORTED_PHENOMENA) {
            for (severity in DemoAlertFactory.SUPPORTED_SEVERITIES) {
                val demo = DemoAlertFactory.build(
                    config = DemoDisasterConfig(option.phenomenon, severity),
                    cityName = "Brest",
                    nowEpochMillis = nowMs
                )
                assertTrue(demo.isDemo)
                assertEquals(AlertSource.DEMO, demo.source)
                assertEquals(option.phenomenon, demo.phenomenon)
                assertEquals(severity, demo.severity)
                assertTrue(demo.title.contains("Démo"))
                assertNull(demo.sourceUrl)

                // Sans vraie alerte, la scène affiche la démo si les effets sont activés
                val overlay = DisasterOverlay.fromAlerts(listOf(demo), enabled = true)
                assertEquals(option.phenomenon, overlay?.phenomenon)
                assertEquals(severity, overlay?.severity)
                assertNull(DisasterOverlay.fromAlerts(listOf(demo), enabled = false))
            }
        }

        // Avec une vraie alerte active, la vraie reste toujours en premier (bandeau et scène)
        val realYellow = WeatherAlert(
            id = "real_1",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vigilance jaune vent",
            summary = "Vent fort",
            area = "Finistère",
            startsAtEpochMillis = nowMs - 1000L,
            endsAtEpochMillis = nowMs + 3600_000L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = nowMs
        )
        val demoRed = DemoAlertFactory.build(
            config = DemoDisasterConfig(AlertPhenomenon.TORNADO, AlertSeverity.RED),
            cityName = "Brest",
            nowEpochMillis = nowMs
        )

        val merged = AlertUtils.mergeWithDemo(listOf(realYellow), demoRed)
        assertEquals(2, merged.size)
        assertEquals("real_1", merged.first().id)
        assertTrue(merged.last().isDemo)

        val overlay = DisasterOverlay.fromAlerts(merged, enabled = true)
        assertEquals(AlertPhenomenon.HIGH_WIND, overlay?.phenomenon)
        assertEquals(AlertSeverity.YELLOW, overlay?.severity)
    }

    @Test
    fun `extraction du vent soutenu GDACS et NWS sans inventer de valeur`() {
        val gdacsJson = """
            {
              "features": [
                {
                  "geometry": {"type": "Point", "coordinates": [-80.1, 25.8]},
                  "properties": {
                    "eventtype": "TC",
                    "eventid": "9001",
                    "alertlevel": "Red",
                    "name": "Hurricane Alpha",
                    "country": "USA",
                    "fromdate": "2026-06-14T12:00:00Z",
                    "todate": "2026-06-16T12:00:00Z",
                    "severitydata": {"severity": 195, "severityunit": "km/h"}
                  }
                }
              ]
            }
        """.trimIndent()
        val miami = City(
            id = "miami", name = "Miami", region = "FL", country = "USA",
            latitude = 25.7617, longitude = -80.1918
        )
        val gdacs = AlertsParsers.parseGdacsJson(gdacsJson, miami, nowMs, nowMs)
        assertEquals(1, gdacs.size)
        assertEquals(195.0, gdacs.first().sustainedWindKmh ?: 0.0, 0.1)

        // Conversion mph -> km/h
        val mphWind = AlertsParsers.extractSustainedWindKmh("Maximum sustained winds near 120 mph.")
        assertEquals(193.1, mphWind ?: 0.0, 0.5)

        // Conversion knots -> km/h
        val ktWind = AlertsParsers.extractSustainedWindKmh("Winds of 100 knots reported near the eyewall.")
        assertEquals(185.2, ktWind ?: 0.0, 0.5)

        // Aucune vitesse mentionnée -> null (jamais d'invention)
        assertNull(AlertsParsers.extractSustainedWindKmh("Severe thunderstorm alert in effect."))
    }

    @Test
    fun `deux alertes actives dont avalanche conservent les deux et choisissent la plus grave en scene`() {
        val windYellow = WeatherAlert(
            id = "wind_y",
            phenomenon = AlertPhenomenon.HIGH_WIND,
            severity = AlertSeverity.YELLOW,
            title = "Vigilance jaune vent",
            summary = "Rafales soutenues",
            area = "Pyrénées-Atlantiques",
            startsAtEpochMillis = nowMs - 60_000L,
            endsAtEpochMillis = nowMs + 3600_000L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = nowMs
        )
        val avalancheRed = WeatherAlert(
            id = "av_r",
            phenomenon = AlertPhenomenon.AVALANCHE,
            severity = AlertSeverity.RED,
            title = "Vigilance rouge avalanche",
            summary = "Risque très fort d'avalanches",
            area = "Pyrénées-Atlantiques",
            startsAtEpochMillis = nowMs - 30_000L,
            endsAtEpochMillis = nowMs + 7200_000L,
            source = AlertSource.METEO_ALARM,
            fetchedAtEpochMillis = nowMs
        )

        val sorted = AlertUtils.filterAndSort(listOf(windYellow, avalancheRed), nowMs)
        assertEquals(2, sorted.size)
        assertEquals(AlertPhenomenon.AVALANCHE, sorted[0].phenomenon)
        assertEquals(AlertPhenomenon.HIGH_WIND, sorted[1].phenomenon)

        val overlay = DisasterOverlay.fromAlerts(sorted, enabled = true)
        assertEquals(AlertPhenomenon.AVALANCHE, overlay?.phenomenon)
        assertEquals(AlertSeverity.RED, overlay?.severity)
    }
}
