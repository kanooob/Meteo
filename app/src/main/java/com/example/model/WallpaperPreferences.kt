package com.example.model

/**
 * Intensité des particules affichées sur le fond d'écran animé.
 */
enum class ParticleIntensity(val scale: Float, val labelFr: String) {
    LOW(0.55f, "Faible"),
    NORMAL(1.0f, "Normale"),
    HIGH(1.4f, "Intense")
}

/**
 * Mode d'affichage des éléments superposés sur le fond d'écran animé.
 */
enum class WallpaperOverlayMode(val labelFr: String, val descFr: String) {
    DEFAULT("Par défaut", "Respecte les options d'infos et d'alertes"),
    SEVERE_ALERTS_ONLY("Alertes graves", "Masque tout sauf les vigilances rouge et violette"),
    NONE("Scène pure", "Masque tous les textes et badges derrière vos icônes")
}

/**
 * Préférences dédiées au fond d'écran animé système (WallpaperService).
 */
data class WallpaperPreferences(
    /** Null = suit automatiquement la ville par défaut de l'application. */
    val cityIdOverride: String? = null,
    val animationsEnabled: Boolean = true,
    val showDiscreetInfo: Boolean = false,
    val showAlerts: Boolean = true,
    val showDisasterEffects: Boolean = true,
    val particleIntensity: ParticleIntensity = ParticleIntensity.NORMAL,
    // LOT 4 : Maintien en scène de nuit jusqu'à l'heure de lever choisie (désactivé par défaut)
    val holdNightUntilWake: Boolean = false,
    val wakeHourWeekday: Int = 7,
    val wakeMinuteWeekday: Int = 0,
    val wakeDifferentWeekend: Boolean = false,
    val wakeHourWeekend: Int = 9,
    val wakeMinuteWeekend: Int = 0,
    val applyNightHoldToApp: Boolean = false,
    /** Force la scène de nuit lorsque « Ne pas déranger » est actif. */
    val forceNightOnDnd: Boolean = false,
    /** Force la scène de nuit lorsque la sonnerie est en mode silencieux. */
    val forceNightOnSilent: Boolean = false,
    /** Force la scène de nuit lorsque le mode Sommeil / Bien-être numérique est détecté. */
    val forceNightOnBedtime: Boolean = false,
    // LOT 5 : Fond d'écran sans interface (par défaut : comportement actuel inchangé)
    val overlayMode: WallpaperOverlayMode = WallpaperOverlayMode.DEFAULT
) {
    val anyQuietNightTriggerEnabled: Boolean
        get() = forceNightOnDnd || forceNightOnSilent || forceNightOnBedtime

    fun wakeMinutesFor(isWeekend: Boolean): Int {
        val h = if (isWeekend && wakeDifferentWeekend) wakeHourWeekend else wakeHourWeekday
        val m = if (isWeekend && wakeDifferentWeekend) wakeMinuteWeekend else wakeMinuteWeekday
        return h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59)
    }

    companion object {
        fun formatTime(hour: Int, minute: Int): String =
            "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }
}
