package com.example

import com.example.data.remote.GeocodingResponseDto
import com.example.data.remote.OpenMeteoForecastDto
import com.example.data.remote.OpenMeteoMapper
import com.example.model.City
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoParsingTest {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun `parsing complet d une reponse forecast Open-Meteo`() {
        val sampleJson = """
            {
              "latitude": 43.2955,
              "longitude": -0.3685,
              "timezone": "Europe/Paris",
              "current": {
                "time": "2026-06-15T14:15",
                "temperature_2m": 22.4,
                "apparent_temperature": 21.8,
                "relative_humidity_2m": 58,
                "weather_code": 2,
                "wind_speed_10m": 14.2,
                "wind_direction_10m": 240.0,
                "wind_gusts_10m": 26.5,
                "pressure_msl": 1016.4,
                "is_day": 1
              },
              "hourly": {
                "time": [
                  "2026-06-15T13:00",
                  "2026-06-15T14:00",
                  "2026-06-15T15:00",
                  "2026-06-15T16:00"
                ],
                "temperature_2m": [21.0, 22.4, 23.1, 22.8],
                "weather_code": [1, 2, 2, 61],
                "precipitation_probability": [5, 10, 20, 65],
                "precipitation": [0.0, 0.0, 0.2, 1.4],
                "is_day": [1, 1, 1, 1]
              },
              "daily": {
                "time": ["2026-06-15", "2026-06-16"],
                "weather_code": [2, 61],
                "temperature_2m_max": [24.0, 19.5],
                "temperature_2m_min": [13.2, 12.1],
                "sunrise": ["2026-06-15T06:15", "2026-06-16T06:15"],
                "sunset": ["2026-06-15T21:45", "2026-06-16T21:45"],
                "uv_index_max": [7.2, 4.1],
                "precipitation_probability_max": [65, 80],
                "wind_speed_10m_max": [22.0, 28.5]
              }
            }
        """.trimIndent()

        val adapter = moshi.adapter(OpenMeteoForecastDto::class.java)
        val dto = adapter.fromJson(sampleJson)
        assertNotNull(dto)

        val snapshot = OpenMeteoMapper.toSnapshot(
            cityId = City.PAU_ID,
            dto = dto!!,
            fetchedAtEpochMillis = 1_750_000_000_000L
        )

        assertEquals("Europe/Paris", snapshot.timezone)
        assertEquals(22.4, snapshot.current.temperatureC, 0.01)
        assertEquals(2, snapshot.current.weatherCode)
        assertEquals(58, snapshot.current.relativeHumidity)
        assertEquals(1016.4, snapshot.current.pressureHpa, 0.01)
        assertTrue(snapshot.current.isDay)

        // L'heure 13:00 est filtrée car l'heure courante est 14:15 -> on démarre à 14:00
        assertEquals(3, snapshot.hourly.size)
        assertEquals("2026-06-15T14:00", snapshot.hourly.first().timeIso)
        assertEquals(65, snapshot.hourly.last().precipitationProbability)
        assertEquals(1.4, snapshot.hourly.last().precipitationMm, 0.01)

        assertEquals(2, snapshot.daily.size)
        assertEquals(24.0, snapshot.daily.first().tempMaxC, 0.01)
        assertEquals(13.2, snapshot.daily.first().tempMinC, 0.01)
        assertEquals("2026-06-15T06:15", snapshot.daily.first().sunriseIso)
        assertEquals(7.2, snapshot.daily.first().uvIndexMax, 0.01)
    }

    @Test
    fun `parsing d une reponse geocoding Open-Meteo`() {
        val sampleJson = """
            {
              "results": [
                {
                  "id": 2988358,
                  "name": "Pau",
                  "admin1": "Nouvelle-Aquitaine",
                  "country": "France",
                  "latitude": 43.295492,
                  "longitude": -0.368481
                }
              ]
            }
        """.trimIndent()

        val dto = moshi.adapter(GeocodingResponseDto::class.java).fromJson(sampleJson)
        assertNotNull(dto)
        val city = OpenMeteoMapper.toCity(dto!!.results!!.first())
        assertEquals("Pau", city.name)
        assertEquals("Nouvelle-Aquitaine, France", city.subtitle())
        assertEquals(43.295492, city.latitude, 0.0001)
        assertEquals(-0.368481, city.longitude, 0.0001)
    }

    @Test
    fun `parsing geocoding recupere admin2 et admin3 et migration douce des villes sauvegardees`() {
        val sampleJson = """
            {
              "results": [
                {
                  "id": 3030300,
                  "name": "Brest",
                  "admin1": "Bretagne",
                  "admin2": "Finistère",
                  "admin3": "Arrondissement de Brest",
                  "country": "France",
                  "latitude": 48.39039,
                  "longitude": -4.48607
                }
              ]
            }
        """.trimIndent()

        val dto = moshi.adapter(GeocodingResponseDto::class.java).fromJson(sampleJson)
        assertNotNull(dto)
        val brest = OpenMeteoMapper.toCity(dto!!.results!!.first())
        assertEquals("Brest", brest.name)
        assertEquals("Bretagne", brest.region)
        assertEquals("Finistère", brest.admin2)
        assertEquals("Arrondissement de Brest", brest.admin3)

        // Migration douce : un JSON sauvegardé en 0.4.0 sans admin2/admin3 reste lisible sans erreur
        val legacyCityJson = """
            {
              "id": "city_48.3904_-4.4861",
              "name": "Brest",
              "region": "Bretagne",
              "country": "France",
              "latitude": 48.3904,
              "longitude": -4.4861,
              "isCurrentLocation": false
            }
        """.trimIndent()
        val legacyCity = moshi.adapter(City::class.java).fromJson(legacyCityJson)
        assertNotNull(legacyCity)
        assertEquals("Brest", legacyCity!!.name)
        assertEquals("Bretagne", legacyCity.region)
        assertEquals(null, legacyCity.admin2)
        assertEquals(null, legacyCity.admin3)
    }
}
