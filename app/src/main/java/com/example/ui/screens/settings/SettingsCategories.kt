package com.example.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.model.AppIconPalette
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPreferences
import java.text.Normalizer

/**
 * Arbre unique des réglages de l'application Météo, classé par usage.
 * Chaque paramètre n'existe qu'à un seul endroit.
 */
enum class SettingsCategory(
    val titleFr: String,
    val icon: ImageVector,
    val keywords: List<String>,
    val isIsolatedDemo: Boolean = false
) {
    DISPLAY(
        titleFr = "Affichage et unités",
        icon = Icons.Rounded.DisplaySettings,
        keywords = listOf(
            "température", "celsius", "fahrenheit", "vent", "km/h", "m/s", "nœuds",
            "unités", "animations", "économie", "écran"
        )
    ),
    WALLPAPER(
        titleFr = "Fond d'écran animé",
        icon = Icons.Rounded.Wallpaper,
        keywords = listOf(
            "fond d'écran", "animé", "particules", "intensité", "superposition",
            "discrètes", "appliquer", "arrière-plan", "infos météo", "scène pure"
        )
    ),
    NIGHT(
        titleFr = "Nuit et lever",
        icon = Icons.Rounded.Bedtime,
        keywords = listOf(
            "nuit", "lever", "réveil", "semaine", "week-end", "ne pas déranger",
            "silencieux", "sommeil", "style", "transition", "aurore", "lune"
        )
    ),
    COLORS(
        titleFr = "Couleurs et palettes",
        icon = Icons.Rounded.Palette,
        keywords = listOf(
            "couleurs", "palette", "material you", "personnalisée", "prédéfinie",
            "icône", "monochrome", "thématique", "samsung", "verrouillage", "widget", "statique"
        )
    ),
    FESTIVE(
        titleFr = "Fêtes et événements",
        icon = Icons.Rounded.Celebration,
        keywords = listOf(
            "fêtes", "événements", "noël", "nouvel an", "anniversaire",
            "calendrier", "étoiles filantes", "perséides", "solstice", "confettis"
        )
    ),
    ALERTS(
        titleFr = "Alertes",
        icon = Icons.Rounded.WarningAmber,
        keywords = listOf(
            "alertes", "vigilance", "catastrophe", "effets", "pastille",
            "meteoalarm", "nws", "gdacs", "reliefweb", "usgs", "sources"
        )
    ),
    CITIES(
        titleFr = "Villes et favoris",
        icon = Icons.Rounded.LocationCity,
        keywords = listOf(
            "ville", "défaut", "favoris", "gps", "position", "fond d'écran",
            "synchroniser", "recherche"
        )
    ),
    DEMO(
        titleFr = "Démo",
        icon = Icons.Rounded.Science,
        keywords = listOf(
            "démo", "simulation", "test", "lune", "phase lunaire", "pluie",
            "précipitations", "forcer la nuit", "variantes", "fêtes", "catastrophe", "réelle"
        ),
        isIsolatedDemo = true
    ),
    ABOUT(
        titleFr = "À propos",
        icon = Icons.Rounded.Info,
        keywords = listOf(
            "version", "sources", "open-meteo", "confidentialité", "licence", "mit", "icônes"
        )
    );

    fun matchesQuery(rawQuery: String): Boolean {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return true
        return normalize(titleFr).contains(q) || keywords.any { normalize(it).contains(q) }
    }

    fun matchingKeywordHint(rawQuery: String): String? {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return null
        return keywords.firstOrNull { normalize(it).contains(q) }?.replaceFirstChar { it.uppercaseChar() }
    }

    companion object {
        private fun normalize(text: String): String {
            return Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace("\\p{Mn}+".toRegex(), "")
                .trim()
        }

        fun filterByQuery(query: String): List<SettingsCategory> =
            entries.filter { it.matchesQuery(query) }
    }
}

/** Calcule le nombre de réglages de démonstration actuellement actifs. */
fun countActiveDemoOverrides(
    appPrefs: AppPreferences,
    wpPrefs: WallpaperPreferences
): Int {
    var count = 0
    if (appPrefs.demoDisaster != null) count++
    if (appPrefs.demoWeatherVariant != null) count++
    if (appPrefs.demoPhenomena.isNotEmpty()) count++
    if (appPrefs.demoMoonPhase != null) count++
    if (appPrefs.demoForceNight) count++
    if (appPrefs.demoPrecipitationMmH != null) count++
    if (wpPrefs.demoFestiveEvent != null) count++
    return count
}

/** Résumé d'une ligne dynamique affiché sous chaque catégorie dans l'arbre des réglages. */
fun SettingsCategory.summaryFr(
    appPrefs: AppPreferences,
    wpPrefs: WallpaperPreferences,
    cities: List<City>,
    isLiveWallpaperActive: Boolean,
    isPowerSaveMode: Boolean,
    activeAlertsCount: Int,
    appVersion: String
): String {
    val defaultCityName = cities.firstOrNull { it.id == appPrefs.defaultCityId }?.name ?: City.DEFAULT_PAU.name
    return when (this) {
        SettingsCategory.DISPLAY -> {
            val anim = when {
                isPowerSaveMode -> "animations en pause"
                appPrefs.animationsEnabled -> "animations actives"
                else -> "animations coupées"
            }
            "${appPrefs.temperatureUnit.symbol}, ${appPrefs.windSpeedUnit.symbol}, $anim"
        }
        SettingsCategory.WALLPAPER -> {
            val status = if (isLiveWallpaperActive) "Actif" else "Inactif"
            val overlay = wpPrefs.overlayMode.labelFr
            "$status • $overlay • ${wpPrefs.particleIntensity.labelFr}"
        }
        SettingsCategory.NIGHT -> {
            if (wpPrefs.holdNightUntilWake) {
                val time = WallpaperPreferences.formatTime(wpPrefs.wakeHourWeekday, wpPrefs.wakeMinuteWeekday)
                "Jusqu'à $time • ${wpPrefs.forcedNightStyle.shortLabelFr}"
            } else {
                val triggers = listOfNotNull(
                    "Ne pas déranger".takeIf { wpPrefs.forceNightOnDnd },
                    "Silencieux".takeIf { wpPrefs.forceNightOnSilent },
                    "Sommeil".takeIf { wpPrefs.forceNightOnBedtime }
                )
                if (triggers.isEmpty()) "Désactivé" else "Déclencheurs : ${triggers.joinToString(", ")}"
            }
        }
        SettingsCategory.COLORS -> {
            val paletteName = when (wpPrefs.colorSource) {
                WallpaperColorSource.MANUAL -> wpPrefs.manualPalettePreset.labelFr
                else -> wpPrefs.colorSource.labelFr
            }
            val iconName = AppIconPalette.fromNameOrDefault(wpPrefs.staticIconPaletteId).labelFr
            "$paletteName • Icône $iconName"
        }
        SettingsCategory.FESTIVE -> {
            if (wpPrefs.festiveEnabled) {
                val n = wpPrefs.enabledFestiveCategories.size
                val catLabel = if (n <= 1) "$n catégorie" else "$n catégories"
                val birthday = if (wpPrefs.hasBirthday) " • anniversaire" else ""
                "Activées • $catLabel$birthday"
            } else {
                "Désactivées"
            }
        }
        SettingsCategory.ALERTS -> {
            val countText = when (activeAlertsCount) {
                0 -> "Aucune alerte active"
                1 -> "1 alerte active"
                else -> "$activeAlertsCount alertes actives"
            }
            val effects = if (appPrefs.disasterEffectsEnabled || wpPrefs.showDisasterEffects) "effets actifs" else "bandeau seul"
            "$countText • $effects"
        }
        SettingsCategory.CITIES -> {
            val wpCityName = wpPrefs.cityIdOverride?.let { id ->
                cities.firstOrNull { it.id == id }?.name
            }
            if (wpCityName != null && wpCityName != defaultCityName) {
                "Défaut : $defaultCityName • Fond : $wpCityName"
            } else {
                "Défaut : $defaultCityName (${cities.size} enregistrée${if (cities.size > 1) "s" else ""})"
            }
        }
        SettingsCategory.DEMO -> {
            val active = countActiveDemoOverrides(appPrefs, wpPrefs)
            when (active) {
                0 -> "Isolée • Météo réelle active"
                1 -> "Isolée • 1 simulation active"
                else -> "Isolée • $active simulations actives"
            }
        }
        SettingsCategory.ABOUT -> "Version $appVersion • Open-Meteo et sources publiques"
    }
}
