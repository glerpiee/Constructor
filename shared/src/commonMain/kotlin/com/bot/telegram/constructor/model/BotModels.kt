package com.bot.telegram.constructor.model

import com.bot.telegram.constructor.platform.*


enum class BotLanguage(
    val id: String,
    val title: String,
    val framework: String,
    val defaultFileName: String,
    val runCommand: String
) {
    PYTHON("python", "Python", "aiogram 3.x / telebot", "main.py", "python main.py"),
    CPP("cpp", "C++", "Clang++ / C++20", "main.cpp", "clang++ -O2 -std=c++20 main.cpp -o bot && ./bot")
}

enum class BlockCategory {
    TRIGGER,
    MESSAGE,
    KEYBOARD,
    LOGIC
}

/**
 * 4 интуитивные вкладки палитры конструктора Material 3 («Рабочая машинка»).
 */
enum class PuzzlePaletteTab(val titleRu: String, val titleEn: String) {
    EVENTS("События", "Events"),
    LOGIC_MEMORY("Логика и Память", "Logic & Memory"),
    INTEGRATIONS_CODE("Интеграции и Код", "Integrations & Code"),
    ACTIONS("Действия", "Actions")
}

/**
 * Специализация блока для полного Telegram Bot API и плагинных супер-пазлов.
 */
enum class BlockActionKind {
    STANDARD,
    TIMER,
    PAYMENT_STARS,
    CHECK_SUBSCRIPTION,
    DB_OPERATION,
    HTTP_API,
    CUSTOM_CODE,
    EDIT_OR_DELETE_MSG,
    MODERATION,
    BROADCAST,
    BRIDGE_SEND,
    BRIDGE_SYNC_VAR
}

enum class BotRunMode(val titleRu: String, val titleEn: String) {
    SANDBOX("Песочница (без токена)", "Sandbox (no token)"),
    POLLING("Telegram Polling (локально)", "Telegram Polling (local)"),
    VPS_WEBHOOK("Сервер VPS / Webhook 24/7", "VPS / Webhook 24/7")
}

/**
 * Профиль одного из ботов в мульти-бот проекте (например «Клиентский бот» и «Админ-бот»).
 */
data class ProjectBotAccount(
    val id: String = newId(),
    val name: String = "Клиентский бот",
    val roleLabel: String = "Client Bot",
    val botToken: String = "",
    val runMode: BotRunMode = BotRunMode.SANDBOX,
    val isPrimary: Boolean = false
)

enum class TriggerType {
    COMMAND,        // /start, /help, etc.
    TEXT_EXACT,     // Exact text match e.g. "Привет"
    TEXT_REGEX,     // Regex pattern match e.g. "^/calc.*"
    CALLBACK_QUERY  // Inline button click callback_data
}

enum class MediaType {
    TEXT_ONLY,
    PHOTO,
    VIDEO,
    ANIMATION,      // GIF animations
    STICKER,        // Telegram Stickers
    VIDEO_NOTE,     // Circular video
    DOCUMENT,
    AUDIO,
    VOICE,
    MEDIA_GROUP     // Album up to 10 elements
}

enum class ParseMode {
    HTML,
    MARKDOWN_V2,
    NONE
}

enum class PuzzleNodeStatus(val titleRu: String, val titleEn: String) {
    WORKING("Работает", "Working"),
    UNCONFIGURED("Не настроен", "Unconfigured"),
    WARNING("Есть предупреждение", "Warning"),
    ERROR("Ошибка", "Error"),
    UNKNOWN_TYPE("Неизвестный тип", "Unknown Type"),
    DISABLED("Отключён", "Disabled")
}

data class PuzzlePortSpec(
    val id: String = newId(),
    val label: String = "OUT",
    val kind: String = "flow" // "flow" | "data" | "condition" | "media"
)

data class MediaAttachmentItem(
    val id: String = newId(),
    val mediaType: MediaType = MediaType.PHOTO,
    val relativePath: String = "",
    val displayName: String = "",
    val caption: String = "",
    val sendAsDocument: Boolean = false,
    val payload: String? = null,
)

data class CustomPuzzleTemplate(
    val id: String = newId(),
    val name: String = "Новый пазл",
    val description: String = "",
    val iconName: String = "Extension",
    val colorHex: Long = 0xFF3865BBL,
    val categoryId: String = "ACTIONS",
    val inputs: List<PuzzlePortSpec> = listOf(PuzzlePortSpec(id = "in", label = "IN", kind = "flow")),
    val outputs: List<PuzzlePortSpec> = listOf(PuzzlePortSpec(id = "out", label = "OUT", kind = "flow")),
    val defaultCode: String = "# Пользовательский код пазла\nuser_vars['custom'] = 'ok'",
    val customFields: Map<String, String> = emptyMap(),
    val isBlankTemplate: Boolean = false
)

data class CustomPuzzleCategory(
    val id: String = newId(),
    val name: String = "Моя категория",
    val colorHex: Long = 0xFF2E7D32L,
    val iconName: String = "Folder",
    val parentId: String? = null,
    val isHidden: Boolean = false
)

fun defaultHotkeyBindings(): Map<String, String> = mapOf(
    "undo" to "Mod+Z",
    "redo" to "Mod+Shift+Z",
    "copy" to "Mod+C",
    "paste" to "Mod+V",
    "cut" to "Mod+X",
    "delete" to "Delete",
    "selectAll" to "Mod+A",
    "deselectAll" to "Mod+Shift+A",
    "save" to "Mod+S",
    "duplicate" to "Mod+D",
    "group" to "Mod+G",
    "ungroup" to "Mod+Shift+G",
    "cancel" to "Escape"
)

enum class ButtonActionType {
    CALLBACK_DATA,
    URL,
    WEB_APP,
    SWITCH_INLINE_QUERY
}

data class InlineButtonItem(
    val id: String = newId(),
    val text: String = "Кнопка",
    val type: ButtonActionType = ButtonActionType.CALLBACK_DATA,
    val value: String = "btn_action",
    val targetBlockId: String? = null,
    val customEmojiId: String? = null,
    val webAppUrl: String? = null
)

data class ReplyButtonItem(
    val id: String = newId(),
    val text: String = "Кнопка",
    val requestContact: Boolean = false,
    val requestLocation: Boolean = false,
    val requestPoll: Boolean = false
)

data class BotCommandItem(
    val id: String = newId(),
    val command: String = "start",
    val description: String = "Запустить бота",
    val targetBlockId: String? = null,
    val isEnabled: Boolean = true
)

data class BotBlock(
    val id: String = newId(),
    val title: String = "",
    val category: BlockCategory = BlockCategory.TRIGGER,
    val orderIndex: Int = 0,

    // --- TRIGGER PROPERTIES ---
    val triggerType: TriggerType = TriggerType.COMMAND,
    val command: String = "start",
    val textPattern: String = "",
    val callbackDataTrigger: String = "",

    // --- MESSAGE & MEDIA PROPERTIES ---
    val mediaType: MediaType = MediaType.TEXT_ONLY,
    val messageText: String = "",
    val parseMode: ParseMode = ParseMode.HTML,
    val mediaSource: String = "",
    val caption: String = "",
    val mediaGroupUrls: List<String> = emptyList(),

    // --- KEYBOARDS ---
    val hasInlineKeyboard: Boolean = false,
    val inlineButtons: List<List<InlineButtonItem>> = emptyList(),
    val hasReplyKeyboard: Boolean = false,
    val replyButtons: List<List<ReplyButtonItem>> = emptyList(),
    val resizeKeyboard: Boolean = true,
    val oneTimeKeyboard: Boolean = false,

    // --- LOGIC & FSM ---
    val waitForUserInput: Boolean = false,
    val fsmStateName: String = "",
    val forwardToAdmin: Boolean = false,
    val adminId: String = "",
    val conditionVar: String = "",
    val conditionExpectedValue: String = "",
    val nextBlockId: String? = null,
    val alternateBlockId: String? = null,

    // --- BRIDGE & INTEGRATION ---
    val isBridge: Boolean = false,
    val bridgeTargetChatId: String = "",

    // --- EXTENDED WORKING MACHINE API FIELDS ---
    val paletteTab: PuzzlePaletteTab? = null,
    val actionKind: BlockActionKind? = BlockActionKind.STANDARD,
    val helpSummary: String = "",
    val helpExample: String = "",

    // Database / Memory
    val dbScope: String = "user",          // "user" | "bot" | "shared"
    val dbOperation: String = "inc",       // "set" | "inc" | "append" | "read"
    val dbValue: String = "1",
    val conditionOperator: String = "==",  // "==" | "!=" | ">" | "contains"

    // Channel Subscription Check
    val subscriptionChannel: String = "@my_channel",

    // Telegram Stars / Payments
    val paymentStarsAmount: Int = 50,
    val paymentItemTitle: String = "VIP Подписка",

    // Scheduled Timer
    val timerIntervalSec: Int = 60,

    // HTTP / AI Request
    val httpMethod: String = "POST",
    val httpUrl: String = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
    val httpBodyTemplate: String = "{\"prompt\": \"{text}\"}",
    val httpSaveToVar: String = "ai_reply",

    // Custom Code (3D Flip)
    val customCodeSnippet: String = "",

    // Group Moderation & Broadcast
    val moderationAction: String = "mute", // "delete" | "warn" | "mute" | "ban"
    val editOrDeleteAction: String = "edit",

    // Multi-Bot Bridge
    val targetBotId: String? = null,
    val bridgeTargetBotId: String = "",
    val bridgeTargetBotName: String = "Админ-бот",
    val bridgePayloadVar: String = "",

    // --- PUZZLE EDITOR CANVAS & SNAP CONNECTIONS ---
    val posX: Float = Float.NaN,
    val posY: Float = Float.NaN,
    val yesTargetId: String? = null,
    val noTargetId: String? = null,
    val groupId: String? = null,
    val statusOverride: PuzzleNodeStatus? = null,
    val customInputs: List<PuzzlePortSpec> = emptyList(),
    val customOutputs: List<PuzzlePortSpec> = emptyList(),
    val customConnections: Map<String, String> = emptyMap(),
    val customFields: Map<String, String> = emptyMap(),
    val attachments: List<MediaAttachmentItem> = emptyList(),
    val codeHistory: List<String> = emptyList(),
    val accentColorHex: Long? = null,
    val version: Int = 1,
    val rawUnknownType: String? = null
) {
    fun resolvedActionKind(): BlockActionKind = actionKind ?: BlockActionKind.STANDARD

    // Titles and callback values are user content. Only an explicit action opts a block into a bridge.
    fun usesBridge(): Boolean = isBridge || resolvedActionKind() == BlockActionKind.BRIDGE_SEND ||
        resolvedActionKind() == BlockActionKind.BRIDGE_SYNC_VAR

    fun resolvedPaletteTab(): PuzzlePaletteTab {
        paletteTab?.let { return it }
        return when (resolvedActionKind()) {
            BlockActionKind.TIMER,
            BlockActionKind.PAYMENT_STARS -> PuzzlePaletteTab.EVENTS
            BlockActionKind.CHECK_SUBSCRIPTION,
            BlockActionKind.DB_OPERATION -> PuzzlePaletteTab.LOGIC_MEMORY
            BlockActionKind.HTTP_API,
            BlockActionKind.CUSTOM_CODE -> PuzzlePaletteTab.INTEGRATIONS_CODE
            BlockActionKind.EDIT_OR_DELETE_MSG,
            BlockActionKind.MODERATION,
            BlockActionKind.BROADCAST,
            BlockActionKind.BRIDGE_SEND,
            BlockActionKind.BRIDGE_SYNC_VAR -> PuzzlePaletteTab.ACTIONS
            BlockActionKind.STANDARD -> when (category) {
                BlockCategory.TRIGGER -> PuzzlePaletteTab.EVENTS
                BlockCategory.LOGIC -> if (isBridge || forwardToAdmin) PuzzlePaletteTab.ACTIONS else PuzzlePaletteTab.LOGIC_MEMORY
                BlockCategory.MESSAGE,
                BlockCategory.KEYBOARD -> PuzzlePaletteTab.ACTIONS
            }
        }
    }
}

data class BotProject(
    val id: String = newId(),
    val name: String,
    val description: String = "",
    val botToken: String = "",
    val language: BotLanguage = BotLanguage.PYTHON,
    val templateId: String = "python_basic",
    val createdAt: Long = currentMillis(),
    val updatedAt: Long = currentMillis(),
    val blocks: List<BotBlock> = emptyList(),
    val commands: List<BotCommandItem> = emptyList(),
    val hasCustomCode: Boolean = false,
    val customFiles: Map<String, String> = emptyMap(),
    val isImported: Boolean = false,
    val botAccounts: List<ProjectBotAccount>? = null,
    val sharedVariables: Map<String, String>? = null,
    val cameraOffsetX: Float = 0f,
    val cameraOffsetY: Float = 0f,
    val cameraZoom: Float = 1f,
    val canvasDensity: Float = 0f,
    val favoritePuzzleIds: List<String> = emptyList(),
    val customPuzzleTemplates: List<CustomPuzzleTemplate> = emptyList(),
    val customCategories: List<CustomPuzzleCategory> = emptyList(),
    val hotkeyBindings: Map<String, String> = defaultHotkeyBindings(),
    val schemaVersion: Int = 2,
    val starred: Boolean = false,
    val archived: Boolean = false
) {
    fun resolvedBotAccounts(): List<ProjectBotAccount> {
        val current = botAccounts?.filter { it.name.isNotBlank() }.orEmpty()
        if (current.isNotEmpty()) {
            val primary = current.first()
            val syncedPrimary = if (botToken.isNotBlank() && primary.botToken.isBlank()) {
                primary.copy(
                    botToken = botToken,
                    runMode = if (primary.runMode == BotRunMode.SANDBOX) BotRunMode.POLLING else primary.runMode
                )
            } else primary
            return listOf(syncedPrimary) + current.drop(1)
        }

        // Автоматическое определение 1, 2 или более ботов по .env / config-файлам
        val envDetected = extractEnvBotAccountsFromFiles(customFiles, botToken)
        if (envDetected.isNotEmpty()) {
            return envDetected
        }

        val mode = if (botToken.isBlank()) BotRunMode.SANDBOX else BotRunMode.POLLING
        val primary = ProjectBotAccount(
            id = "bot_primary",
            name = "Клиентский бот",
            roleLabel = "Основной",
            botToken = botToken,
            runMode = mode,
            isPrimary = true
        )
        val hasBridge = blocks.any(BotBlock::usesBridge)
        return if (hasBridge) {
            listOf(
                primary,
                ProjectBotAccount(
                    id = "bot_admin",
                    name = "Админ-бот",
                    roleLabel = "Менеджер / Бридж",
                    botToken = "",
                    runMode = BotRunMode.SANDBOX,
                    isPrimary = false
                )
            )
        } else {
            listOf(primary)
        }
    }

    fun isSandboxOnly(): Boolean = resolvedBotAccounts().all { it.botToken.isBlank() }

    companion object {
        private val TELEGRAM_TOKEN_REGEX = Regex("""([0-9]{8,11}:[a-zA-Z0-9_-]{35})""")

        fun extractEnvBotAccountsFromFiles(
            files: Map<String, String>?,
            fallbackPrimaryToken: String = ""
        ): List<ProjectBotAccount> {
            if (files.isNullOrEmpty()) return emptyList()
            val found = linkedMapOf<String, String>()

            val envFiles = files.entries.filter { (path, text) ->
                val name = path.substringAfterLast('/').lowercase()
                !text.startsWith("data:base64,") && (name == ".env" || name.startsWith(".env.") ||
                    name in setOf("config.py", "settings.py"))
            }.sortedBy { it.key }
            // An example configuration must not introduce accounts into an actual deployment.
            val realEnv = envFiles.filter { it.key.substringAfterLast('/').equals(".env", true) }
            val inputs = realEnv.ifEmpty { envFiles.filter { it.key.endsWith(".py") }.ifEmpty { envFiles } }
            val assignment = Regex("""^\s*(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=\s*([^#]*)""")
            val numbered = Regex("""BOT_?(\d+)_TOKEN|BOT_TOKEN_?(\d+)""")
            for ((_, content) in inputs) {
                for (line in content.lineSequence()) {
                    val match = assignment.find(line) ?: continue
                    val key = match.groupValues[1].uppercase()
                    val raw = match.groupValues[2].trim().trim('"', '\'')
                    val number = numbered.matchEntire(key)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
                    val canonical = when {
                        number == "1" || key in setOf("TOKEN", "TELEGRAM_TOKEN", "TG_TOKEN", "MAIN_BOT_TOKEN") -> "BOT_TOKEN"
                        number != null -> "BOT${number}_TOKEN"
                        key == "BOT_TOKEN" || key.endsWith("_BOT_TOKEN") || TELEGRAM_TOKEN_REGEX.matches(raw) -> key
                        else -> continue
                    }
                    if (raw.contains("os.getenv") || raw.contains("os.environ")) continue
                    val token = if (raw.startsWith("YOUR_", true) || raw.startsWith('$')) "" else raw
                    if (found[canonical].isNullOrBlank()) found[canonical] = token
                }
            }

            if (found.isEmpty()) return emptyList()

            val accounts = mutableListOf<ProjectBotAccount>()
            val ordered = found.entries.sortedBy { (key, _) ->
                when {
                    key == "BOT_TOKEN" -> 0
                    key in setOf("CLIENT_BOT_TOKEN", "USER_BOT_TOKEN", "CUSTOMER_BOT_TOKEN") -> 1
                    else -> key.removePrefix("BOT").removeSuffix("_TOKEN").toIntOrNull() ?: Int.MAX_VALUE
                }
            }
            ordered.forEachIndexed { idx, (key, value) ->
                val tok = value.ifBlank { if (idx == 0) fallbackPrimaryToken else "" }
                val mode = if (tok.isNotBlank()) BotRunMode.POLLING else BotRunMode.SANDBOX
                val (botId, botName, roleLabel) = when {
                    key.contains("CLIENT") || key.contains("USER") || key.contains("CUSTOMER") ->
                        Triple("bot_client", "Клиентский бот", key)
                    key.contains("ADMIN") || key.contains("STAFF") || key.contains("MOD") || key.contains("OPERATOR") ->
                        Triple("bot_admin", "Админский бот", key)
                    key == "BOT_TOKEN" || key == "TOKEN" || key == "TG_TOKEN" || key == "MAIN_BOT_TOKEN" ->
                        Triple("bot_primary", "Основной бот", key)
                    else -> {
                        val short = key.removeSuffix("_BOT_TOKEN").removeSuffix("_TOKEN")
                            .lowercase().replaceFirstChar { it.uppercase() }
                        Triple("bot_${key.lowercase()}", "Бот $short", key)
                    }
                }
                if (tok.isNotBlank() && accounts.any { it.botToken == tok }) return@forEachIndexed
                val uniqueId = if (accounts.any { it.id == botId }) "bot_${key.lowercase()}" else botId
                if (accounts.none { it.id == uniqueId }) {
                    accounts += ProjectBotAccount(
                        id = uniqueId,
                        name = botName,
                        roleLabel = roleLabel,
                        botToken = tok,
                        runMode = mode,
                        isPrimary = idx == 0
                    )
                }
            }
            return accounts
        }
        fun createDefault(
            name: String,
            botToken: String = "",
            language: BotLanguage = BotLanguage.PYTHON,
            templateId: String = ""
        ): BotProject {
            val resolvedTemplateId = templateId.ifBlank {
                when (language) {
                    BotLanguage.PYTHON -> "python_basic"
                    BotLanguage.CPP -> "cpp_project"
                }
            }
            return BotProject(
                name = name,
                description = "Telegram-бот на ${language.title} (${language.framework})",
                botToken = botToken,
                language = language,
                templateId = resolvedTemplateId,
                blocks = emptyList(),
                commands = emptyList(),
                botAccounts = listOf(
                    ProjectBotAccount(
                        id = "bot_primary",
                        name = "Клиентский бот",
                        roleLabel = "Основной",
                        botToken = botToken,
                        runMode = if (botToken.isBlank()) BotRunMode.SANDBOX else BotRunMode.POLLING,
                        isPrimary = true
                    )
                ),
                sharedVariables = emptyMap()
            )
        }
    }
}

fun getPuzzleCountText(count: Int, isRu: Boolean): String {
    if (!isRu) return "$count ${if (count == 1) "puzzle" else "puzzles"}"
    val rem10 = count % 10
    val rem100 = count % 100
    val word = when {
        rem100 in 11..19 -> "пазлов"
        rem10 == 1 -> "пазл"
        rem10 in 2..4 -> "пазла"
        else -> "пазлов"
    }
    return "$count $word"
}
