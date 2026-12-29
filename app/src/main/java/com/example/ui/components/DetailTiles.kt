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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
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
    modifier: Modifier = Modifier
) {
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
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            HumidityTile(
                humidity = current.relativeHumidity,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        // Ligne 2 : UV & Soleil (Lever/Coucher)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
        ) {
            UvTile(
                uvIndexMax = today?.uvIndexMax ?: 0.0,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            SunArcTile(
                sunriseIso = today?.sunriseIso,
                sunsetIso = today?.sunsetIso,
                progress = snapshot.sunProgress(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        // Ligne 3 : Pression & Précipitations
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
        ) {
            PressureTile(
                pressureHpa = current.pressureHpa,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            PrecipitationTile(
                maxProb = today?.precipitationProbabilityMax ?: 0,
                totalMm24h = precipitation24h,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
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
    modifier: Modifier = Modifier
) {
    val cardinal = WmoWeather.windDirectionLabel(directionDeg)
    GlassCard(modifier = modifier, contentPadding = 16.dp) {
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
                    text = "Direction $cardinal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWhite
                )
            }
            Canvas(modifier = Modifier.size(44.dp)) {
                val r = size.minDimension * 0.42f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
                rotate(degrees = directionDeg.toFloat(), pivot = center) {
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
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.label_gusts, WeatherFormatter.formatWind(gustsKmh, unit)),
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiaryWhite
        )
    }
}

@Composable
private fun HumidityTile(humidity: Int, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, contentPadding = 16.dp) {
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
private fun UvTile(uvIndexMax: Double, modifier: Modifier = Modifier) {
    val level = WmoWeather.uvLevelLabel(uvIndexMax)
    GlassCard(modifier = modifier, contentPadding = 16.dp) {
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
        Spacer(modifier = Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val h = size.height
            val w = size.width
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(TempMild, TempWarm, TempHot, Color(0xFFD14DF5))
                ),
                topLeft = Offset(0f, h * 0.2f),
                size = Size(w, h * 0.6f),
                cornerRadius = CornerRadius(h * 0.3f, h * 0.3f)
            )
            val frac = (uvIndexMax / 11.0).toFloat().coerceIn(0f, 1f)
            drawCircle(
                color = Color.White,
                radius = h * 0.56f,
                center = Offset(w * frac, h * 0.5f)
            )
        }
    }
}

@Composable
private fun SunArcTile(
    sunriseIso: String?,
    sunsetIso: String?,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val sunriseLabel = sunriseIso?.let { WeatherFormatter.formatHourLabel(it) } ?: "--:--"
    val sunsetLabel = sunsetIso?.let { WeatherFormatter.formatHourLabel(it) } ?: "--:--"

    GlassCard(modifier = modifier, contentPadding = 16.dp) {
        TileHeader(icon = Icons.Rounded.WbTwilight, title = stringResource(R.string.tile_sun))
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.80f
            val arcRadiusX = w * 0.42f
            val arcRadiusY = h * 0.66f
            val centerX = w * 0.5f

            // Ligne d'horizon
            drawLine(
                color = Color.White.copy(alpha = 0.26f),
                start = Offset(w * 0.04f, horizonY),
                end = Offset(w * 0.96f, horizonY),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )

            // Arc complet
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
            drawPath(
                path = arcPath,
                color = Color.White.copy(alpha = 0.28f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )

            // Arc parcouru
            val clamped = progress.coerceIn(0f, 1f)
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

            // Halo et disque solaire sur l'arc
            drawCircle(
                color = SunGold.copy(alpha = 0.32f),
                radius = 12f,
                center = Offset(sunX, sunY)
            )
            drawCircle(
                color = Color(0xFFFFF6D1),
                radius = 6f,
                center = Offset(sunX, sunY)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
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
                    text = sunriseLabel,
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
                    text = sunsetLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PressureTile(pressureHpa: Double, modifier: Modifier = Modifier) {
    val normalized = ((pressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)
    GlassCard(modifier = modifier, contentPadding = 16.dp) {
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
            text = WmoWeather.pressureLabel(pressureHpa),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondaryWhite
        )
        Spacer(modifier = Modifier.height(14.dp))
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
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = 16.dp) {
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
            text = "Prob. max $maxProb %",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondaryWhite
        )
        Spacer(modifier = Modifier.height(14.dp))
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
