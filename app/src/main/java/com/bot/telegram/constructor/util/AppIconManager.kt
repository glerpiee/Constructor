package com.bot.telegram.constructor.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.bot.telegram.constructor.R

data class AppIconOption(
    val key: String,
    val nameRu: String,
    val nameEn: String,
    val previewDrawableRes: Int,
    val aliasName: String
)

object AppIconManager {
    val options = listOf(
        AppIconOption(
            key = "default",
            nameRu = "Основная",
            nameEn = "Default",
            previewDrawableRes = R.drawable.ic_preview_icon_default,
            aliasName = "com.bot.telegram.constructor.MainActivityDefault"
        ),
        AppIconOption(
            key = "classic",
            nameRu = "Классическая",
            nameEn = "Classic",
            previewDrawableRes = R.drawable.ic_preview_icon_classic,
            aliasName = "com.bot.telegram.constructor.MainActivityClassic"
        ),
        AppIconOption(
            key = "neko",
            nameRu = "Неко",
            nameEn = "Neko",
            previewDrawableRes = R.drawable.ic_preview_icon_neko,
            aliasName = "com.bot.telegram.constructor.MainActivityNeko"
        ),
        AppIconOption(
            key = "robot",
            nameRu = "Робот",
            nameEn = "Robot",
            previewDrawableRes = R.drawable.ic_preview_icon_robot,
            aliasName = "com.bot.telegram.constructor.MainActivityRobot"
        ),
        AppIconOption(
            key = "newyear",
            nameRu = "Новый год",
            nameEn = "New Year",
            previewDrawableRes = R.drawable.ic_preview_icon_newyear,
            aliasName = "com.bot.telegram.constructor.MainActivityNewYear"
        ),
        AppIconOption(
            key = "monet",
            nameRu = "Монет",
            nameEn = "Monet",
            previewDrawableRes = R.drawable.ic_preview_icon_monet,
            aliasName = "com.bot.telegram.constructor.MainActivityMonet"
        )
    )

    fun applyIcon(context: Context, iconKey: String) {
        val pm = context.packageManager
        val packageName = context.packageName

        // 1. Активируем выбранный алиас первым
        options.find { it.key == iconKey }?.let { selected ->
            try {
                pm.setComponentEnabledSetting(
                    ComponentName(packageName, selected.aliasName),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 2. Отключаем остальные алиасы
        options.filter { it.key != iconKey }.forEach { option ->
            try {
                pm.setComponentEnabledSetting(
                    ComponentName(packageName, option.aliasName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 3. Отключаем устаревшие алиасы, если они остались в системе
        try {
            pm.setComponentEnabledSetting(
                ComponentName(packageName, "com.bot.telegram.constructor.MainActivityError"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }
}
