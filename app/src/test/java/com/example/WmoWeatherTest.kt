package com.example

import com.example.model.WeatherCategory
import com.example.model.WmoWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WmoWeatherTest {

    @Test
    fun `traduction complete des codes WMO en francais`() {
        val expected = mapOf(
            0 to "Ciel dégagé",
            1 to "Peu nuageux",
            2 to "Partiellement nuageux",
            3 to "Couvert",
            45 to "Brouillard",
            48 to "Brouillard givrant",
            51 to "Bruine légère",
            53 to "Bruine modérée",
            55 to "Bruine dense",
            56 to "Bruine verglaçante légère",
            57 to "Bruine verglaçante dense",
            61 to "Pluie légère",
            63 to "Pluie modérée",
            65 to "Pluie forte",
            66 to "Pluie verglaçante légère",
            67 to "Pluie verglaçante forte",
            71 to "Neige légère",
            73 to "Neige modérée",
            75 to "Neige forte",
            77 to "Grains de neige",
            80 to "Averses légères",
            81 to "Averses modérées",
            82 to "Averses fortes",
            85 to "Averses de neige légères",
            86 to "Averses de neige fortes",
            95 to "Orage",
            96 to "Orage avec grêle légère",
            99 to "Orage avec grêle forte"
        )

        expected.forEach { (code, label) ->
            val info = WmoWeather.fromCode(code)
            assertEquals("Code $code", label, info.labelFr)
        }
    }

    @Test
    fun `categories et intensites coherent pour pluie averses et orage`() {
        assertEquals(WeatherCategory.CLEAR, WmoWeather.fromCode(0).category)
        assertEquals(WeatherCategory.RAIN, WmoWeather.fromCode(65).category)
        assertEquals(3, WmoWeather.fromCode(65).intensity)
        assertEquals(WeatherCategory.SHOWERS, WmoWeather.fromCode(82).category)
        assertEquals(3, WmoWeather.fromCode(82).intensity)
        assertEquals(WeatherCategory.THUNDERSTORM_HAIL, WmoWeather.fromCode(99).category)
        assertTrue(WmoWeather.fromCode(999).labelFr.isNotBlank())
    }

    @Test
    fun `directions cardinales du vent et niveaux UV`() {
        assertEquals("N", WmoWeather.windDirectionLabel(0.0))
        assertEquals("NE", WmoWeather.windDirectionLabel(45.0))
        assertEquals("E", WmoWeather.windDirectionLabel(90.0))
        assertEquals("SO", WmoWeather.windDirectionLabel(225.0))
        assertEquals("O", WmoWeather.windDirectionLabel(270.0))
        assertEquals("N", WmoWeather.windDirectionLabel(359.0))

        assertEquals("Faible", WmoWeather.uvLevelLabel(1.5))
        assertEquals("Modéré", WmoWeather.uvLevelLabel(4.0))
        assertEquals("Élevé", WmoWeather.uvLevelLabel(6.8))
        assertEquals("Très élevé", WmoWeather.uvLevelLabel(9.0))
        assertEquals("Extrême", WmoWeather.uvLevelLabel(12.0))
    }
}
