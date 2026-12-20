package com.bot.telegram.constructor.validator

import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.flowProblems
import com.bot.telegram.constructor.model.PuzzleNodeStatus
import com.bot.telegram.constructor.model.BotBlock
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.MediaType
import com.bot.telegram.constructor.model.TriggerType

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    INFO
}

data class DiagnosticIssue(
    val id: String,
    val title: String,
    val description: String,
    val severity: DiagnosticSeverity,
    val blockId: String? = null,
    val canAutoFix: Boolean = false,
    val autoFixActionName: String? = null
)

data class ValidationReport(
    val isExportReady: Boolean,
    val errorCount: Int,
    val warningCount: Int,
    val infoCount: Int,
    val issues: List<DiagnosticIssue>
)

data class NewProjectValidation(
    val isValid: Boolean,
    val nameError: String? = null,
    val tokenError: String? = null,
    val tokenWarning: String? = null,
    val generalError: String? = null
)

object ProjectValidator {

    private val tokenRegex = Regex("""^\d{8,12}:[a-zA-Z0-9_-]{35,}$""")
    private val commandRegex = Regex("""^[a-zA-Z0-9_]{1,32}$""")
    private val invalidNameCharsRegex = Regex("""[/\\:*?"<>|]""")

    internal fun validCommand(value: String) = commandRegex.matches(value)

    fun validateNewProject(
        name: String,
        token: String,
        language: BotLanguage,
        existingProjects: List<BotProject>,
        availableSpaceBytes: Long = Long.MAX_VALUE,
        isRu: Boolean = true
    ): NewProjectValidation {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return NewProjectValidation(
                isValid = false,
                nameError = if (isRu) "Название проекта не может быть пустым" else "Project name cannot be empty"
            )
        }

        if (trimmedName.length > 64) {
            return NewProjectValidation(
                isValid = false,
                nameError = if (isRu) "Название не должно превышать 64 символа" else "Name cannot exceed 64 characters"
            )
        }

        if (invalidNameCharsRegex.containsMatchIn(trimmedName)) {
            return NewProjectValidation(
                isValid = false,
                nameError = if (isRu) "Название содержит недопустимые символы (/\\:*?\"<>|)" else "Name contains prohibited characters (/\\:*?\"<>|)"
            )
        }

        if (existingProjects.any { it.name.trim().equals(trimmedName, ignoreCase = true) }) {
            return NewProjectValidation(
                isValid = false,
                nameError = if (isRu) "Проект с названием '$trimmedName' уже существует" else "Project with name '$trimmedName' already exists"
            )
        }

        var tokenError: String? = null
        var tokenWarning: String? = null
        val trimmedToken = token.trim()

        if (trimmedToken.isNotBlank()) {
            if (!tokenRegex.matches(trimmedToken)) {
                tokenError = if (isRu)
                    "Неверный формат токена Telegram (пример: 123456789:AAF_...)"
                else
                    "Invalid Telegram token format (e.g. 123456789:AAF_...)"
            }
        } else {
            tokenWarning = if (isRu)
                "Токен не указан. Вы сможете указать его позже перед запуском бота."
            else
                "No token provided. You can add it later before running."
        }

        if (availableSpaceBytes in 1 until (10 * 1024 * 1024L)) {
            return NewProjectValidation(
                isValid = false,
                generalError = if (isRu) "Недостаточно свободного места на устройстве (< 10 МБ)" else "Insufficient device storage (< 10 MB)"
            )
        }

        return NewProjectValidation(
            isValid = tokenError == null,
            nameError = null,
            tokenError = tokenError,
            tokenWarning = tokenWarning,
            generalError = null
        )
    }

    fun validate(project: BotProject, isRu: Boolean = true): ValidationReport {
        val issues = mutableListOf<DiagnosticIssue>()

        // 1. Проверка Telegram Bot Token
        if (project.botToken.isBlank()) {
            issues.add(
                DiagnosticIssue(
                    id = "empty_token",
                    title = if (isRu) "Токен бота не заполнен" else "Bot token is empty",
                    description = if (isRu)
                        "Бот не сможет запуститься в Telegram без токена от @BotFather. Укажите токен перед запуском."
                    else
                        "The bot cannot start without a token from @BotFather. Provide a token before running.",
                    severity = DiagnosticSeverity.WARNING,
                    canAutoFix = false
                )
            )
        } else if (!project.botToken.startsWith("SAMPLE") && !tokenRegex.matches(project.botToken.trim())) {
            issues.add(
                DiagnosticIssue(
                    id = "invalid_token_format",
                    title = if (isRu) "Нестандартный формат токена" else "Non-standard token format",
                    description = if (isRu)
                        "Токен должен быть в формате '123456789:ABCdefGhIjkLmNoPqRsTuVwXyZ'. Проверьте правильность."
                    else
                        "Token should match format '123456789:ABCdefGhIjkLmNoPqRsTuVwXyZ'. Please verify.",
                    severity = DiagnosticSeverity.WARNING
                )
            )
        }

        // 2. Проверка наличия стартового пазла (/start)
        val active = project.blocks.filter { it.statusOverride != PuzzleNodeStatus.DISABLED }
        val primaryId = project.resolvedBotAccounts().firstOrNull()?.id
        if (!project.hasCustomCode) active.groupBy { it.targetBotId ?: primaryId }.values.forEach { nodes ->
            nodes.flowProblems(isRu).forEach { (id, message) ->
                issues.add(DiagnosticIssue("flow_$id", nodes.first { it.id == id }.title, message, DiagnosticSeverity.ERROR, id))
            }
        }
        val hasStartBlock = active.any {
            it.triggerType == TriggerType.COMMAND && it.command.trim().trimStart('/') == "start"
        }
        if (!hasStartBlock) {
            issues.add(
                DiagnosticIssue(
                    id = "missing_start_command",
                    title = if (isRu) "Отсутствует стартовая команда /start" else "Missing /start command",
                    description = if (isRu)
                        "Пользователи Telegram не смогут запустить бота кнопкой 'Старт'. Добавьте пазл с командой /start."
                    else
                        "Telegram users cannot start the bot with the 'Start' button. Add a /start command puzzle.",
                    severity = DiagnosticSeverity.ERROR,
                    canAutoFix = true,
                    autoFixActionName = if (isRu) "Создать /start" else "Create /start"
                )
            )
        }

        // 3. Проверка каждого пазла
        val commandSet = mutableSetOf<String>()
        val callbackSet = mutableSetOf<String>()

        active.forEach { block ->
            // Проверка команды
            if (block.triggerType == TriggerType.COMMAND) {
                val cleanCmd = block.command.trim().trimStart('/')
                if (cleanCmd.isBlank()) {
                    issues.add(
                        DiagnosticIssue(
                            id = "empty_command_${block.id}",
                            title = if (isRu) "Пустая команда в пазле '${block.title}'" else "Empty command in puzzle '${block.title}'",
                            description = if (isRu) "Укажите имя команды, например /help или /catalog" else "Provide a command name like /help or /catalog",
                            severity = DiagnosticSeverity.ERROR,
                            blockId = block.id,
                            canAutoFix = true,
                            autoFixActionName = if (isRu) "Установить /help" else "Set /help"
                        )
                    )
                } else if (!validCommand(cleanCmd)) {
                    issues.add(
                        DiagnosticIssue(
                            id = "invalid_command_chars_${block.id}",
                            title = if (isRu) "Некорректные символы в команде /$cleanCmd" else "Invalid characters in command /$cleanCmd",
                            description = if (isRu) "Команда может содержать только латинские буквы, цифры и подчёркивания (без пробелов)." else "Command may only contain latin letters, digits and underscores.",
                            severity = DiagnosticSeverity.ERROR,
                            blockId = block.id
                        )
                    )
                } else {
                    if (commandSet.contains(cleanCmd.lowercase())) {
                        issues.add(
                            DiagnosticIssue(
                                id = "duplicate_command_${block.id}",
                                title = if (isRu) "Дубликат команды /$cleanCmd" else "Duplicate command /$cleanCmd",
                                description = if (isRu) "Команда /$cleanCmd объявлена несколько раз. Сработает только первый обработчик." else "Command /$cleanCmd is defined multiple times. Only the first handler triggers.",
                                severity = DiagnosticSeverity.WARNING,
                                blockId = block.id
                            )
                        )
                    }
                    commandSet.add(cleanCmd.lowercase())
                }
            }

            // Проверка текста сообщения
            val displayText = if (block.messageText.isNotBlank()) block.messageText else block.caption
            if (displayText.isBlank() && block.mediaType == MediaType.TEXT_ONLY) {
                issues.add(
                    DiagnosticIssue(
                        id = "empty_message_${block.id}",
                        title = if (isRu) "Пазл '${block.title}' не содержит текста" else "Puzzle '${block.title}' has no text",
                        description = if (isRu) "Текстовое сообщение не может быть пустым." else "Text message cannot be empty.",
                        severity = DiagnosticSeverity.ERROR,
                        blockId = block.id,
                        canAutoFix = true,
                        autoFixActionName = if (isRu) "Заполнить стандартный текст" else "Fill default text"
                    )
                )
            }

            // Проверка парных HTML-тегов в тексте сообщения
            if (block.messageText.contains("<") && block.messageText.contains(">")) {
                val openB = block.messageText.split("<b>").size - 1
                val closeB = block.messageText.split("</b>").size - 1
                val openI = block.messageText.split("<i>").size - 1
                val closeI = block.messageText.split("</i>").size - 1
                val openCode = block.messageText.split("<code>").size - 1
                val closeCode = block.messageText.split("</code>").size - 1

                if (openB != closeB || openI != closeI || openCode != closeCode) {
                    issues.add(
                        DiagnosticIssue(
                            id = "unclosed_html_${block.id}",
                            title = if (isRu) "Незакрытый HTML-тег в пазле '${block.title}'" else "Unclosed HTML tag in puzzle '${block.title}'",
                            description = if (isRu)
                                "Telegram выдаст ошибку Bad Request: can't parse entities, если теги <b>, <i>, <code> не закрыты."
                            else
                                "Telegram will return Bad Request: can't parse entities if tags are unclosed.",
                            severity = DiagnosticSeverity.WARNING,
                            blockId = block.id
                        )
                    )
                }
            }

            // Проверка медиафайла
            if (block.mediaType in listOf(MediaType.PHOTO, MediaType.VIDEO, MediaType.ANIMATION, MediaType.STICKER)) {
                if (block.mediaSource.isBlank()) {
                    issues.add(
                        DiagnosticIssue(
                            id = "missing_media_${block.id}",
                            title = if (isRu) "Отсутствует ссылка/файл медиа в пазле '${block.title}'" else "Missing media in puzzle '${block.title}'",
                            description = if (isRu)
                                "Для типа ${block.mediaType.name} укажите URL или file_id медиафайла."
                            else
                                "Provide a URL or file_id for ${block.mediaType.name}.",
                            severity = DiagnosticSeverity.WARNING,
                            blockId = block.id
                        )
                    )
                }
            }

            // Проверка дубликатов кнопок
            block.inlineButtons.flatten().forEach { btn ->
                if (btn.type.name == "CALLBACK_DATA" && btn.value.isNotBlank()) {
                    if (callbackSet.contains(btn.value)) {
                        issues.add(
                            DiagnosticIssue(
                                id = "duplicate_callback_${btn.id}",
                                title = if (isRu) "Повторяющийся callback_data '${btn.value}'" else "Duplicate callback_data '${btn.value}'",
                                description = if (isRu) "Кнопка '${btn.text}' имеет такой же callback_data, как и другая кнопка." else "Button '${btn.text}' has duplicate callback_data.",
                                severity = DiagnosticSeverity.INFO,
                                blockId = block.id
                            )
                        )
                    }
                    callbackSet.add(btn.value)
                }
            }
        }

        // 4. Проверка сгенерированного исходного кода
        val allFiles = try {
            CodeGenerator.getAllProjectFiles(project)
        } catch (failure: IllegalArgumentException) {
            issues.add(DiagnosticIssue("generation", if (isRu) "Ошибка генерации" else "Generation failed",
                failure.message.orEmpty(), DiagnosticSeverity.ERROR))
            emptyMap()
        }
        allFiles.forEach { (fileName, code) ->
            if (fileName.endsWith(".py")) {
                val openParen = code.count { it == '(' }
                val closeParen = code.count { it == ')' }
                val openBrack = code.count { it == '[' }
                val closeBrack = code.count { it == ']' }
                val openBrace = code.count { it == '{' }
                val closeBrace = code.count { it == '}' }

                if (openParen != closeParen || openBrack != closeBrack || openBrace != closeBrace) {
                    issues.add(
                        DiagnosticIssue(
                            id = "unbalanced_brackets_$fileName",
                            title = if (isRu) "Дисбаланс скобок в $fileName" else "Unbalanced brackets in $fileName",
                            description = if (isRu)
                                "Количество открывающих и закрывающих скобок не совпадает: () $openParen/$closeParen, [] $openBrack/$closeBrack, {} $openBrace/$closeBrace."
                            else
                                "Parentheses mismatch in $fileName: () $openParen/$closeParen, [] $openBrack/$closeBrack.",
                            severity = DiagnosticSeverity.ERROR
                        )
                    )
                }
            }
        }

        val errors = issues.count { it.severity == DiagnosticSeverity.ERROR }
        val warnings = issues.count { it.severity == DiagnosticSeverity.WARNING }
        val infos = issues.count { it.severity == DiagnosticSeverity.INFO }

        return ValidationReport(
            isExportReady = errors == 0,
            errorCount = errors,
            warningCount = warnings,
            infoCount = infos,
            issues = issues
        )
    }
}
