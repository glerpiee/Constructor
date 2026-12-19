package com.bot.telegram.constructor.platform

fun safeFileName(rawName: String): String? {
    val name = rawName.replace('\\', '/').substringAfterLast('/').trim()
    if (name.isBlank()) return null
    if (name == "." || name == "..") return null
    if (name.contains('\u0000')) return null
    val reserved = setOf("CON", "PRN", "AUX", "NUL") +
        (1..9).map { "COM$it" } + (1..9).map { "LPT$it" }
    val stem = name.substringBefore('.').uppercase()
    if (stem in reserved) return null
    return name
}
