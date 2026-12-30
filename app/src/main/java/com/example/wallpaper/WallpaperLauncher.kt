package com.example.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Ouvre directement l'aperçu système Android du fond d'écran animé Météo,
 * avec repli propre vers le sélecteur générique si le fabricant restreint l'intent.
 */
object WallpaperLauncher {

    fun openLiveWallpaperChooser(context: Context) {
        val component = ComponentName(context, MeteoWallpaperService::class.java)
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(directIntent)
        } catch (_: Exception) {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }
}
