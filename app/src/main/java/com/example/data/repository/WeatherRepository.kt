package com.example.data.repository

import com.example.data.local.LocalMeteoStore
import com.example.data.remote.AlertsClient
import com.example.data.remote.OpenMeteoClient
import com.example.data.remote.OpenMeteoMapper
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class WeatherLoadResult {
    data class Fresh(val snapshot: WeatherSnapshot) : WeatherLoadResult()
    data class CachedFallback(val snapshot: WeatherSnapshot, val errorMessage: String) : WeatherLoadResult()
    data class Failure(val errorMessage: String) : WeatherLoadResult()
}

/**
 * Dépôt unique orchestrant Open-Meteo, les sources publiques d'alertes et le cache local hors ligne.
 */
class WeatherRepository(
    private val client: OpenMeteoClient,
    private val store: LocalMeteoStore,
    private val alertsClient: AlertsClient = AlertsClient()
) {
    val preferencesFlow: Flow<AppPreferences> = store.preferencesFlow
    val citiesFlow: Flow<List<City>> = store.citiesFlow

    suspend fun loadCachedWeather(cityId: String): WeatherSnapshot? {
        return store.readSnapshot(cityId)
    }

    suspend fun loadCachedAlerts(cityId: String): CityAlertsCache? {
        return store.readAlertsCache(cityId)
    }

    suspend fun fetchAlerts(city: City): CityAlertsCache {
        val previous = store.readAlertsCache(city.id)
        val fresh = alertsClient.fetchAlertsForCity(city)
        // Si aucune source applicable n'a pu être jointe, conserve les dernières alertes datées
        // sans prétendre « aucune alerte » comme un fait.
        return if (!fresh.anySourceReached && previous != null) {
            previous.copy(
                sourceStatuses = fresh.sourceStatuses,
                anySourceReached = false
            )
        } else {
            store.saveAlertsCache(fresh)
            fresh
        }
    }

    suspend fun fetchWeather(city: City): WeatherLoadResult {
        return try {
            val dto = client.forecastApi.getForecast(
                latitude = city.latitude,
                longitude = city.longitude
            )
            val snapshot = OpenMeteoMapper.toSnapshot(
                cityId = city.id,
                dto = dto,
                fetchedAtEpochMillis = System.currentTimeMillis()
            )
            store.saveSnapshot(snapshot)
            WeatherLoadResult.Fresh(snapshot)
        } catch (e: Exception) {
            val message = toFrenchError(e)
            val cached = store.readSnapshot(city.id)
            if (cached != null) {
                WeatherLoadResult.CachedFallback(cached, message)
            } else {
                WeatherLoadResult.Failure(message)
            }
        }
    }

    suspend fun searchCities(query: String): Result<List<City>> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return Result.success(emptyList())
        return try {
            val response = client.geocodingApi.searchCities(query = trimmed)
            val cities = response.results.orEmpty().map(OpenMeteoMapper::toCity)
            Result.success(cities)
        } catch (e: Exception) {
            Result.failure(Exception(toFrenchError(e)))
        }
    }

    suspend fun saveCities(cities: List<City>) = store.saveCities(cities)

    suspend fun removeCityCache(cityId: String) = store.removeSnapshot(cityId)

    suspend fun savePreferences(preferences: AppPreferences) = store.savePreferences(preferences)

    private fun toFrenchError(error: Throwable): String = when (error) {
        is UnknownHostException -> "Aucune connexion internet. Vérifiez votre réseau."
        is SocketTimeoutException -> "Le serveur Open-Meteo met trop de temps à répondre."
        is IOException -> "Erreur réseau lors de la récupération des données météo."
        else -> "Impossible d'actualiser la météo pour le moment."
    }
}
