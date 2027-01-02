package com.example.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AppPreferences
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
import com.example.model.FestiveEvent
import com.example.model.MoonPhase
import com.example.model.PrecipitationScale
import com.example.model.ScenePhenomenon
import com.example.model.VariantFamily
import com.example.model.WallpaperPreferences
import com.example.model.WeatherVariant
import com.example.ui.components.AlertPhenomenonIcon
import com.example.ui.components.accentColor
import com.example.ui.components.iconVector
import com.example.ui.components.onAccentColor
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * Catégorie DÉMO strictement isolée des réglages réels.
 * Contient toutes les simulations locales avec un retour immédiat à la météo réelle toujours visible.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DemoSettingsSection(
    appPrefs: AppPreferences,
    wpPrefs: WallpaperPreferences,
    hasActiveRealAlert: Boolean,
    onDemoDisasterChange: (DemoDisasterConfig?) -> Unit,
    onDemoVariantChange: (WeatherVariant?) -> Unit,
    onToggleDemoPhenomenon: (ScenePhenomenon) -> Unit,
    onClearDemoPhenomena: () -> Unit = {},
    onDemoMoonPhaseChange: (MoonPhase?) -> Unit,
    onDemoForceNightChange: (Boolean) -> Unit,
    onDemoPrecipitationChange: (Double?) -> Unit,
    onDemoFestiveEventChange: (FestiveEvent?) -> Unit,
    onResetAllDemo: () -> Unit
) {
    val activeCount = countActiveDemoOverrides(appPrefs, wpPrefs)

    // Bandeau d'isolation clair + bouton toujours visible « Revenir à la météo réelle »
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF423015).copy(alpha = 0.72f))
            .border(1.dp, Color(0xFFFFC15E).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = Color(0xFFFFD86B),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Espace de démonstration local",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFFFFE59E),
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Aperçu visuel local sur la ville active uniquement. Les données météo API ne sont jamais modifiées : un bandeau DÉMO reste affiché sur l'écran principal tant qu'une simulation est active, avec retour au réel en un appui. Changer de ville désactive automatiquement la démo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onResetAllDemo,
                enabled = activeCount > 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFD86B),
                    contentColor = Color(0xFF1F1606),
                    disabledContainerColor = Color.White.copy(alpha = 0.14f),
                    disabledContentColor = TextSecondaryWhite
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("demo_reset_all_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (activeCount > 0) {
                        "Revenir à la météo réelle ($activeCount actif${if (activeCount > 1) "s" else ""})"
                    } else {
                        "Météo réelle déjà active"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(18.dp))
    DemoNightAndMoonSection(
        activePhase = appPrefs.demoMoonPhase,
        forceNight = appPrefs.demoForceNight,
        onPhaseChange = onDemoMoonPhaseChange,
        onForceNightChange = onDemoForceNightChange
    )

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(16.dp))

    DemoPrecipitationSection(
        activeMmH = appPrefs.demoPrecipitationMmH,
        onChange = onDemoPrecipitationChange
    )

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(16.dp))

    DemoFestiveSection(
        activeEvent = wpPrefs.demoFestiveEvent,
        onChange = onDemoFestiveEventChange
    )

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(16.dp))

    DemoWeatherVariantsSection(
        activeVariant = appPrefs.demoWeatherVariant,
        activePhenomena = appPrefs.demoPhenomena,
        onVariantChange = onDemoVariantChange,
        onTogglePhenomenon = onToggleDemoPhenomenon,
        onClearPhenomena = onClearDemoPhenomena
    )

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(16.dp))

    DemoDisasterSection(
        activeDemo = appPrefs.demoDisaster,
        hasActiveRealAlert = hasActiveRealAlert,
        onDemoDisasterChange = onDemoDisasterChange
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoNightAndMoonSection(
    activePhase: MoonPhase?,
    forceNight: Boolean,
    onPhaseChange: (MoonPhase?) -> Unit,
    onForceNightChange: (Boolean) -> Unit
) {
    Text(
        text = "Nuit forcée et phase de la lune",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Forcer la nuit",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
            Text(
                text = "Affiche le rendu nocturne même en plein jour.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiaryWhite
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = forceNight,
            onCheckedChange = onForceNightChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag("demo_force_night_toggle")
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = activePhase == null,
            onClick = { onPhaseChange(null) },
            label = { Text("Automatique") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("demo_moon_AUTO")
        )
        MoonPhase.entries.forEach { phase ->
            val selected = activePhase == phase
            FilterChip(
                selected = selected,
                onClick = { onPhaseChange(if (selected) null else phase) },
                label = { Text(phase.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF7B95BD).copy(alpha = 0.55f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_moon_${phase.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DemoPrecipitationSection(
    activeMmH: Double?,
    onChange: (Double?) -> Unit
) {
    fun mmToSlider(mm: Double?): Float {
        if (mm == null || mm <= 0.0) return 0f
        return (mm.coerceIn(0.0, 20.0) / 20.0).pow(1.0 / 2.6).toFloat().coerceIn(0f, 1f)
    }
    fun sliderToMm(pos: Float): Double? {
        if (pos <= 0.02f) return null
        val raw = 20.0 * pos.coerceIn(0f, 1f).toDouble().pow(2.6)
        return when {
            raw < 0.05 -> 0.05
            raw < 1.0 -> round(raw * 20.0) / 20.0
            else -> round(raw * 2.0) / 2.0
        }
    }

    var dragPos by remember { mutableStateOf(mmToSlider(activeMmH)) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(activeMmH, isDragging) {
        if (!isDragging) dragPos = mmToSlider(activeMmH)
    }
    val displayedMmH = if (isDragging) sliderToMm(dragPos) else activeMmH

    Text(
        text = "Quantité de précipitations",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = if (displayedMmH == null) {
            "Actuel : ${PrecipitationScale.describeRateFr(null)}"
        } else {
            String.format(
                Locale.FRANCE,
                "Actuel : %.2f millimètres par heure — %s",
                displayedMmH,
                PrecipitationScale.describeRateFr(displayedMmH)
            )
        },
        style = MaterialTheme.typography.labelLarge,
        color = RainAccent,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = activeMmH == null,
            onClick = {
                isDragging = false
                dragPos = 0f
                onChange(null)
            },
            label = { Text("Automatique") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("demo_precip_AUTO")
        )
        PrecipitationScale.DEMO_PRESETS_MM_H.forEach { preset ->
            val selected = activeMmH != null && abs(activeMmH - preset) < 0.01
            val label = if (preset < 1.0) {
                String.format(Locale.FRANCE, "%.2f mm/h", preset)
            } else {
                String.format(Locale.FRANCE, "%.0f mm/h", preset)
            }
            FilterChip(
                selected = selected,
                onClick = {
                    isDragging = false
                    val next = if (selected) null else preset
                    dragPos = mmToSlider(next)
                    onChange(next)
                },
                label = { Text(label) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = RainAccent.copy(alpha = 0.35f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_precip_${preset.toString().replace('.', '_')}")
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = RainAccent,
        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
    )
    Slider(
        value = dragPos,
        onValueChange = {
            isDragging = true
            dragPos = it
        },
        onValueChangeFinished = {
            isDragging = false
            onChange(sliderToMm(dragPos))
        },
        valueRange = 0f..1f,
        colors = sliderColors,
        thumb = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.5.dp, RainAccent, CircleShape)
                )
            }
        },
        track = { sliderState ->
            val range = (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(0.0001f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / range).coerceIn(0f, 1f)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.24f))
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(RainAccent)
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("demo_precip_slider")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoFestiveSection(
    activeEvent: FestiveEvent?,
    onChange: (FestiveEvent?) -> Unit
) {
    Text(
        text = "Fêtes et événements",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Affiche immédiatement une animation festive ou astronomique, quelle que soit la date du jour.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = activeEvent == null,
            onClick = { onChange(null) },
            label = { Text("Automatique") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("wp_festive_demo_AUTO")
        )
        FestiveEvent.entries.forEach { event ->
            val selected = activeEvent == event
            FilterChip(
                selected = selected,
                onClick = { onChange(if (selected) null else event) },
                label = { Text(event.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFFFD86B).copy(alpha = 0.28f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wp_festive_demo_${event.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoWeatherVariantsSection(
    activeVariant: WeatherVariant?,
    activePhenomena: Set<ScenePhenomenon>,
    onVariantChange: (WeatherVariant?) -> Unit,
    onTogglePhenomenon: (ScenePhenomenon) -> Unit,
    onClearPhenomena: () -> Unit
) {
    var selectedFamily by remember { mutableStateOf<VariantFamily?>(activeVariant?.family) }
    LaunchedEffect(activeVariant) {
        selectedFamily = activeVariant?.family
    }

    Text(
        text = "Variantes météo",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val isAutoSelected = activeVariant == null && activePhenomena.isEmpty() && selectedFamily == null
        FilterChip(
            selected = isAutoSelected,
            onClick = {
                selectedFamily = null
                onVariantChange(null)
                if (activePhenomena.isNotEmpty()) {
                    onClearPhenomena()
                }
            },
            label = { Text("Automatique") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("demo_variant_AUTO")
        )
        VariantFamily.entries.forEach { family ->
            val familySelected = selectedFamily == family
            FilterChip(
                selected = familySelected,
                onClick = {
                    selectedFamily = family
                    val variants = WeatherVariant.byFamily(family)
                    if (activeVariant?.family != family) {
                        variants.firstOrNull()?.let(onVariantChange)
                    }
                },
                label = { Text(family.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary.copy(alpha = 0.72f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_family_${family.name}")
            )
        }
    }

    val activeFamily = selectedFamily
    if (activeFamily != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${activeFamily.labelFr} — variante appliquée, affinez ci-dessous :",
            style = MaterialTheme.typography.titleSmall,
            color = RainAccent
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            WeatherVariant.byFamily(activeFamily).forEach { variant ->
                val isSelected = activeVariant == variant
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected) {
                            selectedFamily = null
                            onVariantChange(null)
                        } else {
                            onVariantChange(variant)
                        }
                    },
                    label = { Text(variant.labelFr) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RainAccent.copy(alpha = 0.28f),
                        selectedLabelColor = Color.White,
                        labelColor = TextSecondaryWhite
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("demo_variant_${variant.name}")
                )
            }
        }
    } else {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Touchez une famille (Pluie, Neige, Orages…) pour appliquer immédiatement un aperçu.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryWhite
        )
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.demo_phenomena_label),
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        ScenePhenomenon.entries.forEach { phenomenon ->
            val selected = phenomenon in activePhenomena
            FilterChip(
                selected = selected,
                onClick = { onTogglePhenomenon(phenomenon) },
                label = { Text(phenomenon.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF4FD1C5).copy(alpha = 0.28f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_phenomenon_${phenomenon.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoDisasterSection(
    activeDemo: DemoDisasterConfig?,
    hasActiveRealAlert: Boolean,
    onDemoDisasterChange: (DemoDisasterConfig?) -> Unit
) {
    var lastPhenomenon by remember { mutableStateOf(activeDemo?.phenomenon ?: AlertPhenomenon.FLOOD) }
    var lastSeverity by remember { mutableStateOf(activeDemo?.severity ?: AlertSeverity.ORANGE) }
    if (activeDemo != null) {
        lastPhenomenon = activeDemo.phenomenon
        lastSeverity = activeDemo.severity
    }
    val selectedSeverity = activeDemo?.severity ?: lastSeverity

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Alerte et catastrophe simulées",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = "Teste les effets d'alerte dans la scène sans envoyer aucune donnée.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryWhite
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = activeDemo != null,
            onCheckedChange = { enabled ->
                onDemoDisasterChange(if (enabled) DemoDisasterConfig(lastPhenomenon, lastSeverity) else null)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag("demo_disaster_toggle")
        )
    }

    if (hasActiveRealAlert) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.demo_real_alert_priority_note),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFFD86B)
        )
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.demo_level_label),
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DemoAlertFactory.SUPPORTED_SEVERITIES.forEach { severity ->
            val selected = selectedSeverity == severity
            val accent = severity.accentColor()
            FilterChip(
                selected = selected,
                onClick = {
                    lastSeverity = severity
                    onDemoDisasterChange(DemoDisasterConfig(lastPhenomenon, severity))
                },
                label = { Text(severity.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.9f),
                    selectedLabelColor = severity.onAccentColor(),
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_severity_${severity.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.demo_type_label),
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        DemoAlertFactory.SUPPORTED_PHENOMENA.forEach { option ->
            val isSelected = activeDemo?.phenomenon == option.phenomenon
            val selectedAccent = selectedSeverity.accentColor()
            FilterChip(
                selected = isSelected,
                onClick = {
                    if (isSelected) {
                        onDemoDisasterChange(null)
                    } else {
                        lastPhenomenon = option.phenomenon
                        onDemoDisasterChange(DemoDisasterConfig(option.phenomenon, selectedSeverity))
                    }
                },
                leadingIcon = {
                    AlertPhenomenonIcon(
                        phenomenon = option.phenomenon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(option.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = selectedAccent.copy(alpha = 0.25f),
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = selectedAccent,
                    labelColor = TextSecondaryWhite,
                    iconColor = TextSecondaryWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("demo_type_${option.phenomenon.name}")
            )
        }
    }
}
