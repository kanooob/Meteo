package com.example.ui.screens.settings

import android.graphics.Color as AndroidColor
import android.os.Build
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
import androidx.compose.material.icons.rounded.AppShortcut
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppIconPalette
import com.example.model.ManualPalettePreset
import com.example.model.ResolvedScenePalette
import com.example.model.WallpaperColorSource
import com.example.model.WallpaperPaletteResolver
import com.example.model.WallpaperPreferences
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import com.example.wallpaper.AppIconManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Catégorie « Couleurs et palettes » :
 * - Source de teinte (Météo, Depuis la scène, Material You, Prédéfinie, Personnalisée)
 * - Sélecteur de 3 couleurs personnalisées (RVB)
 * - Choix de la palette de l'image statique et de l'icône adaptative (sans réinstallation)
 * - Aperçu monochrome thématique (compatible Samsung One UI / Pixel) et écran de verrouillage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorsAndIconSection(
    prefs: WallpaperPreferences,
    resolvedPalette: ResolvedScenePalette,
    onUpdate: (WallpaperPreferences) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isApplyingWallpaper by remember { mutableStateOf(false) }

    val selectedIconPalette = remember(prefs.staticIconPaletteId) {
        AppIconPalette.fromNameOrDefault(prefs.staticIconPaletteId)
    }

    val isLiveWallpaperActive = remember(context, prefs.staticIconPaletteId, prefs.colorSource) {
        AppIconManager.isLiveWallpaperActive(context)
    }

    // Couleurs effectives utilisées pour générer l'image statique (Material You / écran de verrouillage)
    val staticColors = remember(
        prefs.colorSource,
        prefs.manualPalettePreset,
        prefs.customPrimaryArgb,
        prefs.customSecondaryArgb,
        prefs.customTertiaryArgb,
        prefs.staticIconPaletteId,
        resolvedPalette
    ) {
        AppIconManager.resolveStaticPaletteColors(prefs, resolvedPalette)
    }
    val staticPrimary = staticColors.primaryArgb
    val staticSecondary = staticColors.secondaryArgb
    val staticTertiary = staticColors.tertiaryArgb
    val staticIsDark = staticColors.isDark

    // --- 1. Palette de la scène, de l'application et des widgets ---
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Palette,
            contentDescription = null,
            tint = RainAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Couleurs de la scène et de Material You",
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
            text = "Android 12 ou plus récent est requis pour la palette dynamique système : teinte par défaut appliquée.",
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wp_color_source_${source.name}")
            )
        }
    }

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
        ColorSwatchDot(Color(resolvedPalette.primaryArgb), "Couleur principale")
        ColorSwatchDot(Color(resolvedPalette.secondaryArgb), "Couleur secondaire")
        ColorSwatchDot(Color(resolvedPalette.tertiaryArgb), "Couleur d'accentuation")
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Palette active transmise au système",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 2
            )
            Text(
                text = "Neige blanche, nuit sombre et alertes rouges préservées",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
        }
    }

    // Palettes prédéfinies
    if (prefs.colorSource == WallpaperColorSource.MANUAL) {
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            .size(36.dp)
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

    // 3 couleurs personnalisées (Rouge, Vert, Bleu)
    if (prefs.colorSource == WallpaperColorSource.CUSTOM) {
        Spacer(modifier = Modifier.height(12.dp))
        CustomColorEditor(
            label = "Couleur principale (ciel)",
            argb = prefs.customPrimaryArgb,
            testTagPrefix = "custom_primary",
            onChange = { onUpdate(prefs.copy(customPrimaryArgb = it)) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        CustomColorEditor(
            label = "Couleur secondaire (horizon)",
            argb = prefs.customSecondaryArgb,
            testTagPrefix = "custom_secondary",
            onChange = { onUpdate(prefs.copy(customSecondaryArgb = it)) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        CustomColorEditor(
            label = "Couleur d'accentuation (lueur)",
            argb = prefs.customTertiaryArgb,
            testTagPrefix = "custom_tertiary",
            onChange = { onUpdate(prefs.copy(customTertiaryArgb = it)) }
        )
    }

    // Intensité de la teinte
    if (prefs.colorSource == WallpaperColorSource.MATERIAL_YOU ||
        prefs.colorSource == WallpaperColorSource.MANUAL ||
        prefs.colorSource == WallpaperColorSource.CUSTOM
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Touche légère", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            Text(
                text = "${(prefs.paletteIntensity * 100f).roundToInt()} %",
                style = MaterialTheme.typography.labelMedium,
                color = RainAccent,
                fontWeight = FontWeight.SemiBold
            )
            Text(text = "Franche", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
        }
        Slider(
            value = prefs.paletteIntensity,
            onValueChange = { onUpdate(prefs.copy(paletteIntensity = it.coerceIn(0.1f, 1f))) },
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(thumbColor = RainAccent, activeTrackColor = RainAccent),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wp_palette_intensity_slider")
        )
    }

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
            Text(text = "Revenir aux couleurs météo naturelles", color = Color.White)
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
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

    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
    Spacer(modifier = Modifier.height(16.dp))

    // --- 2. Icône adaptative, icône monochrome et image statique Material You ---
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.AppShortcut,
            contentDescription = null,
            tint = RainAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Icône et image statique Material You",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "L'image statique sert à orienter les couleurs de Material You et de l'écran de verrouillage au lieu du bleu et jaune par défaut.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondaryWhite
    )

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "Choisir la palette de l'icône et de l'image statique",
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondaryWhite
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        AppIconPalette.entries.forEach { palette ->
            val selected = selectedIconPalette == palette
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        val matchingPreset = if (prefs.colorSource == WallpaperColorSource.MANUAL) {
                            ManualPalettePreset.entries.firstOrNull { it.name == palette.name }
                        } else {
                            null
                        }
                        val updatedPrefs = if (matchingPreset != null) {
                            prefs.copy(staticIconPaletteId = palette.name, manualPalettePreset = matchingPreset)
                        } else {
                            prefs.copy(staticIconPaletteId = palette.name)
                        }
                        onUpdate(updatedPrefs)
                        val effectiveColors = AppIconManager.resolveStaticPaletteColors(updatedPrefs, resolvedPalette)
                        scope.launch {
                            AppIconManager.saveStaticPaletteSnapshot(
                                context = context,
                                primaryArgb = effectiveColors.primaryArgb,
                                secondaryArgb = effectiveColors.secondaryArgb,
                                tertiaryArgb = effectiveColors.tertiaryArgb,
                                isDark = effectiveColors.isDark
                            )
                        }
                        val sourceHint = if (effectiveColors.sourceLabelFr.startsWith("Icône")) {
                            "Palette « ${palette.labelFr} » prête."
                        } else {
                            "Icône « ${palette.labelFr} » sélectionnée. L'aperçu verrouillage suit la source active (${effectiveColors.sourceLabelFr})."
                        }
                        feedbackMessage = if (isLiveWallpaperActive) {
                            "$sourceHint Touchez « Écran de verrouillage uniquement » pour remplacer le cache système."
                        } else {
                            "$sourceHint Appliquez-la à l'écran de verrouillage ou activez le fond d'écran animé."
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("app_icon_palette_${palette.name}")
            ) {
                AdaptiveIconPreviewBadge(
                    topColor = Color(palette.bgTopArgb),
                    bottomColor = Color(palette.bgBottomArgb),
                    sunColor = Color(palette.sunArgb),
                    cloudColor = Color(palette.cloudArgb),
                    hillColor = Color(palette.hillArgb),
                    isSelected = selected,
                    contentDescription = "Palette d'icône ${palette.labelFr}"
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = palette.labelFr,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else TextSecondaryWhite,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }

    // Aperçus côte à côte : icône adaptative, icône monochrome (Samsung One UI / Pixel) et écran de verrouillage
    Spacer(modifier = Modifier.height(14.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Aperçu écran de verrouillage généré avec les couleurs choisies
        LockScreenPalettePreview(
            primaryArgb = staticPrimary,
            secondaryArgb = staticSecondary,
            tertiaryArgb = staticTertiary,
            isDark = staticIsDark,
            sourceLabel = staticColors.sourceLabelFr,
            modifier = Modifier
                .weight(1.25f)
                .heightIn(min = 140.dp)
        )
        // Aperçu icônes thématiques (standard + monochrome Samsung One UI)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 132.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .padding(10.dp)
        ) {
            Text(
                text = "Icônes thématiques",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryWhite,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AdaptiveIconPreviewBadge(
                        topColor = Color(staticPrimary),
                        bottomColor = Color(staticSecondary),
                        sunColor = Color(staticTertiary),
                        cloudColor = Color(selectedIconPalette.cloudArgb),
                        hillColor = Color(WallpaperPaletteResolver.scaleBrightness(staticPrimary, 0.45f)),
                        isSelected = false,
                        sizeDp = 42.dp,
                        contentDescription = "Aperçu de l'icône adaptative"
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Couleur", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val monoBg = Color(WallpaperPaletteResolver.scaleBrightness(staticPrimary, 0.30f))
                    val monoFg = Color(WallpaperPaletteResolver.blendRgb(staticSecondary, AndroidColor.WHITE, 0.72f))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(monoBg)
                            .border(1.dp, monoFg.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_launcher_monochrome),
                            contentDescription = "Aperçu de l'icône monochrome thématique",
                            tint = monoFg,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Thème", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                }
            }
            Text(
                text = "Compatible One UI et Pixel",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Button(
        onClick = {
            val targetPalette = if (prefs.colorSource == WallpaperColorSource.CUSTOM) {
                AppIconPalette.closestTo(prefs.customPrimaryArgb)
            } else {
                selectedIconPalette
            }
            val applied = AppIconManager.applyLauncherIconPalette(context, targetPalette)
            feedbackMessage = if (applied) {
                val noteCustom = if (prefs.colorSource == WallpaperColorSource.CUSTOM) {
                    " Variante proche « ${targetPalette.labelFr} » sélectionnée pour l'icône du lanceur."
                } else {
                    ""
                }
                "Icône « ${targetPalette.labelFr} » activée sans réinstaller.$noteCustom Selon votre lanceur (notamment One UI), la mise à jour peut apparaître immédiatement ou après son redémarrage."
            } else {
                "Impossible de modifier l'icône sur cet appareil. Le thème système s'appliquera au prochain redémarrage du lanceur."
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = MeteoPrimary, contentColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("apply_launcher_icon_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.AppShortcut,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Appliquer l'icône adaptative", fontWeight = FontWeight.SemiBold)
    }

    Spacer(modifier = Modifier.height(8.dp))
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedButton(
            enabled = !isApplyingWallpaper,
            onClick = {
                isApplyingWallpaper = true
                scope.launch {
                    val ok = AppIconManager.applyStaticPaletteWallpaper(
                        context = context,
                        primaryArgb = staticPrimary,
                        secondaryArgb = staticSecondary,
                        tertiaryArgb = staticTertiary,
                        targetLockOnly = true,
                        isDark = staticIsDark
                    )
                    isApplyingWallpaper = false
                    feedbackMessage = if (ok) {
                        "Image statique régénérée (${staticColors.sourceLabelFr}) et appliquée à l'écran de verrouillage. Sur Samsung One UI, verrouillez/déverrouillez une fois si l'ancienne image reste en cache."
                    } else {
                        "Le système a refusé la mise à jour de l'écran de verrouillage."
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("apply_static_lock_button")
        ) {
            Icon(imageVector = Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Écran de verrouillage uniquement", color = Color.White, maxLines = 2, textAlign = TextAlign.Center)
        }
        OutlinedButton(
            enabled = !isApplyingWallpaper,
            onClick = {
                isApplyingWallpaper = true
                scope.launch {
                    val ok = AppIconManager.applyStaticPaletteWallpaper(
                        context = context,
                        primaryArgb = staticPrimary,
                        secondaryArgb = staticSecondary,
                        tertiaryArgb = staticTertiary,
                        targetLockOnly = false,
                        isDark = staticIsDark
                    )
                    isApplyingWallpaper = false
                    feedbackMessage = if (ok) {
                        "Image statique régénérée (${staticColors.sourceLabelFr}) appliquée à l'accueil et au verrouillage. Material You actualisera ses couleurs automatiquement."
                    } else {
                        "Le système a refusé la mise à jour du fond d'écran statique."
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("apply_static_both_button")
        ) {
            Icon(imageVector = Icons.Rounded.Wallpaper, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Accueil et verrouillage", color = Color.White, maxLines = 2, textAlign = TextAlign.Center)
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = if (isLiveWallpaperActive) {
            "Fond d'écran animé actif : les couleurs fournies à Material You sont mises à jour immédiatement sans réinstaller ni réappliquer le fond. Les boutons ci-dessus régénèrent en plus l'image statique de verrouillage ou d'accueil (si vous remplacez l'accueil par une image statique, le fond animé sera mis en pause)."
        } else {
            "Android limite les icônes adaptatives à des variantes intégrées : les 7 palettes prédéfinies s'appliquent sans réinstallation (immédiatement ou au redémarrage du lanceur). Les couleurs personnalisées exactes sont utilisées dans la scène, les widgets, Material You et l'image statique générée."
        },
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiaryWhite
    )

    feedbackMessage?.let { message ->
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(RainAccent.copy(alpha = 0.16f))
                .border(1.dp, RainAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ColorSwatchDot(color: Color, label: String) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .semantics { contentDescription = label }
    )
}

@Composable
private fun CustomColorEditor(
    label: String,
    argb: Int,
    testTagPrefix: String,
    onChange: (Int) -> Unit
) {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorSwatchDot(Color(argb), label)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
            Text(
                text = AppIconManager.formatHex(argb),
                style = MaterialTheme.typography.labelMedium,
                color = RainAccent,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        RgbSliderRow("R", r, Color(0xFFFF6B6B), "${testTagPrefix}_r") { newR ->
            onChange((0xFF shl 24) or (newR shl 16) or (g shl 8) or b)
        }
        RgbSliderRow("V", g, Color(0xFF5CE08D), "${testTagPrefix}_g") { newG ->
            onChange((0xFF shl 24) or (r shl 16) or (newG shl 8) or b)
        }
        RgbSliderRow("B", b, Color(0xFF5EB5FF), "${testTagPrefix}_b") { newB ->
            onChange((0xFF shl 24) or (r shl 16) or (g shl 8) or newB)
        }
    }
}

@Composable
private fun RgbSliderRow(
    channelLabel: String,
    value: Int,
    trackColor: Color,
    tag: String,
    onValueChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = channelLabel,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondaryWhite,
            modifier = Modifier.width(18.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = trackColor,
                activeTrackColor = trackColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(tag)
        )
        Text(
            text = value.toString().padStart(3, ' '),
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiaryWhite,
            modifier = Modifier.width(28.dp)
        )
    }
}

@Composable
private fun AdaptiveIconPreviewBadge(
    topColor: Color,
    bottomColor: Color,
    sunColor: Color,
    cloudColor: Color,
    hillColor: Color,
    isSelected: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp = 44.dp,
    contentDescription: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(12.dp)
            )
            .semantics { this.contentDescription = contentDescription }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(topColor, bottomColor),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            val w = size.width
            val h = size.height
            drawCircle(
                color = sunColor.copy(alpha = 0.30f),
                radius = w * 0.22f,
                center = Offset(w * 0.68f, h * 0.34f)
            )
            drawCircle(
                color = sunColor,
                radius = w * 0.14f,
                center = Offset(w * 0.68f, h * 0.34f)
            )
            val hill = Path().apply {
                moveTo(0f, h * 0.72f)
                cubicTo(w * 0.28f, h * 0.58f, w * 0.58f, h * 0.80f, w, h * 0.66f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(hill, color = hillColor, style = Fill)
            drawCircle(cloudColor, radius = w * 0.13f, center = Offset(w * 0.33f, h * 0.50f))
            drawCircle(cloudColor, radius = w * 0.16f, center = Offset(w * 0.45f, h * 0.46f))
            drawCircle(cloudColor, radius = w * 0.11f, center = Offset(w * 0.56f, h * 0.52f))
            drawRoundRect(
                color = cloudColor,
                topLeft = Offset(w * 0.22f, h * 0.49f),
                size = Size(w * 0.42f, h * 0.14f),
                cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(14.dp)
            )
        }
    }
}

@Composable
private fun LockScreenPalettePreview(
    primaryArgb: Int,
    secondaryArgb: Int,
    tertiaryArgb: Int,
    isDark: Boolean,
    sourceLabel: String,
    modifier: Modifier = Modifier
) {
    val opaque = 0xFF000000.toInt()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(18.dp))
            .semantics { contentDescription = "Aperçu de l'écran de verrouillage : $sourceLabel" }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val top = Color(WallpaperPaletteResolver.scaleBrightness(primaryArgb, if (isDark) 0.42f else 0.72f) or opaque)
            val mid = Color(WallpaperPaletteResolver.scaleBrightness(primaryArgb, if (isDark) 0.76f else 1f) or opaque)
            val bot = Color(WallpaperPaletteResolver.scaleBrightness(secondaryArgb, if (isDark) 0.60f else 1f) or opaque)
            drawRect(
                brush = Brush.verticalGradient(listOf(top, mid, bot))
            )
            if (isDark) {
                // Étoiles subtiles + fin croissant lunaire (aucun soleil jaune sur palette sombre)
                drawCircle(color = Color.White.copy(alpha = 0.55f), radius = 1.6f, center = Offset(w * 0.18f, h * 0.26f))
                drawCircle(color = Color.White.copy(alpha = 0.45f), radius = 1.2f, center = Offset(w * 0.34f, h * 0.16f))
                drawCircle(color = Color.White.copy(alpha = 0.60f), radius = 1.5f, center = Offset(w * 0.56f, h * 0.22f))
                drawCircle(color = Color.White.copy(alpha = 0.40f), radius = 1.3f, center = Offset(w * 0.86f, h * 0.18f))
                drawCircle(
                    color = Color(tertiaryArgb).copy(alpha = 0.32f),
                    radius = w * 0.22f,
                    center = Offset(w * 0.74f, h * 0.34f)
                )
                val moonCenter = Offset(w * 0.74f, h * 0.34f)
                val moonR = w * 0.082f
                drawCircle(
                    color = Color(WallpaperPaletteResolver.blendRgb(tertiaryArgb, 0xFFEAF1FF.toInt(), 0.48f)),
                    radius = moonR,
                    center = moonCenter
                )
                drawCircle(
                    color = Color(WallpaperPaletteResolver.scaleBrightness(primaryArgb, 0.58f) or opaque),
                    radius = moonR * 0.85f,
                    center = Offset(moonCenter.x - moonR * 0.34f, moonCenter.y - moonR * 0.14f)
                )
            } else {
                drawCircle(
                    color = Color(tertiaryArgb).copy(alpha = 0.40f),
                    radius = w * 0.32f,
                    center = Offset(w * 0.72f, h * 0.32f)
                )
                drawCircle(
                    color = Color(WallpaperPaletteResolver.blendRgb(tertiaryArgb, AndroidColor.WHITE, 0.25f)),
                    radius = w * 0.08f,
                    center = Offset(w * 0.72f, h * 0.32f)
                )
                val cloudCol = Color(WallpaperPaletteResolver.blendRgb(secondaryArgb, AndroidColor.WHITE, 0.42f)).copy(alpha = 0.48f)
                drawCircle(cloudCol, radius = w * 0.09f, center = Offset(w * 0.34f, h * 0.52f))
                drawCircle(cloudCol, radius = w * 0.11f, center = Offset(w * 0.46f, h * 0.49f))
                drawCircle(cloudCol, radius = w * 0.08f, center = Offset(w * 0.57f, h * 0.53f))
            }
            val hill = Path().apply {
                moveTo(0f, h * 0.76f)
                cubicTo(w * 0.30f, h * 0.68f, w * 0.64f, h * 0.86f, w, h * 0.72f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                hill,
                color = Color(WallpaperPaletteResolver.scaleBrightness(primaryArgb, if (isDark) 0.20f else 0.34f) or opaque)
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp, start = 8.dp, end = 8.dp)
        ) {
            Text(
                text = "09:41",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Verrouillage",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp, start = 8.dp, end = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
