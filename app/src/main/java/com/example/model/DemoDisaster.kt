package com.example.model

/**
 * Configuration locale du mode démo catastrophe / vigilance.
 * Strictement locale : rien n'est envoyé sur le réseau et aucune vraie alerte n'est modifiée.
 */
data class DemoDisasterConfig(
    val phenomenon: AlertPhenomenon = AlertPhenomenon.FLOOD,
    val severity: AlertSeverity = AlertSeverity.ORANGE
)

/**
 * Type de catastrophe disponible dans la section Développeur / Démo des réglages.
 */
data class DemoPhenomenonOption(
    val phenomenon: AlertPhenomenon,
    val labelFr: String
)

/**
 * Fabrique pure (testable en JUnit) des alertes fictives locales étiquetées « Démo ».
 */
object DemoAlertFactory {

    val SUPPORTED_PHENOMENA: List<DemoPhenomenonOption> = listOf(
        DemoPhenomenonOption(AlertPhenomenon.FLOOD, "Inondation"),
        DemoPhenomenonOption(AlertPhenomenon.TORNADO, "Tornade"),
        DemoPhenomenonOption(AlertPhenomenon.TSUNAMI, "Tsunami"),
        DemoPhenomenonOption(AlertPhenomenon.EARTHQUAKE, "Séisme"),
        DemoPhenomenonOption(AlertPhenomenon.VOLCANO, "Volcan"),
        DemoPhenomenonOption(AlertPhenomenon.TROPICAL_CYCLONE, "Cyclone"),
        DemoPhenomenonOption(AlertPhenomenon.WILDFIRE, "Feu de forêt"),
        DemoPhenomenonOption(AlertPhenomenon.HEAT_WAVE, "Canicule"),
        DemoPhenomenonOption(AlertPhenomenon.DROUGHT, "Sécheresse"),
        DemoPhenomenonOption(AlertPhenomenon.SNOW, "Neige-verglas"),
        DemoPhenomenonOption(AlertPhenomenon.AVALANCHE, "Avalanche"),
        DemoPhenomenonOption(AlertPhenomenon.HIGH_WIND, "Vent violent"),
        DemoPhenomenonOption(AlertPhenomenon.SEVERE_THUNDERSTORM, "Orage violent"),
        DemoPhenomenonOption(AlertPhenomenon.HAIL, "Grêle")
    )

    val SUPPORTED_SEVERITIES: List<AlertSeverity> = listOf(
        AlertSeverity.YELLOW,
        AlertSeverity.ORANGE,
        AlertSeverity.RED
    )

    fun labelFor(phenomenon: AlertPhenomenon): String =
        SUPPORTED_PHENOMENA.firstOrNull { it.phenomenon == phenomenon }?.labelFr ?: phenomenon.labelFr

    fun build(
        config: DemoDisasterConfig,
        cityName: String,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): WeatherAlert {
        val label = labelFor(config.phenomenon)
        val levelLabel = config.severity.labelFr
        return WeatherAlert(
            id = "demo_${config.phenomenon.name}_${config.severity.name}",
            phenomenon = config.phenomenon,
            severity = config.severity,
            title = "[Démo] $label",
            summary = "Alerte fictive locale • Niveau $levelLabel • aucune donnée envoyée",
            officialDescription = buildString {
                append("DÉMO LOCALE — Alerte entièrement fictive.\n\n")
                append("Elle sert uniquement à prévisualiser la scène combinée catastrophe + météo actuelle ")
                append("dans l'application et sur le fond d'écran animé.\n\n")
                append("• Phénomène simulé : $label\n")
                append("• Niveau simulé : $levelLabel\n")
                append("• Ville : $cityName\n")
                append("• Réseau : aucune requête ni envoi effectué.")
            },
            instruction = "Aucune consigne réelle. Vous pouvez désactiver cette démo en un tap depuis le bandeau, ce panneau ou les réglages.",
            area = "$cityName (Démo locale)",
            startsAtEpochMillis = nowEpochMillis,
            endsAtEpochMillis = null,
            source = AlertSource.DEMO,
            sourceUrl = null,
            fetchedAtEpochMillis = nowEpochMillis,
            rawLevelLabel = "DÉMO • $levelLabel",
            isDemo = true
        )
    }
}
