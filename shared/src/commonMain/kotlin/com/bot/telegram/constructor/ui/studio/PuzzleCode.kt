package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.model.MediaType

internal object PuzzleCode {
    fun detectMediaType(fileName: String): MediaType {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "webp", "bmp" -> MediaType.PHOTO
            "gif" -> MediaType.ANIMATION
            "mp4", "mov", "mkv", "avi", "webm" -> MediaType.VIDEO
            "ogg", "opus" -> MediaType.VOICE
            "mp3", "wav", "m4a", "flac", "aac" -> MediaType.AUDIO
            else -> MediaType.DOCUMENT
        }
    }

    fun checkPythonSyntax(code: String): List<String> {
        if (code.isBlank()) return emptyList()
        val issues = mutableListOf<String>()
        var paren = 0
        var bracket = 0
        var brace = 0
        val lines = code.lines()

        lines.forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed

            if (line.contains("os.system(") || line.contains("subprocess.") || line.contains("eval(") || line.contains("exec(")) {
                issues.add("Строка ${idx + 1}: Запрещённый вызов в песочнице (ограничение безопасности)")
            }
            if ((line.startsWith("def ") || line.startsWith("if ") || line.startsWith("elif ") ||
                    line.startsWith("else") || line.startsWith("for ") || line.startsWith("while ") ||
                    line.startsWith("try") || line.startsWith("except")) && !line.endsWith(":") && !line.contains("#")
            ) {
                issues.add("Строка ${idx + 1}: Ожидается двоеточие ':' в конце заголовка")
            }
            rawLine.forEach { ch ->
                when (ch) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    '{' -> brace++
                    '}' -> brace--
                }
            }
        }
        if (paren != 0) issues.add("Несбалансированные круглые скобки '()'")
        if (bracket != 0) issues.add("Несбалансированные квадратные скобки '[]'")
        if (brace != 0) issues.add("Несбалансированные фигурные скобки '{}'")
        return issues
    }
}
