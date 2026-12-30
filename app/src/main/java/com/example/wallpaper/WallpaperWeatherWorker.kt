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
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Tâche périodique différée (WorkManager) rafraîchissant la météo de la ville du fond d'écran
 * toutes les 45 minutes maximum. Réutilise le cache local de l'app s'il est encore récent
 * (< 30 min) afin d'économiser batterie et données mobiles.
 */
class WallpaperWeatherWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // S'auto-annule si le fond d'écran animé n'est plus sélectionné par l'utilisateur
        val activeWallpaper = runCatching {
            WallpaperManager.getInstance(applicationContext).wallpaperInfo
        }.getOrNull()
        if (activeWallpaper != null && activeWallpaper.serviceName != MeteoWallpaperService::class.java.name) {
            cancel(applicationContext)
            return Result.success()
        }

        val client = OpenMeteoClient()
        val store = LocalMeteoStore(applicationContext, client.moshi)
        val targetCity = store.resolveWallpaperCity()

        // Réutilise le cache local de l'app s'il a moins de 30 minutes
        val cached = store.readSnapshot(targetCity.id)
        val cachedAlerts = store.readAlertsCache(targetCity.id)
        val now = System.currentTimeMillis()
        val weatherFresh = cached != null && (now - cached.fetchedAtEpochMillis) < FRESH_CACHE_MAX_AGE_MS
        val alertsFresh = cachedAlerts != null && (now - cachedAlerts.fetchedAtEpochMillis) < FRESH_CACHE_MAX_AGE_MS
        if (weatherFresh && alertsFresh) {
            return Result.success()
        }

        val alertsClient = AlertsClient()
        var effectiveCity = targetCity
        var weatherOk = weatherFresh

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
                val dto = client.forecastApi.getForecast(
                    latitude = effectiveCity.latitude,
                    longitude = effectiveCity.longitude
                )
                val snapshot = OpenMeteoMapper.toSnapshot(
                    cityId = effectiveCity.id,
                    dto = dto,
                    fetchedAtEpochMillis = now
                )
                store.saveSnapshot(snapshot)
                weatherOk = true
            }
        }

        // Même rythme que la météo : pas de requêtes supplémentaires agressives
        if (!alertsFresh) {
            runCatching {
                val freshAlerts = alertsClient.fetchAlertsForCity(effectiveCity, now)
                if (freshAlerts.anySourceReached || cachedAlerts == null) {
                    store.saveAlertsCache(freshAlerts)
                }
            }
        }

        return if (weatherOk || runAttemptCount >= 2) Result.success() else Result.retry()
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK = "meteo_wallpaper_weather_refresh"
        const val FRESH_CACHE_MAX_AGE_MS = 30L * 60L * 1000L // 30 minutes
        private const val PERIODIC_INTERVAL_MINUTES = 45L

        /** Planifie la mise à jour périodique (45 min, réseau requis, batterie non faible). */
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
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        /** Déclenche une mise à jour ponctuelle si le cache est expiré (ex. changement de ville). */
        fun triggerImmediateIfStale(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WallpaperWeatherWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }

        /** Annule la tâche périodique lorsque le fond d'écran animé n'est plus actif. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC_WORK)
        }
    }
}
