package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.OpenMeteoClient
import com.example.model.AlertPhenomenon
import com.example.model.AlertSeverity
import com.example.model.AlertUtils
import com.example.model.City
import com.example.model.DemoAlertFactory
import com.example.model.DisasterOverlay
import com.example.model.FestiveEvent
import com.example.model.HolidayCalendar
import com.example.model.MoonCalculator
import com.example.model.NightHoldResolver
import com.example.model.ResolvedScenePalette
import com.example.model.SceneKind
import com.example.model.SunCalculator
import com.example.model.TimeOfDay
import com.example.model.WeatherFormatter
import com.example.model.WeatherScene
import com.example.ui.background.NativeSceneRenderer
import com.example.ui.background.ParticleEngine
import com.example.wallpaper.SystemPaletteExtractor
import kotlinx.coroutines.flow.first
import java.time.ZoneId

enum class MeteoWidgetSize(val layoutRes: Int, val widthPx: Int, val heightPx: Int) {
    COMPACT(R.layout.widget_meteo_compact, 380, 380),
    MEDIUM(R.layout.widget_meteo_medium, 640, 320),
    LARGE(R.layout.widget_meteo_large, 640, 480)
}

/**
 * Construit les [RemoteViews] dans l'esprit Samsung Météo :
 * - fond généré depuis le vrai moteur [NativeSceneRenderer] (avec phase de lune réelle et état du paysage figé)
 * - ville, température géante, condition en français, min/max du jour
 * - bandeau horaire (moyen & grand) et prévisions journalières (grand)
 * - tap qui ouvre l'app directement sur la bonne ville.
 */
object MeteoWidgetRenderer {

    const val EXTRA_CITY_ID = "com.example.EXTRA_CITY_ID"

    suspend fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        size: MeteoWidgetSize
    ): RemoteViews {
        val client = OpenMeteoClient()
        val store = LocalMeteoStore(context, client.moshi)
        val appPrefs = store.preferencesFlow.first()
        val wpPrefs = store.wallpaperPreferencesFlow.first()
        val cities = store.citiesFlow.first()

        val overrideId = MeteoWidgetPrefs.getCityIdOverride(context, appWidgetId)
        val targetCityId = overrideId ?: wpPrefs.cityIdOverride ?: appPrefs.defaultCityId
        val city = cities.firstOrNull { it.id == targetCityId }
            ?: cities.firstOrNull { it.id == appPrefs.defaultCityId }
            ?: cities.firstOrNull()
            ?: City.DEFAULT_PAU

        val snapshot = store.readSnapshot(city.id)
        val alertsCache = store.readAlertsCache(city.id)
        val now = System.currentTimeMillis()
        val realAlerts = alertsCache?.activeAlerts(now).orEmpty()
        val demoAlert = appPrefs.demoDisaster?.let { DemoAlertFactory.build(it, city.name, now) }
        val effectiveAlerts = AlertUtils.mergeWithDemo(realAlerts, demoAlert)
        val hasWildfire = effectiveAlerts.any {
            it.phenomenon == AlertPhenomenon.WILDFIRE || it.phenomenon == AlertPhenomenon.AIR_QUALITY
        }
        val zone = snapshot?.let { SunCalculator.resolveZoneId(it.timezone, it.utcOffsetSeconds) }
            ?: ZoneId.systemDefault()
        val moon = MoonCalculator.resolve(appPrefs.demoMoonPhase, now, city.latitude, zone, city.longitude)
        val realTimeOfDay = snapshot?.currentTimeOfDay(now) ?: TimeOfDay.DAY
        val demoMm = appPrefs.demoPrecipitationMmH
        val baseScene = when {
            appPrefs.demoWeatherVariant != null -> com.example.model.SkyRealismEnricher.enrichFallback(
                scene = appPrefs.demoWeatherVariant.toDemoScene(
                    fallbackTimeOfDay = realTimeOfDay,
                    extraPhenomena = appPrefs.demoPhenomena
                ).copy(
                    moonInfo = moon,
                    precipitationRateMmH = demoMm,
                    snowfallRateCmH = com.example.model.PrecipitationScale.demoSnowfallFromMmH(demoMm),
                    isPrecipitationDemo = demoMm != null
                ),
                epochMillis = now,
                latitude = city.latitude,
                longitude = city.longitude,
                zoneId = zone
            )
            snapshot != null -> {
                val real = snapshot.currentScene(
                    nowEpochMillis = now,
                    latitude = city.latitude,
                    longitude = city.longitude,
                    hasWildfireOrSmokeAlert = hasWildfire,
                    activeAlerts = realAlerts,
                    demoMoonPhase = appPrefs.demoMoonPhase,
                    demoPrecipitationMmH = demoMm
                )
                if (appPrefs.demoPhenomena.isNotEmpty()) real.copy(phenomena = real.phenomena + appPrefs.demoPhenomena) else real
            }
            else -> com.example.model.SkyRealismEnricher.enrichFallback(
                scene = WeatherScene(
                    kind = SceneKind.CLEAR_DAY,
                    timeOfDay = TimeOfDay.DAY,
                    intensity = 0,
                    windSpeedKmh = 10.0,
                    windDirectionDeg = 270.0,
                    cloudCoverage = 0.2f,
                    moonInfo = moon,
                    precipitationRateMmH = demoMm,
                    snowfallRateCmH = com.example.model.PrecipitationScale.demoSnowfallFromMmH(demoMm),
                    isPrecipitationDemo = demoMm != null
                ),
                epochMillis = now,
                latitude = city.latitude,
                longitude = city.longitude,
                zoneId = zone
            )
        }
        val scene = if (appPrefs.demoForceNight) {
            NightHoldResolver.applyForcedNightStyle(baseScene, wpPrefs.forcedNightStyle)
        } else {
            baseScene
        }
        val hasSevereAlert = effectiveAlerts.any {
            it.severity == AlertSeverity.RED || it.severity == AlertSeverity.VIOLET
        }
        val disaster = DisasterOverlay.fromAlerts(effectiveAlerts, appPrefs.disasterEffectsEnabled)
        val useCustomPalette = wpPrefs.applyPaletteToWidget && MeteoWidgetPrefs.isPaletteEnabled(context, appWidgetId)
        val scenePalette = SystemPaletteExtractor.resolveForScene(
            context = context,
            prefs = wpPrefs,
            scene = scene,
            hasSevereAlert = hasSevereAlert
        )
        val widgetPalette = if (useCustomPalette) scenePalette else null
        val widgetFestive = HolidayCalendar.resolveActiveEvent(
            epochMillis = now,
            zoneId = zone,
            cityCountry = city.country,
            cityLatitude = city.latitude,
            cityLongitude = city.longitude,
            isNight = scene.timeOfDay == TimeOfDay.NIGHT || scene.forcedNightStyle != null,
            prefs = wpPrefs,
            hasSevereAlert = hasSevereAlert
        )

        val views = RemoteViews(context.packageName, size.layoutRes)
        val bgBitmap = renderRoundedSceneBitmap(size.widthPx, size.heightPx, scene, disaster, widgetPalette, widgetFestive)
        views.setImageViewBitmap(R.id.widget_bg_image, bgBitmap)

        views.setTextViewText(R.id.widget_city, city.name)
        if (snapshot != null) {
            val today = snapshot.daily.firstOrNull()
            views.setTextViewText(
                R.id.widget_temp,
                WeatherFormatter.formatTemp(snapshot.current.temperatureC, appPrefs.temperatureUnit)
            )
            views.setTextViewText(
                R.id.widget_condition,
                scene.displayLabelFr(snapshot.current.weatherCode)
            )
            val highLow = if (today != null) {
                "Max ${WeatherFormatter.formatTemp(today.tempMaxC, appPrefs.temperatureUnit)}  Min ${WeatherFormatter.formatTemp(today.tempMinC, appPrefs.temperatureUnit)}"
            } else {
                ""
            }
            views.setTextViewText(R.id.widget_high_low, highLow)

            val topAlert = effectiveAlerts.firstOrNull()
            if (size != MeteoWidgetSize.COMPACT) {
                if (topAlert != null) {
                    views.setViewVisibility(R.id.widget_alert_pill, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_alert_pill,
                        "● ${topAlert.severity.labelFr} • ${topAlert.phenomenon.shortLabelFr}"
                    )
                } else {
                    views.setViewVisibility(R.id.widget_alert_pill, View.GONE)
                }

                // Teinte subtilement le bandeau horaire et la pastille d'alerte aux couleurs de la scène
                val rowTint = scenePalette.cardSurfaceArgb(baseAlpha = 0.42f)
                views.setInt(R.id.widget_hourly_row, "setBackgroundColor", rowTint)
                if (topAlert != null) {
                    views.setInt(R.id.widget_alert_pill, "setBackgroundColor", topAlert.severity.containerColorArgb.toInt())
                }

                val hourlyIds = if (size == MeteoWidgetSize.LARGE) {
                    intArrayOf(R.id.widget_h0, R.id.widget_h1, R.id.widget_h2, R.id.widget_h3, R.id.widget_h4)
                } else {
                    intArrayOf(R.id.widget_h0, R.id.widget_h1, R.id.widget_h2, R.id.widget_h3)
                }
                for (i in hourlyIds.indices) {
                    val h = snapshot.hourly.getOrNull(i)
                    if (h != null) {
                        val label = if (i == 0) "Maint." else WeatherFormatter.formatHourLabel(
                            h.timeIso,
                            snapshot.timezone,
                            snapshot.utcOffsetSeconds
                        )
                        val temp = WeatherFormatter.formatTemp(h.temperatureC, appPrefs.temperatureUnit)
                        val rain = if (h.precipitationProbability >= 20) "\n${h.precipitationProbability} %" else ""
                        views.setTextViewText(hourlyIds[i], "$label\n$temp$rain")
                    } else {
                        views.setTextViewText(hourlyIds[i], "")
                    }
                }
            }

            if (size == MeteoWidgetSize.LARGE) {
                val dailyIds = intArrayOf(R.id.widget_d0, R.id.widget_d1, R.id.widget_d2, R.id.widget_d3)
                for (i in dailyIds.indices) {
                    val d = snapshot.daily.getOrNull(i)
                    if (d != null) {
                        val dayLabel = if (i == 0) "Auj." else WeatherFormatter.formatDayLabel(d.dateIso, i)
                        val minT = WeatherFormatter.formatTemp(d.tempMinC, appPrefs.temperatureUnit)
                        val maxT = WeatherFormatter.formatTemp(d.tempMaxC, appPrefs.temperatureUnit)
                        val prob = if (d.precipitationProbabilityMax >= 15) " • ${d.precipitationProbabilityMax}%" else ""
                        views.setTextViewText(dailyIds[i], "$dayLabel   $minT / $maxT$prob")
                    } else {
                        views.setTextViewText(dailyIds[i], "")
                    }
                }
            }
        } else {
            views.setTextViewText(R.id.widget_temp, "--°")
            views.setTextViewText(R.id.widget_condition, "Ouvrez l'app pour actualiser")
            views.setTextViewText(R.id.widget_high_low, "")
        }

        // Tap : ouvre l'application directement sur la ville affichée par ce widget (URI unique par widget/ville)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.ACTION_OPEN_CITY"
            data = Uri.parse("meteo://city/${Uri.encode(city.id)}/$appWidgetId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CITY_ID, city.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

        return views
    }

    private fun renderRoundedSceneBitmap(
        widthPx: Int,
        heightPx: Int,
        scene: WeatherScene,
        disaster: DisasterOverlay?,
        palette: ResolvedScenePalette?,
        festiveEvent: FestiveEvent?
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = 44f
        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val engine = ParticleEngine(seed = 2026)
        engine.landscape.snapTo(scene, disaster, windStretchFactor = ((scene.windSpeedKmh.toFloat() - 16f) / 78f).coerceIn(0f, 1f))
        val renderer = NativeSceneRenderer()
        renderer.renderFrame(
            canvas = canvas,
            width = widthPx.toFloat(),
            height = heightPx.toFloat(),
            activeScene = scene,
            previousScene = null,
            transitionProgress = 1f,
            engine = engine,
            particleScale = 0.72f,
            forWallpaper = true,
            activeDisaster = disaster,
            activePalette = palette,
            activeFestiveEvent = festiveEvent
        )
        return bitmap
    }
}
