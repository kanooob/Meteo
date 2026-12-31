package com.example.wallpaper

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

/**
 * Détecte de façon légère et sans permission supplémentaire si le téléphone est en mode
 * Ne pas déranger / Sommeil (Zen / InterruptionFilter) ou en mode silencieux.
 *
 * Note Android : le mode Sommeil (Bien-être numérique / Pixel / Samsung Bedtime) active
 * un filtre d'interruption `PRIORITY`, `ALARMS` ou `NONE`. Aucune permission spéciale n'est requise
 * pour lire l'état courant.
 */
object SystemQuietModeDetector {

    fun isQuietModeActive(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndActive = try {
            val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        } catch (_: SecurityException) {
            false
        }
        if (dndActive) return true

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val silentActive = try {
            am?.ringerMode == AudioManager.RINGER_MODE_SILENT
        } catch (_: SecurityException) {
            false
        }
        return silentActive
    }
}
