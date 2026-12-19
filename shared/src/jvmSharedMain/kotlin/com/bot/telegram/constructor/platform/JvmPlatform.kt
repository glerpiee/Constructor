package com.bot.telegram.constructor.platform

import com.bot.telegram.constructor.bridger.BridgerGraphDefinition
import com.bot.telegram.constructor.generator.GraphProgram
import com.bot.telegram.constructor.ui.theme.isAndroidTarget
import com.google.gson.GsonBuilder
import java.time.LocalTime
import java.time.format.DateTimeFormatter

actual fun botAppOs(): String {
    if (isAndroidTarget) return "Android"
    val name = System.getProperty("os.name") ?: "Unknown"
    return when {
        name.startsWith("Mac", ignoreCase = true) -> "macOS"
        name.startsWith("Win", ignoreCase = true) -> "Windows"
        name.contains("Linux", ignoreCase = true) -> "Linux"
        else -> name
    }
}

actual fun botAppArchitecture(): String {
    val raw = System.getProperty("os.arch") ?: "unknown"
    return when (raw.lowercase()) {
        "aarch64", "arm64" -> "arm64-v8a"
        "arm" -> "armeabi-v7a"
        "amd64", "x86_64" -> "x86_64"
        "x86", "i386", "i686" -> "x86"
        else -> raw
    }
}

private val format = DateTimeFormatter.ofPattern("HH:mm:ss")
private val jsonCodec = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
internal actual fun localTimestamp(): String = LocalTime.now().format(format)
internal actual fun encodeJson(value: Any): String = jsonCodec.toJson(value)
internal actual fun decodeBridge(json: String): BridgerGraphDefinition =
    requireNotNull(jsonCodec.fromJson(json, BridgerGraphDefinition::class.java))
internal actual fun loadTemplate(path: String): String =
    requireNotNull(GraphProgram::class.java.getResourceAsStream("/constructor/bot/$path.txt")) {
        "Отсутствует шаблон $path"
    }.bufferedReader().use { it.readText() }
