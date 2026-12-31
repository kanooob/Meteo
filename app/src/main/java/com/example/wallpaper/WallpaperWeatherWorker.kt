package com.example.wallpaper

import android.app.WallpaperManager
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.AlertsClient
import com.example.data.remote.OpenMeteoClient
import com.example.data.remote.OpenMeteoMapper
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Tâche périodique différée (WorkManager) rafraîchissant la météo et les alertes de la ville
 * du fond d'écran toutes les 30 minutes. Réutilise le cache local de l'app s'il est encore
 * récent (< 20 min) afin d'économiser batterie et données mobiles.
 */
class WallpaperWeatherWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // S'auto-annule seulement si ni le fond d'écran animé ni aucun widget Météo n'est actif
        val activeWallpaper = runCatching {
            WallpaperManager.getInstance(applicationContext).wallpaperInfo
        }.getOrNull()
        val hasWidget = com.example.widget.MeteoWidgetUpdater.hasAnyWidget(applicationContext)
        val wallpaperIsMeteo = activeWallpaper == null || activeWallpaper.serviceName == MeteoWallpaperService::class.java.name
        if (!wallpaperIsMeteo && !hasWidget) {
            cancel(applicationContext)
            return Result.success()
        }

        val client = OpenMeteoClient()
        val store = LocalMeteoStore(applicationContext, client.moshi)
        val targetCity = store.resolveWallpaperCity()

        // Réutilise le cache local de l'app s'il a moins de 20 minutes
        val cached = store.readSnapshot(targetCity.id)
        val cachedAlerts = store.readAlertsCache(targetCity.id)
        val now = System.currentTimeMillis()
        val weatherFresh = cached != null && (now - cached.fetchedAtEpochMillis) < FRESH_CACHE_MAX_AGE_MS
        val alertsFresh = cachedAlerts != null && (now - cachedAlerts.fetchedAtEpochMillis) < FRESH_CACHE_MAX_AGE_MS
        if (weatherFresh && alertsFresh) {
            if (hasWidget) {
                runCatching { com.example.widget.MeteoWidgetUpdater.updateAll(applicationContext) }
            }
            return Result.success()
        }

        val alertsClient = AlertsClient()
        var effectiveCity = targetCity
        var weatherOk = weatherFresh
        var alertsOk = alertsFresh

        if (effectiveCity.admin2.isNullOrBlank() && !effectiveCity.isCurrentLocation) {
            runCatching {
                val repo = com.example.data.repository.WeatherRepository(client, store, alertsClient)
                val enriched = repo.enrichCityAdminIfMissing(effectiveCity)
                if (enriched != effectiveCity) {
                    val savedCities = store.citiesFlow.first()
                    val updatedCities = savedCities.map { if (it.id == enriched.id) enriched else it }
                    store.saveCities(updatedCities)
                    effectiveCity = enriched
                }
            }
        }

        if (!weatherFresh) {
            runCatching {
                val (dto, airQuality) = coroutineScope {
                    val forecastDeferred = async {
                        client.forecastApi.getForecast(
                            latitude = effectiveCity.latitude,
                            longitude = effectiveCity.longitude
                        )
                    }
                    val aqDeferred = async {
                        runCatching {
                            client.airQualityApi.getAirQuality(
                                latitude = effectiveCity.latitude,
                                longitude = effectiveCity.longitude
                            )
                        }.getOrNull()
                    }
                    forecastDeferred.await() to aqDeferred.await()
                }
                val snapshot = OpenMeteoMapper.toSnapshot(
                    cityId = effectiveCity.id,
                    dto = dto,
                    fetchedAtEpochMillis = now,
                    airQuality = airQuality
                )
                store.saveSnapshot(snapshot)
                weatherOk = true
            }
        }

        // Même rythme que la météo : conserve la dernière donnée datée si aucune source n'est joignable
        if (!alertsFresh) {
            runCatching {
                val freshAlerts = alertsClient.fetchAlertsForCity(effectiveCity, now)
                if (freshAlerts.anySourceReached || cachedAlerts == null) {
                    store.saveAlertsCache(freshAlerts)
                    alertsOk = freshAlerts.anySourceReached
                }
            }
        }

        if (hasWidget) {
            runCatching { com.example.widget.MeteoWidgetUpdater.updateAll(applicationContext) }
        }

        return if ((weatherOk && alertsOk) || runAttemptCount >= 2) Result.success() else Result.retry()
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK = "meteo_wallpaper_weather_refresh"
        const val UNIQUE_IMMEDIATE_WORK = "meteo_wallpaper_immediate_refresh"
        const val FRESH_CACHE_MAX_AGE_MS = 20L * 60L * 1000L // 20 minutes
        const val PERIODIC_INTERVAL_MINUTES = 30L

        /** Planifie la mise à jour périodique (30 min, réseau requis, batterie non faible). */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<WallpaperWeatherWorker>(
                PERIODIC_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        /** Déclenche une mise à jour ponctuelle unique si le cache est expiré (ex. déverrouillage ou changement de ville). */
        fun triggerImmediateIfStale(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WallpaperWeatherWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK,
                androidx.work.ExistingWorkPolicy.KEEP,
                request
            )
        }

        /** Annule les tâches lorsque le fond d'écran animé n'est plus actif. */
        fun cancel(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            wm.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK)
        }
    }
}
