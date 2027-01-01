package com.example.model

/**
 * Style visuel appliqué lorsque la nuit est forcée (heure de lever, Ne pas déranger,
 * mode silencieux, mode Sommeil ou démo nuit forcée).
 */
enum class ForcedNightStyle(
    val labelFr: String,
    val shortLabelFr: String,
    val descFr: String
) {
    /** Défaut : conserve fidèlement la météo en cours (pluie, vent, neige, orage, brouillard, nuages, lune réelle) sous lumière nocturne. */
    WEATHER_NIGHT(
        labelFr = "Météo rendue de nuit",
        shortLabelFr = "Météo de nuit",
        descFr = "Conserve pluie, neige, vent, orage, brouillard, nuages et lune réelle avec un éclairage nocturne"
    ),

    /** Nuit claire étoilée avec phase réelle de la lune (sur demande explicite de l'utilisateur). */
    CLEAR_STARRY_MOON(
        labelFr = "Nuit claire étoilée",
        shortLabelFr = "Nuit étoilée",
        descFr = "Ciel étoilé apaisant avec la phase réelle de la lune"
    ),

    /** Nuit très sombre orientée économie batterie OLED et confort nocturne, tout en conservant la météo. */
    DEEP_DARK(
        labelFr = "Nuit profonde",
        shortLabelFr = "Profonde",
        descFr = "Très sombre pour économiser la batterie et éviter d'éblouir, météo réelle préservée"
    ),

    /** Nuit douce bleu profond, apaisante, en conservant la météo active. */
    SOFT_DEEP_BLUE(
        labelFr = "Nuit douce bleu profond",
        shortLabelFr = "Bleu profond",
        descFr = "Ambiance bleu nocturne douce et uniforme, météo réelle préservée"
    )
}
