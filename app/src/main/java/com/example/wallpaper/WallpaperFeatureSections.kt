package com.example.wallpaper

import android.app.AlertDialog
import android.os.Build
import android.widget.NumberPicker
import android.widget.LinearLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FestiveCategory
import com.example.model.FestiveEvent
import com.example.model.ForcedNightStyle
import com.example.model.HolidayCalendar
import com.example.model.ManualPalettePreset
import com.example.model.NightHoldResolver
import com.example.model.ResolvedScenePalette
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPreferences
import com.example.model.WeatherScene
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import kotlin.math.roundToInt

/**
 * Réglages des couleurs Material You / palette depuis la scène / palettes manuelles,
 * avec aperçu des 3 teintes transmises au système, slider d'intensité et retour en un tap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WallpaperColorPaletteSection(
    prefs: WallpaperPreferences,
    resolvedPalette: ResolvedScenePalette,
    onUpdate: (WallpaperPreferences) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Palette,
            contentDescription = null,
            tint = RainAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Couleurs & Material You",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = prefs.colorSource.descFr,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )
    if (prefs.colorSource == WallpaperColorSource.MATERIAL_YOU && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Android 12+ requis pour la palette système dynamique : teinte par défaut appliquée.",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFFD86B)
        )
    }

    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        WallpaperColorSource.entries.forEach { source ->
            FilterChip(
                selected = prefs.colorSource == source,
                onClick = { onUpdate(prefs.copy(colorSource = source)) },
                label = { Text(source.labelFr, maxLines = 1) },
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MeteoPrimary,
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier.testTag("wp_color_source_${source.name}")
            )
        }
    }

    // Pastilles d'aperçu des 3 couleurs transmises au système (WallpaperColors) et aux cartes
    Spacer(modifier = Modifier.height(10.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        PaletteDot(Color(resolvedPalette.primaryArgb), "Couleur primaire")
        PaletteDot(Color(resolvedPalette.secondaryArgb), "Couleur secondaire")
        PaletteDot(Color(resolvedPalette.tertiaryArgb), "Couleur tertiaire")
        Spacer(modifier = Modifier.width(2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (prefs.colorSource == WallpaperColorSource.SCENE_ADAPTIVE) {
                    "Palette extraite de la scène en cours"
                } else {
                    "Palette active fournie au système"
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Neige blanche, nuit sombre et alertes rouges préservées",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // Sélection des palettes manuelles
    if (prefs.colorSource == WallpaperColorSource.MANUAL) {
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ManualPalettePreset.entries.forEach { preset ->
                val selected = prefs.manualPalettePreset == preset
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onUpdate(prefs.copy(manualPalettePreset = preset)) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("wp_manual_preset_${preset.name}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(preset.primaryArgb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = preset.labelFr,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.labelFr,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color.White else TextSecondaryWhite
                    )
                }
            }
        }
    }

    // Slider d'intensité (uniquement quand une teinte est appliquée à la scène)
    if (prefs.colorSource == WallpaperColorSource.MATERIAL_YOU || prefs.colorSource == WallpaperColorSource.MANUAL) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Touche légère",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
            Text(
                text = "${(prefs.paletteIntensity * 100f).roundToInt()} %",
                style = MaterialTheme.typography.labelMedium,
                color = RainAccent,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Franche",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
        }
        Slider(
            value = prefs.paletteIntensity,
            onValueChange = { onUpdate(prefs.copy(paletteIntensity = it.coerceIn(0f, 1f))) },
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = RainAccent,
                activeTrackColor = RainAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wp_palette_intensity_slider")
        )
    }

    // Bouton retour aux couleurs météo en un tap
    if (prefs.colorSource != WallpaperColorSource.WEATHER_DEFAULT) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onUpdate(prefs.copy(colorSource = WallpaperColorSource.WEATHER_DEFAULT)) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("wp_color_reset_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Restore,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Revenir aux couleurs météo naturelles",
                color = Color.White
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Accorder les cartes de l'application",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = prefs.applyPaletteToApp,
            onCheckedChange = { onUpdate(prefs.copy(applyPaletteToApp = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag("wp_palette_app_toggle")
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Appliquer aussi aux widgets",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = prefs.applyPaletteToWidget,
            onCheckedChange = { onUpdate(prefs.copy(applyPaletteToWidget = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag("wp_palette_widget_toggle")
        )
    }
}

@Composable
private fun PaletteDot(color: Color, label: String) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            .semantics { contentDescription = label }
    )
}

/**
 * Grille 2×2 avec aperçu réel de chaque style de nuit forcée (appliqué immédiatement).
 */
@Composable
fun ForcedNightStyleSection(
    baseScene: WeatherScene,
    selectedStyle: ForcedNightStyle,
    palette: ResolvedScenePalette?,
    onSelectStyle: (ForcedNightStyle) -> Unit
) {
    val engine = remember { ParticleEngine(seed = 2026) }
    val renderer = remember { NativeSceneRenderer() }

    Text(
        text = "Style de nuit forcée",
        style = MaterialTheme.typography.titleMedium,
        color = Color.White
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = selectedStyle.descFr,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(10.dp))

    val rows = ForcedNightStyle.entries.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { style ->
                    val isSelected = style == selectedStyle
                    val previewScene = remember(baseScene, style) {
                        NightHoldResolver.applyForcedNightStyle(baseScene, style)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(92.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) RainAccent else Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectStyle(style) }
                            .testTag("wp_night_style_${style.name}")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawIntoCanvas { canvas ->
                                renderer.renderFrame(
                                    canvas = canvas.nativeCanvas,
                                    width = size.width,
                                    height = size.height,
                                    activeScene = previewScene,
                                    previousScene = null,
                                    transitionProgress = 1f,
                                    engine = engine,
                                    particleScale = 0.55f,
                                    forWallpaper = true,
                                    activePalette = palette
                                )
                            }
                        }
                        if (isSelected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(RainAccent)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Sélectionné",
                                    tint = Color(0xFF0A1B2E),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.42f))
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = style.shortLabelFr,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Réglages des animations discrètes de fêtes et d'événements astronomiques (100 % locales)
 * avec mode démo pour forcer chaque animation immédiatement.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FestiveAnimationsSection(
    prefs: WallpaperPreferences,
    cityCountry: String?,
    onUpdate: (WallpaperPreferences) -> Unit
) {
    val context = LocalContext.current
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
                imageVector = Icons.Rounded.Celebration,
                contentDescription = null,
                tint = Color(0xFFFFD86B),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "Animations de fêtes & événements",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = "Superposées à la vraie météo, coupées pendant les alertes graves",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWhite
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = prefs.festiveEnabled,
            onCheckedChange = { onUpdate(prefs.copy(festiveEnabled = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MeteoPrimary),
            modifier = Modifier.testTag("wp_festive_toggle")
        )
    }

    Spacer(modifier = Modifier.height(6.dp))
    val calendarSummary = remember(cityCountry) { HolidayCalendar.describeUpcomingInfo(cityCountry) }
    Text(
        text = "Calendrier local${if (!cityCountry.isNullOrBlank()) " ($cityCountry)" else ""} : $calendarSummary",
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiaryWhite
    )

    if (prefs.festiveEnabled) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Catégories actives",
            style = MaterialTheme.typography.titleSmall,
            color = TextSecondaryWhite
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FestiveCategory.entries.forEach { category ->
                val enabled = category in prefs.enabledFestiveCategories
                FilterChip(
                    selected = enabled,
                    onClick = {
                        val updated = if (enabled) {
                            prefs.enabledFestiveCategories - category
                        } else {
                            prefs.enabledFestiveCategories + category
                        }
                        onUpdate(prefs.copy(enabledFestiveCategories = updated))
                    },
                    label = { Text(category.labelFr) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MeteoPrimary,
                        selectedLabelColor = Color.White,
                        labelColor = TextSecondaryWhite
                    ),
                    modifier = Modifier.testTag("wp_festive_cat_${category.name}")
                )
            }
        }

        // Date d'anniversaire optionnelle (strictement locale)
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .clickable {
                    showBirthdayPickerDialog(
                        context = context,
                        initialDay = prefs.birthdayDay ?: 1,
                        initialMonth = prefs.birthdayMonth ?: 1
                    ) { d, m ->
                        onUpdate(prefs.copy(birthdayDay = d, birthdayMonth = m))
                    }
                }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("wp_birthday_picker")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Cake,
                    contentDescription = null,
                    tint = Color(0xFFFFB3C6),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Anniversaire (optionnel)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Text(
                        text = prefs.formatBirthday()?.let { "Enregistré localement : $it" }
                            ?: "Toucher pour choisir jour / mois (confettis)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiaryWhite
                    )
                }
            }
            if (prefs.hasBirthday) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Effacer l'anniversaire",
                    tint = TextSecondaryWhite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onUpdate(prefs.copy(birthdayDay = null, birthdayMonth = null)) }
                        .padding(8.dp)
                )
            }
        }
    }

    // Mode démo : tester chaque animation quelle que soit la date
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "Mode démo des fêtes (aperçu immédiat)",
        style = MaterialTheme.typography.titleSmall,
        color = RainAccent
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = prefs.demoFestiveEvent == null,
            onClick = { onUpdate(prefs.copy(demoFestiveEvent = null)) },
            label = { Text("Auto (date réelle)") },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MeteoPrimary,
                selectedLabelColor = Color.White,
                labelColor = TextSecondaryWhite
            ),
            modifier = Modifier.testTag("wp_festive_demo_AUTO")
        )
        FestiveEvent.entries.forEach { event ->
            val selected = prefs.demoFestiveEvent == event
            FilterChip(
                selected = selected,
                onClick = {
                    onUpdate(prefs.copy(demoFestiveEvent = if (selected) null else event))
                },
                label = { Text(event.labelFr) },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFFFD86B).copy(alpha = 0.28f),
                    selectedLabelColor = Color.White,
                    labelColor = TextSecondaryWhite
                ),
                modifier = Modifier.testTag("wp_festive_demo_${event.name}")
            )
        }
    }
}

private fun showBirthdayPickerDialog(
    context: android.content.Context,
    initialDay: Int,
    initialMonth: Int,
    onPicked: (day: Int, month: Int) -> Unit
) {
    val months = arrayOf(
        "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
        "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
    )
    val dayPicker = NumberPicker(context).apply {
        minValue = 1
        maxValue = 31
        value = initialDay.coerceIn(1, 31)
    }
    val monthPicker = NumberPicker(context).apply {
        minValue = 1
        maxValue = 12
        displayedValues = months
        value = initialMonth.coerceIn(1, 12)
    }
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(48, 24, 48, 8)
        gravity = android.view.Gravity.CENTER
        addView(dayPicker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(monthPicker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
    }
    AlertDialog.Builder(context)
        .setTitle("Anniversaire (local)")
        .setView(container)
        .setPositiveButton("Enregistrer") { _, _ ->
            onPicked(dayPicker.value, monthPicker.value)
        }
        .setNegativeButton("Annuler", null)
        .show()
}
