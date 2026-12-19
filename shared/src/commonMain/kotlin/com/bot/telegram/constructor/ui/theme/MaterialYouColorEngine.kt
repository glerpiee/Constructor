package com.bot.telegram.constructor.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin Material You (Material 3) tonal palette & dynamic color engine.
 * Converts any seed color (OS accent, gradient, or wallpaper bitmap) into a complete
 * perceptual tonal ColorScheme using OKLab / OKLCH tone steps and contrast checks.
 */
object MaterialYouColorEngine {

    private data class Oklch(val l: Float, val c: Float, val h: Float)

    private fun linearize(channel: Float): Float =
        if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)

    private fun delinearize(linear: Float): Float {
        val clamped = linear.coerceIn(0f, 1f)
        return if (clamped <= 0.0031308f) clamped * 12.92f
        else 1.055f * clamped.pow(1f / 2.4f) - 0.055f
    }

    private fun Color.toOklch(): Oklch {
        val r = linearize(red)
        val g = linearize(green)
        val b = linearize(blue)

        val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
        val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
        val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)

        val okL = 0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s
        val okA = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
        val okB = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s

        val c = sqrt(okA * okA + okB * okB)
        var h = (atan2(okB, okA) * 180f / PI.toFloat())
        if (h < 0f) h += 360f
        return Oklch(okL.coerceIn(0f, 1f), c, h)
    }

    private fun oklchToSrgbInGamut(okL: Float, okC: Float, hueDeg: Float): Color {
        val lClamped = okL.coerceIn(0f, 1f)
        if (lClamped <= 0.001f) return Color.Black
        if (lClamped >= 0.999f) return Color.White

        val rad = hueDeg * (PI.toFloat() / 180f)
        val cosH = cos(rad)
        val sinH = sin(rad)

        fun tryRgb(c: Float): Triple<Float, Float, Float> {
            val a = c * cosH
            val b = c * sinH
            val l_ = lClamped + 0.3963377774f * a + 0.2158037573f * b
            val m_ = lClamped - 0.1055613458f * a - 0.0638541728f * b
            val s_ = lClamped - 0.0894841775f * a - 1.2914855480f * b
            val l = l_ * l_ * l_
            val m = m_ * m_ * m_
            val s = s_ * s_ * s_
            val r = +4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s
            val g = -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s
            val bCh = -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s
            return Triple(r, g, bCh)
        }

        fun inGamut(rgb: Triple<Float, Float, Float>): Boolean {
            val eps = -0.0005f
            val maxEps = 1.0005f
            return rgb.first in eps..maxEps && rgb.second in eps..maxEps && rgb.third in eps..maxEps
        }

        val full = tryRgb(okC)
        val finalRgb = if (inGamut(full)) {
            full
        } else {
            var lo = 0f
            var hi = okC
            repeat(14) {
                val mid = (lo + hi) * 0.5f
                if (inGamut(tryRgb(mid))) lo = mid else hi = mid
            }
            tryRgb(lo)
        }

        return Color(
            red = delinearize(finalRgb.first),
            green = delinearize(finalRgb.second),
            blue = delinearize(finalRgb.third),
            alpha = 1f,
        )
    }

    /** Maps standard Material 3 tone [0..100] to perceptual OKLab lightness [0..1]. */
    private fun tone(hue: Float, chroma: Float, tone: Int): Color {
        val okL = when {
            tone <= 0 -> 0f
            tone >= 100 -> 1f
            else -> (tone / 100f).pow(0.84f)
        }
        // Taper chroma smoothly near extremes so dark/light containers stay crisp and readable.
        val edgeTaper = sin((okL.coerceIn(0.05f, 0.98f)) * PI.toFloat()).pow(0.55f)
        val scaledChroma = (chroma * edgeTaper).coerceAtLeast(0f)
        return oklchToSrgbInGamut(okL, scaledChroma, hue)
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val hi = max(la, lb)
        val lo = min(la, lb)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun ensureContrast(fg: Color, bg: Color, hue: Float, chroma: Float, targetTone: Int, darkTarget: Boolean): Color {
        if (contrastRatio(fg, bg) >= 4.5f) return fg
        var step = targetTone
        repeat(10) {
            step = if (darkTarget) (step - 5).coerceAtLeast(0) else (step + 5).coerceAtMost(100)
            val candidate = tone(hue, chroma * 0.5f, step)
            if (contrastRatio(candidate, bg) >= 4.5f) return candidate
        }
        return if (bg.luminance() > 0.45f) Color(0xFF101012) else Color(0xFFFAFAFC)
    }

    fun fromSeed(seed: Color, dark: Boolean, expressive: Boolean = true): ColorScheme {
        val baseOklch = seed.toOklch()
        val hue = baseOklch.h
        val isMonochrome = baseOklch.c < 0.015f
        val primaryChroma = if (isMonochrome) 0f else baseOklch.c.coerceIn(0.09f, if (expressive) 0.21f else 0.17f)
        val secondaryChroma = if (isMonochrome) 0f else (primaryChroma * 0.42f).coerceIn(0.03f, 0.075f)
        val tertiaryHue = (hue + 60f) % 360f
        val tertiaryChroma = if (isMonochrome) 0f else (primaryChroma * 0.62f).coerceIn(0.05f, 0.12f)
        val neutralChroma = if (isMonochrome) 0f else (primaryChroma * 0.10f).coerceIn(0.008f, 0.018f)
        val neutralVarChroma = if (isMonochrome) 0f else (primaryChroma * 0.18f).coerceIn(0.014f, 0.030f)

        val primary = if (dark) tone(hue, primaryChroma * 0.86f, 80) else tone(hue, primaryChroma, 40)
        val onPrimaryRaw = if (dark) tone(hue, primaryChroma * 0.5f, 20) else Color.White
        val onPrimary = ensureContrast(onPrimaryRaw, primary, hue, primaryChroma * 0.4f, if (dark) 12 else 98, dark)
        val primaryContainer = if (dark) tone(hue, primaryChroma * 0.85f, 30) else tone(hue, primaryChroma * 0.68f, 90)
        val onPrimaryContainer = ensureContrast(
            if (dark) tone(hue, primaryChroma * 0.5f, 92) else tone(hue, primaryChroma * 0.7f, 12),
            primaryContainer, hue, primaryChroma * 0.4f, if (dark) 96 else 10, !dark,
        )
        val inversePrimary = if (dark) tone(hue, primaryChroma, 40) else tone(hue, primaryChroma * 0.86f, 80)

        val secondary = if (dark) tone(hue, secondaryChroma, 80) else tone(hue, secondaryChroma, 40)
        val onSecondary = ensureContrast(
            if (dark) tone(hue, secondaryChroma * 0.5f, 20) else Color.White,
            secondary, hue, secondaryChroma * 0.4f, if (dark) 12 else 98, dark,
        )
        val secondaryContainer = if (dark) tone(hue, secondaryChroma, 30) else tone(hue, secondaryChroma * 0.9f, 90)
        val onSecondaryContainer = ensureContrast(
            if (dark) tone(hue, secondaryChroma * 0.6f, 92) else tone(hue, secondaryChroma * 0.7f, 12),
            secondaryContainer, hue, secondaryChroma * 0.4f, if (dark) 95 else 10, !dark,
        )

        val tertiary = if (dark) tone(tertiaryHue, tertiaryChroma, 80) else tone(tertiaryHue, tertiaryChroma, 40)
        val onTertiary = ensureContrast(
            if (dark) tone(tertiaryHue, tertiaryChroma * 0.5f, 20) else Color.White,
            tertiary, tertiaryHue, tertiaryChroma * 0.4f, if (dark) 12 else 98, dark,
        )
        val tertiaryContainer = if (dark) tone(tertiaryHue, tertiaryChroma, 30) else tone(tertiaryHue, tertiaryChroma * 0.85f, 90)
        val onTertiaryContainer = ensureContrast(
            if (dark) tone(tertiaryHue, tertiaryChroma * 0.6f, 92) else tone(tertiaryHue, tertiaryChroma * 0.7f, 12),
            tertiaryContainer, tertiaryHue, tertiaryChroma * 0.4f, if (dark) 95 else 10, !dark,
        )

        val primaryFixed = tone(hue, primaryChroma * 0.68f, 90)
        val primaryFixedDim = tone(hue, primaryChroma * 0.82f, 80)
        val onPrimaryFixed = tone(hue, primaryChroma * 0.7f, 10)
        val onPrimaryFixedVariant = tone(hue, primaryChroma * 0.8f, 30)

        val secondaryFixed = tone(hue, secondaryChroma * 0.9f, 90)
        val secondaryFixedDim = tone(hue, secondaryChroma, 80)
        val onSecondaryFixed = tone(hue, secondaryChroma * 0.7f, 10)
        val onSecondaryFixedVariant = tone(hue, secondaryChroma, 30)

        val tertiaryFixed = tone(tertiaryHue, tertiaryChroma * 0.85f, 90)
        val tertiaryFixedDim = tone(tertiaryHue, tertiaryChroma, 80)
        val onTertiaryFixed = tone(tertiaryHue, tertiaryChroma * 0.7f, 10)
        val onTertiaryFixedVariant = tone(tertiaryHue, tertiaryChroma, 30)

        val surface = if (dark) tone(hue, neutralChroma, 6) else tone(hue, neutralChroma, 98)
        val onSurface = if (dark) tone(hue, neutralChroma, 90) else tone(hue, neutralChroma, 10)
        val surfaceVariant = if (dark) tone(hue, neutralVarChroma, 30) else tone(hue, neutralVarChroma, 90)
        val onSurfaceVariant = if (dark) tone(hue, neutralVarChroma, 80) else tone(hue, neutralVarChroma, 30)

        val surfaceDim = if (dark) tone(hue, neutralChroma, 6) else tone(hue, neutralChroma, 87)
        val surfaceBright = if (dark) tone(hue, neutralChroma, 24) else tone(hue, neutralChroma, 98)
        val surfaceContainerLowest = if (dark) tone(hue, neutralChroma, 4) else tone(hue, neutralChroma, 100)
        val surfaceContainerLow = if (dark) tone(hue, neutralChroma, 10) else tone(hue, neutralChroma, 96)
        val surfaceContainer = if (dark) tone(hue, neutralChroma, 12) else tone(hue, neutralChroma, 94)
        val surfaceContainerHigh = if (dark) tone(hue, neutralChroma, 17) else tone(hue, neutralChroma, 92)
        val surfaceContainerHighest = if (dark) tone(hue, neutralChroma, 22) else tone(hue, neutralChroma, 90)

        val inverseSurface = if (dark) tone(hue, neutralChroma, 90) else tone(hue, neutralChroma, 20)
        val inverseOnSurface = if (dark) tone(hue, neutralChroma, 20) else tone(hue, neutralChroma, 95)

        val outline = if (dark) tone(hue, neutralVarChroma, 60) else tone(hue, neutralVarChroma, 50)
        val outlineVariant = if (dark) tone(hue, neutralVarChroma, 30) else tone(hue, neutralVarChroma, 80)

        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = inversePrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            primaryFixed = primaryFixed,
            primaryFixedDim = primaryFixedDim,
            onPrimaryFixed = onPrimaryFixed,
            onPrimaryFixedVariant = onPrimaryFixedVariant,
            secondaryFixed = secondaryFixed,
            secondaryFixedDim = secondaryFixedDim,
            onSecondaryFixed = onSecondaryFixed,
            onSecondaryFixedVariant = onSecondaryFixedVariant,
            tertiaryFixed = tertiaryFixed,
            tertiaryFixedDim = tertiaryFixedDim,
            onTertiaryFixed = onTertiaryFixed,
            onTertiaryFixedVariant = onTertiaryFixedVariant,
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            outline = outline,
            outlineVariant = outlineVariant,
            error = if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A),
            onError = if (dark) Color(0xFF690005) else Color(0xFFFFFFFF),
            errorContainer = if (dark) Color(0xFF93000A) else Color(0xFFFFDAD6),
            onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF93000A),
            scrim = Color.Black,
            surfaceTint = primary,
        )
    }

    /**
     * Quantizes sampled image pixels into 24 hue buckets + luminance/chroma weights
     * to pick a balanced Material You seed color from a wallpaper or photo.
     */
    fun extractSeedFromBitmap(bitmap: ImageBitmap): Color? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        runCatching { bitmap.readPixels(pixels) }.getOrElse { return null }

        val bucketScores = FloatArray(24)
        val bucketRed = FloatArray(24)
        val bucketGreen = FloatArray(24)
        val bucketBlue = FloatArray(24)
        val bucketWeight = FloatArray(24)

        val step = max(1, (w * h) / 2048)
        var i = 0
        while (i < pixels.size) {
            val argb = pixels[i]
            val a = (argb ushr 24) and 0xFF
            if (a >= 128) {
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val c = Color(r, g, b)
                val oklch = c.toOklch()
                if (oklch.l in 0.14f..0.90f) {
                    val bucket = ((oklch.h / 15f).roundToInt()) % 24
                    val score = (oklch.c * 4.5f + 0.08f) * (1f - kotlin.math.abs(oklch.l - 0.52f) * 0.7f)
                    bucketScores[bucket] += score
                    bucketRed[bucket] += r * score
                    bucketGreen[bucket] += g * score
                    bucketBlue[bucket] += b * score
                    bucketWeight[bucket] += score
                }
            }
            i += step
        }

        var bestBucket = -1
        var bestScore = 0f
        for (b in 0 until 24) {
            if (bucketScores[b] > bestScore && bucketWeight[b] > 0f) {
                bestScore = bucketScores[b]
                bestBucket = b
            }
        }
        if (bestBucket < 0) return null
        val wt = bucketWeight[bestBucket]
        return Color(
            red = (bucketRed[bestBucket] / wt).coerceIn(0f, 1f),
            green = (bucketGreen[bestBucket] / wt).coerceIn(0f, 1f),
            blue = (bucketBlue[bestBucket] / wt).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    /**
     * Picks an expressive Material You seed color from a dark/custom gradient pair.
     */
    fun seedFromGradient(primaryArgb: Long, secondaryArgb: Long): Color {
        val c1 = Color(primaryArgb.toInt())
        val c2 = Color(secondaryArgb.toInt())
        val o1 = c1.toOklch()
        val o2 = c2.toOklch()
        val winner = if (o1.c >= o2.c) o1 else o2
        val boostedChroma = winner.c.coerceIn(0.08f, 0.18f)
        return oklchToSrgbInGamut(0.56f, boostedChroma, winner.h)
    }

    fun seedColorHex(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL
}
