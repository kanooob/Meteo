package com.example

import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherSceneSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WeatherSceneTest {

    private val sunrise = "2026-06-15T06:15"
    private val sunset = "2026-06-15T21:45"

    @Test
    fun `calcul du moment de la journee depuis lever et coucher`() {
        assertEquals(
            TimeOfDay.NIGHT,
            WeatherSceneSelector.computeTimeOfDay("2026-06-15T02:30", sunrise, sunset, false)
        )
        assertEquals(
            TimeOfDay.DAWN,
            WeatherSceneSelector.computeTimeOfDay("2026-06-15T06:00", sunrise, sunset, false)
        )
        assertEquals(
            TimeOfDay.DAY,
            WeatherSceneSelector.computeTimeOfDay("2026-06-15T14:00", sunrise, sunset, true)
        )
        assertEquals(
            TimeOfDay.DUSK,
            WeatherSceneSelector.computeTimeOfDay("2026-06-15T21:30", sunrise, sunset, true)
        )
        assertEquals(
            TimeOfDay.NIGHT,
            WeatherSceneSelector.computeTimeOfDay("2026-06-15T23:45", sunrise, sunset, false)
        )
    }

    @Test
    fun `selection de scene selon code WMO et moment`() {
        assertEquals(
            SceneKind.CLEAR_DAY,
            WeatherSceneSelector.selectScene(0, TimeOfDay.DAY).kind
        )
        assertEquals(
            SceneKind.CLEAR_NIGHT,
            WeatherSceneSelector.selectScene(0, TimeOfDay.NIGHT).kind
        )
        assertEquals(
            SceneKind.CLEAR_DAWN_DUSK,
            WeatherSceneSelector.selectScene(0, TimeOfDay.DAWN).kind
        )
        assertEquals(
            SceneKind.CLEAR_DAWN_DUSK,
            WeatherSceneSelector.selectScene(0, TimeOfDay.DUSK).kind
        )
        assertEquals(
            SceneKind.CLOUDY,
            WeatherSceneSelector.selectScene(3, TimeOfDay.DAY).kind
        )
        assertEquals(
            SceneKind.FOG,
            WeatherSceneSelector.selectScene(45, TimeOfDay.DAY).kind
        )
        assertEquals(
            SceneKind.RAIN,
            WeatherSceneSelector.selectScene(63, TimeOfDay.DAY).kind
        )
        assertEquals(
            SceneKind.HEAVY_SHOWERS,
            WeatherSceneSelector.selectScene(82, TimeOfDay.DAY).kind
        )
        assertEquals(
            SceneKind.SNOW,
            WeatherSceneSelector.selectScene(73, TimeOfDay.NIGHT).kind
        )
        assertEquals(
            SceneKind.THUNDERSTORM,
            WeatherSceneSelector.selectScene(95, TimeOfDay.NIGHT).kind
        )
        assertEquals(
            SceneKind.HAIL,
            WeatherSceneSelector.selectScene(99, TimeOfDay.DAY).kind
        )
    }

    @Test
    fun `cle de transition differe quand condition ou moment change`() {
        val day = WeatherSceneSelector.selectScene(0, TimeOfDay.DAY)
        val night = WeatherSceneSelector.selectScene(0, TimeOfDay.NIGHT)
        val rain = WeatherSceneSelector.selectScene(61, TimeOfDay.DAY)
        assertNotEquals(day.transitionKey, night.transitionKey)
        assertNotEquals(day.transitionKey, rain.transitionKey)
    }

    @Test
    fun `progression du soleil bornee entre 0 et 1`() {
        assertEquals(0f, WeatherSceneSelector.computeSunProgress("2026-06-15T04:00", sunrise, sunset), 0.001f)
        assertEquals(0.5f, WeatherSceneSelector.computeSunProgress("2026-06-15T14:00", sunrise, sunset), 0.01f)
        assertEquals(1f, WeatherSceneSelector.computeSunProgress("2026-06-15T23:00", sunrise, sunset), 0.001f)
    }
}
