package com.example.widget

import android.content.Context

/**
 * Stockage léger (SharedPreferences) associant optionnellement un widget à une ville précise.
 * `null` = suit automatiquement la ville affichée sur le fond d'écran animé.
 */
object MeteoWidgetPrefs {
    private const val PREFS_NAME = "meteo_widget_prefs"
    private const val KEY_PREFIX = "widget_city_"
    private const val KEY_PALETTE_PREFIX = "widget_palette_"

    fun getCityIdOverride(context: Context, appWidgetId: Int): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("$KEY_PREFIX$appWidgetId", null)?.takeIf { it.isNotBlank() }
    }

    fun setCityIdOverride(context: Context, appWidgetId: Int, cityId: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (cityId.isNullOrBlank()) {
                remove("$KEY_PREFIX$appWidgetId")
            } else {
                putString("$KEY_PREFIX$appWidgetId", cityId)
            }
        }.apply()
    }

    fun isPaletteEnabled(context: Context, appWidgetId: Int): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("$KEY_PALETTE_PREFIX$appWidgetId", true)
    }

    fun setPaletteEnabled(context: Context, appWidgetId: Int, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("$KEY_PALETTE_PREFIX$appWidgetId", enabled).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("$KEY_PREFIX$appWidgetId")
            .remove("$KEY_PALETTE_PREFIX$appWidgetId")
            .apply()
    }
}
