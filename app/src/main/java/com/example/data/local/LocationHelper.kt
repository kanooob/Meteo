package com.example.data.local

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.City
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Helper de géolocalisation fraîche uniquement (pas de position obsolète mise en cache).
 * La position n'est utilisée que pour interroger Open-Meteo et n'est jamais transmise ailleurs.
 */
class LocationHelper(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshLocationCity(): City? {
        if (!hasLocationPermission()) return null

        val location = withTimeoutOrNull(12_000L) {
            requestFreshFusedLocation()
        } ?: return null

        val geocoded = reverseGeocodeName(location)
        return City(
            id = CURRENT_LOCATION_ID,
            name = geocoded.name ?: "Ma position",
            region = geocoded.region,
            country = geocoded.country,
            latitude = location.latitude,
            longitude = location.longitude,
            isCurrentLocation = true,
            admin2 = geocoded.admin2
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshFusedLocation(): Location? = suspendCancellableCoroutine { cont ->
        val client = LocationServices.getFusedLocationProviderClient(context)
        val tokenSource = CancellationTokenSource()
        cont.invokeOnCancellation { tokenSource.cancel() }

        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        client.getCurrentLocation(priority, tokenSource.token)
            .addOnSuccessListener { loc ->
                if (cont.isActive) cont.resume(loc)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
            .addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    private data class GeocodedLocation(
        val name: String? = null,
        val region: String? = null,
        val admin2: String? = null,
        val country: String? = null
    )

    private suspend fun reverseGeocodeName(location: Location): GeocodedLocation =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext GeocodedLocation()
            val geocoder = Geocoder(context, Locale.FRANCE)
            val address: Address? = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            location.latitude,
                            location.longitude,
                            1
                        ) { list ->
                            if (cont.isActive) cont.resume(list.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
                }
            } catch (_: Exception) {
                null
            }
            GeocodedLocation(
                name = address?.locality ?: address?.subAdminArea ?: address?.featureName,
                region = address?.adminArea?.takeIf { it.isNotBlank() },
                admin2 = address?.subAdminArea?.takeIf { it.isNotBlank() },
                country = address?.countryName?.takeIf { it.isNotBlank() }
            )
        }

    companion object {
        const val CURRENT_LOCATION_ID = "city_current_gps"
    }
}
