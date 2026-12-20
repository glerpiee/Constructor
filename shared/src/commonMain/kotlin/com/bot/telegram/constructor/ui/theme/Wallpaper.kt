package com.bot.telegram.constructor.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.*

internal class Wallpaper(val path: String, val image: ImageBitmap, val seed: Color?)
internal val LocalWallpaper = staticCompositionLocalOf<Wallpaper?> { null }

internal fun textContrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
}

// Bound both extremes of the photo so a crop or window resize cannot expose low-contrast text.
internal fun photoVeil(scheme: ColorScheme, requested: Float): Color {
    val dark = scheme.surface.luminance() < scheme.onSurface.luminance()
    val extreme = if (dark) Color.White else Color.Black
    fun readable(alpha: Float): Boolean {
        val backdrop = scheme.surface.copy(alpha = alpha).compositeOver(extreme)
        return textContrast(scheme.onSurface, backdrop) >= 4.55f &&
            textContrast(scheme.onSurfaceVariant, backdrop) >= 4.55f
    }
    var low = requested.coerceIn(0f, 1f)
    if (readable(low)) return scheme.surface.copy(alpha = low)
    var high = 1f
    repeat(10) {
        val mid = (low + high) / 2f
        if (readable(mid)) high = mid else low = mid
    }
    return scheme.surface.copy(alpha = high)
}
