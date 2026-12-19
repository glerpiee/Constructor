package com.bot.telegram.constructor.bridger

import com.bot.telegram.constructor.model.BlockActionKind
import com.bot.telegram.constructor.model.BlockCategory
import com.bot.telegram.constructor.model.BotBlock

data class BridgerNodeDocCard(
    val nodeType: String,
    val title: String,
    val categoryRu: String,
    val categoryEn: String,
    val purpose: String,
    val inputs: List<String>,
    val outputs: List<String>,
    val settings: List<String>,
    val example: String,
    val possibleErrors: List<String>
)

/**
 * Автоматически формирует структурированную карточку документации узла
 * на основе реальной конфигурации и типа BotBlock / Bot Bridger NodeRegistry.
 */
object BotBridgerNodeRegistry {
    fun describeBlock(block: BotBlock, isRu: Boolean): BridgerNodeDocCard {
        val nodeType = BotBridgerGraphCodec.resolveNodeType(block)
        val title = block.title.ifBlank { nodeType }

        val (catRu, catEn) = when {
            nodeType.startsWith("commands.") -> "Команды" to "Commands"
            nodeType.startsWith("telegram_events.") -> "События Telegram" to "Telegram Events"
            nodeType.startsWith("messages.") -> "Сообщения" to "Messages"
            nodeType.startsWith("keyboards.") -> "Клавиатуры" to "Keyboards"
            nodeType.startsWith("conditions.") || nodeType == "flow.if_else" || nodeType == "flow.switch" ->
                "Условия" to "Conditions"
            nodeType.startsWith("variables.") -> "Переменные" to "Variables"
            nodeType.startsWith("users.") -> "Пользователи" to "Users"
            nodeType.startsWith("database.") -> "База данных" to "Database"
            nodeType.startsWith("moderation.") -> "Модерация" to "Moderation"
            nodeType.startsWith("relay.") -> "Пересылка (Bot Bridge)" to "Relay (Bot Bridge)"
            nodeType.startsWith("http_api.") -> "HTTP и API" to "HTTP & API"
            nodeType.startsWith("python.") -> "Python" to "Python"
            else -> "Инструменты" to "Tools"
        }

        val purpose = block.helpSummary.ifBlank {
            when (nodeType) {
                "commands.command_trigger" -> if (isRu) "Запускает сценарий при получении команды /${block.command}." else "Triggers flow on /${block.command}."
                "telegram_events.callback_trigger" -> if (isRu) "Реагирует на нажатие inline-кнопки (${block.callbackDataTrigger})." else "Handles inline callback."
                "messages.send_client" -> if (isRu) "Отправляет сообщение пользователю Telegram (${block.parseMode.name})." else "Sends Telegram message."
                "flow.wait_for_input" -> if (isRu) "Приостанавливает сценарий и сохраняет следующий ввод пользователя в переменную." else "Waits for next user message."
                "flow.if_else" -> if (isRu) "Разветвляет сценарий по условию ${block.conditionVar} ${block.conditionOperator} ${block.conditionExpectedValue}." else "Branches flow by condition."
                "database.create_ticket" -> if (isRu) "Создаёт заявку в SQLite и возвращает номер тикета." else "Creates ticket in SQLite."
                "moderation.ban_user" -> if (isRu) "Блокирует пользователя в SQLite." else "Bans user."
                "relay.relay_message" -> if (isRu) "Пересылает текст и медиа между Client Bot и Admin Bot через Bot Bridger." else "Relays message via Bot Bridger."
                "python.safe_expression" -> if (isRu) "Выполняет безопасное выражение / скрипт." else "Evaluates Python logic."
                else -> if (isRu) "Выполняет узел типа $nodeType." else "Executes node $nodeType."
            }
        }

        val inputs = when {
            block.category == BlockCategory.TRIGGER -> listOf(if (isRu) "Входящее событие Telegram (Update)" else "Incoming Telegram Update")
            block.waitForUserInput -> listOf(if (isRu) "Поток выполнения" else "Flow input")
            block.actionKind == BlockActionKind.BRIDGE_SEND -> listOf("target_chat_id (int)", "message (Message)")
            else -> listOf(if (isRu) "Поток выполнения и переменные контекста" else "Flow & context variables")
        }

        val outputs = buildList {
            if (block.conditionVar.isNotBlank() || block.actionKind == BlockActionKind.CHECK_SUBSCRIPTION) {
                add(if (isRu) "ДА / Истина (true)" else "YES / True")
                add(if (isRu) "НЕТ / Ложь (false)" else "NO / False")
            } else {
                add(if (isRu) "Основной переход (out)" else "Next (out)")
            }
            block.customOutputs.forEach { add("${it.label} (${it.id})") }
        }

        val settings = buildList {
            if (block.category == BlockCategory.TRIGGER) add("command = /${block.command}")
            if (block.messageText.isNotBlank()) add("text (${block.messageText.length} симв.)")
            if (block.waitForUserInput) add("save_to = ${block.fsmStateName.ifBlank { "user_input" }}")
            if (block.conditionVar.isNotBlank()) add("${block.conditionVar} ${block.conditionOperator} ${block.conditionExpectedValue}")
            if (block.actionKind == BlockActionKind.TIMER) add("seconds = ${block.timerIntervalSec}")
            if (isEmpty()) add(if (isRu) "Базовые параметры узла" else "Default node parameters")
        }

        val example = block.helpExample.ifBlank {
            if (isRu) "${inputs.first()} → [$title] → ${outputs.first()}"
            else "${inputs.first()} → [$title] → ${outputs.first()}"
        }

        val possibleErrors = buildList {
            if (block.category != BlockCategory.TRIGGER && block.messageText.isBlank() &&
                block.actionKind == BlockActionKind.STANDARD && !block.waitForUserInput && block.conditionVar.isBlank()
            ) {
                add(if (isRu) "Не заполнен текст сообщения." else "Message text is empty.")
            }
            if (block.yesTargetId == null && block.nextBlockId == null) {
                add(if (isRu) "Конечный узел (нет исходящего соединения)." else "Terminal node (no outgoing wire).")
            }
            if (isEmpty()) {
                add(if (isRu) "Внешние ошибки Telegram API или SQLite при выполнении." else "Telegram API / SQLite runtime errors.")
            }
        }

        return BridgerNodeDocCard(
            nodeType = nodeType,
            title = title,
            categoryRu = catRu,
            categoryEn = catEn,
            purpose = purpose,
            inputs = inputs,
            outputs = outputs,
            settings = settings,
            example = example,
            possibleErrors = possibleErrors
        )
    }
}
