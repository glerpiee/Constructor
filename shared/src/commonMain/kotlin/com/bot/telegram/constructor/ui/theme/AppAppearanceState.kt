package com.bot.telegram.constructor.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf


/**
 * Режимы фона рабочей области (Material 3).
 */
enum class AppBackgroundMode(val storageKey: String, val labelRu: String, val labelEn: String) {
    STANDARD("standard", "Обычный", "Default"),
    CUSTOM_COLOR_GRADIENT("gradient", "Цвет", "Color"),
    CUSTOM_PHOTO("photo", "Фото", "Photo");

    companion object {
        fun fromKey(key: String?): AppBackgroundMode =
            entries.firstOrNull { it.storageKey == key } ?: STANDARD
    }
}

enum class DockModuleTab(val key: String, val titleRu: String, val titleEn: String) {
    BOTS("bots", "Боты", "Bots"),
    DASHBOARD("dashboard", "Чат", "Chat"),
    PLUGINS("plugins", "Плагины", "Plugins"),
    SETTINGS("settings", "Настройки", "Settings");

    fun title(isRu: Boolean): String = if (isRu) titleRu else titleEn
}

@Immutable
data class AppAppearanceState(
    val backgroundMode: AppBackgroundMode = AppBackgroundMode.STANDARD,
    val customPrimaryColorArgb: Long = 0xFF191C2B,
    val customSecondaryColorArgb: Long = 0xFF0E1017,
    val customPhotoPath: String? = null,
    val photoDimmer: Float = 0.45f,
    val reduceMotion: Boolean = false,
    val amoled: Boolean = false,
    val textScale: Float = 1f,
    val dynamicFromBackground: Boolean = true,
    val customSeedArgb: Long? = null,
)

val LocalAppAppearanceState = staticCompositionLocalOf { AppAppearanceState() }
