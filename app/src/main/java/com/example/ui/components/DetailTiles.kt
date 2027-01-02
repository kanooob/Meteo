package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AirQualityStatus
import com.example.model.MetricDetailType
import com.example.model.MoonCalculator
import com.example.model.MoonInfo
import com.example.model.SunPhase
import com.example.model.SunCalculator
import com.example.model.SunStatus
import com.example.model.TimeOfDay
import com.example.model.WeatherFormatter
import com.example.model.WeatherSnapshot
import com.example.model.WindSpeedUnit
import com.example.model.WmoWeather
import com.example.ui.theme.RainAccent
import com.example.ui.theme.SunGold
import com.example.ui.theme.TempCool
import com.example.ui.theme.TempHot
import com.example.ui.theme.TempMild
import com.example.ui.theme.TempWarm
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Grille 2 colonnes de tuiles atmosphériques inspirées de la météo Samsung.
 */
@Composable
fun WeatherDetailGrid(
    snapshot: WeatherSnapshot,
    windUnit: WindSpeedUnit,
    nowEpochMillis: Long = System.currentTimeMillis(),
    moonInfo: MoonInfo? = null,
    onTileClick: (MetricDetailType) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val resolvedMoon = moonInfo ?: snapshot.moonInfo(nowEpochMillis)
    val current = snapshot.current
    val today = snapshot.daily.firstOrNull()
    val precipitation24h = snapshot.hourly.take(24).sumOf { it.precipitationMm }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Ligne 1 : Vent & Humidité
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
        ) {
            WindTile(
                speedKmh = current.windSpeedKmh,
                gustsKmh = current.windGustsKmh,
                directionDeg = current.windDirectionDeg,
                unit = windUnit,
                onClick = { onTileClick(MetricDetailType.WIND) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_wind")
            )
            HumidityTile(
                humidity = current.relativeHumidity,
                onClick = { onTileClick(MetricDetailType.HUMIDITY) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_humidity")
            )
        }

        // Ligne 2 : UV & Soleil (Lever/Coucher + Lune)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
        ) {
            UvTile(
                uvIndexMax = today?.uvIndexMax ?: 0.0,
                onClick = { onTileClick(MetricDetailType.UV) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_uv")
            )
            SunArcTile(
                sunStatus = snapshot.sunStatus(nowEpochMillis),
                onClick = { onTileClick(MetricDetailType.SUN_MOON) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_sun_moon")
            )
        }

        // Ligne 3 : Pression & Précipitations (calculs partagés avec les feuilles de détail)
        val pressureTrend = computePressureTrend(snapshot)
        val precipSummary = computePrecipitationSummary(snapshot)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
        ) {
            PressureTile(
                pressureHpa = current.pressureHpa,
                trendShortFr = pressureTrend.shortLabelFr,
                onClick = { onTileClick(MetricDetailType.PRESSURE) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_pressure")
            )
            PrecipitationTile(
                maxProb = precipSummary.maxProbabilityPercent,
                totalMm24h = precipSummary.totalMm24h,
                onClick = { onTileClick(MetricDetailType.PRECIPITATION) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("tile_precipitation")
            )
        }

        // Ligne 4 : Lune dédiée (phase réelle, nom complet, lever/coucher locaux)
        val cityZone = SunCalculator.resolveZoneId(snapshot.timezone, snapshot.utcOffsetSeconds)
        MoonTile(
            moonInfo = resolvedMoon,
            zoneId = cityZone,
            onClick = { onTileClick(MetricDetailType.MOON) },
            modifier = Modifier.testTag("tile_moon")
        )

        // Ligne 5 : Qualité de l'air (pleine largeur, honnête si source injoignable)
        AirQualityTile(
            snapshot = snapshot,
            onClick = { onTileClick(MetricDetailType.AIR_QUALITY) },
            modifier = Modifier.testTag("tile_air_quality")
        )
    }
}

@Composable
private fun TileHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondaryWhite,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondaryWhite,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun WindTile(
    speedKmh: Double,
    gustsKmh: Double,
    directionDeg: Double,
    unit: WindSpeedUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardinal = WmoWeather.windDirectionLabel(directionDeg)
    val toCardinal = WmoWeather.windToDirectionLabel(directionDeg)
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.Air, title = stringResource(R.string.tile_wind))
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = WeatherFormatter.formatWind(speedKmh, unit),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "De $cardinal vers $toCardinal",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "N",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite,
                    fontWeight = FontWeight.Bold
                )
                Canvas(modifier = Modifier.size(40.dp)) {
                    val r = size.minDimension * 0.44f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.24f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.5f)
                    )
                    // Repère nord discret en haut du cercle.
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(center.x, center.y - r - 2f),
                        end = Offset(center.x, center.y - r + 5f),
                        strokeWidth = 2f
                    )
                    // La flèche pointe dans la direction vers laquelle le vent souffle (+180°).
                    rotate(degrees = (directionDeg + 180.0).toFloat(), pivot = center) {
                        val arrow = Path().apply {
                            moveTo(center.x, center.y - r * 0.72f)
                            lineTo(center.x + r * 0.34f, center.y + r * 0.44f)
                            lineTo(center.x, center.y + r * 0.16f)
                            lineTo(center.x - r * 0.34f, center.y + r * 0.44f)
                            close()
                        }
                        drawPath(path = arrow, color = Color.White)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.label_gusts, WeatherFormatter.formatWind(gustsKmh, unit)),
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiaryWhite
        )
    }
}

@Composable
private fun HumidityTile(
    humidity: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.WaterDrop, title = stringResource(R.string.tile_humidity))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "$humidity %",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = WmoWeather.humidityComfortLabel(humidity),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondaryWhite
        )
        Spacer(modifier = Modifier.height(14.dp))
        ThinIndicatorBar(
            progress = (humidity / 100f).coerceIn(0f, 1f),
            colors = listOf(TempCool, RainAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

@Composable
private fun UvTile(
    uvIndexMax: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val level = WmoWeather.uvLevelLabel(uvIndexMax)
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.WbSunny, title = stringResource(R.string.tile_uv))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = uvIndexMax.roundToInt().toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = level,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondaryWhite
        )
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val h = size.height
            val w = size.width
            val barH = 6.dp.toPx().coerceAtMost(h * 0.55f)
            val barTop = (h - barH) * 0.5f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(TempMild, TempWarm, TempHot, Color(0xFFD14DF5))
                ),
                topLeft = Offset(0f, barTop),
                size = Size(w, barH),
                cornerRadius = CornerRadius(barH * 0.5f, barH * 0.5f)
            )
            val frac = (uvIndexMax / 11.0).toFloat().coerceIn(0f, 1f)
            val outerR = (h * 0.44f).coerceAtMost(6.dp.toPx())
            val cx = (w * frac).coerceIn(outerR, (w - outerR).coerceAtLeast(outerR))
            drawCircle(
                color = Color(0xFF0E1B2E).copy(alpha = 0.55f),
                radius = outerR,
                center = Offset(cx, h * 0.5f)
            )
            drawCircle(
                color = Color.White,
                radius = outerR * 0.72f,
                center = Offset(cx, h * 0.5f)
            )
        }
    }
}

@Composable
private fun SunArcTile(
    sunStatus: SunStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNightOrOutsideDay = sunStatus.phase == SunPhase.BEFORE_SUNRISE ||
        sunStatus.phase == SunPhase.AFTER_SUNSET
    val statusCaption = when {
        sunStatus.phase == SunPhase.UNAVAILABLE -> "Données solaires indisponibles"
        sunStatus.phase == SunPhase.BEFORE_SUNRISE && sunStatus.timeOfDay == TimeOfDay.DAWN ->
            "Aube • Lever ${sunStatus.nextSunriseLabel ?: sunStatus.sunriseLabel}"
        sunStatus.phase == SunPhase.BEFORE_SUNRISE ->
            "Nuit • Lever ${sunStatus.nextSunriseLabel ?: sunStatus.sunriseLabel}"
        sunStatus.phase == SunPhase.AFTER_SUNSET && sunStatus.timeOfDay == TimeOfDay.DUSK ->
            "Crépuscule • Lever ${sunStatus.nextSunriseLabel ?: "--:--"}"
        sunStatus.phase == SunPhase.AFTER_SUNSET ->
            "Nuit • Prochain lever ${sunStatus.nextSunriseLabel ?: "--:--"}"
        sunStatus.isDifferentFromDeviceTimezone ->
            "${sunStatus.cityLocalTimeLabel} (${sunStatus.timezoneOffsetLabel})"
        else -> "Jour en cours"
    }

    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.WbTwilight, title = stringResource(R.string.tile_sun))
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.70f
            val arcRadiusX = w * 0.40f
            val arcRadiusY = h * 0.48f
            val centerX = w * 0.5f

            // Ligne d'horizon
            drawLine(
                color = Color.White.copy(alpha = 0.26f),
                start = Offset(w * 0.04f, horizonY),
                end = Offset(w * 0.96f, horizonY),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )

            // Arc complet (pointillé discret la nuit, plein le jour)
            val arcPath = Path().apply {
                val steps = 36
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val angle = PI * (1.0 - t)
                    val x = centerX + cos(angle).toFloat() * arcRadiusX
                    val y = horizonY - sin(angle).toFloat() * arcRadiusY
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            val dashEffect = if (isNightOrOutsideDay) {
                PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            } else {
                null
            }
            drawPath(
                path = arcPath,
                color = Color.White.copy(alpha = if (isNightOrOutsideDay) 0.20f else 0.28f),
                style = Stroke(width = 3f, cap = StrokeCap.Round, pathEffect = dashEffect)
            )

            when (sunStatus.phase) {
                SunPhase.DAYLIGHT -> {
                    val clamped = sunStatus.progress.coerceIn(0f, 1f)
                    val sunAngle = PI * (1.0 - clamped)
                    val sunX = centerX + cos(sunAngle).toFloat() * arcRadiusX
                    val sunY = horizonY - sin(sunAngle).toFloat() * arcRadiusY

                    val progressPath = Path().apply {
                        val steps = 24
                        for (i in 0..steps) {
                            val t = (i / steps.toFloat()) * clamped
                            val angle = PI * (1.0 - t)
                            val x = centerX + cos(angle).toFloat() * arcRadiusX
                            val y = horizonY - sin(angle).toFloat() * arcRadiusY
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = progressPath,
                        color = SunGold,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = SunGold.copy(alpha = 0.34f),
                        radius = 10f.coerceAtMost(h * 0.20f),
                        center = Offset(sunX, sunY)
                    )
                    drawCircle(
                        color = Color(0xFFFFF6D1),
                        radius = 5.5f.coerceAtMost(h * 0.11f),
                        center = Offset(sunX, sunY)
                    )
                }

                SunPhase.BEFORE_SUNRISE, SunPhase.AFTER_SUNSET -> {
                    // Indicateur discret sous l'horizon (aucun soleil de jour affiché la nuit)
                    val markerX = if (sunStatus.phase == SunPhase.BEFORE_SUNRISE) {
                        centerX - arcRadiusX
                    } else {
                        centerX + arcRadiusX
                    }
                    val markerY = (horizonY + 6f).coerceAtMost(h - 9f)
                    val glowColor = when (sunStatus.timeOfDay) {
                        TimeOfDay.DAWN, TimeOfDay.DUSK -> Color(0xFFFFA56B)
                        else -> Color(0xFF9DB9E8)
                    }
                    drawCircle(
                        color = glowColor.copy(alpha = 0.28f),
                        radius = 8f,
                        center = Offset(markerX, markerY)
                    )
                    drawCircle(
                        color = glowColor,
                        radius = 4f,
                        center = Offset(markerX, markerY)
                    )
                }

                SunPhase.UNAVAILABLE -> Unit
            }
        }
        Text(
            text = statusCaption,
            style = MaterialTheme.typography.labelSmall,
            color = if (isNightOrOutsideDay) TextSecondaryWhite else TextTertiaryWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = stringResource(R.string.label_sunrise),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite
                )
                Text(
                    text = sunStatus.sunriseLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.label_sunset),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite
                )
                Text(
                    text = sunStatus.sunsetLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun MoonTile(
    moonInfo: MoonInfo,
    zoneId: java.time.ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.Bedtime, title = "Lune")
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MiniMoonPhaseDisc(
                moonInfo = moonInfo,
                modifier = Modifier.size(54.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = moonInfo.phase.labelFr + if (moonInfo.isDemo) " • Démo" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${moonInfo.illuminationPercent}\u00A0% éclairée • ${moonInfo.formatAgeDays()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWhite,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = moonInfo.horizonStatusFr,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (moonInfo.isAboveHorizon) Color(0xFFD6E6FF) else TextTertiaryWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lever de la lune",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite
                )
                Text(
                    text = moonInfo.formatMoonrise(zoneId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Coucher de la lune",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite
                )
                Text(
                    text = moonInfo.formatMoonset(zoneId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun MiniMoonPhaseDisc(
    moonInfo: MoonInfo,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.48f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val norm = moonInfo.normalizedPhase.toDouble()
        val illum = moonInfo.illuminationFraction.coerceIn(0f, 1f)
        val side = if (moonInfo.litOnRight) 1f else -1f

        // Disque sombre (lumière cendrée)
        drawCircle(
            color = Color(0xFF314466).copy(alpha = 0.72f),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f)
        )
        if (illum > 0.015f) {
            val k = cos(2.0 * PI * norm).toFloat()
            val path = Path().apply {
                if (illum >= 0.988f) {
                    addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
                } else {
                    val steps = 28
                    for (i in 0..steps) {
                        val t = (i / steps.toFloat()) * PI.toFloat()
                        val x = cx + side * r * sin(t)
                        val y = cy - r * cos(t)
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    for (i in steps downTo 0) {
                        val t = (i / steps.toFloat()) * PI.toFloat()
                        val x = cx + side * k * r * sin(t)
                        val y = cy - r * cos(t)
                        lineTo(x, y)
                    }
                    close()
                }
            }
            drawPath(path = path, color = Color(0xFFEEF4FF))
        }
    }
}

data class PressureTrendSummary(
    val deltaHpa: Double?,
    val shortLabelFr: String,
    val detailLabelFr: String
)

fun computePressureTrend(snapshot: WeatherSnapshot): PressureTrendSummary {
    val current = snapshot.current
    val next24 = snapshot.hourly.take(24)
    val startPressure = next24.firstNotNullOfOrNull { it.pressureHpa } ?: current.pressureHpa
    val endPressure = next24.lastOrNull { it.pressureHpa != null }?.pressureHpa
    val delta = endPressure?.let { it - startPressure }
    val locale = java.util.Locale.FRANCE
    return when {
        delta == null -> PressureTrendSummary(null, "Tendance indisponible", "Tendance non disponible")
        delta >= 2.0 -> PressureTrendSummary(
            delta,
            "En hausse (${String.format(locale, "+%.1f", delta)} hPa)",
            "En hausse (${String.format(locale, "+%.1f", delta)} hPa sur 24 heures)"
        )
        delta <= -2.0 -> PressureTrendSummary(
            delta,
            "En baisse (${String.format(locale, "%.1f", delta)} hPa)",
            "En baisse (${String.format(locale, "%.1f", delta)} hPa sur 24 heures)"
        )
        else -> PressureTrendSummary(
            delta,
            "Stable (${String.format(locale, "%+.1f", delta)} hPa)",
            "Stable (${String.format(locale, "%+.1f", delta)} hPa sur 24 heures)"
        )
    }
}

data class PrecipitationSummary(
    val totalMm24h: Double,
    val maxProbabilityPercent: Int
)

fun computePrecipitationSummary(snapshot: WeatherSnapshot): PrecipitationSummary {
    val next24 = snapshot.hourly.take(24)
    val total = next24.sumOf { it.precipitationMm }
    val maxProb = snapshot.daily.firstOrNull()?.precipitationProbabilityMax
        ?: next24.maxOfOrNull { it.precipitationProbability }
        ?: 0
    return PrecipitationSummary(totalMm24h = total, maxProbabilityPercent = maxProb)
}

@Composable
private fun PressureTile(
    pressureHpa: Double,
    trendShortFr: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = ((pressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.Speed, title = stringResource(R.string.tile_pressure))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = WeatherFormatter.formatPressure(pressureHpa),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${WmoWeather.pressureLabel(pressureHpa)} • $trendShortFr",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        ThinIndicatorBar(
            progress = normalized,
            colors = listOf(TempCool, Color.White, TempWarm),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

@Composable
private fun PrecipitationTile(
    maxProb: Int,
    totalMm24h: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        TileHeader(icon = Icons.Rounded.WaterDrop, title = stringResource(R.string.tile_precipitation))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = WeatherFormatter.formatPrecipitationMm(totalMm24h),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Max\u00A0: $maxProb\u00A0%",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryWhite,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        ThinIndicatorBar(
            progress = (maxProb / 100f).coerceIn(0f, 1f),
            colors = listOf(RainAccent.copy(alpha = 0.6f), RainAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

@Composable
private fun AirQualityTile(
    snapshot: WeatherSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = snapshot.current
    val unreachable = snapshot.airQualityStatus == AirQualityStatus.UNREACHABLE ||
        (current.pm25UgM3 == null && current.pm10UgM3 == null && current.dustUgM3 == null)
    val pm25 = current.pm25UgM3 ?: 0.0
    val label = when {
        unreachable -> "Source injoignable"
        pm25 >= 50.0 -> "Dégradée"
        pm25 >= 25.0 -> "Médiocre"
        pm25 >= 12.0 -> "Moyenne"
        else -> "Bonne"
    }
    GlassCard(modifier = modifier, contentPadding = 16.dp, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                TileHeader(
                    icon = if (unreachable) Icons.Rounded.CloudOff else Icons.Rounded.Grain,
                    title = "Qualité de l'air"
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (unreachable) Color(0xFFFFD86B) else Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (unreachable) {
                        "Open-Meteo Air Quality indisponible — touchez pour en savoir plus"
                    } else {
                        "PM2,5 : ${String.format(java.util.Locale.FRANCE, "%.1f", pm25)} µg/m³" +
                            (current.dustUgM3?.let { " • Poussières : ${it.roundToInt()} µg/m³" } ?: "")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondaryWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ThinIndicatorBar(
    progress: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = h / 2f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )
        val fillW = (w * progress).coerceAtLeast(if (progress > 0f) h else 0f)
        if (fillW > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(colors = colors, startX = 0f, endX = fillW),
                topLeft = Offset.Zero,
                size = Size(fillW, h),
                cornerRadius = CornerRadius(r, r)
            )
        }
    }
}
