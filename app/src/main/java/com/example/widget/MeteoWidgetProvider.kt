package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Base commune aux 3 tailles de widgets écran d'accueil Météo (compact, moyen, grand).
 */
abstract class BaseMeteoWidgetProvider(private val widgetSize: MeteoWidgetSize) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                for (id in appWidgetIds) {
                    val views = MeteoWidgetRenderer.buildRemoteViews(context, id, widgetSize)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { MeteoWidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }
}

class MeteoWidgetCompactProvider : BaseMeteoWidgetProvider(MeteoWidgetSize.COMPACT)
class MeteoWidgetMediumProvider : BaseMeteoWidgetProvider(MeteoWidgetSize.MEDIUM)
class MeteoWidgetLargeProvider : BaseMeteoWidgetProvider(MeteoWidgetSize.LARGE)

object MeteoWidgetUpdater {
    /** Retourne true si au moins un widget Météo est posé sur l'écran d'accueil. */
    fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val classes = listOf(
            MeteoWidgetCompactProvider::class.java,
            MeteoWidgetMediumProvider::class.java,
            MeteoWidgetLargeProvider::class.java
        )
        return classes.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }

    /** Rafraîchit tous les widgets Météo posés sur l'écran d'accueil. */
    suspend fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val targets = listOf(
            MeteoWidgetCompactProvider::class.java to MeteoWidgetSize.COMPACT,
            MeteoWidgetMediumProvider::class.java to MeteoWidgetSize.MEDIUM,
            MeteoWidgetLargeProvider::class.java to MeteoWidgetSize.LARGE
        )
        for ((clazz, size) in targets) {
            val ids = manager.getAppWidgetIds(ComponentName(context, clazz))
            for (id in ids) {
                runCatching {
                    val views = MeteoWidgetRenderer.buildRemoteViews(context, id, size)
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    suspend fun updateSingle(context: Context, appWidgetId: Int) {
        val manager = AppWidgetManager.getInstance(context)
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return
        val size = when (info.provider.className) {
            MeteoWidgetCompactProvider::class.java.name -> MeteoWidgetSize.COMPACT
            MeteoWidgetMediumProvider::class.java.name -> MeteoWidgetSize.MEDIUM
            MeteoWidgetLargeProvider::class.java.name -> MeteoWidgetSize.LARGE
            else -> MeteoWidgetSize.MEDIUM
        }
        val views = MeteoWidgetRenderer.buildRemoteViews(context, appWidgetId, size)
        manager.updateAppWidget(appWidgetId, views)
    }
}
