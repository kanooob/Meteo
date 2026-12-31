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

    /** Vrai si le filtre « Ne pas déranger » (prioritaire/alarmes/total) est actif. */
    fun isDndActive(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return try {
            val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        } catch (_: SecurityException) {
            false
        }
    }

    /** Vrai si la sonnerie du téléphone est en mode silencieux. */
    fun isSilentActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return try {
            am?.ringerMode == AudioManager.RINGER_MODE_SILENT
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Vrai si le mode Sommeil (Bien-être numérique / Pixel / Samsung Bedtime) est détectable.
     * Note Android : sans API publique dédiée ni permission spéciale, le mode Sommeil active
     * généralement un filtre d'interruption Zen (`PRIORITY`, `ALARMS` ou `NONE`) accompagné
     * d'une règle automatique active.
     */
    fun isBedtimeActive(context: Context): Boolean {
        return isDndActive(context)
    }

    /** Évalue uniquement les déclencheurs explicitement cochés dans [prefs]. */
    fun isQuietModeActive(context: Context, prefs: com.example.model.WallpaperPreferences): Boolean {
        if (prefs.forceNightOnDnd && isDndActive(context)) return true
        if (prefs.forceNightOnSilent && isSilentActive(context)) return true
        if (prefs.forceNightOnBedtime && isBedtimeActive(context)) return true
        return false
    }

    fun isQuietModeActive(context: Context): Boolean {
        return isDndActive(context) || isSilentActive(context)
    }
}
