package com.example.model

import kotlin.math.roundToInt

/**
 * Paramètres de rendu de la pluie (ou pluie verglaçante) dérivés du taux horaire réel (mm/h).
 */
data class RainRenderParams(
    val dropCount: Int,
    val lengthScale: Float,
    val thicknessScale: Float,
    val alphaScale: Float,
    val splashIntensity: Float,
    val rivuletIntensity: Float
)

/**
 * Paramètres de rendu de la neige dérivés de la chute horaire (cm/h) ou du repli par variante.
 */
data class SnowRenderParams(
    val flakeCount: Int,
    val sizeScale: Float,
    val alphaScale: Float,
    val speedScale: Float
)

/**
 * Paramètres de rendu de la grêle dérivés du taux horaire (mm/h) ou du repli par variante.
 */
data class HailRenderParams(
    val stoneCount: Int,
    val sizeScale: Float,
    val alphaScale: Float
)

/**
 * Paramètres de rendu du grésil dérivés du taux horaire (mm/h) ou du repli par variante.
 */
data class SleetRenderParams(
    val rainCount: Int,
    val snowCount: Int,
    val lengthScale: Float,
    val thicknessScale: Float,
    val alphaScale: Float
)

/**
 * Échelle lisible et documentée reliant la quantité réelle de précipitations Open-Meteo
 * (en mm/h pour pluie/grêle/grésil, cm/h pour la neige) aux paramètres visuels de la scène.
 *
 * **Échelle pluie (mm/h)** :
 * - `< 0,1 mm/h` : bruine à peine visible (6 à 14 gouttes fines, très discrètes).
 * - `0,1 – 0,5 mm/h` : pluie très faible / bruine légère (15 à 28 gouttes).
 * - `~ 1,0 mm/h` : pluie nette (46 gouttes, longueur et épaisseur franches).
 * - `~ 5,0 mm/h` : averse franche (112 gouttes, éclaboussures et ruissellement marqués).
 * - `>= 10,0 mm/h` : déluge (175 à 220 gouttes denses, longues et épaisses).
 *
 * **Règle d'or** : si la donnée est absente (`null`), repli exact sur les valeurs fixes
 * historiques par variante (30 bruine, 46 faible, 70 modérée, 104 averse).
 * Aucune valeur n'est jamais inventée.
 */
object PrecipitationScale {

    const val MAX_RAIN_DROPS = 220
    const val MAX_SNOW_FLAKES = 120
    const val MAX_HAIL_STONES = 90

    /** Repères pré-réglés proposés dans le mode Démo pour tester toute l'échelle. */
    val DEMO_PRESETS_MM_H: List<Double> = listOf(0.05, 0.2, 1.0, 5.0, 12.0, 20.0)

    private data class RainAnchor(
        val mmH: Double,
        val drops: Float,
        val length: Float,
        val thickness: Float,
        val alpha: Float,
        val splash: Float,
        val rivulet: Float
    )

    private val RAIN_ANCHORS = listOf(
        RainAnchor(0.00, 6f, 0.34f, 0.50f, 0.26f, 0.04f, 0.08f),
        RainAnchor(0.05, 10f, 0.40f, 0.56f, 0.35f, 0.08f, 0.14f),
        RainAnchor(0.10, 15f, 0.48f, 0.62f, 0.46f, 0.15f, 0.22f),
        RainAnchor(0.40, 26f, 0.62f, 0.74f, 0.64f, 0.26f, 0.36f),
        RainAnchor(1.00, 46f, 0.84f, 0.88f, 0.84f, 0.44f, 0.54f),
        RainAnchor(2.50, 76f, 1.04f, 1.04f, 0.92f, 0.65f, 0.72f),
        RainAnchor(5.00, 112f, 1.24f, 1.20f, 0.97f, 0.84f, 0.90f),
        RainAnchor(10.0, 175f, 1.50f, 1.40f, 1.00f, 1.05f, 1.16f),
        RainAnchor(20.0, 220f, 1.72f, 1.58f, 1.00f, 1.25f, 1.38f)
    )

    fun rainParams(
        precipitationMmH: Double?,
        variant: WeatherVariant?,
        intensity: Int,
        isPouringOrStorm: Boolean
    ): RainRenderParams {
        if (precipitationMmH == null) {
            return legacyRainParams(variant, intensity, isPouringOrStorm)
        }
        val mm = precipitationMmH.coerceAtLeast(0.0)
        val anchor = interpolateRain(mm)
        return RainRenderParams(
            dropCount = anchor.drops.roundToInt().coerceIn(4, MAX_RAIN_DROPS),
            lengthScale = anchor.length,
            thicknessScale = anchor.thickness,
            alphaScale = anchor.alpha,
            splashIntensity = anchor.splash,
            rivuletIntensity = anchor.rivulet
        )
    }

    fun legacyRainParams(
        variant: WeatherVariant?,
        intensity: Int,
        isPouringOrStorm: Boolean
    ): RainRenderParams = when {
        variant == WeatherVariant.DRIZZLE -> RainRenderParams(
            dropCount = 30,
            lengthScale = 0.48f,
            thicknessScale = 0.65f,
            alphaScale = 0.58f,
            splashIntensity = 0.18f,
            rivuletIntensity = 0.25f
        )
        variant == WeatherVariant.LIGHT_RAIN || variant == WeatherVariant.SCATTERED_RAIN -> RainRenderParams(
            dropCount = 46,
            lengthScale = 0.78f,
            thicknessScale = 0.85f,
            alphaScale = 0.82f,
            splashIntensity = 0.36f,
            rivuletIntensity = 0.46f
        )
        variant == WeatherVariant.POURING_RAIN || isPouringOrStorm -> RainRenderParams(
            dropCount = 104,
            lengthScale = 1.28f,
            thicknessScale = 1.22f,
            alphaScale = 1.0f,
            splashIntensity = 0.96f,
            rivuletIntensity = 1.0f
        )
        intensity <= 1 -> RainRenderParams(
            dropCount = 46,
            lengthScale = 0.78f,
            thicknessScale = 0.85f,
            alphaScale = 0.82f,
            splashIntensity = 0.36f,
            rivuletIntensity = 0.46f
        )
        intensity == 2 -> RainRenderParams(
            dropCount = 70,
            lengthScale = 1.0f,
            thicknessScale = 1.0f,
            alphaScale = 0.94f,
            splashIntensity = 0.68f,
            rivuletIntensity = 0.74f
        )
        else -> RainRenderParams(
            dropCount = 104,
            lengthScale = 1.28f,
            thicknessScale = 1.22f,
            alphaScale = 1.0f,
            splashIntensity = 0.96f,
            rivuletIntensity = 1.0f
        )
    }

    /**
     * Intensité normalisée du ruissellement / éclaboussures pour [LandscapeAnimator].
     * Retombe sur la valeur par défaut de variante si aucune mesure mm/h n'est présente.
     */
    fun rivuletIntensity(
        precipitationMmH: Double?,
        variant: WeatherVariant?,
        intensity: Int,
        isPouringOrStorm: Boolean
    ): Float = rainParams(precipitationMmH, variant, intensity, isPouringOrStorm).rivuletIntensity

    fun snowParams(
        snowfallCmH: Double?,
        variant: WeatherVariant?,
        intensity: Int
    ): SnowRenderParams {
        if (snowfallCmH == null) {
            return legacySnowParams(variant, intensity)
        }
        val cm = snowfallCmH.coerceAtLeast(0.0)
        val count = when {
            cm < 0.1 -> lerp(12f, 22f, (cm / 0.1).toFloat())
            cm < 0.5 -> lerp(22f, 44f, ((cm - 0.1) / 0.4).toFloat())
            cm < 1.5 -> lerp(44f, 72f, ((cm - 0.5) / 1.0).toFloat())
            cm < 4.0 -> lerp(72f, 102f, ((cm - 1.5) / 2.5).toFloat())
            else -> lerp(102f, MAX_SNOW_FLAKES.toFloat(), ((cm - 4.0) / 4.0).toFloat().coerceIn(0f, 1f))
        }.roundToInt().coerceIn(8, MAX_SNOW_FLAKES)
        val factor = ((cm - 0.05) / 4.0).toFloat().coerceIn(0f, 1f)
        return SnowRenderParams(
            flakeCount = count,
            sizeScale = lerp(0.68f, 1.30f, factor),
            alphaScale = lerp(0.45f, 1.00f, factor),
            speedScale = lerp(0.75f, 1.25f, factor)
        )
    }

    private fun legacySnowParams(variant: WeatherVariant?, intensity: Int): SnowRenderParams = when (variant) {
        WeatherVariant.LIGHT_SNOW -> SnowRenderParams(36, 0.80f, 0.82f, 0.88f)
        WeatherVariant.POWDER_SNOW -> SnowRenderParams(58, 0.85f, 0.90f, 0.95f)
        WeatherVariant.WET_SNOW -> SnowRenderParams(62, 1.15f, 0.96f, 1.05f)
        WeatherVariant.SNOW_PELLETS -> SnowRenderParams(72, 0.92f, 0.95f, 1.12f)
        WeatherVariant.SNOW_DRIFTS,
        WeatherVariant.WINTER_STORM,
        WeatherVariant.BLIZZARD -> SnowRenderParams(MAX_SNOW_FLAKES, 1.08f, 1.0f, 1.25f)
        else -> when {
            intensity <= 1 -> SnowRenderParams(46, 0.90f, 0.88f, 0.92f)
            intensity == 2 -> SnowRenderParams(78, 1.00f, 0.95f, 1.00f)
            else -> SnowRenderParams(MAX_SNOW_FLAKES, 1.08f, 1.0f, 1.15f)
        }
    }

    fun hailParams(precipitationMmH: Double?, intensity: Int): HailRenderParams {
        if (precipitationMmH == null) {
            return if (intensity >= 3) {
                HailRenderParams(MAX_HAIL_STONES, 1.10f, 1.0f)
            } else {
                HailRenderParams(64, 0.95f, 0.92f)
            }
        }
        val mm = precipitationMmH.coerceAtLeast(0.0)
        val count = when {
            mm < 0.2 -> lerp(10f, 20f, (mm / 0.2).toFloat())
            mm < 1.0 -> lerp(20f, 34f, ((mm - 0.2) / 0.8).toFloat())
            mm < 5.0 -> lerp(34f, 62f, ((mm - 1.0) / 4.0).toFloat())
            mm < 10.0 -> lerp(62f, 78f, ((mm - 5.0) / 5.0).toFloat())
            else -> lerp(78f, MAX_HAIL_STONES.toFloat(), ((mm - 10.0) / 10.0).toFloat().coerceIn(0f, 1f))
        }.roundToInt().coerceIn(8, MAX_HAIL_STONES)
        val f = (mm / 10.0).toFloat().coerceIn(0f, 1f)
        return HailRenderParams(
            stoneCount = count,
            sizeScale = lerp(0.70f, 1.25f, f),
            alphaScale = lerp(0.55f, 1.0f, f)
        )
    }

    fun sleetParams(precipitationMmH: Double?, variant: WeatherVariant?, intensity: Int): SleetRenderParams {
        if (precipitationMmH == null) {
            return SleetRenderParams(
                rainCount = if (intensity >= 2) 52 else 36,
                snowCount = if (intensity >= 2) 38 else 24,
                lengthScale = 0.88f,
                thicknessScale = 0.88f,
                alphaScale = 0.88f
            )
        }
        val rain = rainParams(precipitationMmH, variant, intensity, isPouringOrStorm = false)
        val snowRatio = (rain.dropCount * 0.62f).roundToInt().coerceIn(4, MAX_SNOW_FLAKES)
        return SleetRenderParams(
            rainCount = (rain.dropCount * 0.78f).roundToInt().coerceIn(4, MAX_RAIN_DROPS),
            snowCount = snowRatio,
            lengthScale = rain.lengthScale,
            thicknessScale = rain.thicknessScale,
            alphaScale = rain.alphaScale
        )
    }

    /** Étiquette française synthétique de l'échelle pour le mode Démo. */
    fun describeRateFr(mmH: Double?): String {
        if (mmH == null) return "Automatique"
        return when {
            mmH < 0.1 -> "Bruine à peine visible"
            mmH < 0.5 -> "Pluie très faible"
            mmH < 2.0 -> "Pluie nette"
            mmH < 8.0 -> "Averse franche"
            else -> "Déluge"
        }
    }

    /** Convertit un taux de pluie démo (mm/h) en équivalent neige (cm/h) uniquement en mode démo. */
    fun demoSnowfallFromMmH(demoMmH: Double?): Double? = demoMmH?.let { (it * 0.65).coerceAtLeast(0.0) }

    private fun interpolateRain(mm: Double): RainAnchor {
        val first = RAIN_ANCHORS.first()
        if (mm <= first.mmH) return first
        for (i in 0 until RAIN_ANCHORS.lastIndex) {
            val a = RAIN_ANCHORS[i]
            val b = RAIN_ANCHORS[i + 1]
            if (mm <= b.mmH) {
                val t = ((mm - a.mmH) / (b.mmH - a.mmH)).toFloat().coerceIn(0f, 1f)
                return RainAnchor(
                    mmH = mm,
                    drops = lerp(a.drops, b.drops, t),
                    length = lerp(a.length, b.length, t),
                    thickness = lerp(a.thickness, b.thickness, t),
                    alpha = lerp(a.alpha, b.alpha, t),
                    splash = lerp(a.splash, b.splash, t),
                    rivulet = lerp(a.rivulet, b.rivulet, t)
                )
            }
        }
        return RAIN_ANCHORS.last()
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
