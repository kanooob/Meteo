package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DailyForecast
import com.example.model.HourlyForecast
import com.example.model.TemperatureUnit
import com.example.model.WeatherFormatter
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TempCool
import com.example.ui.theme.TempFreeze
import com.example.ui.theme.TempHot
import com.example.ui.theme.TempMild
import com.example.ui.theme.TempWarm
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite

import androidx.compose.ui.platform.testTag

@Composable
fun HourlyForecastCard(
    hourly: List<HourlyForecast>,
    tempUnit: TemperatureUnit,
    timezoneId: String? = null,
    utcOffsetSeconds: Int? = null,
    onCardClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val slotWidth = 62.dp
    val slotGap = 8.dp
    val minTemp = hourly.minOfOrNull { it.temperatureC } ?: 0.0
    val maxTemp = (hourly.maxOfOrNull { it.temperatureC } ?: 1.0).coerceAtLeast(minTemp + 1.0)

    GlassCard(
        modifier = modifier.testTag("card_hourly_forecast"),
        contentPadding = 0.dp,
        onClick = onCardClick
    ) {
        SectionHeader(
            icon = Icons.Rounded.Schedule,
            title = stringResource(R.string.section_hourly),
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .padding(bottom = 14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(slotGap)) {
                hourly.forEachIndexed { index, item ->
                    val timeLabel = if (index == 0) {
                        stringResource(R.string.label_now)
                    } else {
                        WeatherFormatter.formatHourLabel(item.timeIso, timezoneId, utcOffsetSeconds)
                    }
                    val iconCode = effectiveHourlyWeatherCode(item)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(slotWidth)
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (index == 0) Color.White else TextSecondaryWhite,
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        WeatherVectorIcon(
                            weatherCode = iconCode,
                            isDay = item.isDay,
                            size = 30.dp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = WeatherFormatter.formatTemp(item.temperatureC, tempUnit),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = if (item.precipitationProbability >= 20) RainAccent else TextTertiaryWhite.copy(alpha = 0.55f),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${item.precipitationProbability}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.precipitationProbability >= 20) RainAccent else TextTertiaryWhite
                            )
                        }
                    }
                }
            }

            if (hourly.size >= 2) {
                val totalWidth = slotWidth * hourly.size + slotGap * (hourly.size - 1)
                Spacer(modifier = Modifier.height(6.dp))
                Canvas(
                    modifier = Modifier
                        .width(totalWidth)
                        .height(34.dp)
                ) {
                    val slotPx = slotWidth.toPx()
                    val gapPx = slotGap.toPx()
                    val padY = 6.dp.toPx()
                    val span = (maxTemp - minTemp).coerceAtLeast(1.0)
                    val plotH = (size.height - padY * 2f).coerceAtLeast(6f)
                    val points = hourly.mapIndexed { idx, item ->
                        val x = idx * (slotPx + gapPx) + slotPx * 0.5f
                        val frac = ((item.temperatureC - minTemp) / span).toFloat().coerceIn(0f, 1f)
                        val y = padY + plotH * (1f - frac)
                        Offset(x, y)
                    }
                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val cur = points[i]
                            val midX = (prev.x + cur.x) * 0.5f
                            cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(TempCool, TempMild, TempWarm)
                        ),
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                    points.forEachIndexed { idx, pt ->
                        if (idx == 0) {
                            drawCircle(color = Color(0xFF0B1324), radius = 4.6.dp.toPx(), center = pt)
                            drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = pt)
                        } else {
                            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 2.1.dp.toPx(), center = pt)
                        }
                    }
                }
            }
        }
    }
}

internal fun effectiveHourlyWeatherCode(item: HourlyForecast): Int {
    val code = item.weatherCode
    if (code >= 51) return code
    return when {
        item.precipitationMm >= 2.5 || item.precipitationProbability >= 90 -> 63
        item.precipitationMm >= 0.2 || item.precipitationProbability >= 70 -> 61
        item.precipitationProbability >= 55 -> 51
        else -> code
    }
}

internal fun effectiveDailyWeatherCode(day: DailyForecast): Int {
    val code = day.weatherCode
    if (code >= 51) return code
    val isCold = day.tempMaxC <= 1.0
    val prob = day.precipitationProbabilityMax
    val sum = day.precipitationSumMm ?: 0.0
    return when {
        prob >= 85 || sum >= 2.5 -> if (isCold) 73 else 63
        prob >= 70 || sum >= 0.5 -> if (isCold) 71 else 61
        prob >= 55 && sum > 0.1 -> if (isCold) 71 else 51
        else -> code
    }
}

@Composable
fun DailyForecastCard(
    daily: List<DailyForecast>,
    currentTempC: Double,
    tempUnit: TemperatureUnit,
    onCardClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (daily.isEmpty()) return

    val globalMin = daily.minOf { it.tempMinC }
    val globalMax = daily.maxOf { it.tempMaxC }.coerceAtLeast(globalMin + 1.0)

    GlassCard(
        modifier = modifier.testTag("card_daily_forecast"),
        onClick = onCardClick
    ) {
        SectionHeader(
            icon = Icons.Rounded.CalendarMonth,
            title = stringResource(R.string.section_daily),
            modifier = Modifier.padding(bottom = 12.dp)
        )

        daily.forEachIndexed { index, day ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = WeatherFormatter.formatDayLabel(day.dateIso, index),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.width(82.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.width(64.dp)
                ) {
                    if (day.precipitationProbabilityMax >= 10) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            tint = RainAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${day.precipitationProbabilityMax}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = RainAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                WeatherVectorIcon(
                    weatherCode = effectiveDailyWeatherCode(day),
                    isDay = true,
                    size = 26.dp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = WeatherFormatter.formatTemp(day.tempMinC, tempUnit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWhite,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                SamsungTempRangeBar(
                    dayMin = day.tempMinC,
                    dayMax = day.tempMaxC,
                    globalMin = globalMin,
                    globalMax = globalMax,
                    currentTemp = if (index == 0) currentTempC else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = WeatherFormatter.formatTemp(day.tempMaxC, tempUnit),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp)
                )
            }

            if (index < daily.lastIndex) {
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.10f),
                    thickness = 0.5.dp
                )
            }
        }
    }
}

@Composable
private fun SamsungTempRangeBar(
    dayMin: Double,
    dayMax: Double,
    globalMin: Double,
    globalMax: Double,
    currentTemp: Double?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barH = 6.dp.toPx().coerceAtMost(h * 0.55f)
        val barTop = (h - barH) * 0.5f
        val span = (globalMax - globalMin).coerceAtLeast(1.0)
        val radius = barH / 2f

        // Piste translucide centrée verticalement (zéro rognage du point blanc)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(0f, barTop),
            size = Size(w, barH),
            cornerRadius = CornerRadius(radius, radius)
        )

        val startFrac = ((dayMin - globalMin) / span).toFloat().coerceIn(0f, 1f)
        val endFrac = ((dayMax - globalMin) / span).toFloat().coerceIn(startFrac + 0.08f, 1f)
        val startX = w * startFrac
        val barWidth = (w * (endFrac - startFrac)).coerceAtLeast(barH)

        val gradientColors = tempRangeColors(dayMin, dayMax)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = gradientColors,
                startX = startX,
                endX = startX + barWidth
            ),
            topLeft = Offset(startX, barTop),
            size = Size(barWidth, barH),
            cornerRadius = CornerRadius(radius, radius)
        )

        // Point blanc indiquant la température actuelle sur la ligne d'aujourd'hui
        if (currentTemp != null) {
            val dotFrac = ((currentTemp - globalMin) / span).toFloat().coerceIn(startFrac, endFrac)
            val outerR = (h * 0.44f).coerceAtMost(6.dp.toPx())
            val innerR = outerR * 0.72f
            val dotX = (w * dotFrac).coerceIn(outerR, (w - outerR).coerceAtLeast(outerR))
            drawCircle(
                color = Color(0xFF0E1B2E).copy(alpha = 0.55f),
                radius = outerR,
                center = Offset(dotX, h * 0.5f)
            )
            drawCircle(
                color = Color.White,
                radius = innerR,
                center = Offset(dotX, h * 0.5f)
            )
        }
    }
}

private fun tempRangeColors(minC: Double, maxC: Double): List<Color> {
    return listOf(colorForTemp(minC), colorForTemp(maxC))
}

private fun colorForTemp(celsius: Double): Color = when {
    celsius <= 2.0 -> TempFreeze
    celsius <= 10.0 -> TempCool
    celsius <= 18.0 -> TempMild
    celsius <= 26.0 -> TempWarm
    else -> TempHot
}

@Composable
internal fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondaryWhite,
            modifier = Modifier.size(16.dp)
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
