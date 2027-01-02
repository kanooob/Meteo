package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Landslide
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SevereCold
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Tornado
import androidx.compose.material.icons.rounded.Tsunami
import androidx.compose.material.icons.rounded.Volcano
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertUtils
import com.example.model.CityAlertsCache
import com.example.model.SunCalculator
import com.example.model.WeatherAlert
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

fun AlertPhenomenon.iconVector(): ImageVector = when (this) {
    AlertPhenomenon.TORNADO -> Icons.Rounded.Tornado
    AlertPhenomenon.SEVERE_THUNDERSTORM -> Icons.Rounded.Thunderstorm
    AlertPhenomenon.FLOOD -> Icons.Rounded.Water
    AlertPhenomenon.FLASH_FLOOD -> Icons.Rounded.WaterDrop
    AlertPhenomenon.TSUNAMI -> Icons.Rounded.Tsunami
    AlertPhenomenon.EARTHQUAKE -> Icons.Rounded.Landscape
    AlertPhenomenon.VOLCANO -> Icons.Rounded.Volcano
    AlertPhenomenon.TROPICAL_CYCLONE -> Icons.Rounded.Cyclone
    AlertPhenomenon.STORM -> Icons.Rounded.Thunderstorm
    AlertPhenomenon.HIGH_WIND -> Icons.Rounded.Air
    AlertPhenomenon.SNOW -> Icons.Rounded.AcUnit
    AlertPhenomenon.HAIL -> Icons.Rounded.Grain
    AlertPhenomenon.ICE -> Icons.Rounded.SevereCold
    AlertPhenomenon.HEAT_WAVE -> Icons.Rounded.WbSunny
    AlertPhenomenon.EXTREME_COLD -> Icons.Rounded.SevereCold
    AlertPhenomenon.DROUGHT -> Icons.Rounded.WbSunny
    AlertPhenomenon.WILDFIRE -> Icons.Rounded.LocalFireDepartment
    AlertPhenomenon.AVALANCHE -> Icons.Rounded.Landslide
    AlertPhenomenon.COASTAL_FLOOD -> Icons.Rounded.Waves
    AlertPhenomenon.DENSE_FOG -> Icons.Rounded.Cloud
    AlertPhenomenon.AIR_QUALITY -> Icons.Rounded.Grain
    AlertPhenomenon.OTHER -> Icons.Rounded.Warning
}

@Composable
fun AlertPhenomenonIcon(
    phenomenon: AlertPhenomenon,
    contentDescription: String?,
    tint: Color = androidx.compose.material3.LocalContentColor.current,
    modifier: Modifier = Modifier
) {
    if (phenomenon == AlertPhenomenon.AVALANCHE) {
        Icon(
            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_avalanche),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = phenomenon.iconVector(),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier
        )
    }
}

fun AlertSeverity.accentColor(): Color = Color(accentColorArgb.toInt())
fun AlertSeverity.containerColor(): Color = Color(containerColorArgb.toInt())
fun AlertSeverity.onAccentColor(): Color = Color(onAccentColorArgb.toInt())

/**
 * Empilement visible en haut de l'écran principal lorsque des alertes officielles sont actives.
 * N'affiche rien s'il n'y a aucune alerte active (ou si les sources sont injoignables sans cache valide).
 */
internal fun deduplicateAlertsForDisplay(
    alerts: List<WeatherAlert>,
    timezoneId: String?,
    utcOffsetSeconds: Int?
): List<WeatherAlert> {
    if (alerts.size <= 1) return alerts
    val zone = SunCalculator.resolveZoneId(timezoneId, utcOffsetSeconds)
    val seenKeys = mutableSetOf<String>()
    return alerts.filter { alert ->
        val isPointSeismic = alert.phenomenon == AlertPhenomenon.EARTHQUAKE ||
            alert.phenomenon == AlertPhenomenon.TSUNAMI
        if (isPointSeismic || alert.isDemo) {
            true
        } else {
            val localDay = Instant.ofEpochMilli(alert.startsAtEpochMillis).atZone(zone).toLocalDate()
            val key = "${alert.source.name}|${alert.phenomenon.name}|${alert.severity.name}|" +
                "${AlertUtils.normalizeText(alert.area)}|$localDay"
            seenKeys.add(key)
        }
    }
}

@Composable
fun AlertBannerStack(
    alerts: List<WeatherAlert>,
    timezoneId: String?,
    utcOffsetSeconds: Int?,
    onAlertClick: (WeatherAlert) -> Unit,
    onDisableDemo: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (alerts.isEmpty()) return

    val displayAlerts = remember(alerts, timezoneId, utcOffsetSeconds) {
        deduplicateAlertsForDisplay(alerts, timezoneId, utcOffsetSeconds)
    }
    var expanded by remember(displayAlerts.size) { mutableStateOf(false) }
    val visibleAlerts = if (expanded || displayAlerts.size <= 2) {
        displayAlerts
    } else {
        val topReal = displayAlerts.take(2)
        val missingDemo = displayAlerts.filter { it.isDemo && it !in topReal }
        topReal + missingDemo
    }
    val hiddenCount = (displayAlerts.size - visibleAlerts.size).coerceAtLeast(0)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("alert_banner_stack")
    ) {
        visibleAlerts.forEach { alert ->
            AlertBannerItem(
                alert = alert,
                timezoneId = timezoneId,
                utcOffsetSeconds = utcOffsetSeconds,
                onClick = { onAlertClick(alert) },
                onDisableDemo = if (alert.isDemo) onDisableDemo else null
            )
        }

        AnimatedVisibility(
            visible = hiddenCount > 0 || (expanded && displayAlerts.size > 2),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.34f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = !expanded }
                    .testTag("toggle_all_alerts_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (expanded) {
                            "Réduire les alertes"
                        } else if (hiddenCount == 1) {
                            "Voir l'autre alerte active"
                        } else {
                            "Voir les $hiddenCount autres alertes actives"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertBannerItem(
    alert: WeatherAlert,
    timezoneId: String?,
    utcOffsetSeconds: Int?,
    onClick: () -> Unit,
    onDisableDemo: (() -> Unit)? = null
) {
    val accent = alert.severity.accentColor()
    val container = alert.severity.containerColor()
    val periodLabel = remember(alert.id, alert.startsAtEpochMillis, alert.endsAtEpochMillis, timezoneId) {
        if (alert.isDemo) "Locale uniquement" else AlertUtils.formatPeriod(alert, timezoneId, utcOffsetSeconds)
    }
    val metaLine = buildString {
        append(periodLabel)
        alert.distanceKm?.let { append(" • ").append(AlertUtils.formatDistance(it)) }
        append(" • ").append(alert.source.shortName)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = if (onDisableDemo != null) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("alert_banner_${alert.id}")
    ) {
        // Pastille couleur du niveau avec icône du phénomène
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent)
        ) {
            AlertPhenomenonIcon(
                phenomenon = alert.phenomenon,
                contentDescription = alert.phenomenon.labelFr,
                tint = alert.severity.onAccentColor(),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (alert.isDemo) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp)
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.demo_badge_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = alert.severity.labelFr.uppercase(Locale.FRANCE),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = alert.phenomenon.shortLabelFr,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = alert.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (onDisableDemo != null) {
            IconButton(
                onClick = onDisableDemo,
                modifier = Modifier.testTag("dismiss_demo_banner_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.demo_disable_action),
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.alert_detail_open),
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Feuille modale détaillée affichant le texte officiel complet non déformé,
 * la zone, la distance éventuelle, les sources citées et l'heure réelle de récupération.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertDetailSheet(
    alert: WeatherAlert,
    alertsCache: CityAlertsCache?,
    timezoneId: String?,
    utcOffsetSeconds: Int?,
    onDisableDemo: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = alert.severity.accentColor()
    val cityZone = remember(timezoneId, utcOffsetSeconds) {
        SunCalculator.resolveZoneId(timezoneId, utcOffsetSeconds)
    }
    val fetchDateFormat = remember {
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)
    }
    val fetchedLabel = remember(alert.fetchedAtEpochMillis, cityZone) {
        Instant.ofEpochMilli(alert.fetchedAtEpochMillis)
            .atZone(cityZone)
            .format(fetchDateFormat)
    }
    val periodLabel = remember(alert, timezoneId, utcOffsetSeconds) {
        AlertUtils.formatPeriod(alert, timezoneId, utcOffsetSeconds)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF131B2A),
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent)
                ) {
                    AlertPhenomenonIcon(
                        phenomenon = alert.phenomenon,
                        contentDescription = alert.phenomenon.labelFr,
                        tint = alert.severity.onAccentColor(),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (alert.isDemo) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.demo_badge_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "Niveau ${alert.severity.labelFr}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        val cleanLevelLabel = if (alert.isDemo) {
                            null
                        } else {
                            com.example.data.remote.AlertsParsers.translateRawLevelLabel(alert.rawLevelLabel)
                        }
                        if (!cleanLevelLabel.isNullOrBlank() &&
                            !cleanLevelLabel.equals(alert.severity.labelFr, ignoreCase = true)
                        ) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cleanLevelLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondaryWhite
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = alert.phenomenon.labelFr,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondaryWhite
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_alert_detail_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondaryWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = alert.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Métadonnées période / zone / distance / magnitude
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    DetailRow(icon = Icons.Rounded.Schedule, label = "Période", value = periodLabel)
                    DetailRow(
                        icon = Icons.Rounded.LocationOn,
                        label = "Zone",
                        value = buildString {
                            append(alert.area)
                            alert.distanceKm?.let { append(" (${AlertUtils.formatDistance(it)})") }
                        }
                    )
                    alert.magnitude?.let { mag ->
                        DetailRow(
                            icon = Icons.Rounded.Landscape,
                            label = "Magnitude",
                            value = String.format(Locale.FRANCE, "M %.1f", mag)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Résumé / Texte officiel non déformé
            Text(
                text = if (alert.isDemo) "Simulation locale (Démo)" else "Bulletin officiel",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondaryWhite
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = alert.officialDescription ?: alert.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.94f)
            )

            if (!alert.instruction.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (alert.isDemo) "Information de démonstration" else "Consignes officielles",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = alert.instruction,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(12.dp))

            // Honnêteté : sources et heure réelle de récupération
            val sourceLabel = if (alert.secondarySources.isEmpty()) "Source" else "Sources"
            DetailRow(icon = Icons.Rounded.Info, label = sourceLabel, value = alert.allSourcesLabel())
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (alert.isDemo) "Générée localement le $fetchedLabel" else "Récupérée le $fetchedLabel",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )

            if (!alert.isDemo && alertsCache != null && alertsCache.unreachableSources.isNotEmpty()) {
                val unreachableCount = alertsCache.unreachableSources.size
                val names = alertsCache.unreachableSources.joinToString(", ") { it.shortName }
                val prefix = if (unreachableCount == 1) {
                    "Source temporairement injoignable"
                } else {
                    "Sources temporairement injoignables"
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$prefix lors de la dernière vérification : $names.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFD86B)
                )
            }

            if (alert.isDemo && onDisableDemo != null) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        onDisableDemo()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = alert.severity.onAccentColor()
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("disable_demo_from_detail_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.demo_disable_action),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (AlertUtils.isSafeHttpUrl(alert.sourceUrl)) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        val safeUrl = alert.sourceUrl ?: return@Button
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = alert.severity.onAccentColor()
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_alert_source_link_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.alert_open_official_source),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondaryWhite,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
        }
    }
}
