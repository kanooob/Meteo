package com.example.data.repository

import com.example.data.local.LocalMeteoStore
import com.example.data.remote.AlertsClient
import com.example.data.remote.OpenMeteoClient
import com.example.data.remote.OpenMeteoMapper
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.CityAlertsCache
import com.example.model.WeatherSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
            val (dto, airQuality) = coroutineScope {
                val forecastDeferred = async {
                    client.forecastApi.getForecast(
                        latitude = city.latitude,
                        longitude = city.longitude
                    )
                }
                val aqDeferred = async {
                    runCatching {
                        client.airQualityApi.getAirQuality(
                            latitude = city.latitude,
                            longitude = city.longitude
                        )
                    }.getOrNull()
                }
                forecastDeferred.await() to aqDeferred.await()
            }
            val snapshot = OpenMeteoMapper.toSnapshot(
                cityId = city.id,
                dto = dto,
                fetchedAtEpochMillis = System.currentTimeMillis(),
                airQuality = airQuality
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

    suspend fun searchCities(
        query: String,
        referenceLat: Double? = null,
        referenceLon: Double? = null,
        referenceCountry: String? = null
    ): Result<List<City>> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return Result.success(emptyList())
        return try {
            val response = client.geocodingApi.searchCities(query = trimmed, count = 20)
            val rawCities = response.results.orEmpty().map(OpenMeteoMapper::toCity)
            val sorted = rankSearchCities(
                cities = rawCities,
                query = trimmed,
                referenceLat = referenceLat,
                referenceLon = referenceLon,
                referenceCountry = referenceCountry
            )
            Result.success(sorted.take(10))
        } catch (e: Exception) {
            Result.failure(Exception(toFrenchError(e)))
        }
    }

    companion object {
        /**
         * Trie les résultats de recherche :
         * 1. Correspondance exacte du nom normalisé
         * 2. Pays de l'appareil / de la ville active (ex. France pour langue fr)
         * 3. Proximité géographique avec la ville active
         */
        fun rankSearchCities(
            cities: List<City>,
            query: String,
            referenceLat: Double? = null,
            referenceLon: Double? = null,
            referenceCountry: String? = null,
            deviceCountryCode: String = java.util.Locale.getDefault().country,
            deviceLanguage: String = java.util.Locale.getDefault().language
        ): List<City> {
            val normQuery = com.example.model.AlertUtils.normalizeText(query)
            val preferredCountries = buildSet {
                if (!referenceCountry.isNullOrBlank()) {
                    add(com.example.model.AlertUtils.normalizeText(referenceCountry))
                }
                if (deviceCountryCode.isNotBlank()) {
                    val loc = java.util.Locale("", deviceCountryCode)
                    add(com.example.model.AlertUtils.normalizeText(deviceCountryCode))
                    add(com.example.model.AlertUtils.normalizeText(loc.getDisplayCountry(java.util.Locale.FRENCH)))
                    add(com.example.model.AlertUtils.normalizeText(loc.getDisplayCountry(java.util.Locale.ENGLISH)))
                }
                if (deviceLanguage.equals("fr", ignoreCase = true) && isEmpty()) {
                    add("france")
                    add("fr")
                }
            }.filter { it.isNotBlank() }.toSet()

            fun matchesPreferredCountry(city: City): Boolean {
                if (preferredCountries.isEmpty()) return false
                val normCityCountry = com.example.model.AlertUtils.normalizeText(city.country)
                return normCityCountry.isNotBlank() && normCityCountry in preferredCountries
            }

            return cities.sortedWith(
                compareByDescending<City> { city ->
                    if (normQuery.isNotBlank() && com.example.model.AlertUtils.normalizeText(city.name) == normQuery) 1 else 0
                }.thenByDescending { city ->
                    if (matchesPreferredCountry(city)) 1 else 0
                }.thenBy { city ->
                    if (referenceLat != null && referenceLon != null) {
                        com.example.model.AlertUtils.distanceKm(
                            referenceLat, referenceLon, city.latitude, city.longitude
                        )
                    } else {
                        0.0
                    }
                }
            )
        }
    }

    /**
     * Migration douce : pour une ville sauvegardée sans `admin2`, tente de compléter
     * `admin2` / `admin3` (et `region` si absente) à partir du géocodage Open-Meteo.
     */
    suspend fun enrichCityAdminIfMissing(city: City): City {
        if (!city.admin2.isNullOrBlank()) return city
        val query = city.name.trim()
        if (query.length < 2 || city.isCurrentLocation) return city
        return runCatching {
            val response = client.geocodingApi.searchCities(query = query, count = 10)
            val results = response.results.orEmpty()
            val normName = com.example.model.AlertUtils.normalizeText(city.name)
            val closest = results
                .filter { dto ->
                    val distKm = com.example.model.AlertUtils.distanceKm(
                        city.latitude, city.longitude, dto.latitude, dto.longitude
                    )
                    distKm <= 25.0 && (
                        com.example.model.AlertUtils.normalizeText(dto.name) == normName ||
                            distKm <= 5.0
                        )
                }
                .minByOrNull { dto ->
                    com.example.model.AlertUtils.distanceKm(
                        city.latitude, city.longitude, dto.latitude, dto.longitude
                    )
                }
            if (closest != null && (!closest.admin2.isNullOrBlank() || !closest.admin3.isNullOrBlank())) {
                city.copy(
                    region = city.region?.takeIf { it.isNotBlank() } ?: closest.admin1?.takeIf { it.isNotBlank() },
                    admin2 = closest.admin2?.takeIf { it.isNotBlank() },
                    admin3 = city.admin3?.takeIf { it.isNotBlank() } ?: closest.admin3?.takeIf { it.isNotBlank() }
                )
            } else {
                city
            }
        }.getOrDefault(city)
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
