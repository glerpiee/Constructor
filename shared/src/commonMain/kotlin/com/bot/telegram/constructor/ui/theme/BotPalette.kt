package com.bot.telegram.constructor.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal fun botColorScheme(
    dark: Boolean,
    preset: String,
    system: ColorScheme? = null,
    amoled: Boolean = false,
    backgroundSeed: Color? = null,
    customSeed: Color? = null,
): ColorScheme {
    val colors = when {
        preset == "custom" && customSeed != null -> MaterialYouColorEngine.fromSeed(customSeed, dark)
        preset == "dynamic" && backgroundSeed != null -> MaterialYouColorEngine.fromSeed(backgroundSeed, dark)
        preset == "dynamic" && system != null -> system
        else -> presetColors(preset, dark)
    }
    return if (dark && amoled) colors.copy(
        surface = Color.Black,
        background = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0B0B0D),
        surfaceContainer = Color(0xFF121215),
        surfaceContainerHigh = Color(0xFF19191D),
        surfaceContainerHighest = Color(0xFF212126),
    ) else colors
}

@Composable
fun botStatusSuccess(): Color = if (LocalIsDarkTheme.current) Color(0xFF87CDA3) else Color(0xFF17613C)
