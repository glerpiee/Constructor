package com.bot.telegram.constructor.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private object DesktopAccentReader {
    val cachedSeed: Color? by lazy { readOsAccentSeed() }

    private fun readOsAccentSeed(): Color? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("mac") -> readMacAccent()
            os.contains("win") -> readWindowsAccent()
            else -> null
        }
    }

    private fun readMacAccent(): Color? {
        val out = runQuickCommand("defaults", "read", "-g", "AppleAccentColor")
        return when (out?.trim()?.toIntOrNull()) {
            -1 -> Color(0xFF7B7F86) // Graphite
            0 -> Color(0xFFE5484D)  // Red
            1 -> Color(0xFFF76808)  // Orange
            2 -> Color(0xFFF5B800)  // Yellow
            3 -> Color(0xFF30A46C)  // Green
            4 -> Color(0xFF007AFF)  // Blue
            5 -> Color(0xFF8E4EC6)  // Purple
            6 -> Color(0xFFE93D82)  // Pink
            else -> Color(0xFF007AFF) // Default macOS accent blue
        }
    }

    private fun readWindowsAccent(): Color? {
        val out = runQuickCommand("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\DWM", "/v", "AccentColor")
            ?: return Color(0xFF0078D4) // Default Windows 11 Fluent Blue
        val match = Regex("""0x([0-9a-fA-F]{6,8})""").find(out) ?: return Color(0xFF0078D4)
        val abgr = match.groupValues[1].toLongOrNull(16) ?: return Color(0xFF0078D4)
        val r = (abgr and 0xFF).toInt()
        val g = ((abgr shr 8) and 0xFF).toInt()
        val b = ((abgr shr 16) and 0xFF).toInt()
        return Color(r, g, b)
    }

    private fun runQuickCommand(vararg cmd: String): String? = runCatching {
        val proc = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        if (!proc.waitFor(700, TimeUnit.MILLISECONDS)) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() == 0) proc.inputStream.bufferedReader().readText() else null
    }.getOrNull()
}

@Composable
internal actual fun deviceColors(dark: Boolean): ColorScheme? {
    val seed by produceState<Color?>(null) {
        value = withContext(Dispatchers.IO) { DesktopAccentReader.cachedSeed }
    }
    return remember(seed, dark) {
        seed?.let { MaterialYouColorEngine.fromSeed(it, dark) }
    }
}

internal actual val isAndroidTarget: Boolean = false
