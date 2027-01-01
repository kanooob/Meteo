package com.example.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Origine du maintien en scène de nuit. */
enum class NightHoldTrigger {
    NONE,
    SCHEDULED_WAKE,
    QUIET_MODE,
    BOTH
}

/**
 * Résultat du calcul de maintien en scène de nuit jusqu'à l'heure de lever choisie
 * et/ou pendant le mode Sommeil / Ne pas déranger.
 */
data class NightHoldResult(
    val isHeldInNight: Boolean,
    /** 0f = entièrement nuit retenue, 1f = vraie lumière du jour / météo réelle. */
    val fadeToRealProgress: Float,
    /** Scène de nuit utilisée comme base pendant le maintien ou le fondu de sortie. */
    val nightScene: WeatherScene?,
    val trigger: NightHoldTrigger = NightHoldTrigger.NONE,
    /** Vrai pendant la fenêtre de transition chorégraphiée lune ↔ soleil. */
    val isTransitioning: Boolean = false,
    /** État exact de la transition céleste à injecter dans la scène rendue. */
    val celestialTransition: CelestialTransition? = null
)

/**
 * Résout si le fond d'écran (ou l'app si activé) doit rester visuellement en scène de nuit
 * jusqu'à l'heure de lever choisie par l'utilisateur et/ou quand le téléphone est en mode
 * Sommeil / Ne pas déranger / silencieux.
 *
 * Règles de sécurité et d'UX :
 * - Désactivé par défaut.
 * - La météo affichée (température, condition, icône) reste la vraie météo : seule la lumière
 *   de la scène est retenue en nuit.
 * - Les alertes graves (rouge / violette) ne sont JAMAIS masquées par la nuit retenue.
 * - Transition continue de 10 minutes autour du lever (coucher de lune avec halo sur la crête
 *   + lever de soleil de l'autre côté + teintes d'aube + effacement progressif des étoiles).
 * - Transition soignée également au démarrage de la nuit forcée en mode Sommeil / NpD.
 */
object NightHoldResolver {

    const val FADE_DURATION_MINUTES = 10
    const val FADE_DURATION_MS = FADE_DURATION_MINUTES * 60_000L
    /** Fondu doux lors de la coupure manuelle du mode Sommeil / NpD hors fenêtre de lever. */
    const val QUIET_EXIT_FADE_MS = 90_000L

    fun resolve(
        realScene: WeatherScene,
        prefs: WallpaperPreferences,
        cityNow: ZonedDateTime,
        hasSevereAlert: Boolean,
        isQuietModeActive: Boolean = false,
        quietModeChangedAtEpochMillis: Long? = null,
        quietModeWasActive: Boolean? = null,
        nowEpochMillis: Long? = null
    ): NightHoldResult {
        if (hasSevereAlert) {
            return noHold()
        }
        if (realScene.timeOfDay == TimeOfDay.NIGHT) {
            return noHold()
        }

        val isWeekend = cityNow.dayOfWeek == DayOfWeek.SATURDAY || cityNow.dayOfWeek == DayOfWeek.SUNDAY
        val wakeMinutes = prefs.wakeMinutesFor(isWeekend)
        val nowMinutes = cityNow.hour * 60 + cityNow.minute + cityNow.second / 60f

        val scheduledActive = prefs.holdNightUntilWake && nowMinutes < wakeMinutes + FADE_DURATION_MINUTES
        val scheduledProgress = when {
            !prefs.holdNightUntilWake -> 1f
            nowMinutes < wakeMinutes -> 0f
            nowMinutes < wakeMinutes + FADE_DURATION_MINUTES -> {
                val raw = ((nowMinutes - wakeMinutes) / FADE_DURATION_MINUTES.toFloat()).coerceIn(0f, 1f)
                smoothstep(raw)
            }
            else -> 1f
        }

        val quietActive = prefs.anyQuietNightTriggerEnabled && isQuietModeActive
        val quietEntryProgress = if (quietActive) {
            if (quietModeChangedAtEpochMillis != null && nowEpochMillis != null) {
                val elapsedMs = (nowEpochMillis - quietModeChangedAtEpochMillis).coerceAtLeast(0L)
                if (elapsedMs < FADE_DURATION_MS) {
                    1f - smoothstep((elapsedMs / FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f))
                } else {
                    0f
                }
            } else {
                0f
            }
        } else {
            1f
        }

        val quietExitTransitionActive = !quietActive &&
            prefs.anyQuietNightTriggerEnabled &&
            quietModeWasActive == true &&
            quietModeChangedAtEpochMillis != null &&
            nowEpochMillis != null &&
            (nowEpochMillis - quietModeChangedAtEpochMillis) in 0L until QUIET_EXIT_FADE_MS

        val quietExitProgress = if (quietExitTransitionActive && quietModeChangedAtEpochMillis != null && nowEpochMillis != null) {
            val elapsedMs = (nowEpochMillis - quietModeChangedAtEpochMillis).coerceAtLeast(0L)
            smoothstep((elapsedMs / QUIET_EXIT_FADE_MS.toFloat()).coerceIn(0f, 1f))
        } else {
            1f
        }

        val shouldHold = scheduledActive || quietActive || quietExitTransitionActive
        if (!shouldHold) {
            return noHold()
        }

        val effectiveProgress = minOf(scheduledProgress, quietEntryProgress, quietExitProgress).coerceIn(0f, 1f)
        val trigger = when {
            scheduledActive && quietActive -> NightHoldTrigger.BOTH
            quietActive -> NightHoldTrigger.QUIET_MODE
            scheduledActive -> NightHoldTrigger.SCHEDULED_WAKE
            quietExitTransitionActive -> NightHoldTrigger.QUIET_MODE
            else -> NightHoldTrigger.NONE
        }
        val isRising = when {
            quietActive && quietEntryProgress > 0f && quietEntryProgress < 1f && !scheduledActive -> false
            else -> true
        }
        val isTransitioning = effectiveProgress in 0.001f..0.999f
        val transition = CelestialTransition(
            progress = effectiveProgress,
            isRisingToDay = isRising,
            isForcedQuietMode = trigger == NightHoldTrigger.QUIET_MODE || trigger == NightHoldTrigger.BOTH
        )

        val nightScene = applyForcedNightStyle(
            realScene = realScene,
            style = prefs.forcedNightStyle,
            transition = transition
        )

        return NightHoldResult(
            isHeldInNight = true,
            fadeToRealProgress = effectiveProgress,
            nightScene = nightScene,
            trigger = trigger,
            isTransitioning = isTransitioning,
            celestialTransition = transition
        )
    }

    /**
     * Transforme la scène météo courante en scène nocturne selon le [style] choisi :
     * - [ForcedNightStyle.WEATHER_NIGHT] (défaut), [ForcedNightStyle.DEEP_DARK] et
     *   [ForcedNightStyle.SOFT_DEEP_BLUE] conservent TOUJOURS la vraie météo (pluie, neige,
     *   brouillard, orage, grêle, nuages, vent, lune réelle). Seule la lumière change.
     * - [ForcedNightStyle.CLEAR_STARRY_MOON] affiche une nuit claire étoilée avec lune réelle.
     */
    fun applyForcedNightStyle(
        realScene: WeatherScene,
        style: ForcedNightStyle,
        transition: CelestialTransition? = null
    ): WeatherScene {
        return when (style) {
            ForcedNightStyle.CLEAR_STARRY_MOON -> realScene.copy(
                kind = SceneKind.CLEAR_NIGHT,
                timeOfDay = TimeOfDay.NIGHT,
                cloudCoverage = realScene.cloudCoverage.coerceAtMost(0.18f),
                celestialTransition = transition,
                forcedNightStyle = style
            )
            ForcedNightStyle.WEATHER_NIGHT,
            ForcedNightStyle.DEEP_DARK,
            ForcedNightStyle.SOFT_DEEP_BLUE -> {
                val nightKind = when (realScene.kind) {
                    SceneKind.CLEAR_DAY, SceneKind.CLEAR_DAWN_DUSK -> SceneKind.CLEAR_NIGHT
                    else -> realScene.kind
                }
                realScene.copy(
                    kind = nightKind,
                    timeOfDay = TimeOfDay.NIGHT,
                    celestialTransition = transition,
                    forcedNightStyle = style
                )
            }
        }
    }

    fun resolve(
        realScene: WeatherScene,
        prefs: WallpaperPreferences,
        epochMillis: Long,
        zoneId: ZoneId,
        activeAlerts: List<WeatherAlert>,
        isQuietModeActive: Boolean = false,
        quietModeChangedAtEpochMillis: Long? = null,
        quietModeWasActive: Boolean? = null
    ): NightHoldResult {
        val hasSevere = activeAlerts.any {
            it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET
        }
        val cityNow = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return resolve(
            realScene = realScene,
            prefs = prefs,
            cityNow = cityNow,
            hasSevereAlert = hasSevere,
            isQuietModeActive = isQuietModeActive,
            quietModeChangedAtEpochMillis = quietModeChangedAtEpochMillis,
            quietModeWasActive = quietModeWasActive,
            nowEpochMillis = epochMillis
        )
    }

    /** Construit un [CelestialTransition] pour l'aperçu de la transition nuit ↔ aube dans les réglages. */
    fun previewTransition(progress: Float, isRisingToDay: Boolean = true): CelestialTransition =
        CelestialTransition(
            progress = progress.coerceIn(0f, 1f),
            isRisingToDay = isRisingToDay,
            isForcedQuietMode = false
        )

    private fun noHold() = NightHoldResult(
        isHeldInNight = false,
        fadeToRealProgress = 1f,
        nightScene = null,
        trigger = NightHoldTrigger.NONE,
        isTransitioning = false,
        celestialTransition = null
    )

    private fun smoothstep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
