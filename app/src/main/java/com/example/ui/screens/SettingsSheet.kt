package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AppPreferences
import com.example.model.City
import com.example.model.DemoAlertFactory
import com.example.model.DemoDisasterConfig
import com.example.model.MoonPhase
import com.example.model.PrecipitationScale
import com.example.model.ScenePhenomenon
import com.example.model.TemperatureUnit
import com.example.model.VariantFamily
import com.example.model.WeatherVariant
import com.example.model.WindSpeedUnit
import com.example.ui.components.accentColor
import com.example.ui.components.iconVector
import com.example.ui.components.onAccentColor
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import com.example.wallpaper.WallpaperLauncher
import com.example.wallpaper.WallpaperSettingsActivity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    preferences: AppPreferences,
    cities: List<City>,
    isPowerSaveMode: Boolean,
    hasActiveRealAlert: Boolean = false,
    onTempUnitChange: (TemperatureUnit) -> Unit,
    onWindUnitChange: (WindSpeedUnit) -> Unit,
    onDefaultCityChange: (String) -> Unit,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    onDisasterEffectsEnabledChange: (Boolean) -> Unit,
    onDemoDisasterChange: (DemoDisasterConfig?) -> Unit = {},
    onDemoVariantChange: (WeatherVariant?) -> Unit = {},
    onToggleDemoPhenomenon: (ScenePhenomenon) -> Unit = {},
    onDemoMoonPhaseChange: (MoonPhase?) -> Unit = {},
    onDemoForceNightChange: (Boolean) -> Unit = {},
    onDemoPrecipitationChange: (Double?) -> Unit = {},
    onClearDemoVariants: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF161F30),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.action_settings),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondaryWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Unité de température
            Text(
                text = "Température",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TemperatureUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = preferences.temperatureUnit == unit,
                        onClick = { onTempUnitChange(unit) },
                        label = { Text(unit.labelFr) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MeteoPrimary,
                            selectedLabelColor = Color.White,
                            labelColor = TextSecondaryWhite
                        ),
                        modifier = Modifier.testTag("unit_temp_${unit.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Unité de vent
            Text(
                text = "Vitesse du vent",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WindSpeedUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = preferences.windSpeedUnit == unit,
                        onClick = { onWindUnitChange(unit) },
                        label = { Text(unit.symbol) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MeteoPrimary,
                            selectedLabelColor = Color.White,
                            labelColor = TextSecondaryWhite
                        ),
                        modifier = Modifier.testTag("unit_wind_${unit.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Animations du fond
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Animations du fond",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (isPowerSaveMode) {
                            "Suspendues automatiquement (mode économie d'énergie actif)"
                        } else {
                            "Pluie, neige, nuages et éclairages dynamiques en Compose Canvas"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isPowerSaveMode) Color(0xFFFFD86B) else TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = preferences.animationsEnabled,
                    onCheckedChange = onAnimationsEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("animations_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Effets catastrophe combinés dans la scène animée (bandeau conservé si désactivé)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.setting_disaster_effects),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.setting_disaster_effects_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = preferences.disasterEffectsEnabled,
                    onCheckedChange = onDisasterEffectsEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MeteoPrimary
                    ),
                    modifier = Modifier.testTag("disaster_effects_toggle")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Ville par défaut
            Text(
                text = "Ville par défaut au démarrage",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            cities.forEach { city ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDefaultCityChange(city.id) }
                        .padding(vertical = 6.dp)
                ) {
                    RadioButton(
                        selected = preferences.defaultCityId == city.id,
                        onClick = { onDefaultCityChange(city.id) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = RainAccent,
                            unselectedColor = TextTertiaryWhite
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = city.name + if (city.isCurrentLocation) " (Position GPS)" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Fond d'écran animé système (Live Wallpaper)
            val context = LocalContext.current
            Text(
                text = stringResource(R.string.wallpaper_settings_title),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    onDismiss()
                    WallpaperLauncher.openLiveWallpaperChooser(context)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeteoPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_live_wallpaper_chooser_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_apply_wallpaper),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    onDismiss()
                    context.startActivity(Intent(context, WallpaperSettingsActivity::class.java))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_wallpaper_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_open_wallpaper_settings),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Inclut : couleurs Material You / scène, style de nuit forcée (4 aperçus), animations de fêtes et mode démo.",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(16.dp))

            // Section Développeur / Démo des catastrophes (100 % locale)
            DemoDisasterSection(
                activeDemo = preferences.demoDisaster,
                hasActiveRealAlert = hasActiveRealAlert,
                onDemoDisasterChange = onDemoDisasterChange
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(16.dp))

            // Sélecteur de variantes météo fines & phénomènes secondaires (100 % local)
            DemoWeatherVariantsSection(
                activeVariant = preferences.demoWeatherVariant,
                activePhenomena = preferences.demoPhenomena,
                onVariantChange = onDemoVariantChange,
                onTogglePhenomenon = onToggleDemoPhenomenon,
                onClearAll = onClearDemoVariants
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(16.dp))

            // Sélecteur de phase lunaire (mode démo local)
            DemoMoonPhaseSection(
                activePhase = preferences.demoMoonPhase,
                forceNight = preferences.demoForceNight,
                onPhaseChange = onDemoMoonPhaseChange,
                onForceNightChange = onDemoForceNightChange
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(16.dp))

            // Sélecteur d'intensité des précipitations (mode démo local)
            DemoPrecipitationSection(
                activeMmH = preferences.demoPrecipitationMmH,
                onChange = onDemoPrecipitationChange
            )

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(14.dp))

            // À propos & Versioning SemVer synchronisé
            Text(
                text = "${stringResource(R.string.app_name)} — v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Sources : Open-Meteo • Alertes : MeteoAlarm, NWS, GDACS, ReliefWeb, USGS (sans clé API, sans télémétrie) • Licence MIT",
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiaryWhite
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
    var lastPhenomenon by remember {
        mutableStateOf(activeDemo?.phenomenon ?: AlertPhenomenon.FLOOD)
    }
    var lastSeverity by remember {
        mutableStateOf(activeDemo?.severity ?: AlertSeverity.ORANGE)
    }
    if (activeDemo != null) {
        lastPhenomenon = activeDemo.phenomenon
        lastSeverity = activeDemo.severity
    }

    val selectedSeverity = activeDemo?.severity ?: lastSeverity

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Rounded.Science,
                contentDescription = null,
                tint = RainAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = stringResource(R.string.demo_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.demo_section_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWhite
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = activeDemo != null,
            onCheckedChange = { enabled ->
                if (enabled) {
                    onDemoDisasterChange(DemoDisasterConfig(lastPhenomenon, lastSeverity))
                } else {
                    onDemoDisasterChange(null)
                }
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MeteoPrimary
            ),
            modifier = Modifier.testTag("demo_disaster_toggle")
        )
    }

    if (hasActiveRealAlert) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.demo_real_alert_priority_note),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFFD86B)
        )
    }

    if (activeDemo != null) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = { onDemoDisasterChange(null) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("demo_disaster_disable_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${stringResource(R.string.demo_disable_action)} (${DemoAlertFactory.labelFor(activeDemo.phenomenon)} • ${activeDemo.severity.labelFr})",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.demo_level_label),
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DemoAlertFactory.SUPPORTED_SEVERITIES.forEach { severity ->
            val selected = activeDemo?.severity == severity || (activeDemo == null && selectedSeverity == severity)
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
                modifier = Modifier.testTag("demo_severity_${severity.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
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
                    Icon(
                        imageVector = option.phenomenon.iconVector(),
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
                modifier = Modifier.testTag("demo_type_${option.phenomenon.name}")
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
    onClearAll: () -> Unit
) {
    var selectedFamily by remember {
        mutableStateOf(activeVariant?.family ?: VariantFamily.RAIN)
    }
    androidx.compose.runtime.LaunchedEffect(activeVariant) {
        if (activeVariant != null) {
            selectedFamily = activeVariant.family
        }
    }

    Text(
        text = stringResource(R.string.demo_variants_title),
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = stringResource(R.string.demo_variants_desc),
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )

    if (activeVariant != null || activePhenomena.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        val activeSummary = buildList {
            activeVariant?.let { add(it.labelFr) }
            if (activePhenomena.isNotEmpty()) {
                val count = activePhenomena.size
                add(if (count == 1) "1 phénomène" else "$count phénomènes")
            }
        }.joinToString(" • ")
        OutlinedButton(
            onClick = onClearAll,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("demo_variant_clear_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Revenir à la météo réelle ($activeSummary)",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.demo_variants_family_label),
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        VariantFamily.entries.forEach { family ->
            val selected = selectedFamily == family
            FilterChip(
                selected = selected,
                onClick = { selectedFamily = family },
                label = { Text(family.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier.testTag("demo_family_${family.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = selectedFamily.labelFr,
        style = MaterialTheme.typography.titleSmall,
        color = RainAccent
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        WeatherVariant.byFamily(selectedFamily).forEach { variant ->
            val isSelected = activeVariant == variant
            FilterChip(
                selected = isSelected,
                onClick = {
                    if (isSelected) onVariantChange(null) else onVariantChange(variant)
                },
                label = { Text(variant.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = RainAccent.copy(alpha = 0.28f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier.testTag("demo_variant_${variant.name}")
            )
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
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
                modifier = Modifier.testTag("demo_phenomenon_${phenomenon.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoMoonPhaseSection(
    activePhase: MoonPhase?,
    forceNight: Boolean,
    onPhaseChange: (MoonPhase?) -> Unit,
    onForceNightChange: (Boolean) -> Unit
) {
    Text(
        text = "Phase de la lune (Démo)",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = "Force une phase lunaire locale pour vérifier le disque, le terminateur et l'éclairage nocturne.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Forcer la nuit en démo",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
            Text(
                text = "Permet de voir la pleine ou nouvelle lune même en plein jour.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiaryWhite
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = forceNight,
            onCheckedChange = onForceNightChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MeteoPrimary
            ),
            modifier = Modifier.testTag("demo_force_night_toggle")
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = activePhase == null,
            onClick = { onPhaseChange(null) },
            label = { Text("Réelle (auto)") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier.testTag("demo_moon_AUTO")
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
                modifier = Modifier.testTag("demo_moon_${phase.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoPrecipitationSection(
    activeMmH: Double?,
    onChange: (Double?) -> Unit
) {
    // Courbe non linéaire (puissance 2,6) pour rendre 0,05..20 mm/h finement réglable au doigt.
    fun mmToSlider(mm: Double?): Float {
        if (mm == null || mm <= 0.0) return 0f
        return Math.pow(mm.coerceIn(0.0, 20.0) / 20.0, 1.0 / 2.6).toFloat().coerceIn(0f, 1f)
    }
    fun sliderToMm(pos: Float): Double? {
        if (pos <= 0.02f) return null
        val raw = 20.0 * Math.pow(pos.coerceIn(0f, 1f).toDouble(), 2.6)
        return when {
            raw < 0.05 -> 0.05
            raw < 1.0 -> kotlin.math.round(raw * 20.0) / 20.0
            else -> kotlin.math.round(raw * 2.0) / 2.0
        }
    }

    var dragPos by remember { mutableStateOf(mmToSlider(activeMmH)) }
    var isDragging by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(activeMmH, isDragging) {
        if (!isDragging) {
            dragPos = mmToSlider(activeMmH)
        }
    }
    val displayedMmH = if (isDragging) sliderToMm(dragPos) else activeMmH

    Text(
        text = "Quantité de précipitations (Démo)",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = "Teste l'échelle pluie/neige/grêle/grésil (mm/h) : bruine < 0,1 • pluie nette ~1 • averse ~5 • déluge > 10.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = if (displayedMmH == null) {
            "Actuel : ${PrecipitationScale.describeRateFr(null)}"
        } else {
            String.format(
                java.util.Locale.FRANCE,
                "Actuel : %.2f mm/h — %s",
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
            label = { Text("Auto (réel)") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier.testTag("demo_precip_AUTO")
        )
        PrecipitationScale.DEMO_PRESETS_MM_H.forEach { preset ->
            val selected = activeMmH != null && kotlin.math.abs(activeMmH - preset) < 0.01
            val label = if (preset < 1.0) {
                String.format(java.util.Locale.FRANCE, "%.2f mm/h", preset)
            } else {
                String.format(java.util.Locale.FRANCE, "%.0f mm/h", preset)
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
                modifier = Modifier.testTag("demo_precip_${preset.toString().replace('.', '_')}")
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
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
        colors = SliderDefaults.colors(
            thumbColor = RainAccent,
            activeTrackColor = RainAccent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("demo_precip_slider")
    )
}



