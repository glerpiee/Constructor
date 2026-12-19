package com.bot.telegram.constructor.model

import com.bot.telegram.constructor.platform.*


enum class LogSeverity {
    SYSTEM,
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
    TIP,
    NORMAL
}

/**
 * Единый форматер логов для macOS и Android:
 * добавляет время [HH:mm:ss] и понятные человеку подсказки при типовых ошибках Telegram/Python/C++.
 */
object BotLogFormatter {
    private val moduleRegex = Regex("No module named ['\"]([^'\"]+)['\"]")

    fun timestamp(): String = localTimestamp()

    fun stamp(tag: String, message: String): String = "[${timestamp()}] [$tag] $message"

    fun formatLine(rawLine: String, isRu: Boolean = true): List<String> {
        val trimmed = rawLine.trimEnd()
        if (trimmed.isBlank()) return emptyList()

        val stamped = if (trimmed.startsWith("[") && trimmed.length > 9 && trimmed[3] == ':' && trimmed[6] == ':' && trimmed[9] == ']') {
            trimmed
        } else {
            "[${timestamp()}] $trimmed"
        }

        val out = mutableListOf(stamped)

        when {
            trimmed.contains("TelegramConflictError", ignoreCase = true) ||
                trimmed.contains("terminated by other getUpdates request", ignoreCase = true) -> {
                out += stamp(
                    "TIP",
                    if (isRu) {
                        "Конфликт токена: этот бот уже запущен на другом устройстве или в другом процессе. Остановите второй экземпляр."
                    } else {
                        "Token conflict: another instance of this bot is already polling updates. Stop the other instance."
                    }
                )
            }
            trimmed.contains("Unauthorized", ignoreCase = true) ||
                trimmed.contains("TokenValidationError", ignoreCase = true) ||
                trimmed.contains("Token is invalid", ignoreCase = true) -> {
                out += stamp(
                    "TIP",
                    if (isRu) {
                        "Неверный токен Telegram! Откройте .env или настройки блока и вставьте актуальный токен от @BotFather."
                    } else {
                        "Invalid Telegram bot token! Check your .env file or @BotFather token."
                    }
                )
            }
            trimmed.contains("ModuleNotFoundError", ignoreCase = true) -> {
                val modName = moduleRegex.find(trimmed)?.groupValues?.getOrNull(1) ?: "package"
                out += stamp(
                    "TIP",
                    if (isRu) {
                        "Не найден модуль «$modName». Добавьте «$modName» в requirements.txt или установите через терминал: pip install $modName"
                    } else {
                        "Missing Python module '$modName'. Add '$modName' to requirements.txt or run: pip install $modName"
                    }
                )
            }
            trimmed.contains("SyntaxError", ignoreCase = true) ||
                trimmed.contains("IndentationError", ignoreCase = true) -> {
                out += stamp(
                    "TIP",
                    if (isRu) {
                        "Ошибка синтаксиса в коде. Откройте Редактор кода и проверьте строку, указанную строкой выше."
                    } else {
                        "Syntax or indentation error in source code. Open the Code Editor at the indicated line."
                    }
                )
            }
            trimmed.contains("ClientConnectorError", ignoreCase = true) ||
                trimmed.contains("Network is unreachable", ignoreCase = true) ||
                trimmed.contains("Temporary failure in name resolution", ignoreCase = true) -> {
                out += stamp(
                    "TIP",
                    if (isRu) {
                        "Нет доступа к серверам Telegram API. Проверьте интернет-соединение или прокси."
                    } else {
                        "Cannot reach Telegram API servers. Check your internet connection or proxy."
                    }
                )
            }
            trimmed.contains("Run polling for bot", ignoreCase = true) ||
                trimmed.contains("Start polling", ignoreCase = true) ||
                trimmed.contains("Bot started", ignoreCase = true) ||
                trimmed.contains("Polling started", ignoreCase = true) -> {
                out += stamp(
                    "SUCCESS",
                    if (isRu) {
                        "Бот в сети и готов отвечать на сообщения в Telegram!"
                    } else {
                        "Bot is online and listening for Telegram updates!"
                    }
                )
            }
            trimmed.contains("Successfully installed", ignoreCase = true) -> {
                out += stamp(
                    "SUCCESS",
                    if (isRu) {
                        "Все зависимости Python успешно установлены в изолированное окружение."
                    } else {
                        "Python dependencies installed cleanly into the isolated environment."
                    }
                )
            }
        }
        return out
    }

    fun classify(line: String): LogSeverity = when {
        line.contains("[TIP]") || line.contains("[Подсказка]") || line.contains("[ДИАГНОСТИКА]") -> LogSeverity.TIP
        line.contains("[SUCCESS]") || line.contains("запущен", ignoreCase = true) || line.contains("Бот в сети", ignoreCase = true) -> LogSeverity.SUCCESS
        line.contains("[ERROR]") || line.contains("Traceback", ignoreCase = true) ||
            line.contains("Exception", ignoreCase = true) || line.contains("ERROR:", ignoreCase = true) ||
            line.contains("ОШИБКА", ignoreCase = true) -> LogSeverity.ERROR
        line.contains("[WARNING]") || line.contains("WARNING:", ignoreCase = true) -> LogSeverity.WARNING
        line.contains("[Constructor") || line.contains("[INFO]") -> LogSeverity.SYSTEM
        else -> LogSeverity.NORMAL
    }
}
