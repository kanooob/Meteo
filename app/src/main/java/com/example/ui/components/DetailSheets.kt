package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AirQualityStatus
import com.example.model.MetricDetailType
import com.example.model.MoonInfo
import com.example.model.TemperatureUnit
import com.example.model.WeatherFormatter
import com.example.model.WeatherSnapshot
import com.example.model.WindSpeedUnit
import com.example.model.WmoWeather
import com.example.ui.theme.RainAccent
import com.example.ui.theme.SunGold
import com.example.ui.theme.TempCool
import com.example.ui.theme.TempFreeze
import com.example.ui.theme.TempHot
import com.example.ui.theme.TempMild
import com.example.ui.theme.TempWarm
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Feuille modale détaillée ouverte au clic sur n'importe quelle tuile ou carte météo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricDetailSheet(
    metric: MetricDetailType,
    snapshot: WeatherSnapshot,
    tempUnit: TemperatureUnit,
    windUnit: WindSpeedUnit,
    moonInfo: MoonInfo,
    nowEpochMillis: Long,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val icon = metric.icon()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF131B2A),
        contentColor = Color.White,
        modifier = Modifier.testTag("metric_detail_sheet_${metric.name.lowercase(Locale.ROOT)}")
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
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = metric.labelFr,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_metric_detail_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondaryWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (metric) {
                MetricDetailType.TEMPERATURE -> TemperatureDetailContent(snapshot, tempUnit)
                MetricDetailType.WIND -> WindDetailContent(snapshot, windUnit)
                MetricDetailType.HUMIDITY -> HumidityDetailContent(snapshot, tempUnit)
                MetricDetailType.PRESSURE -> PressureDetailContent(snapshot)
                MetricDetailType.UV -> UvDetailContent(snapshot)
                MetricDetailType.PRECIPITATION -> PrecipitationDetailContent(snapshot)
                MetricDetailType.SUN_MOON -> SunMoonDetailContent(snapshot, moonInfo, nowEpochMillis)
                MetricDetailType.MOON -> MoonDetailContent(snapshot, moonInfo, nowEpochMillis)
                MetricDetailType.AIR_QUALITY -> AirQualityDetailContent(snapshot)
                MetricDetailType.HOURLY -> HourlyDetailContent(snapshot, tempUnit, windUnit)
                MetricDetailType.DAILY -> DailyDetailContent(snapshot, tempUnit, windUnit)
            }
        }
    }
}

private fun MetricDetailType.icon(): ImageVector = when (this) {
    MetricDetailType.TEMPERATURE -> Icons.Rounded.Thermostat
    MetricDetailType.WIND -> Icons.Rounded.Air
    MetricDetailType.HUMIDITY -> Icons.Rounded.WaterDrop
    MetricDetailType.PRESSURE -> Icons.Rounded.Speed
    MetricDetailType.UV -> Icons.Rounded.WbSunny
    MetricDetailType.PRECIPITATION -> Icons.Rounded.WaterDrop
    MetricDetailType.SUN_MOON -> Icons.Rounded.WbTwilight
    MetricDetailType.MOON -> Icons.Rounded.Bedtime
    MetricDetailType.AIR_QUALITY -> Icons.Rounded.Grain
    MetricDetailType.HOURLY -> Icons.Rounded.Schedule
    MetricDetailType.DAILY -> Icons.Rounded.CalendarMonth
}

@Composable
private fun TemperatureDetailContent(snapshot: WeatherSnapshot, tempUnit: TemperatureUnit) {
    val current = snapshot.current
    val today = snapshot.daily.firstOrNull()
    val next24 = snapshot.hourly.take(24)

    MetricHeroValue(
        primary = WeatherFormatter.formatTemp(current.temperatureC, tempUnit, includeUnit = true),
        secondary = "Ressenti ${WeatherFormatter.formatTemp(current.apparentTemperatureC, tempUnit, includeUnit = true)}" +
            (today?.let { " • Max ${WeatherFormatter.formatTemp(it.tempMaxC, tempUnit)} / Min ${WeatherFormatter.formatTemp(it.tempMinC, tempUnit)}" } ?: "")
    )
    Spacer(modifier = Modifier.height(10.dp))
    val delta = current.apparentTemperatureC - current.temperatureC
    val explanation = when {
        delta <= -2.5 -> "Le vent ou l'air sec accentue la sensation de fraîcheur par rapport à la température mesurée."
        delta >= 2.5 -> "L'humidité et/ou le soleil renforcent la sensation de chaleur par rapport au thermomètre."
        else -> "La température ressentie est très proche de la température réelle mesurée sous abri."
    }
    ExplanationCard(explanation)

    Spacer(modifier = Modifier.height(16.dp))
    Text("Évolution sur 24 h", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    SimpleLineChart(
        values = next24.map { it.temperatureC.toFloat() },
        labels = next24.mapIndexed { idx, h ->
            if (idx == 0) "Maint." else WeatherFormatter.formatHourLabel(h.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds)
        },
        lineColor = TempWarm,
        fillTopColor = TempHot.copy(alpha = 0.28f),
        unitFormatter = { WeatherFormatter.formatTemp(it.toDouble(), tempUnit) },
        contentDesc = "Courbe des températures sur les 24 prochaines heures"
    )
    Spacer(modifier = Modifier.height(14.dp))
    HourlyMetricList(
        rows = next24.take(12).map { h ->
            Triple(
                WeatherFormatter.formatHourLabel(h.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds),
                WmoWeather.fromCode(h.weatherCode).labelFr,
                WeatherFormatter.formatTemp(h.temperatureC, tempUnit)
            )
        }
    )
}

@Composable
private fun WindDetailContent(snapshot: WeatherSnapshot, windUnit: WindSpeedUnit) {
    val current = snapshot.current
    val next24 = snapshot.hourly.take(24)
    val fromCardinal = WmoWeather.windDirectionLabel(current.windDirectionDeg)
    val toCardinal = WmoWeather.windToDirectionLabel(current.windDirectionDeg)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        MetricHeroValue(
            primary = WeatherFormatter.formatWind(current.windSpeedKmh, windUnit),
            secondary = "Rafales ${WeatherFormatter.formatWind(current.windGustsKmh, windUnit)} • D'où : $fromCardinal (${current.windDirectionDeg.roundToInt()}°) → vers $toCardinal",
            modifier = Modifier.weight(1f)
        )
        Canvas(
            modifier = Modifier
                .size(64.dp)
                .semantics {
                    contentDescription = "Vent venant de $fromCardinal et soufflant vers $toCardinal"
                }
        ) {
            val r = size.minDimension * 0.44f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = r,
                center = center,
                style = Stroke(width = 3f)
            )
            // Convention claire : la flèche pointe dans le sens où souffle le vent (+180°).
            rotate(degrees = (current.windDirectionDeg + 180.0).toFloat(), pivot = center) {
                val arrow = Path().apply {
                    moveTo(center.x, center.y - r * 0.72f)
                    lineTo(center.x + r * 0.34f, center.y + r * 0.44f)
                    lineTo(center.x, center.y + r * 0.16f)
                    lineTo(center.x - r * 0.34f, center.y + r * 0.44f)
                    close()
                }
                drawPath(path = arrow, color = RainAccent)
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    val windNote = when {
        current.windGustsKmh >= 75.0 -> "Rafales très fortes : prudence près des arbres et sur la route."
        current.windGustsKmh >= 50.0 -> "Vent soutenu avec rafales sensibles. Objets légers à sécuriser."
        current.windSpeedKmh >= 20.0 -> "Brise modérée à assez fraîche, bien ressentie en terrain dégagé."
        else -> "Vent faible à calme, peu d'effet sur la sensation thermique."
    }
    ExplanationCard("$windNote La flèche indique la direction vers laquelle souffle le vent.")

    val speeds = next24.mapNotNull { it.windSpeedKmh?.toFloat() }
    if (speeds.size >= 3) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("Vent prévu (24 h)", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
        Spacer(modifier = Modifier.height(8.dp))
        SimpleBarChart(
            values = next24.map { (it.windSpeedKmh ?: 0.0).toFloat() },
            labels = next24.map { WeatherFormatter.formatHourLabel(it.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds) },
            maxReference = maxOf(40f, (next24.maxOfOrNull { it.windGustsKmh ?: it.windSpeedKmh ?: 0.0 } ?: 40.0).toFloat()),
            barColor = RainAccent,
            contentDesc = "Histogramme du vent sur les 24 prochaines heures"
        )
        Spacer(modifier = Modifier.height(12.dp))
        HourlyMetricList(
            rows = next24.take(12).map { h ->
                val dir = h.windDirectionDeg?.let { WmoWeather.windDirectionLabel(it) } ?: "—"
                val gust = h.windGustsKmh?.let { " (rafales ${WeatherFormatter.formatWind(it, windUnit)})" } ?: ""
                Triple(
                    WeatherFormatter.formatHourLabel(h.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds),
                    "Direction $dir$gust",
                    h.windSpeedKmh?.let { WeatherFormatter.formatWind(it, windUnit) } ?: "—"
                )
            }
        )
    } else {
        Spacer(modifier = Modifier.height(12.dp))
        ExplanationCard("Actualisez la ville pour charger la courbe horaire détaillée du vent.")
    }
}

@Composable
private fun HumidityDetailContent(snapshot: WeatherSnapshot, tempUnit: TemperatureUnit) {
    val current = snapshot.current
    val dewPoint = current.dewPointC ?: snapshot.hourly.firstOrNull()?.dewPointC
    val dewLabel = dewPoint?.let { WeatherFormatter.formatTemp(it, tempUnit, includeUnit = true) } ?: "—"

    MetricHeroValue(
        primary = "${current.relativeHumidity}\u00A0%",
        secondary = "${WmoWeather.humidityComfortLabel(current.relativeHumidity)} • Point de rosée $dewLabel"
    )
    Spacer(modifier = Modifier.height(10.dp))
    ExplanationCard(
        "L'humidité relative mesure la quantité de vapeur d'eau dans l'air. " +
            "Plus le point de rosée ($dewLabel) est proche de la température réelle, plus l'air paraît lourd ou propice à la condensation (brouillard, rosée)."
    )

    val humidities = snapshot.hourly.take(24).mapNotNull { it.relativeHumidity?.toFloat() }
    if (humidities.size >= 3) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("Humidité prévue (24 h)", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
        Spacer(modifier = Modifier.height(8.dp))
        SimpleLineChart(
            values = snapshot.hourly.take(24).map { (it.relativeHumidity ?: current.relativeHumidity).toFloat() },
            labels = snapshot.hourly.take(24).map { WeatherFormatter.formatHourLabel(it.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds) },
            lineColor = TempCool,
            fillTopColor = RainAccent.copy(alpha = 0.25f),
            unitFormatter = { "${it.roundToInt()}\u00A0%" },
            contentDesc = "Courbe d'humidité sur les 24 prochaines heures"
        )
    }
}

@Composable
private fun PressureDetailContent(snapshot: WeatherSnapshot) {
    val current = snapshot.current
    val trend = computePressureTrend(snapshot)

    MetricHeroValue(
        primary = WeatherFormatter.formatPressure(current.pressureHpa),
        secondary = "${WmoWeather.pressureLabel(current.pressureHpa)} • ${trend.detailLabelFr}"
    )
    Spacer(modifier = Modifier.height(10.dp))
    ExplanationCard(
        "Au niveau de la mer, la pression moyenne est d'environ 1013 hPa. " +
            "Une baisse annonce souvent l'arrivée de nuages ou de perturbations ; une hausse accompagne généralement un temps plus calme et dégagé."
    )

    val pressures = snapshot.hourly.take(24).mapNotNull { it.pressureHpa?.toFloat() }
    if (pressures.size >= 3) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("Évolution de la pression (24 h)", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
        Spacer(modifier = Modifier.height(8.dp))
        SimpleLineChart(
            values = snapshot.hourly.take(24).map { (it.pressureHpa ?: current.pressureHpa).toFloat() },
            labels = snapshot.hourly.take(24).map { WeatherFormatter.formatHourLabel(it.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds) },
            lineColor = Color.White,
            fillTopColor = TempCool.copy(alpha = 0.20f),
            unitFormatter = { "${it.roundToInt()} hPa" },
            contentDesc = "Courbe de pression atmosphérique sur 24 heures"
        )
    }
}

@Composable
private fun UvDetailContent(snapshot: WeatherSnapshot) {
    val todayMax = snapshot.daily.firstOrNull()?.uvIndexMax ?: 0.0
    val currentUv = snapshot.hourly.firstOrNull()?.uvIndex ?: 0.0
    val level = WmoWeather.uvLevelLabel(todayMax)
    val advice = when {
        todayMax >= 8 -> "Indice très fort : évitez le soleil direct entre 12 h et 16 h, chapeau, lunettes et crème SPF 50+."
        todayMax >= 6 -> "Indice élevé : protection solaire indispensable (crème SPF 30+, lunettes, ombre régulière)."
        todayMax >= 3 -> "Indice modéré : portez lunettes et crème solaire lors des expositions prolongées."
        else -> "Indice faible : risque solaire réduit pour la journée."
    }

    MetricHeroValue(
        primary = "Max ${todayMax.roundToInt()}",
        secondary = "$level" + if (snapshot.hourly.firstOrNull()?.uvIndex != null) " • Actuel ${String.format(Locale.FRANCE, "%.1f", currentUv)}" else ""
    )
    Spacer(modifier = Modifier.height(10.dp))
    ExplanationCard(advice)

    val uvs = snapshot.hourly.take(24).mapNotNull { it.uvIndex?.toFloat() }
    if (uvs.size >= 3) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("Indice UV heure par heure", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
        Spacer(modifier = Modifier.height(8.dp))
        SimpleBarChart(
            values = snapshot.hourly.take(24).map { (it.uvIndex ?: 0.0).toFloat() },
            labels = snapshot.hourly.take(24).map { WeatherFormatter.formatHourLabel(it.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds) },
            maxReference = maxOf(10f, todayMax.toFloat()),
            barColor = TempWarm,
            contentDesc = "Histogramme de l'indice UV sur 24 heures"
        )
    }
}

@Composable
private fun PrecipitationDetailContent(snapshot: WeatherSnapshot) {
    val next24 = snapshot.hourly.take(24)
    val summary = computePrecipitationSummary(snapshot)

    MetricHeroValue(
        primary = WeatherFormatter.formatPrecipitationMm(summary.totalMm24h),
        secondary = "Cumul sur 24 heures • Probabilité maximale ${summary.maxProbabilityPercent}\u00A0%"
    )
    Spacer(modifier = Modifier.height(10.dp))
    ExplanationCard(
        "La probabilité exprime la chance d'observer au moins une faible averse sur la zone durant l'heure. " +
            "Le cumul en millimètres correspond à la hauteur d'eau tombée au sol."
    )

    Spacer(modifier = Modifier.height(16.dp))
    Text("Probabilités de pluie (24 h)", style = MaterialTheme.typography.titleSmall, color = TextSecondaryWhite)
    Spacer(modifier = Modifier.height(8.dp))
    SimpleBarChart(
        values = next24.map { it.precipitationProbability.toFloat() },
        labels = next24.map { WeatherFormatter.formatHourLabel(it.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds) },
        maxReference = 100f,
        barColor = RainAccent,
        contentDesc = "Probabilité de précipitations heure par heure"
    )
    Spacer(modifier = Modifier.height(12.dp))
    HourlyMetricList(
        rows = next24.map { h ->
            Triple(
                WeatherFormatter.formatHourLabel(h.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds),
                "${h.precipitationProbability}\u00A0%",
                WeatherFormatter.formatPrecipitationMm(h.precipitationMm)
            )
        }
    )
}

@Composable
private fun SunMoonDetailContent(
    snapshot: WeatherSnapshot,
    moonInfo: MoonInfo,
    nowEpochMillis: Long
) {
    val sun = snapshot.sunStatus(nowEpochMillis)
    val cityZone = com.example.model.SunCalculator.resolveZoneId(snapshot.timezone, snapshot.utcOffsetSeconds)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        MiniMoonPhaseDisc(
            moonInfo = moonInfo,
            modifier = Modifier
                .size(72.dp)
                .semantics { contentDescription = "Phase de la lune : ${moonInfo.phase.labelFr}" }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = moonInfo.phase.labelFr + if (moonInfo.isDemo) " (Démo)" else "",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = "${moonInfo.illuminationPercent}\u00A0% éclairée • Âge ${moonInfo.formatAgeDays()}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryWhite
            )
            Text(
                text = if (moonInfo.isSouthernHemisphere) "Hémisphère sud (orientation inversée)" else "Hémisphère nord",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiaryWhite
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    ExplanationCard(moonInfo.skyEffectDescriptionFr)

    Spacer(modifier = Modifier.height(14.dp))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            KeyValueLine("Lever du soleil", sun.sunriseLabel)
            KeyValueLine("Coucher du soleil", sun.sunsetLabel)
            if (sun.nextSunriseLabel != null && sun.phase != com.example.model.SunPhase.DAYLIGHT) {
                KeyValueLine("Prochain lever", sun.nextSunriseLabel)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            KeyValueLine("Lever de la lune", moonInfo.formatMoonrise(cityZone))
            KeyValueLine("Coucher de la lune", moonInfo.formatMoonset(cityZone))
            KeyValueLine("Position actuelle", moonInfo.horizonStatusFr)
            KeyValueLine("Prochaine pleine lune", moonInfo.formatNextFullMoon())
            KeyValueLine("Prochaine nouvelle lune", moonInfo.formatNextNewMoon())
            KeyValueLine("Fuseau de la ville", "${sun.cityLocalTimeLabel} (${sun.timezoneOffsetLabel})")
        }
    }
}

@Composable
private fun MoonDetailContent(
    snapshot: WeatherSnapshot,
    moonInfo: MoonInfo,
    nowEpochMillis: Long
) {
    val sun = snapshot.sunStatus(nowEpochMillis)
    val cityZone = com.example.model.SunCalculator.resolveZoneId(snapshot.timezone, snapshot.utcOffsetSeconds)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        MiniMoonPhaseDisc(
            moonInfo = moonInfo,
            modifier = Modifier
                .size(80.dp)
                .semantics { contentDescription = "Phase de la lune : ${moonInfo.phase.labelFr}" }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = moonInfo.phase.labelFr + if (moonInfo.isDemo) " (Démo)" else "",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = "${moonInfo.illuminationPercent}\u00A0% éclairée • Âge ${moonInfo.formatAgeDays()}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryWhite
            )
            Text(
                text = moonInfo.horizonStatusFr,
                style = MaterialTheme.typography.bodySmall,
                color = if (moonInfo.isAboveHorizon) Color(0xFFD6E6FF) else TextTertiaryWhite
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    ExplanationCard(
        moonInfo.skyEffectDescriptionFr +
            if (moonInfo.isDemo) " En mode démo, seule la phase affichée est simulée : les heures de lever, de coucher et la hauteur dans le ciel restent calculées pour la ville réelle." else ""
    )

    Spacer(modifier = Modifier.height(14.dp))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            KeyValueLine("Lever de la lune", moonInfo.formatMoonrise(cityZone))
            KeyValueLine("Coucher de la lune", moonInfo.formatMoonset(cityZone))
            KeyValueLine("Azimut actuel", "${moonInfo.azimuthDeg.roundToInt()}° (${WmoWeather.windDirectionLabel(moonInfo.azimuthDeg)})")
            KeyValueLine("Hauteur sur l'horizon", "${moonInfo.altitudeDeg.roundToInt()}°")
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            KeyValueLine("Orientation", if (moonInfo.isSouthernHemisphere) "Hémisphère sud" else "Hémisphère nord")
            KeyValueLine("Prochaine pleine lune", moonInfo.formatNextFullMoon())
            KeyValueLine("Prochaine nouvelle lune", moonInfo.formatNextNewMoon())
            KeyValueLine("Fuseau de la ville", "${sun.cityLocalTimeLabel} (${sun.timezoneOffsetLabel})")
        }
    }
}

@Composable
private fun AirQualityDetailContent(snapshot: WeatherSnapshot) {
    val current = snapshot.current
    val isUnreachable = snapshot.airQualityStatus == AirQualityStatus.UNREACHABLE ||
        (current.dustUgM3 == null && current.pm10UgM3 == null && current.pm25UgM3 == null)

    if (isUnreachable) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFFFD86B).copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFFFFD86B).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = Color(0xFFFFD86B),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Source qualité de l'air injoignable",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFD86B)
                    )
                    Text(
                        text = "Les mesures de poussières, PM10 et PM2,5 n'ont pas pu être récupérées depuis Open-Meteo Air Quality lors de la dernière mise à jour.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }
            }
        }
        return
    }

    val pm25 = current.pm25UgM3 ?: 0.0
    val qualityLabel = when {
        pm25 >= 50.0 -> "Dégradée"
        pm25 >= 25.0 -> "Médiocre"
        pm25 >= 12.0 -> "Moyenne"
        else -> "Bonne"
    }
    MetricHeroValue(
        primary = qualityLabel,
        secondary = "PM2,5 : ${fmtUg(current.pm25UgM3)} • PM10 : ${fmtUg(current.pm10UgM3)}"
    )
    Spacer(modifier = Modifier.height(10.dp))
    ExplanationCard(
        "Les particules fines (PM2,5 et PM10) et les poussières désertiques influencent directement la visibilité, " +
            "la teinte du ciel et le confort respiratoire en extérieur."
    )
    Spacer(modifier = Modifier.height(14.dp))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            KeyValueLine("PM2,5 (particules fines)", fmtUg(current.pm25UgM3))
            KeyValueLine("PM10 (particules inhalables)", fmtUg(current.pm10UgM3))
            KeyValueLine("Poussières (sable / minérales)", fmtUg(current.dustUgM3))
        }
    }
}

@Composable
private fun HourlyDetailContent(
    snapshot: WeatherSnapshot,
    tempUnit: TemperatureUnit,
    windUnit: WindSpeedUnit
) {
    ExplanationCard("Prévisions heure par heure sur les 48 prochaines heures dans le fuseau horaire local de la ville.")
    Spacer(modifier = Modifier.height(12.dp))
    val next48 = snapshot.hourly.take(48)
    next48.forEachIndexed { idx, h ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = if (idx == 0) "Maintenant" else WeatherFormatter.formatHourLabel(h.timeIso, snapshot.timezone, snapshot.utcOffsetSeconds),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.width(86.dp)
            )
            val effectiveCode = effectiveHourlyWeatherCode(h)
            WeatherVectorIcon(weatherCode = effectiveCode, isDay = h.isDay, size = 24.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = WmoWeather.fromCode(effectiveCode).labelFr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
                val extras = buildList {
                    add("Pluie ${h.precipitationProbability} %")
                    h.windSpeedKmh?.let { add(WeatherFormatter.formatWind(it, windUnit)) }
                }.joinToString(" • ")
                Text(text = extras, style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            }
            Text(
                text = WeatherFormatter.formatTemp(h.temperatureC, tempUnit),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
        if (idx < next48.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    }
}

@Composable
private fun DailyDetailContent(
    snapshot: WeatherSnapshot,
    tempUnit: TemperatureUnit,
    windUnit: WindSpeedUnit
) {
    ExplanationCard("Tendance des 10 prochains jours : températures extrêmes, risque de précipitations, vent max et indice UV.")
    Spacer(modifier = Modifier.height(12.dp))
    snapshot.daily.forEachIndexed { idx, d ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp)
        ) {
            Text(
                text = WeatherFormatter.formatDayLabel(d.dateIso, idx),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.width(86.dp)
            )
            WeatherVectorIcon(weatherCode = effectiveDailyWeatherCode(d), isDay = true, size = 26.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pluie ${d.precipitationProbabilityMax}\u00A0% • UV ${d.uvIndexMax.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWhite
                )
                Text(
                    text = "Vent max ${WeatherFormatter.formatWind(d.windSpeedMaxKmh, windUnit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiaryWhite
                )
            }
            Text(
                text = "${WeatherFormatter.formatTemp(d.tempMinC, tempUnit)} / ${WeatherFormatter.formatTemp(d.tempMaxC, tempUnit)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
        if (idx < snapshot.daily.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    }
}

@Composable
private fun MetricHeroValue(primary: String, secondary: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = primary,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Light,
            color = Color.White
        )
        Text(
            text = secondary,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondaryWhite
        )
    }
}

@Composable
private fun ExplanationCard(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun KeyValueLine(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondaryWhite)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun HourlyMetricList(rows: List<Triple<String, String, String>>) {
    rows.forEachIndexed { idx, (time, middle, value) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp)
        ) {
            Text(text = time, style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.width(56.dp))
            Text(text = middle, style = MaterialTheme.typography.bodySmall, color = TextSecondaryWhite, modifier = Modifier.weight(1f))
            Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        if (idx < rows.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
    }
}

@Composable
private fun SimpleLineChart(
    values: List<Float>,
    labels: List<String>,
    lineColor: Color,
    fillTopColor: Color,
    unitFormatter: (Float) -> String,
    contentDesc: String
) {
    if (values.size < 2) return
    val minV = values.minOrNull() ?: 0f
    val maxV = values.maxOrNull() ?: 1f
    val span = abs(maxV - minV).coerceAtLeast(1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Min ${unitFormatter(minV)}", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            Text("Max ${unitFormatter(maxV)}", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .semantics { contentDescription = contentDesc }
        ) {
            val w = size.width
            val h = size.height
            val padY = 12f
            val chartH = (h - padY * 2f).coerceAtLeast(10f)
            val stepX = w / (values.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()

            values.forEachIndexed { i, v ->
                val x = i * stepX
                val y = padY + chartH * (1f - ((v - minV) / span).coerceIn(0f, 1f))
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(fillTopColor, Color.Transparent))
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
        }
        if (labels.size >= 3) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(labels.first(), style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                Text(labels[labels.size / 2], style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                Text(labels.last(), style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            }
        }
    }
}

@Composable
private fun SimpleBarChart(
    values: List<Float>,
    labels: List<String>,
    maxReference: Float,
    barColor: Color,
    contentDesc: String
) {
    if (values.isEmpty()) return
    val maxV = maxOf(maxReference, values.maxOrNull() ?: 1f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .semantics { contentDescription = contentDesc }
        ) {
            val w = size.width
            val h = size.height
            val slot = w / values.size
            val barW = (slot * 0.56f).coerceAtLeast(3f)
            values.forEachIndexed { i, v ->
                val frac = (v / maxV).coerceIn(0f, 1f)
                val barH = (h * frac).coerceAtLeast(if (v > 0f) 4f else 2f)
                drawRoundRect(
                    color = if (v > 0f) barColor else Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(i * slot + (slot - barW) * 0.5f, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        if (labels.size >= 3) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(labels.first(), style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                Text(labels[labels.size / 2], style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                Text(labels.last(), style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
            }
        }
    }
}

private fun fmtUg(value: Double?): String =
    value?.let { String.format(Locale.FRANCE, "%.1f µg/m³", it) } ?: "—"
