package com.bot.telegram.constructor.sandbox

import com.bot.telegram.constructor.model.ButtonActionType
import com.bot.telegram.constructor.model.InlineButtonItem
import com.bot.telegram.constructor.model.ProjectBotAccount

data class OfflineHandlerMatch(
    val text: String,
    val buttons: List<List<InlineButtonItem>> = emptyList(),
    val mediaKind: SandboxMediaKind = SandboxMediaKind.TEXT,
    val tag: String = "Python AST",
    val sourceLocation: String = "",
    val sourceSnippet: String = "",
    val isAdminBlocked: Boolean = false
)

/**
 * Оффлайн-анализатор и симулятор логики многофайловых Python-ботов (aiogram 2/3, telebot, PTB).
 * Понимает словари локализации t(lang, "key"), функции клавиатур reply_markup=kb(),
 * ветвления if/else (админ, username, ban) и сохраняет точную ссылку на файл и строку кода.
 */
object PythonBotLogicEngine {

    fun buildLocalizationTable(files: Map<String, String>?): Map<String, String> {
        if (files.isNullOrEmpty()) return emptyMap()
        val dict = linkedMapOf<String, String>()

        val orderedFiles = files.entries
            .filter { (name, content) ->
                !content.startsWith("data:base64,") && (name.endsWith(".py") || name.endsWith(".json"))
            }
            .sortedByDescending { (name, _) ->
                val l = name.lowercase()
                when {
                    l.contains("local") || l.contains("text") || l.contains("i18n") || l.contains("lang") || l.contains("msg") -> 3
                    l.contains("config") || l.contains("const") || l.contains("client") || l.contains("admin") -> 2
                    else -> 1
                }
            }

        // Вариант А: вложенный словарь "welcome": { "ru": "Текст...", "en": "Text..." }
        val nestedLangRegex = Regex(
            """["']([a-zA-Z0-9_.\-]{2,60})["']\s*:\s*\{[^}]{0,120}?["']ru["']\s*:\s*(f?""" + "\"\"\"[\\s\\S]{1,1200}?\"\"\"|f?'''[\\s\\S]{1,1200}?'''|f?\"[^\"\\n]{1,600}\"|f?'[^'\\n]{1,600}')",
            RegexOption.IGNORE_CASE
        )
        // Вариант Б: плоский или "ru": { "welcome": "Текст..." }
        val flatPairRegex = Regex(
            """["']([a-zA-Z0-9_.\-]{2,60})["']\s*:\s*(f?""" + "\"\"\"[\\s\\S]{1,1200}?\"\"\"|f?'''[\\s\\S]{1,1200}?'''|f?\"[^\"\\n]{1,600}\"|f?'[^'\\n]{1,600}')"
        )

        for ((_, content) in orderedFiles) {
            nestedLangRegex.findAll(content).forEach { m ->
                val key = m.groupValues[1].trim()
                val valClean = unquotePythonString(m.groupValues[2])
                if (key.isNotBlank() && valClean.isNotBlank() && !isCodeOrTechKey(key, valClean)) {
                    dict[key] = valClean
                }
            }
            flatPairRegex.findAll(content).forEach { m ->
                val key = m.groupValues[1].trim()
                val valClean = unquotePythonString(m.groupValues[2])
                if (key.isNotBlank() && valClean.isNotBlank() && !isCodeOrTechKey(key, valClean)) {
                    val existing = dict[key]
                    val hasCyrillic = valClean.any { it in 'а'..'я' || it in 'А'..'Я' }
                    if (existing == null || (hasCyrillic && existing.none { it in 'а'..'я' || it in 'А'..'Я' })) {
                        dict[key] = valClean
                    }
                }
            }
        }
        return dict
    }

    private fun unquotePythonString(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("f\"", ignoreCase = false) || s.startsWith("f'", ignoreCase = false) ||
            s.startsWith("r\"", ignoreCase = false) || s.startsWith("r'", ignoreCase = false)
        ) {
            s = s.drop(1)
        }
        s = when {
            s.startsWith("\"\"\"") && s.endsWith("\"\"\"") && s.length >= 6 -> s.substring(3, s.length - 3)
            s.startsWith("'''") && s.endsWith("'''") && s.length >= 6 -> s.substring(3, s.length - 3)
            s.startsWith("\"") && s.endsWith("\"") && s.length >= 2 -> s.substring(1, s.length - 1)
            s.startsWith("'") && s.endsWith("'") && s.length >= 2 -> s.substring(1, s.length - 1)
            else -> s
        }
        return s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\'", "'").trim()
    }

    private fun isCodeOrTechKey(key: String, value: String): Boolean {
        val lk = key.lowercase()
        if (lk == "ru" || lk == "en" || lk == "uk" || lk == "uz" || lk == "parse_mode" || lk == "callback_data") return true
        if (value == "HTML" || value == "Markdown" || value == "MarkdownV2") return true
        return false
    }

    fun trySimulateCommandOrText(
        files: Map<String, String>?,
        activeBot: ProjectBotAccount,
        userInput: String,
        role: SandboxTesterRole,
        username: String
    ): OfflineHandlerMatch? {
        if (files.isNullOrEmpty()) return null
        val dict = buildLocalizationTable(files)
        val trimmed = userInput.trim()

        val candidateFiles = prioritizeFilesForBot(files, activeBot)

        for ((filePath, content) in candidateFiles) {
            val lines = content.lines()
            for ((idx, line) in lines.withIndex()) {
                val matched = if (trimmed.startsWith("/")) {
                    val cmd = trimmed.removePrefix("/").substringBefore(" ").substringBefore("@").trim()
                    matchesCommandLine(line, cmd)
                } else {
                    matchesTextLine(line, trimmed)
                }
                if (matched) {
                    val block = extractFunctionBlock(lines, idx)
                    return analyzeHandlerBlock(
                        filePath = filePath,
                        startLineOneBased = idx + 1,
                        handlerLines = block,
                        allFiles = files,
                        dict = dict,
                        role = role,
                        username = username,
                        fallbackLabel = trimmed
                    )
                }
            }
        }
        return null
    }

    fun trySimulateCallback(
        files: Map<String, String>?,
        activeBot: ProjectBotAccount,
        callbackData: String,
        role: SandboxTesterRole,
        username: String
    ): OfflineHandlerMatch? {
        if (files.isNullOrEmpty() || callbackData.isBlank()) return null
        val dict = buildLocalizationTable(files)
        val candidateFiles = prioritizeFilesForBot(files, activeBot)

        for ((filePath, content) in candidateFiles) {
            val lines = content.lines()
            for ((idx, line) in lines.withIndex()) {
                if (matchesCallbackLine(line, callbackData)) {
                    val block = extractFunctionBlock(lines, idx)
                    return analyzeHandlerBlock(
                        filePath = filePath,
                        startLineOneBased = idx + 1,
                        handlerLines = block,
                        allFiles = files,
                        dict = dict,
                        role = role,
                        username = username,
                        fallbackLabel = callbackData
                    )
                }
            }
        }
        return null
    }

    fun trySimulateMedia(
        files: Map<String, String>?,
        activeBot: ProjectBotAccount,
        mediaKind: SandboxMediaKind,
        role: SandboxTesterRole,
        username: String
    ): OfflineHandlerMatch? {
        if (files.isNullOrEmpty()) return null
        val dict = buildLocalizationTable(files)
        val candidateFiles = prioritizeFilesForBot(files, activeBot)
        val filterToken = when (mediaKind) {
            SandboxMediaKind.PHOTO -> listOf("F.photo", "content_types=['photo']", "content_types=[\"photo\"]")
            SandboxMediaKind.VIDEO -> listOf("F.video", "content_types=['video']", "content_types=[\"video\"]")
            SandboxMediaKind.VOICE -> listOf("F.voice", "content_types=['voice']", "content_types=[\"voice\"]")
            SandboxMediaKind.VIDEO_NOTE -> listOf("F.video_note", "content_types=['video_note']", "content_types=[\"video_note\"]")
            SandboxMediaKind.DOCUMENT -> listOf("F.document", "content_types=['document']", "content_types=[\"document\"]")
            else -> emptyList()
        }
        if (filterToken.isEmpty()) return null

        for ((filePath, content) in candidateFiles) {
            val lines = content.lines()
            for ((idx, line) in lines.withIndex()) {
                if (filterToken.any { line.contains(it, ignoreCase = true) }) {
                    val block = extractFunctionBlock(lines, idx)
                    return analyzeHandlerBlock(
                        filePath = filePath,
                        startLineOneBased = idx + 1,
                        handlerLines = block,
                        allFiles = files,
                        dict = dict,
                        role = role,
                        username = username,
                        fallbackLabel = mediaKind.name
                    )
                }
            }
        }
        return null
    }

    private fun prioritizeFilesForBot(
        files: Map<String, String>,
        activeBot: ProjectBotAccount
    ): List<Map.Entry<String, String>> {
        val pyFiles = files.entries.filter { (name, content) ->
            name.endsWith(".py") && !content.startsWith("data:base64,") && !name.contains("__init__")
        }
        val isAdminBot = activeBot.id == "bot_admin" || activeBot.roleLabel.contains("ADMIN", ignoreCase = true)
        return pyFiles.sortedByDescending { (name, content) ->
            val l = name.lowercase()
            var score = 0
            if (isAdminBot && (l.contains("admin") || l.contains("staff") || content.contains("ADMIN_BOT_TOKEN"))) score += 10
            if (!isAdminBot && (l.contains("client") || l.contains("user") || l.contains("start") || content.contains("CLIENT_BOT_TOKEN"))) score += 10
            if (l.contains("handler") || l.contains("router")) score += 3
            score
        }
    }

    private fun matchesCommandLine(line: String, cmd: String): Boolean {
        if (!line.contains("@") && !line.contains("Command")) return false
        if (cmd.equals("start", ignoreCase = true) && (line.contains("CommandStart()") || line.contains(".start("))) return true
        if (Regex("""Command\(\s*["']${Regex.escape(cmd)}["']\s*\)""").containsMatchIn(line)) return true
        if (Regex("""commands\s*=\s*\[[^\]]*["']${Regex.escape(cmd)}["']""").containsMatchIn(line)) return true
        return false
    }

    private fun matchesTextLine(line: String, text: String): Boolean {
        val esc = Regex.escape(text)
        return Regex("""F\.text\s*==\s*["']$esc["']""").containsMatchIn(line) ||
            Regex("""text\s*==\s*["']$esc["']""").containsMatchIn(line)
    }

    private fun matchesCallbackLine(line: String, cbData: String): Boolean {
        val esc = Regex.escape(cbData)
        if (Regex("""F\.data\s*==\s*["']$esc["']""").containsMatchIn(line)) return true
        val prefix = cbData.substringBefore(":")
        if (prefix != cbData && prefix.isNotBlank()) {
            val escPrefix = Regex.escape(prefix)
            if (Regex("""F\.data\.startswith\(\s*["']$escPrefix:?["']\s*\)""").containsMatchIn(line)) return true
        }
        return false
    }

    private fun extractFunctionBlock(lines: List<String>, decoratorLineIdx: Int): List<String> {
        val result = mutableListOf<String>()
        var defIndent = -1
        var seenDef = false
        for (i in decoratorLineIdx until (decoratorLineIdx + 70).coerceAtMost(lines.size)) {
            val l = lines[i]
            val trimmed = l.trim()
            if (i > decoratorLineIdx && seenDef && trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                val indent = l.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                if (indent <= defIndent && (trimmed.startsWith("@") || trimmed.startsWith("def ") || trimmed.startsWith("async def "))) {
                    break
                }
            }
            if (trimmed.startsWith("def ") || trimmed.startsWith("async def ")) {
                seenDef = true
                defIndent = l.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            }
            result += l
        }
        return result
    }

    private fun analyzeHandlerBlock(
        filePath: String,
        startLineOneBased: Int,
        handlerLines: List<String>,
        allFiles: Map<String, String>,
        dict: Map<String, String>,
        role: SandboxTesterRole,
        username: String,
        fallbackLabel: String
    ): OfflineHandlerMatch {
        val fullCode = handlerLines.joinToString("\n")
        val snippet = handlerLines.take(26).joinToString("\n")
        val location = "$filePath:$startLineOneBased"

        // Проверка: требуется ли роль админа для всего хендлера
        val isAdminGuardPresent = Regex("""(?:not\s+in\s+ADMIN|!=\s*ADMIN|is_admin|admin_only)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(fullCode)
        val isExplicitAdminFile = filePath.lowercase().contains("admin")
        if ((isAdminGuardPresent || isExplicitAdminFile) && role != SandboxTesterRole.ADMIN) {
            return OfflineHandlerMatch(
                text = "🚫 Нет доступа: обработчик `$location` требует роль «Админ» (переключите роль сверху).",
                tag = "Admin Guard",
                sourceLocation = location,
                sourceSnippet = snippet,
                isAdminBlocked = true
            )
        }

        // Собираем все вызовы answer / reply / edit_text / send_message (а также переходим в 1-уровневые helper-функции!)
        val expandedCode = expandHelperCalls(fullCode, allFiles)
        val replyCalls = extractReplyCalls(expandedCode)
        val chosenReplyText = replyCalls
            .map { rawArg -> resolveExpressionToText(rawArg, dict) }
            .firstOrNull { candidate ->
                candidate.isNotBlank() && !isGuardRejectionText(candidate)
            }
            ?: "Обработчик «$fallbackLabel» выполнен ($location) от @$username."

        // Ищем клавиатуру (reply_markup=...)
        val buttons = extractButtonsForHandler(expandedCode, allFiles, dict)

        val mediaKind = when {
            fullCode.contains("answer_photo") || fullCode.contains("send_photo") -> SandboxMediaKind.PHOTO
            fullCode.contains("answer_video") || fullCode.contains("send_video") -> SandboxMediaKind.VIDEO
            fullCode.contains("answer_voice") || fullCode.contains("send_voice") -> SandboxMediaKind.VOICE
            fullCode.contains("answer_document") || fullCode.contains("send_document") -> SandboxMediaKind.DOCUMENT
            else -> SandboxMediaKind.TEXT
        }

        return OfflineHandlerMatch(
            text = chosenReplyText,
            buttons = buttons,
            mediaKind = mediaKind,
            tag = filePath.substringAfterLast("/"),
            sourceLocation = location,
            sourceSnippet = snippet
        )
    }

    private fun expandHelperCalls(handlerCode: String, allFiles: Map<String, String>): String {
        val sb = StringBuilder(handlerCode)
        val awaitCallRegex = Regex("""await\s+([a-zA-Z_][a-zA-Z0-9_]*)\s*\(""")
        val seen = mutableSetOf<String>()
        awaitCallRegex.findAll(handlerCode).forEach { m ->
            val fnName = m.groupValues[1]
            if (fnName !in setOf("answer", "reply", "edit_text", "send_message", "delete", "sleep") && seen.add(fnName)) {
                val defRegex = Regex("""(?:async\s+)?def\s+${Regex.escape(fnName)}\s*\(""")
                for ((name, content) in allFiles) {
                    if (!name.endsWith(".py") || content.startsWith("data:base64,")) continue
                    val defMatch = defRegex.find(content)
                    if (defMatch != null) {
                        val lineIdx = content.substring(0, defMatch.range.first).count { it == '\n' }
                        sb.append("\n").append(extractFunctionBlock(content.lines(), lineIdx).joinToString("\n"))
                        break
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun extractReplyCalls(code: String): List<String> {
        val results = mutableListOf<String>()
        val callStartRegex = Regex("""(?:answer|reply|edit_text|send_message|answer_photo|answer_video|answer_document)\s*\(""")
        callStartRegex.findAll(code).forEach { match ->
            var depth = 1
            var i = match.range.last + 1
            var inSingle = false
            var inDouble = false
            var escaped = false
            val buf = StringBuilder()
            while (i < code.length && depth > 0) {
                val ch = code[i]
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '\'' && !inDouble) {
                    inSingle = !inSingle
                } else if (ch == '"' && !inSingle) {
                    inDouble = !inDouble
                } else if (!inSingle && !inDouble) {
                    if (ch == '(') depth++
                    else if (ch == ')') {
                        depth--
                        if (depth == 0) break
                    }
                }
                buf.append(ch)
                i++
            }
            if (buf.isNotBlank()) results += buf.toString()
        }
        return results
    }

    fun resolveExpressionToText(expr: String, dict: Map<String, String>): String {
        val cleanExpr = expr.trim()
        // 1. Поиск i18n-вызовов: t(lang, "key"), _( "key" ), TEXTS[lang]["key"], get_text(..., "key")
        val i18nRegex = Regex("""(?:t|_|get_text|i18n\.get|tr)\s*\([^)]*?["']([a-zA-Z0-9_.\-]{2,50})["']""")
        val dictBracketRegex = Regex("""(?:TEXTS|LOCALES|MESSAGES|STRINGS)\s*\[[^\]]+\]\s*\[\s*["']([a-zA-Z0-9_.\-]{2,50})["']\s*\]""")

        val resolvedKeys = (i18nRegex.findAll(cleanExpr).map { it.groupValues[1] } +
            dictBracketRegex.findAll(cleanExpr).map { it.groupValues[1] }).toList()
        if (resolvedKeys.isNotEmpty()) {
            val parts = resolvedKeys.mapNotNull { key -> dict[key] }
            if (parts.isNotEmpty()) return parts.joinToString("\n")
        }

        // 2. Явный аргумент text=... или caption=... или первый строковый литерал
        val textArgRegex = Regex("""(?:text|caption)\s*=\s*f?["']{1,3}([\s\S]{2,500}?)["']{1,3}""")
        val argMatch = textArgRegex.find(cleanExpr)
        if (argMatch != null) {
            return argMatch.groupValues[1].trim().replace("\\n", "\n")
        }

        // 3. Первый строковый литерал (исключая технические ключи типа "HTML" или ключи словарей внутри t(...))
        if (resolvedKeys.isEmpty()) {
            val strRegex = Regex("""f?["']{1,3}([\s\S]{3,500}?)["']{1,3}""")
            val candidate = strRegex.findAll(cleanExpr)
                .map { it.groupValues[1].trim().replace("\\n", "\n") }
                .firstOrNull { s ->
                    s != "HTML" && s != "Markdown" && s != "MarkdownV2" &&
                        (s.contains(" ") || s.any { it in 'а'..'я' || it in 'А'..'Я' })
                }
            if (!candidate.isNullOrBlank()) return candidate
        }

        // 4. Если нашли ключ i18n, но не нашли его значение в файлах
        if (resolvedKeys.isNotEmpty()) {
            return "Локализованный текст [${resolvedKeys.joinToString(", ")}]"
        }
        return ""
    }

    private fun isGuardRejectionText(text: String): Boolean {
        val l = text.lowercase()
        return l.contains("нет доступа") || l.contains("доступ запрещ") ||
            l.contains("access denied") || l.contains("только для админ") ||
            l.contains("no_access") || l.contains("no username") ||
            l.contains("no_username") || l.contains("ban_reason") ||
            l.contains("заблокирован")
    }

    private fun extractButtonsForHandler(
        handlerCode: String,
        allFiles: Map<String, String>,
        dict: Map<String, String>
    ): List<List<InlineButtonItem>> {
        val buttons = mutableListOf<InlineButtonItem>()
        // 1. Кнопки прямо внутри хендлера
        buttons += parseButtonsFromCode(handlerCode, dict)

        // 2. Поиск reply_markup=func_name(...) или reply_markup=KB_NAME
        val markupMatch = Regex("""reply_markup\s*=\s*([a-zA-Z_][a-zA-Z0-9_]*)""").find(handlerCode)
        val kbSymbol = markupMatch?.groupValues?.getOrNull(1)
        if (!kbSymbol.isNullOrBlank() && kbSymbol != "None") {
            for ((name, content) in allFiles) {
                if (!name.endsWith(".py") || content.startsWith("data:base64,")) continue
                val defRegex = Regex("""def\s+${Regex.escape(kbSymbol)}\s*\(""")
                val defMatch = defRegex.find(content)
                if (defMatch != null) {
                    val startIdx = content.substring(0, defMatch.range.first).count { it == '\n' }
                    val kbLines = extractFunctionBlock(content.lines(), startIdx)
                    buttons += parseButtonsFromCode(kbLines.joinToString("\n"), dict)
                    break
                }
            }
        }
        return buttons.distinctBy { it.text + "|" + it.value }.chunked(2)
    }

    private fun parseButtonsFromCode(code: String, dict: Map<String, String>): List<InlineButtonItem> {
        val list = mutableListOf<InlineButtonItem>()
        val btnRegex = Regex("""InlineKeyboardButton\s*\(([\s\S]{5,240}?)\)""")
        btnRegex.findAll(code).take(8).forEach { m ->
            val inside = m.groupValues[1]
            val textArg = Regex("""(?:text\s*=\s*)?(t\([^)]+\)|f?["'][^"']+["'])""").find(inside)?.groupValues?.getOrNull(1) ?: ""
            val resolvedText = resolveExpressionToText(textArg, dict).ifBlank { textArg.trim('"', '\'') }
            val cbVal = Regex("""callback_data\s*=\s*f?["']([^"']+)["']""").find(inside)?.groupValues?.getOrNull(1)
            val urlVal = Regex("""url\s*=\s*f?["']([^"']+)["']""").find(inside)?.groupValues?.getOrNull(1)
            val isWebApp = inside.contains("web_app") || inside.contains("WebAppInfo")
            if (resolvedText.isNotBlank()) {
                list += InlineButtonItem(
                    text = resolvedText,
                    type = when {
                        isWebApp -> ButtonActionType.WEB_APP
                        urlVal != null -> ButtonActionType.URL
                        else -> ButtonActionType.CALLBACK_DATA
                    },
                    value = cbVal ?: urlVal ?: resolvedText.lowercase().replace(" ", "_"),
                    webAppUrl = urlVal ?: ""
                )
            }
        }
        return list
    }
}
