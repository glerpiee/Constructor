package com.bot.telegram.constructor.importer

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.model.*

object BotImporter {

    fun detectLanguage(sourceCode: String, fileName: String): BotLanguage {
        val lowerName = fileName.lowercase()
        return when {
            lowerName.endsWith(".py") -> BotLanguage.PYTHON
            lowerName.endsWith(".cpp") || lowerName.endsWith(".cc") || lowerName.endsWith(".cxx") || lowerName.endsWith(".c") || lowerName.endsWith(".hpp") || lowerName.endsWith(".h") -> BotLanguage.CPP
            sourceCode.contains("#include") || sourceCode.contains("std::") || sourceCode.contains("int main(") -> BotLanguage.CPP
            else -> BotLanguage.PYTHON
        }
    }

    fun extractBotToken(sourceCode: String): String {
        val tokenRegex = Regex("""([0-9]{8,11}:[a-zA-Z0-9_-]{35})""")
        return tokenRegex.find(sourceCode)?.value ?: ""
    }

    fun analyzeAndImport(
        sourceCode: String,
        fileName: String,
        userBotName: String? = null,
        forcedLanguage: BotLanguage? = null
    ): BotProject {
        val language = forcedLanguage ?: detectLanguage(sourceCode, fileName)
        val extractedToken = extractBotToken(sourceCode)
        val safeFileName = safeFileName(fileName) ?: language.defaultFileName
        val botName = if (!userBotName.isNullOrBlank()) userBotName else "Imported_${language.title}_Bot"

        // 1. Извлекаем блоки (пазлы) из кода
        val extractedBlocks = parseBlocksFromCode(sourceCode, language)

        val finalBlocks = if (extractedBlocks.isNotEmpty()) {
            extractedBlocks
        } else {
            // Если специфических команд не удалось выделить, создаем стартовый блок для безопасной интеграции
            listOf(
                BotBlock(
                    id = newId(),
                    title = "Точка входа /start",
                    category = BlockCategory.TRIGGER,
                    orderIndex = 0,
                    triggerType = TriggerType.COMMAND,
                    command = "start",
                    mediaType = MediaType.TEXT_ONLY,
                    messageText = "Импортированный бот '$botName' на ${language.title}.\nВсе оригинальные функции сохранены в редакторе кода."
                )
            )
        }

        // 2. ВАЖНО: сохраняем ВЕСЬ оригинальный код проекта без каких-либо удалений!
        val customFilesMap = mutableMapOf<String, String>()
        customFilesMap[safeFileName] = sourceCode

        // Генерируем сопутствующий .env
        customFilesMap[".env"] = "BOT_TOKEN=${extractedToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}\n"

        // Генерируем соответствующий скрипт для запуска в Termux
        val runScript = generateImportedRunTermuxSh(language, safeFileName)
        customFilesMap["run_termux.sh"] = runScript
        customFilesMap["start.sh"] = runScript

        return BotProject(
            name = botName,
            description = "Импортированный проект Telegram-бота на ${language.title}",
            botToken = extractedToken,
            language = language,
            blocks = finalBlocks,
            hasCustomCode = true,
            customFiles = customFilesMap,
            isImported = true
        )
    }

    private fun handlerContext(lines: List<String>, start: Int, limit: Int): String {
        val end = minOf(lines.size, start + limit)
        val next = (start + 1 until end).firstOrNull { lines[it].trimStart().startsWith('@') } ?: end
        return lines.subList(start, next).joinToString("\n")
    }

    private fun parseBlocksFromCode(
        code: String,
        language: BotLanguage,
        moduleName: String = "",
        defaultTargetBotId: String? = null,
        adminBotId: String? = null
    ): List<BotBlock> {
        val blocks = mutableListOf<BotBlock>()
        val lines = code.lines()
        val moduleLabel = moduleName.substringAfterLast("/").substringBeforeLast(".")
            .takeIf { it.isNotBlank() && it != "main" && it != "bot" } ?: ""
        val prefix = if (moduleLabel.isNotBlank()) "[$moduleLabel] " else ""

        // Обнаружение команд
        val commandPatterns = listOf(
            // Python aiogram 3.x
            Regex("""@(?:router|dp|bot)\.message\((?:Command\("([^"]+)"\)|CommandStart\(\)|commands=\[([^\]]+)\])\)"""),
            Regex("""(?:Command\("([^"]+)"\)|CommandStart\(\))"""),
            // Python aiogram 2.x & Telebot
            Regex("""@(?:dp|bot)\.message_handler\((?:commands=\[['"]([^'"]+)['"]\])?\)"""),
            Regex("""@(?:router|dp|bot)\.message\(F\.text\s*==\s*["']([^"']+)["']\)"""),
            // JS / TS Telegraf & grammY
            Regex("""bot\.command\(['"]([^'"]+)['"]"""),
            Regex("""bot\.start\("""),
            Regex("""bot\.help\("""),
            // Python-telegram-bot
            Regex("""CommandHandler\(['"]([^'"]+)['"]"""),
            // Java & C#
            Regex("""case\s+["'](/?[a-zA-Z0-9_]+)["']\s*:"""),
            Regex("""equals\(\s*["'](/?[a-zA-Z0-9_]+)["']\s*\)"""),
            Regex("""StartsWith\(\s*["'](/?[a-zA-Z0-9_]+)["']\s*\)"""),
            // PHP
            Regex("""->command\(['"]([^'"]+)['"]"""),
            Regex("""addCommand\(['"]([^'"]+)['"]""")
        )

        val foundCommands = mutableSetOf<String>()

        for ((lineIdx, line) in lines.withIndex()) {
            for (pattern in commandPatterns) {
                val match = pattern.find(line)
                if (match != null) {
                    val rawCmd = when {
                        line.contains("CommandStart()") || line.contains("bot.start(") -> "start"
                        line.contains("bot.help(") -> "help"
                        else -> match.groupValues.getOrNull(1)?.trim()?.removePrefix("/") ?: "cmd"
                    }

                    if (rawCmd.isNotBlank() && !foundCommands.contains(rawCmd)) {
                        foundCommands.add(rawCmd)

                        // Безопасное извлечение контекста ответа
                        val contextSlice = handlerContext(lines, lineIdx, 30)
                        val responseText = extractTextFromContext(contextSlice)
                        val hasPhoto = contextSlice.contains("photo", ignoreCase = true) || contextSlice.contains("send_photo", ignoreCase = true)
                        val hasVideo = contextSlice.contains("video", ignoreCase = true) || contextSlice.contains("send_video", ignoreCase = true)

                        // Проверяем наличие inline кнопок в контексте
                        val buttons = extractButtonsFromContext(contextSlice)
                        val isAdminOnly = isAdminContext(contextSlice, moduleName)
                        val resolvedTargetBot = if (isAdminOnly && adminBotId != null) adminBotId else defaultTargetBotId

                        val block = BotBlock(
                            id = newId(),
                            title = "${prefix}Команда /$rawCmd",
                            category = BlockCategory.TRIGGER,
                            orderIndex = blocks.size,
                            triggerType = TriggerType.COMMAND,
                            command = rawCmd,
                            mediaType = when {
                                hasPhoto -> MediaType.PHOTO
                                hasVideo -> MediaType.VIDEO
                                else -> MediaType.TEXT_ONLY
                            },
                            messageText = responseText.ifBlank { "Ответ на команду /$rawCmd (${moduleLabel.ifBlank { "логика в коде" }})" },
                            caption = if (hasPhoto || hasVideo) responseText.ifBlank { "Медиафайл для /$rawCmd" } else "",
                            conditionVar = if (isAdminOnly) "__ADMIN_ONLY__" else "",
                            targetBotId = resolvedTargetBot,
                            hasInlineKeyboard = buttons.isNotEmpty(),
                            inlineButtons = if (buttons.isNotEmpty()) listOf(buttons) else emptyList()
                        )
                        blocks.add(block)
                    }
                }
            }
        }

        // Обнаружение callback_query (инлайн-действий)
        val callbackRegexes = listOf(
            Regex("""@(?:router|dp|bot)\.callback_query\(F\.data\s*==\s*["']([^"']+)["']\)"""),
            Regex("""@(?:dp|bot)\.callback_query_handler\(.*?text\s*=\s*["']([^"']+)["']\)"""),
            Regex("""CallbackQueryHandler\(.*?pattern\s*=\s*["']([^"']+)["']\)"""),
            Regex("""bot\.action\(["']([^"']+)["']"""),
            Regex("""callback_data\s*=\s*["']([^"']+)["']""")
        )

        val foundCallbacks = mutableSetOf<String>()
        for ((lineIdx, line) in lines.withIndex()) {
            for (pattern in callbackRegexes) {
                val match = pattern.find(line)
                if (match != null) {
                    val cbData = match.groupValues.getOrNull(1)?.trim() ?: ""
                    if (cbData.isNotBlank() && !foundCallbacks.contains(cbData)) {
                        foundCallbacks.add(cbData)
                        val contextSlice = handlerContext(lines, lineIdx, 16)
                        val cbText = extractTextFromContext(contextSlice)
                        val isAdminOnly = isAdminContext(contextSlice, moduleName)
                        val resolvedTargetBot = if (isAdminOnly && adminBotId != null) adminBotId else defaultTargetBotId

                        blocks.add(
                            BotBlock(
                                id = newId(),
                                title = "${prefix}Действие: $cbData",
                                category = BlockCategory.MESSAGE,
                                orderIndex = blocks.size,
                                triggerType = TriggerType.CALLBACK_QUERY,
                                callbackDataTrigger = cbData,
                                conditionVar = if (isAdminOnly) "__ADMIN_ONLY__" else "",
                                targetBotId = resolvedTargetBot,
                                mediaType = MediaType.TEXT_ONLY,
                                messageText = cbText.ifBlank { "Обработчик нажатия кнопки '$cbData'" }
                            )
                        )
                    }
                }
            }
        }

        // Обнаружение текстовых, FSM и общих обработчиков
        val textHandlerRegexes = listOf(
            Regex("""@(?:router|dp|bot)\.message\(F\.text\s*==\s*["']([^"']+)["']\)"""),
            Regex("""@(?:router|dp|bot)\.message\(F\.text\.startswith\(["']([^"']+)["']\)\)"""),
            Regex("""@(?:router|dp|bot)\.message\(StateFilter\(([^)]+)\)\)"""),
            Regex("""class\s+([A-Za-z0-9_]+)\(StatesGroup\):""")
        )
        val foundTextTriggers = mutableSetOf<String>()
        for ((lineIdx, line) in lines.withIndex()) {
            for (pattern in textHandlerRegexes) {
                val match = pattern.find(line)
                if (match != null) {
                    val triggerVal = match.groupValues.getOrNull(1)?.trim() ?: ""
                    if (triggerVal.isNotBlank() && !foundTextTriggers.contains(triggerVal)) {
                        foundTextTriggers.add(triggerVal)
                        val contextSlice = handlerContext(lines, lineIdx, 14)
                        val txt = extractTextFromContext(contextSlice)
                        val isFsm = line.contains("StateFilter") || line.contains("StatesGroup")
                        blocks.add(
                            BotBlock(
                                id = newId(),
                                title = if (isFsm) "Состояние FSM: $triggerVal" else "Текст: $triggerVal",
                                category = BlockCategory.LOGIC,
                                orderIndex = blocks.size,
                                triggerType = TriggerType.TEXT_EXACT,
                                targetBotId = defaultTargetBotId,
                                textPattern = triggerVal,
                                fsmStateName = if (isFsm) triggerVal else "",
                                waitForUserInput = isFsm,
                                mediaType = MediaType.TEXT_ONLY,
                                messageText = txt.ifBlank { "Обработчик '$triggerVal' (адаптировано из кода)" }
                            )
                        )
                    }
                }
            }
        }

        return blocks
    }

    /** Use the same file ownership policy for import and sandbox simulation. */
    internal fun sourceOwner(path: String, code: String, accounts: List<ProjectBotAccount>): String? {
        if (accounts.size < 2) return accounts.firstOrNull()?.id
        val parts = path.lowercase().split('/', '.', '_', '-')
        val byPath = accounts.firstOrNull { account ->
            when (account.id) {
                "bot_admin" -> parts.any { it in setOf("admin", "staff", "moderator", "operator") }
                "bot_client" -> parts.any { it in setOf("client", "user", "customer") }
                else -> account.roleLabel.endsWith("_TOKEN") && account.roleLabel.removeSuffix("_TOKEN").lowercase() in parts
            }
        }
        if (byPath != null) return byPath.id
        return accounts.singleOrNull { it.roleLabel.endsWith("_TOKEN") && code.contains(it.roleLabel) }?.id
            ?: accounts.first().id
    }

    private fun isAdminContext(context: String, moduleName: String): Boolean {
        val lower = context.lowercase()
        val mod = moduleName.lowercase()
        return mod.contains("admin") || mod.contains("staff") ||
            lower.contains("admin_ids") || lower.contains("is_admin") ||
            lower.contains("admin_bot_token") || lower.contains("admin_only") ||
            lower.contains("no_access") || lower.contains("нет доступа") ||
            lower.contains("доступ запрещ") || lower.contains("только для админ")
    }

    private fun isDeniedText(text: String): Boolean {
        val l = text.lowercase()
        return l.contains("нет доступа") || l.contains("доступ запрещ") ||
            l.contains("access denied") || l.contains("только для админ") ||
            l.contains("недостаточно прав") || l.contains("no_access") ||
            l.contains("no access") || l.contains("no username") ||
            l.contains("no_username") || l.contains("нет username") ||
            l.contains("укажите username")
    }

    private fun isTechnicalIdentifier(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 3) return true
        // Отбрасываем snake_case ключи словарей, callback_data и технические строки вроде ban_reason, ticket_accept:
        if (!trimmed.contains(" ") && (trimmed.contains("_") || trimmed.endsWith(":"))) return true
        val lower = trimmed.lowercase()
        if (lower.startsWith("select ") || lower.startsWith("insert ") || lower.startsWith("update ") || lower.startsWith("delete from")) {
            return true
        }
        return false
    }

    private fun extractTextFromContext(context: String): String {
        val resolved = com.bot.telegram.constructor.sandbox.PythonBotLogicEngine
            .resolveExpressionToText(context, emptyMap())
        if (resolved.isNotBlank() && !isDeniedText(resolved) && !isTechnicalIdentifier(resolved)) {
            return resolved
        }

        // Общий поиск человекочитаемых фраз (с пробелами или кириллицей, не технические ключи)
        val humanPhrase = Regex("""f?["']([А-Яа-яЁёA-Za-z0-9\s!,.:?()\-🔥✅👋🤖🎉]{6,140})["']""")
        return humanPhrase.findAll(context)
            .map { it.groupValues[1].trim() }
            .firstOrNull { !isDeniedText(it) && !isTechnicalIdentifier(it) && it.contains(" ") }
            ?: ""
    }

    /**
     * Живой поиск реального ответа команды/кнопки прямо в файлах проекта (для исправления старых импортов).
     */
    fun extractLiveReplyForCommand(files: Map<String, String>?, command: String): String {
        if (files.isNullOrEmpty() || command.isBlank()) return ""
        val cleanCmd = command.trim().removePrefix("/")
        val cmdRegex = Regex("""(?:Command\(["']$cleanCmd["']\)|CommandStart\(\)|commands=\[["']$cleanCmd["']\]|command\(["']$cleanCmd["']\))""")
        for ((name, content) in files) {
            if (!name.endsWith(".py") || content.startsWith("data:base64,")) continue
            val lines = content.lines()
            for ((idx, line) in lines.withIndex()) {
                if ((cleanCmd == "start" && line.contains("CommandStart()")) || cmdRegex.containsMatchIn(line)) {
                    val slice = lines.drop(idx).take(35).joinToString("\n")
                    val found = extractTextFromContext(slice)
                    if (found.isNotBlank()) return found
                }
            }
        }
        return ""
    }

    private fun extractButtonsFromContext(context: String): List<InlineButtonItem> {
        val buttons = mutableListOf<InlineButtonItem>()
        val btnRegex = Regex("""InlineKeyboardButton\s*\(\s*(?:text\s*=\s*)?["']([^"']+)["'](?:\s*,\s*(?:callback_data|url)\s*=\s*["']([^"']+)["'])?""")
        btnRegex.findAll(context).take(4).forEach { m ->
            val text = m.groupValues.getOrNull(1) ?: "Кнопка"
            val target = m.groupValues.getOrNull(2) ?: "action"
            val isUrl = target.startsWith("http")
            buttons.add(
                InlineButtonItem(
                    text = text,
                    type = if (isUrl) ButtonActionType.URL else ButtonActionType.CALLBACK_DATA,
                    value = target
                )
            )
        }
        return buttons
    }

    private fun generateImportedRunTermuxSh(language: BotLanguage, mainFileName: String) =
        com.bot.telegram.constructor.generator.LaunchFiles.script(language, mainFileName, false)

    fun importFiles(files: Map<String, String>, userBotName: String? = null): BotProject {
        require(files.isNotEmpty()) { "Нет доступных файлов проекта" }
        // Если все файлы лежат внутри одной общей подпапки (например, "my_bot/main.py")
        val topDirs = files.keys.mapNotNull {
            if (it.contains("/")) it.substringBefore("/") else null
        }.distinct()
        val hasSingleRootFolder = topDirs.size == 1 && files.keys.all { it.startsWith("${topDirs.first()}/") }
        val prefixToRemove = if (hasSingleRootFolder) "${topDirs.first()}/" else ""

        val normalizedFiles = mutableMapOf<String, String>()
        for ((k, v) in files.entries.sortedBy { it.key }) {
            val key = if (prefixToRemove.isNotEmpty()) k.removePrefix(prefixToRemove) else k
            if (key.isNotBlank()) {
                normalizedFiles[key] = v
            }
        }

        // Поиск основной точки входа
        val priorityEntrypoints = listOf("main.py", "main.cpp", "main.cc", "main.cxx", "bot.py", "app.py", "run.py", "index.py")
        var mainFile = priorityEntrypoints.find { normalizedFiles.containsKey(it) }

        if (mainFile == null) {
            mainFile = normalizedFiles.keys.find { key ->
                key.endsWith(".py") && !key.contains("__init__") &&
                        (normalizedFiles[key]?.contains("Bot(") == true ||
                         normalizedFiles[key]?.contains("dp.") == true ||
                         normalizedFiles[key]?.contains("TeleBot") == true ||
                         normalizedFiles[key]?.contains("main") == true)
            } ?: normalizedFiles.keys.find { it.endsWith(".py") && !it.contains("__init__") }
              ?: normalizedFiles.keys.find { it.endsWith(".cpp") || it.endsWith(".cc") || it.endsWith(".cxx") || it.endsWith(".c") }
              ?: error("Не найден файл запуска Python или C++")
        }

        val mainCode = normalizedFiles[mainFile] ?: ""
        val language = if (mainFile.substringAfterLast('.').lowercase() in setOf("cpp","cc","cxx","c")) BotLanguage.CPP else BotLanguage.PYTHON

        // Определение ботов и токенов из .env (включая CLIENT_BOT_TOKEN, ADMIN_BOT_TOKEN и любые 2+ токена)
        val finalAccounts = BotProject.extractEnvBotAccountsFromFiles(normalizedFiles)
        // Preserve a blank primary account. A secondary token cannot run the primary bot.
        val token = finalAccounts.firstOrNull()?.botToken ?: extractBotToken(mainCode).ifBlank {
            normalizedFiles.entries.firstNotNullOfOrNull { (file, source) ->
                if (file.endsWith(".py") && !source.startsWith("data:base64,")) {
                    extractBotToken(source).takeIf(String::isNotEmpty)
                } else null
            }.orEmpty()
        }
        val adminBotId = finalAccounts.firstOrNull { it.id == "bot_admin" }?.id

        // Парсинг блоков сценария для редактора пазлов по ВСЕМ файлам проекта с определением модулей и ролей
        val combinedBlocks = mutableListOf<BotBlock>()
        combinedBlocks.addAll(
            parseBlocksFromCode(
                code = mainCode,
                language = language,
                moduleName = mainFile,
                defaultTargetBotId = sourceOwner(mainFile, mainCode, finalAccounts),
                adminBotId = adminBotId
            )
        )

        val otherSourceFiles = normalizedFiles.filter { (k, v) ->
            k != mainFile && (k.endsWith(".py") || k.endsWith(".cpp") || k.endsWith(".cc") || k.endsWith(".cxx") || k.endsWith(".c")) &&
                !v.startsWith("data:base64,") && !k.contains("__init__")
        }
        for ((filePath, codeText) in otherSourceFiles) {
            val fileDefaultBotId = sourceOwner(filePath, codeText, finalAccounts)
            val extra = parseBlocksFromCode(
                code = codeText,
                language = language,
                moduleName = filePath,
                defaultTargetBotId = fileDefaultBotId,
                adminBotId = adminBotId
            )
            if (extra.isNotEmpty()) {
                for (b in extra) {
                    if (combinedBlocks.none {
                        it.targetBotId == b.targetBotId && it.title == b.title && it.command == b.command && it.callbackDataTrigger == b.callbackDataTrigger
                    }) {
                        combinedBlocks.add(b.copy(orderIndex = combinedBlocks.size))
                    }
                }
            } else {
                // Если файл содержит вспомогательную логику (config, db, utils) без декораторов — создаем модульный пазл
                val funcs = Regex("""(?:async\s+)?def\s+([a-zA-Z0-9_]+)\s*\(""").findAll(codeText)
                    .map { it.groupValues[1] }.take(5).toList()
                if (funcs.isNotEmpty() || codeText.lines().size > 3) {
                    val modName = filePath.substringAfterLast("/").substringBeforeLast(".")
                    combinedBlocks.add(
                        BotBlock(
                            id = newId(),
                            title = "Модуль «$modName»",
                            category = BlockCategory.LOGIC,
                            orderIndex = combinedBlocks.size,
                            triggerType = TriggerType.TEXT_EXACT,
                            targetBotId = fileDefaultBotId,
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = if (funcs.isNotEmpty()) {
                                "Модуль $filePath: ${funcs.joinToString(", ")}"
                            } else {
                                "Конфигурация / логика из $filePath (${codeText.lines().size} строк)"
                            }
                        )
                    )
                }
            }
        }

        val finalBlocks = if (combinedBlocks.isNotEmpty()) {
            combinedBlocks
        } else {
            listOf(
                BotBlock(
                    id = newId(),
                    title = "Точка входа /start",
                    category = BlockCategory.TRIGGER,
                    orderIndex = 0,
                    triggerType = TriggerType.COMMAND,
                    command = "start",
                    mediaType = MediaType.TEXT_ONLY,
                    messageText = "Импортированный бот '${userBotName ?: "Bot"}' на ${language.title}.\nВсе файлы (${normalizedFiles.size}) распакованы и сохранены в проекте."
                )
            )
        }

        // Скрипты запуска Termux
        val runScript = generateImportedRunTermuxSh(language, mainFile)
        normalizedFiles.getOrPut("run_termux.sh") { runScript }
        normalizedFiles.getOrPut("start.sh") { runScript }
        if (!normalizedFiles.containsKey(".env")) {
            normalizedFiles[".env"] = "BOT_TOKEN=${token.ifBlank { "YOUR_BOT_TOKEN_HERE" }}\n"
        }

        val projectName = userBotName?.ifBlank { null }
            ?: (if (hasSingleRootFolder) topDirs.first() else "Imported_${language.title}_Bot")

        return BotProject(
            name = projectName,
            description = if (finalAccounts.size > 1) {
                "Мульти-бот (${finalAccounts.joinToString(" + ") { it.name }}), ${normalizedFiles.size} файлов"
            } else {
                "Импортированный проект (${normalizedFiles.size} файлов) на ${language.title}"
            },
            botToken = token,
            language = language,
            blocks = finalBlocks,
            hasCustomCode = true,
            customFiles = normalizedFiles,
            isImported = true,
            botAccounts = finalAccounts.ifEmpty { null }
        )
    }

}
