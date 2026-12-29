package com.example.ui.background

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.SceneKind
import com.example.model.TimeOfDay
import com.example.model.WeatherScene
import com.example.ui.theme.MoonSilver
import com.example.ui.theme.SkyClearDayBottom
import com.example.ui.theme.SkyClearDayMid
import com.example.ui.theme.SkyClearDayTop
import com.example.ui.theme.SkyCloudyDayBottom
import com.example.ui.theme.SkyCloudyDayMid
import com.example.ui.theme.SkyCloudyDayTop
import com.example.ui.theme.SkyCloudyNightBottom
import com.example.ui.theme.SkyCloudyNightMid
import com.example.ui.theme.SkyCloudyNightTop
import com.example.ui.theme.SkyDawnBottom
import com.example.ui.theme.SkyDawnMid
import com.example.ui.theme.SkyDawnTop
import com.example.ui.theme.SkyDeepNightBottom
import com.example.ui.theme.SkyDeepNightMid
import com.example.ui.theme.SkyDeepNightTop
import com.example.ui.theme.SkyDuskBottom
import com.example.ui.theme.SkyDuskMid
import com.example.ui.theme.SkyDuskTop
import com.example.ui.theme.SkyFogDayBottom
import com.example.ui.theme.SkyFogDayMid
import com.example.ui.theme.SkyFogDayTop
import com.example.ui.theme.SkyFogNightBottom
import com.example.ui.theme.SkyFogNightMid
import com.example.ui.theme.SkyFogNightTop
import com.example.ui.theme.SkyHailBottom
import com.example.ui.theme.SkyHailMid
import com.example.ui.theme.SkyHailTop
import com.example.ui.theme.SkyHeavyShowerBottom
import com.example.ui.theme.SkyHeavyShowerMid
import com.example.ui.theme.SkyHeavyShowerTop
import com.example.ui.theme.SkyRainDayBottom
import com.example.ui.theme.SkyRainDayMid
import com.example.ui.theme.SkyRainDayTop
import com.example.ui.theme.SkySnowDayBottom
import com.example.ui.theme.SkySnowDayMid
import com.example.ui.theme.SkySnowDayTop
import com.example.ui.theme.SkySnowNightBottom
import com.example.ui.theme.SkySnowNightMid
import com.example.ui.theme.SkySnowNightTop
import com.example.ui.theme.SkyThunderBottom
import com.example.ui.theme.SkyThunderMid
import com.example.ui.theme.SkyThunderTop
import com.example.ui.theme.SunGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fonctions de rendu Compose Canvas dédiées à chaque scène météo dynamique.
 */
object SceneRenderers {

    private fun skyPalette(scene: WeatherScene): List<Color> {
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT
        val isDawn = scene.timeOfDay == TimeOfDay.DAWN
        val isDusk = scene.timeOfDay == TimeOfDay.DUSK

        return when (scene.kind) {
            SceneKind.CLEAR_DAY -> listOf(SkyClearDayTop, SkyClearDayMid, SkyClearDayBottom)
            SceneKind.CLEAR_NIGHT -> listOf(SkyDeepNightTop, SkyDeepNightMid, SkyDeepNightBottom)
            SceneKind.CLEAR_DAWN_DUSK -> if (isDawn) {
                listOf(SkyDawnTop, SkyDawnMid, SkyDawnBottom)
            } else {
                listOf(SkyDuskTop, SkyDuskMid, SkyDuskBottom)
            }
            SceneKind.CLOUDY -> when {
                isNight -> listOf(SkyCloudyNightTop, SkyCloudyNightMid, SkyCloudyNightBottom)
                isDawn -> listOf(Color(0xFF3E4566), Color(0xFF7D637A), Color(0xFFBD8D7E))
                isDusk -> listOf(Color(0xFF2B3152), Color(0xFF634E6E), Color(0xFFA9756B))
                else -> listOf(SkyCloudyDayTop, SkyCloudyDayMid, SkyCloudyDayBottom)
            }
            SceneKind.FOG -> if (isNight) {
                listOf(SkyFogNightTop, SkyFogNightMid, SkyFogNightBottom)
            } else {
                listOf(SkyFogDayTop, SkyFogDayMid, SkyFogDayBottom)
            }
            SceneKind.RAIN -> if (isNight) {
                listOf(Color(0xFF101926), Color(0xFF1E2D40), Color(0xFF2C3F56))
            } else {
                listOf(SkyRainDayTop, SkyRainDayMid, SkyRainDayBottom)
            }
            SceneKind.HEAVY_SHOWERS -> listOf(SkyHeavyShowerTop, SkyHeavyShowerMid, SkyHeavyShowerBottom)
            SceneKind.SNOW -> if (isNight) {
                listOf(SkySnowNightTop, SkySnowNightMid, SkySnowNightBottom)
            } else {
                listOf(SkySnowDayTop, SkySnowDayMid, SkySnowDayBottom)
            }
            SceneKind.THUNDERSTORM -> listOf(SkyThunderTop, SkyThunderMid, SkyThunderBottom)
            SceneKind.HAIL -> listOf(SkyHailTop, SkyHailMid, SkyHailBottom)
        }
    }

    fun DrawScope.drawScene(
        scene: WeatherScene,
        engine: ParticleEngine,
        alpha: Float
    ) {
        if (alpha <= 0.005f) return

        val colors = skyPalette(scene).map { it.copy(alpha = it.alpha * alpha) }
        drawRect(
            brush = Brush.verticalGradient(
                colors = colors,
                startY = 0f,
                endY = size.height
            )
        )

        val time = engine.elapsedSeconds
        val isNight = scene.timeOfDay == TimeOfDay.NIGHT

        when (scene.kind) {
            SceneKind.CLEAR_DAY -> {
                drawSunWithHalo(
                    center = Offset(size.width * 0.80f, size.height * 0.16f),
                    time = time,
                    alpha = alpha,
                    warmColor = SunGold,
                    sizeFactor = 1.0f
                )
            }

            SceneKind.CLEAR_NIGHT -> {
                drawStars(engine, time, alpha)
                drawCrescentMoon(
                    center = Offset(size.width * 0.78f, size.height * 0.16f),
                    radius = size.minDimension * 0.068f,
                    alpha = alpha
                )
                if (scene.cloudCoverage > 0.1f) {
                    drawClouds(engine, scene.cloudCoverage, isNight = true, isStormy = false, alpha = alpha * 0.55f)
                }
            }

            SceneKind.CLEAR_DAWN_DUSK -> {
                val sunY = if (scene.timeOfDay == TimeOfDay.DAWN) 0.44f else 0.48f
                drawHorizonGlow(yFraction = sunY, alpha = alpha, isDawn = scene.timeOfDay == TimeOfDay.DAWN)
                drawSunWithHalo(
                    center = Offset(size.width * 0.50f, size.height * sunY),
                    time = time,
                    alpha = alpha * 0.85f,
                    warmColor = Color(0xFFFFB26B),
                    sizeFactor = 1.25f
                )
                if (scene.cloudCoverage > 0.1f) {
                    drawClouds(engine, scene.cloudCoverage, isNight = false, isStormy = false, alpha = alpha * 0.45f)
                }
            }

            SceneKind.CLOUDY -> {
                if (isNight) {
                    drawStars(engine, time, alpha * 0.45f)
                } else if (scene.cloudCoverage < 0.75f) {
                    drawSunWithHalo(
                        center = Offset(size.width * 0.82f, size.height * 0.14f),
                        time = time,
                        alpha = alpha * 0.55f,
                        warmColor = SunGold,
                        sizeFactor = 0.8f
                    )
                }
                drawClouds(engine, scene.cloudCoverage, isNight = isNight, isStormy = false, alpha = alpha)
            }

            SceneKind.FOG -> {
                drawFogLayers(engine, isNight = isNight, alpha = alpha)
            }

            SceneKind.RAIN -> {
                drawClouds(engine, coverage = 0.92f, isNight = isNight, isStormy = true, alpha = alpha * 0.75f)
                val rainCount = when (scene.intensity) {
                    0, 1 -> 44
                    2 -> 76
                    else -> 108
                }
                drawRain(
                    engine = engine,
                    count = rainCount,
                    windSpeedKmh = scene.windSpeedKmh,
                    alpha = alpha * if (scene.intensity <= 1) 0.75f else 0.95f
                )
                drawRect(
                    color = Color(0xFFCADAE8).copy(alpha = 0.06f * alpha)
                )
            }

            SceneKind.HEAVY_SHOWERS -> {
                drawClouds(engine, coverage = 1.0f, isNight = true, isStormy = true, alpha = alpha * 0.85f)
                drawRain(
                    engine = engine,
                    count = ParticleEngine.MAX_RAIN,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 28.0),
                    alpha = alpha
                )
                drawRect(color = Color(0xFF1A2636).copy(alpha = 0.14f * alpha))
            }

            SceneKind.SNOW -> {
                drawClouds(engine, coverage = 0.8f, isNight = isNight, isStormy = false, alpha = alpha * 0.65f)
                val snowCount = when (scene.intensity) {
                    0, 1 -> 40
                    2 -> 64
                    else -> ParticleEngine.MAX_SNOW
                }
                drawSnow(engine, snowCount, alpha)
            }

            SceneKind.THUNDERSTORM -> {
                drawClouds(engine, coverage = 1.0f, isNight = true, isStormy = true, alpha = alpha * 0.9f)
                drawRain(
                    engine = engine,
                    count = ParticleEngine.MAX_RAIN,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 30.0),
                    alpha = alpha
                )
                if (engine.lightningAlpha > 0.02f) {
                    drawLightning(
                        xFraction = engine.lightningBoltX,
                        seed = engine.lightningBoltSeed,
                        flashAlpha = engine.lightningAlpha * alpha
                    )
                }
            }

            SceneKind.HAIL -> {
                drawClouds(engine, coverage = 1.0f, isNight = true, isStormy = true, alpha = alpha * 0.9f)
                drawRain(
                    engine = engine,
                    count = 72,
                    windSpeedKmh = maxOf(scene.windSpeedKmh, 26.0),
                    alpha = alpha * 0.65f
                )
                drawHail(engine, windSpeedKmh = maxOf(scene.windSpeedKmh, 24.0), alpha = alpha)
                if (engine.lightningAlpha > 0.04f) {
                    drawRect(color = Color.White.copy(alpha = engine.lightningAlpha * 0.25f * alpha))
                }
            }
        }
    }

    private fun DrawScope.drawSunWithHalo(
        center: Offset,
        time: Float,
        alpha: Float,
        warmColor: Color,
        sizeFactor: Float
    ) {
        val pulse = 1f + sin(time * 0.85f) * 0.06f
        val baseRadius = size.minDimension * 0.095f * sizeFactor

        // Halo atmosphérique large
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    warmColor.copy(alpha = 0.42f * alpha),
                    warmColor.copy(alpha = 0.14f * alpha),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius * 4.4f * pulse
            ),
            radius = baseRadius * 4.4f * pulse,
            center = center
        )

        // Rayons solaires très doux
        val rayCount = 8
        for (i in 0 until rayCount) {
            val angle = (i * (2f * PI / rayCount)) + time * 0.04f
            val inner = baseRadius * 1.15f
            val outer = baseRadius * (2.35f + sin(time * 0.6f + i) * 0.22f)
            val start = Offset(
                center.x + cos(angle).toFloat() * inner,
                center.y + sin(angle).toFloat() * inner
            )
            val end = Offset(
                center.x + cos(angle).toFloat() * outer,
                center.y + sin(angle).toFloat() * outer
            )
            drawLine(
                color = warmColor.copy(alpha = 0.14f * alpha),
                start = start,
                end = end,
                strokeWidth = 10f * sizeFactor,
                cap = StrokeCap.Round
            )
        }

        // Disque solaire lumineux
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF8DC).copy(alpha = 0.96f * alpha),
                    warmColor.copy(alpha = 0.82f * alpha),
                    warmColor.copy(alpha = 0f)
                ),
                center = center,
                radius = baseRadius * 1.4f
            ),
            radius = baseRadius * 1.4f,
            center = center
        )
    }

    private fun DrawScope.drawHorizonGlow(yFraction: Float, alpha: Float, isDawn: Boolean) {
        val glowColor = if (isDawn) Color(0xFFFFB07A) else Color(0xFFFF7F5E)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.55f * alpha),
                    glowColor.copy(alpha = 0.16f * alpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, size.height * yFraction),
                radius = size.width * 0.9f
            )
        )
    }

    private fun DrawScope.drawCrescentMoon(center: Offset, radius: Float, alpha: Float) {
        // Halo nocturne
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    MoonSilver.copy(alpha = 0.24f * alpha),
                    MoonSilver.copy(alpha = 0.06f * alpha),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 3.8f
            ),
            radius = radius * 3.8f,
            center = center
        )

        // Croissant dessiné par superposition douce
        drawCircle(
            color = MoonSilver.copy(alpha = 0.92f * alpha),
            radius = radius,
            center = center
        )
        drawCircle(
            color = SkyDeepNightTop.copy(alpha = 0.96f * alpha),
            radius = radius * 0.88f,
            center = Offset(center.x + radius * 0.36f, center.y - radius * 0.22f)
        )
    }

    private fun DrawScope.drawStars(engine: ParticleEngine, time: Float, alpha: Float) {
        for (star in engine.stars) {
            val twinkle = 0.35f + 0.65f * ((sin(time * star.speed + star.phase) + 1f) * 0.5f)
            drawCircle(
                color = Color.White.copy(alpha = twinkle * alpha * 0.85f),
                radius = star.radius,
                center = Offset(star.x * size.width, star.y * size.height)
            )
        }
    }

    private fun DrawScope.drawClouds(
        engine: ParticleEngine,
        coverage: Float,
        isNight: Boolean,
        isStormy: Boolean,
        alpha: Float
    ) {
        val activeClouds = (engine.clouds.size * coverage.coerceIn(0.25f, 1f)).toInt().coerceAtLeast(3)
        val baseColor = when {
            isStormy -> Color(0xFF283447)
            isNight -> Color(0xFF4B5E7A)
            else -> Color(0xFFEAF2FA)
        }

        for (i in 0 until activeClouds) {
            val cloud = engine.clouds[i]
            val cx = cloud.x * size.width
            val cy = cloud.y * size.height
            val w = size.width * 0.34f * cloud.scale
            val h = w * 0.32f
            val layerAlpha = when (cloud.layer) {
                0 -> 0.14f
                1 -> 0.20f
                else -> 0.26f
            } * cloud.alphaFactor * alpha

            val c = baseColor.copy(alpha = layerAlpha)
            // Silhouette multicouches douce et arrondie
            drawOval(
                color = c,
                topLeft = Offset(cx - w * 0.5f, cy - h * 0.15f),
                size = Size(w, h * 0.72f)
            )
            drawCircle(
                color = c,
                radius = h * 0.48f,
                center = Offset(cx - w * 0.18f, cy - h * 0.08f)
            )
            drawCircle(
                color = c,
                radius = h * 0.58f,
                center = Offset(cx + w * 0.06f, cy - h * 0.20f)
            )
            drawCircle(
                color = c,
                radius = h * 0.40f,
                center = Offset(cx + w * 0.26f, cy - h * 0.02f)
            )
        }
    }

    private fun DrawScope.drawFogLayers(engine: ParticleEngine, isNight: Boolean, alpha: Float) {
        val fogColor = if (isNight) Color(0xFF8EA0B5) else Color(0xFFF0F4F8)
        for (band in engine.fogBands) {
            val w = size.width * band.widthFraction
            val h = size.height * band.heightFraction
            val left = band.x * size.width - w * 0.5f
            val top = band.y * size.height
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        fogColor.copy(alpha = band.alpha * alpha),
                        Color.Transparent
                    ),
                    startY = top,
                    endY = top + h
                ),
                topLeft = Offset(left, top),
                size = Size(w, h)
            )
        }
    }

    private fun DrawScope.drawRain(
        engine: ParticleEngine,
        count: Int,
        windSpeedKmh: Double,
        alpha: Float
    ) {
        val slant = ((windSpeedKmh / 28.0).toFloat().coerceIn(0.10f, 1.4f)) * 0.018f
        val safeCount = count.coerceIn(0, engine.rainDrops.size)
        for (i in 0 until safeCount) {
            val drop = engine.rainDrops[i]
            val startX = drop.x * size.width
            val startY = drop.y * size.height
            val endX = startX + slant * size.width
            val endY = startY + drop.length * size.height
            drawLine(
                color = Color(0xFFD5ECFF).copy(alpha = drop.alpha * alpha),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = drop.thickness,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawSnow(engine: ParticleEngine, count: Int, alpha: Float) {
        val safeCount = count.coerceIn(0, engine.snowFlakes.size)
        for (i in 0 until safeCount) {
            val flake = engine.snowFlakes[i]
            drawCircle(
                color = Color.White.copy(alpha = flake.alpha * alpha),
                radius = flake.radius,
                center = Offset(flake.x * size.width, flake.y * size.height)
            )
        }
    }

    private fun DrawScope.drawHail(engine: ParticleEngine, windSpeedKmh: Double, alpha: Float) {
        val slant = ((windSpeedKmh / 25.0).toFloat().coerceIn(0.2f, 1.2f)) * 10f
        for (hail in engine.hailStones) {
            val cx = hail.x * size.width
            val cy = hail.y * size.height
            drawLine(
                color = Color(0xFFEAF7FF).copy(alpha = hail.alpha * 0.55f * alpha),
                start = Offset(cx - slant * 0.5f, cy - hail.size * 3f),
                end = Offset(cx, cy),
                strokeWidth = hail.size * 0.65f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White.copy(alpha = hail.alpha * alpha),
                radius = hail.size,
                center = Offset(cx, cy)
            )
        }
    }

    private fun DrawScope.drawLightning(xFraction: Float, seed: Int, flashAlpha: Float) {
        // Flash lumineux bref sur le ciel
        drawRect(
            color = Color(0xFFEAF2FF).copy(alpha = flashAlpha * 0.34f)
        )

        // Éclair ramifié subtil et court
        val rng = Random(seed)
        val path = Path()
        var currentX = xFraction * size.width
        var currentY = size.height * 0.04f
        path.moveTo(currentX, currentY)
        repeat(7) {
            currentX += (rng.nextFloat() - 0.5f) * size.width * 0.11f
            currentY += size.height * (0.04f + rng.nextFloat() * 0.04f)
            path.lineTo(currentX, currentY)
        }
        drawPath(
            path = path,
            color = Color(0xFFF3F8FF).copy(alpha = flashAlpha * 0.85f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
        drawPath(
            path = path,
            color = Color(0xFFB5D8FF).copy(alpha = flashAlpha * 0.38f),
            style = Stroke(width = 12f, cap = StrokeCap.Round)
        )
    }
}
