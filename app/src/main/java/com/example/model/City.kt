package com.example.model

import com.squareup.moshi.JsonClass

/**
 * Représente une ville suivie par l'application (favorite, par défaut ou issue du GPS).
 */
@JsonClass(generateAdapter = true)
data class City(
    val id: String,
    val name: String,
    val region: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
    val isCurrentLocation: Boolean = false,
    /** Subdivision administrative de niveau 2 (ex. département en France, province/comté ailleurs). */
    val admin2: String? = null,
    /** Subdivision administrative de niveau 3 (niveau local complémentaire pour certains pays). */
    val admin3: String? = null
) {
    /** Libellé secondaire compact (région, pays) pour les listes de recherche. */
    fun subtitle(): String {
        return listOfNotNull(
            region?.takeIf { it.isNotBlank() },
            country?.takeIf { it.isNotBlank() }
        ).joinToString(", ")
    }

    companion object {
        const val PAU_ID = "city_pau_default"
        val DEFAULT_PAU = City(
            id = PAU_ID,
            name = "Pau",
            region = "Nouvelle-Aquitaine",
            country = "France",
            latitude = 43.295492,
            longitude = -0.368481,
            isCurrentLocation = false,
            admin2 = "Pyrénées-Atlantiques"
        )

        fun buildId(latitude: Double, longitude: Double): String {
            val lat = String.format(java.util.Locale.US, "%.4f", latitude)
            val lon = String.format(java.util.Locale.US, "%.4f", longitude)
            return "city_${lat}_$lon"
        }
    }
}
