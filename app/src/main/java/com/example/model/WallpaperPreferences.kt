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
 * Préférences dédiées au fond d'écran animé système (WallpaperService).
 */
data class WallpaperPreferences(
    /** Null = suit automatiquement la ville par défaut de l'application. */
    val cityIdOverride: String? = null,
    val animationsEnabled: Boolean = true,
    val showDiscreetInfo: Boolean = false,
    val showAlerts: Boolean = true,
    val showDisasterEffects: Boolean = true,
    val particleIntensity: ParticleIntensity = ParticleIntensity.NORMAL
)
