package com.example.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Résultat du calcul de maintien en scène de nuit jusqu'à l'heure de lever choisie.
 */
data class NightHoldResult(
    val isHeldInNight: Boolean,
    /** 0f = entièrement nuit retenue, 1f = vraie lumière du jour / météo réelle. */
    val fadeToRealProgress: Float,
    /** Scène de nuit utilisée comme base pendant le maintien ou le fondu de sortie. */
    val nightScene: WeatherScene?
)

/**
 * Résout si le fond d'écran (ou l'app si activé) doit rester visuellement en scène de nuit
 * jusqu'à l'heure de lever choisie par l'utilisateur.
 *
 * Règles de sécurité et d'UX :
 * - Désactivé par défaut.
 * - La météo affichée (température, condition, icône) reste la vraie météo : seule la lumière
 *   de la scène est retenue en nuit.
 * - Les alertes graves (rouge / violette) ne sont JAMAIS masquées par la nuit retenue.
 * - Transition en fondu doux de 10 minutes à l'heure de lever.
 */
object NightHoldResolver {

    const val FADE_DURATION_MINUTES = 10

    fun resolve(
        realScene: WeatherScene,
        prefs: WallpaperPreferences,
        cityNow: ZonedDateTime,
        hasSevereAlert: Boolean
    ): NightHoldResult {
        if (!prefs.holdNightUntilWake || hasSevereAlert) {
            return NightHoldResult(isHeldInNight = false, fadeToRealProgress = 1f, nightScene = null)
        }
        if (realScene.timeOfDay == TimeOfDay.NIGHT) {
            return NightHoldResult(isHeldInNight = false, fadeToRealProgress = 1f, nightScene = null)
        }

        val isWeekend = cityNow.dayOfWeek == DayOfWeek.SATURDAY || cityNow.dayOfWeek == DayOfWeek.SUNDAY
        val wakeMinutes = prefs.wakeMinutesFor(isWeekend)
        val nowMinutes = cityNow.hour * 60 + cityNow.minute + cityNow.second / 60f

        // Nuit retenue uniquement si l'heure locale est avant l'heure de lever + fenêtre de fondu
        val fadeEnd = wakeMinutes + FADE_DURATION_MINUTES
        if (nowMinutes >= fadeEnd) {
            return NightHoldResult(isHeldInNight = false, fadeToRealProgress = 1f, nightScene = null)
        }

        val nightKind = when (realScene.kind) {
            SceneKind.CLEAR_DAY, SceneKind.CLEAR_DAWN_DUSK -> SceneKind.CLEAR_NIGHT
            else -> realScene.kind
        }
        val nightScene = realScene.copy(
            kind = nightKind,
            timeOfDay = TimeOfDay.NIGHT
        )

        return if (nowMinutes < wakeMinutes) {
            NightHoldResult(
                isHeldInNight = true,
                fadeToRealProgress = 0f,
                nightScene = nightScene
            )
        } else {
            val raw = ((nowMinutes - wakeMinutes) / FADE_DURATION_MINUTES.toFloat()).coerceIn(0f, 1f)
            // Courbe smoothstep pour une transition organique sans à-coup
            val smooth = raw * raw * (3f - 2f * raw)
            NightHoldResult(
                isHeldInNight = true,
                fadeToRealProgress = smooth,
                nightScene = nightScene
            )
        }
    }

    fun resolve(
        realScene: WeatherScene,
        prefs: WallpaperPreferences,
        epochMillis: Long,
        zoneId: ZoneId,
        activeAlerts: List<WeatherAlert>
    ): NightHoldResult {
        val hasSevere = activeAlerts.any {
            it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET
        }
        val cityNow = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return resolve(realScene, prefs, cityNow, hasSevere)
    }
}
