package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.WeatherCategory
import com.example.model.WmoWeather
import com.example.ui.theme.MoonSilver
import com.example.ui.theme.RainAccent
import com.example.ui.theme.SunGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Icônes météo vectorielles originales dessinées en Compose Canvas.
 */
@Composable
fun WeatherVectorIcon(
    weatherCode: Int,
    isDay: Boolean,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val info = WmoWeather.fromCode(weatherCode)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = info.labelFr }
    ) {
        val w = this.size.width
        val h = this.size.height

        when (info.category) {
            WeatherCategory.CLEAR -> {
                if (isDay) {
                    drawMiniSun(Offset(w * 0.5f, h * 0.5f), w * 0.23f)
                } else {
                    drawMiniMoon(Offset(w * 0.52f, h * 0.50f), w * 0.26f)
                }
            }

            WeatherCategory.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawMiniSun(Offset(w * 0.62f, h * 0.36f), w * 0.17f)
                } else {
                    drawMiniMoon(Offset(w * 0.64f, h * 0.35f), w * 0.17f)
                }
                drawCloudShape(Offset(w * 0.44f, h * 0.60f), w * 0.66f, Color.White, Color(0xFFD7E6F5))
            }

            WeatherCategory.CLOUDY -> {
                drawCloudShape(Offset(w * 0.56f, h * 0.42f), w * 0.52f, Color(0xFFD7E2EC), Color(0xFFAEC0D4))
                drawCloudShape(Offset(w * 0.44f, h * 0.60f), w * 0.68f, Color.White, Color(0xFFCFDFEE))
            }

            WeatherCategory.FOG -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.40f), w * 0.58f, Color(0xFFEBF1F7), Color(0xFFBCCBD8))
                val strokeW = h * 0.075f
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(w * 0.20f, h * 0.67f),
                    end = Offset(w * 0.80f, h * 0.67f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(w * 0.28f, h * 0.82f),
                    end = Offset(w * 0.72f, h * 0.82f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }

            WeatherCategory.DRIZZLE,
            WeatherCategory.FREEZING_DRIZZLE -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.42f), w * 0.64f, Color.White, Color(0xFFC9D9E8))
                drawRainDrops(count = 3, yStart = h * 0.68f, length = h * 0.14f, color = RainAccent)
            }

            WeatherCategory.RAIN,
            WeatherCategory.FREEZING_RAIN,
            WeatherCategory.SHOWERS -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.39f), w * 0.66f, Color(0xFFE6EEF6), Color(0xFFB5C7DA))
                val drops = if (info.intensity >= 3) 4 else 3
                drawRainDrops(count = drops, yStart = h * 0.65f, length = h * 0.20f, color = RainAccent)
            }

            WeatherCategory.SNOW,
            WeatherCategory.SNOW_GRAINS,
            WeatherCategory.SNOW_SHOWERS -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.39f), w * 0.66f, Color.White, Color(0xFFCFDFEE))
                val flakeXs = listOf(0.32f, 0.50f, 0.68f)
                flakeXs.forEachIndexed { idx, xf ->
                    val yf = if (idx == 1) 0.79f else 0.71f
                    drawCircle(
                        color = Color.White,
                        radius = w * 0.055f,
                        center = Offset(w * xf, h * yf)
                    )
                }
            }

            WeatherCategory.THUNDERSTORM -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.37f), w * 0.68f, Color(0xFFD5DFEB), Color(0xFF93A6BC))
                drawLightningBolt(Offset(w * 0.50f, h * 0.54f), w * 0.22f, h * 0.36f)
            }

            WeatherCategory.THUNDERSTORM_HAIL -> {
                drawCloudShape(Offset(w * 0.50f, h * 0.36f), w * 0.68f, Color(0xFFD5DFEB), Color(0xFF8EA1B8))
                drawLightningBolt(Offset(w * 0.44f, h * 0.54f), w * 0.19f, h * 0.32f)
                drawCircle(color = Color(0xFFEAF7FF), radius = w * 0.055f, center = Offset(w * 0.68f, h * 0.72f))
                drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(w * 0.28f, h * 0.78f))
            }
        }
    }
}

private fun DrawScope.drawMiniSun(center: Offset, radius: Float) {
    // Halo discret
    drawCircle(
        color = SunGold.copy(alpha = 0.25f),
        radius = radius * 1.6f,
        center = center
    )
    // Rayons fins
    val rays = 8
    for (i in 0 until rays) {
        val angle = i * (2.0 * PI / rays)
        val inner = radius * 1.25f
        val outer = radius * 1.72f
        drawLine(
            color = SunGold,
            start = Offset(
                center.x + cos(angle).toFloat() * inner,
                center.y + sin(angle).toFloat() * inner
            ),
            end = Offset(
                center.x + cos(angle).toFloat() * outer,
                center.y + sin(angle).toFloat() * outer
            ),
            strokeWidth = (radius * 0.20f).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF2B2), SunGold),
            center = Offset(center.x - radius * 0.2f, center.y - radius * 0.2f),
            radius = radius * 1.3f
        ),
        radius = radius,
        center = center
    )
}

private fun DrawScope.drawMiniMoon(center: Offset, radius: Float) {
    val fullMoon = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    val shadow = Path().apply {
        val sx = center.x + radius * 0.42f
        val sy = center.y - radius * 0.22f
        val sr = radius * 0.84f
        addOval(androidx.compose.ui.geometry.Rect(sx - sr, sy - sr, sx + sr, sy + sr))
    }
    val crescent = Path().apply {
        op(fullMoon, shadow, androidx.compose.ui.graphics.PathOperation.Difference)
    }
    drawCircle(color = MoonSilver.copy(alpha = 0.22f), radius = radius * 1.38f, center = center)
    drawPath(path = crescent, color = MoonSilver)
    // Étoile minuscule à côté
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = radius * 0.14f,
        center = Offset(center.x - radius * 0.95f, center.y - radius * 0.65f)
    )
}

private fun DrawScope.drawCloudShape(
    center: Offset,
    width: Float,
    topColor: Color,
    bottomColor: Color
) {
    val h = width * 0.56f
    val brush = Brush.verticalGradient(
        colors = listOf(topColor, bottomColor),
        startY = center.y - h * 0.6f,
        endY = center.y + h * 0.4f
    )
    // Base arrondie
    drawRoundRect(
        brush = brush,
        topLeft = Offset(center.x - width * 0.5f, center.y - h * 0.08f),
        size = Size(width, h * 0.48f),
        cornerRadius = CornerRadius(h * 0.26f, h * 0.26f)
    )
    // Dômes
    drawCircle(
        brush = brush,
        radius = width * 0.26f,
        center = Offset(center.x - width * 0.14f, center.y - h * 0.09f)
    )
    drawCircle(
        brush = brush,
        radius = width * 0.20f,
        center = Offset(center.x + width * 0.18f, center.y - h * 0.03f)
    )
}

private fun DrawScope.drawRainDrops(count: Int, yStart: Float, length: Float, color: Color) {
    val w = size.width
    val spacing = (w * 0.54f) / (count - 1).coerceAtLeast(1)
    val startX = w * 0.23f
    for (i in 0 until count) {
        val x = startX + spacing * i
        val yOffset = if (i % 2 == 1) length * 0.35f else 0f
        drawLine(
            color = color,
            start = Offset(x + length * 0.22f, yStart + yOffset),
            end = Offset(x, yStart + length + yOffset),
            strokeWidth = (w * 0.07f).coerceAtLeast(2.2f),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawLightningBolt(topCenter: Offset, width: Float, height: Float) {
    val path = Path().apply {
        moveTo(topCenter.x + width * 0.12f, topCenter.y)
        lineTo(topCenter.x - width * 0.38f, topCenter.y + height * 0.54f)
        lineTo(topCenter.x + width * 0.04f, topCenter.y + height * 0.54f)
        lineTo(topCenter.x - width * 0.16f, topCenter.y + height)
        lineTo(topCenter.x + width * 0.42f, topCenter.y + height * 0.38f)
        lineTo(topCenter.x - width * 0.02f, topCenter.y + height * 0.38f)
        close()
    }
    drawPath(path = path, color = SunGold)
    drawPath(path = path, color = Color.White.copy(alpha = 0.65f), style = Stroke(width = 1f))
}
