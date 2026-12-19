package com.bot.telegram.constructor.sandbox

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.bridger.BotBridgerDebugger
import com.bot.telegram.constructor.bridger.BridgerExecutionTrace
import com.bot.telegram.constructor.model.*

enum class SandboxTesterRole(val labelRu: String, val labelEn: String) {
    USER("Обычный юзер", "Regular User"),
    ADMIN("Админ", "Admin")
}

enum class SandboxMediaKind {
    TEXT,
    PHOTO,
    VIDEO,
    VOICE,
    VIDEO_NOTE,
    DOCUMENT,
    WEB_APP
}

data class SandboxMessage(
    val id: String = newId(),
    val botId: String,
    val botName: String,
    val isFromUser: Boolean,
    val text: String,
    val buttons: List<List<InlineButtonItem>> = emptyList(),
    val tag: String? = null,
    val mediaKind: SandboxMediaKind = SandboxMediaKind.TEXT,
    val mediaTitle: String = "",
    val mediaPath: String = "",
    val durationSec: Int = 0,
    val isEdited: Boolean = false,
    val sourceLocation: String = "",
    val sourceSnippet: String = "",
    val timestamp: Long = currentMillis()
)

data class PendingStarsInvoice(
    val blockId: String,
    val title: String,
    val starsAmount: Int,
    val callbackData: String
)

data class SandboxSessionState(
    val projectId: String,
    val role: SandboxTesterRole = SandboxTesterRole.USER,
    val activeBotId: String = "bot_primary",
    val isChannelSubscribed: Boolean = false,
    val botUsernames: Map<String, String> = emptyMap(),
    val userVars: Map<String, String> = mapOf(
        "first_name" to "Алексей",
        "username" to "creator_user",
        "user_id" to "7741029",
        "points" to "0",
        "is_vip" to "false"
    ),
    val sharedVars: Map<String, String> = emptyMap(),
    val messages: List<SandboxMessage> = emptyList(),
    val pendingInvoice: PendingStarsInvoice? = null,
    val activeBlockIds: Set<String> = emptySet(),
    val localVars: Map<String, Map<String, String>> = emptyMap(),
    val lastTrace: BridgerExecutionTrace? = null
) {
    fun switchBot(botId: String): SandboxSessionState {
        if (activeBotId == botId) return this
        return copy(activeBotId = botId, activeBlockIds = emptySet(), lastTrace = null,
            localVars = localVars + (activeBotId to userVars),
            userVars = localVars[botId] ?: SandboxSessionState(projectId).userVars,
            pendingInvoice = null, isChannelSubscribed = false,
            role = if (botId == "bot_admin") SandboxTesterRole.ADMIN else SandboxTesterRole.USER)
    }

    fun activeUsernameFor(botId: String): String {
        val custom = botUsernames[botId]?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
        if (custom != null) return custom
        return if (botId == "bot_admin" || role == SandboxTesterRole.ADMIN) "admin_user" else "client_user"
    }
}

/**
 * Полноценный локальный движок симуляции Telegram-бота (Режим песочницы без токена).
 */
object BotSandboxEngine {

    fun createInitialSession(project: BotProject): SandboxSessionState {
        val bots = project.resolvedBotAccounts()
        val primary = bots.first()
        val welcomeMsg = SandboxMessage(
            botId = primary.id,
            botName = primary.name,
            isFromUser = false,
            text = "Песочница запущена без токена.\nОтправьте /start или любую команду, чтобы проверить работу пазлов.",
            tag = "Sandbox"
        )
        return SandboxSessionState(
            projectId = project.id,
            activeBotId = primary.id,
            sharedVars = project.sharedVariables ?: emptyMap(),
            messages = listOf(welcomeMsg)
        )
    }

    private fun BotProject.forBot(bot: ProjectBotAccount, accounts: List<ProjectBotAccount>): BotProject {
        val owned = blocksForAccount(bot.id, accounts.first().id)
        val files = if (accounts.size == 1) customFiles else customFiles.filter { (path, code) ->
            com.bot.telegram.constructor.importer.BotImporter.sourceOwner(path, code, accounts) == bot.id
        }
        return copy(blocks = owned, customFiles = files, botAccounts = accounts)
    }

    fun sendUserText(
        project: BotProject,
        session: SandboxSessionState,
        rawText: String
    ): SandboxSessionState {
        val text = rawText.trim()
        if (text.isEmpty()) return session

        val bots = project.resolvedBotAccounts()
        val currentBot = bots.firstOrNull { it.id == session.activeBotId } ?: return session
        val scoped = project.forBot(currentBot, bots)

        val userMsg = SandboxMessage(
            botId = currentBot.id,
            botName = currentBot.name,
            isFromUser = true,
            text = text
        )
        val bridgerTrace = BotBridgerDebugger.runTrace(scoped, text, session.userVars + session.sharedVars)
        val nextSession = session.copy(messages = session.messages + userMsg, lastTrace = bridgerTrace)

        if (scoped.hasCustomCode && scoped.customFiles.isNotEmpty()) {
            val activeUsername = nextSession.activeUsernameFor(currentBot.id)
            val astMatch = PythonBotLogicEngine.trySimulateCommandOrText(
                files = scoped.customFiles,
                activeBot = currentBot,
                userInput = text,
                role = nextSession.role,
                username = activeUsername
            )
            if (astMatch != null) {
                val varsWithUsername = nextSession.userVars + ("username" to activeUsername)
                val rendered = interpolate(astMatch.text, varsWithUsername, nextSession.sharedVars)
                return nextSession.copy(
                    messages = nextSession.messages + SandboxMessage(
                        botId = currentBot.id,
                        botName = currentBot.name,
                        isFromUser = false,
                        text = rendered,
                        buttons = astMatch.buttons,
                        tag = astMatch.tag,
                        mediaKind = astMatch.mediaKind,
                        sourceLocation = astMatch.sourceLocation,
                        sourceSnippet = astMatch.sourceSnippet
                    )
                )
            }
        }

        val prioritized = scoped.blocks

        val matched = findMatchingBlockForText(prioritized, text)
        return if (matched == null) {
            val fallback = SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = "🤷 Команда или сообщение «$text» пока не привязано ни к одному пазлу.\nПопробуйте /start или добавьте триггер на холст.",
                tag = "No match"
            )
            nextSession.copy(messages = nextSession.messages + fallback)
        } else {
            executeBlock(scoped, nextSession, currentBot, matched, userInput = text)
        }
    }

    fun triggerCallback(
        project: BotProject,
        session: SandboxSessionState,
        button: InlineButtonItem
    ): SandboxSessionState {
        val bots = project.resolvedBotAccounts()
        val currentBot = bots.firstOrNull { it.id == session.activeBotId } ?: return session
        val scoped = project.forBot(currentBot, bots)
        if (button.type == ButtonActionType.URL || button.type == ButtonActionType.WEB_APP) {
            val infoMsg = SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = "🌐 Открыта внешняя ссылка (${button.type.name}): ${button.webAppUrl ?: button.value}",
                tag = "Link"
            )
            return session.copy(messages = session.messages + infoMsg)
        }

        val clickEcho = SandboxMessage(
            botId = currentBot.id,
            botName = currentBot.name,
            isFromUser = true,
            text = "🔘 ${button.text}"
        )
        val withClick = session.copy(messages = session.messages + clickEcho)

        if (scoped.hasCustomCode && scoped.customFiles.isNotEmpty()) {
            val activeUsername = withClick.activeUsernameFor(currentBot.id)
            val astMatch = PythonBotLogicEngine.trySimulateCallback(
                files = scoped.customFiles,
                activeBot = currentBot,
                callbackData = button.value,
                role = withClick.role,
                username = activeUsername
            )
            if (astMatch != null) {
                val varsWithUsername = withClick.userVars + ("username" to activeUsername)
                val rendered = interpolate(astMatch.text, varsWithUsername, withClick.sharedVars)
                return withClick.copy(
                    messages = withClick.messages + SandboxMessage(
                        botId = currentBot.id,
                        botName = currentBot.name,
                        isFromUser = false,
                        text = rendered,
                        buttons = astMatch.buttons,
                        tag = astMatch.tag,
                        mediaKind = astMatch.mediaKind,
                        sourceLocation = astMatch.sourceLocation,
                        sourceSnippet = astMatch.sourceSnippet
                    )
                )
            }
        }

        val prioritized = scoped.blocks

        val matched = prioritized.firstOrNull {
            it.triggerType == TriggerType.CALLBACK_QUERY && it.callbackDataTrigger == button.value
        } ?: prioritized.firstOrNull { it.id == button.targetBlockId }

        if (matched == null) {
            return withClick.copy(
                messages = withClick.messages + SandboxMessage(
                    botId = currentBot.id,
                    botName = currentBot.name,
                    isFromUser = false,
                    text = "ℹ️ Нажата кнопка с callback_data=\"${button.value}\", но для неё нет пазла-обработчика.",
                    tag = "Callback"
                )
            )
        }

        if (matched.resolvedActionKind() == BlockActionKind.PAYMENT_STARS) {
            return withClick.copy(
                pendingInvoice = PendingStarsInvoice(
                    blockId = matched.id,
                    title = matched.paymentItemTitle.ifBlank { matched.title },
                    starsAmount = matched.paymentStarsAmount.coerceAtLeast(1),
                    callbackData = matched.callbackDataTrigger
                )
            )
        }

        return executeBlock(scoped, withClick, currentBot, matched, userInput = button.text)
    }

    fun sendUserMedia(
        project: BotProject,
        session: SandboxSessionState,
        mediaKind: SandboxMediaKind,
        mediaTitle: String,
        mediaPath: String = "",
        durationSec: Int = 0
    ): SandboxSessionState {
        val bots = project.resolvedBotAccounts()
        val currentBot = bots.firstOrNull { it.id == session.activeBotId } ?: return session
        val scoped = project.forBot(currentBot, bots)
        val activeUsername = session.activeUsernameFor(currentBot.id)
        val kindLabel = when (mediaKind) {
            SandboxMediaKind.PHOTO -> "Фото"
            SandboxMediaKind.VIDEO -> "Видео"
            SandboxMediaKind.VOICE -> "Голосовое (${durationSec}с)"
            SandboxMediaKind.VIDEO_NOTE -> "Видеокружок (${durationSec}с)"
            SandboxMediaKind.DOCUMENT -> "Файл: $mediaTitle"
            else -> mediaTitle
        }
        val userMsg = SandboxMessage(
            botId = currentBot.id,
            botName = currentBot.name,
            isFromUser = true,
            text = kindLabel,
            mediaKind = mediaKind,
            mediaTitle = mediaTitle,
            mediaPath = mediaPath,
            durationSec = durationSec
        )
        val astMedia = if (scoped.hasCustomCode && scoped.customFiles.isNotEmpty()) {
            PythonBotLogicEngine.trySimulateMedia(
                files = scoped.customFiles,
                activeBot = currentBot,
                mediaKind = mediaKind,
                role = session.role,
                username = activeUsername
            )
        } else null

        val botReply = if (astMedia != null) {
            val varsWithUsername = session.userVars + ("username" to activeUsername)
            SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = interpolate(astMedia.text, varsWithUsername, session.sharedVars),
                buttons = astMedia.buttons,
                tag = astMedia.tag,
                mediaKind = astMedia.mediaKind,
                sourceLocation = astMedia.sourceLocation,
                sourceSnippet = astMedia.sourceSnippet
            )
        } else {
            SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = "Бот «${currentBot.name}» получил медиа ($kindLabel) от @$activeUsername.",
                tag = mediaKind.name
            )
        }
        return session.copy(messages = session.messages + userMsg + botReply)
    }

    fun editMessage(session: SandboxSessionState, messageId: String, newText: String): SandboxSessionState {
        val clean = newText.trim()
        if (clean.isEmpty()) return session
        return session.copy(
            messages = session.messages.map { m ->
                if (m.id == messageId) m.copy(text = clean, isEdited = true) else m
            }
        )
    }

    fun deleteMessage(session: SandboxSessionState, messageId: String): SandboxSessionState {
        return session.copy(
            messages = session.messages.filterNot { it.id == messageId }
        )
    }

    fun confirmPendingStarsPayment(
        project: BotProject,
        session: SandboxSessionState
    ): SandboxSessionState {
        val invoice = session.pendingInvoice ?: return session
        val bots = project.resolvedBotAccounts()
        val currentBot = bots.firstOrNull { it.id == session.activeBotId } ?: return session
        val scoped = project.forBot(currentBot, bots)
        val block = scoped.blocks.firstOrNull { it.id == invoice.blockId }
            ?: return session.copy(pendingInvoice = null)
        return executeBlock(
            project = scoped,
            session = session.copy(pendingInvoice = null),
            currentBot = currentBot,
            block = block,
            userInput = "paid_${invoice.starsAmount}_stars"
        )
    }

    private fun findMatchingBlockForText(blocks: List<BotBlock>, text: String): BotBlock? {
        if (text.startsWith("/")) {
            val cmd = text.removePrefix("/").substringBefore(" ").substringBefore("@").trim()
            blocks.firstOrNull {
                it.triggerType == TriggerType.COMMAND &&
                    it.command.trim().removePrefix("/").equals(cmd, ignoreCase = true)
            }?.let { return it }
        }
        blocks.firstOrNull {
            it.triggerType == TriggerType.TEXT_EXACT &&
                it.textPattern.trim().equals(text, ignoreCase = true)
        }?.let { return it }

        blocks.firstOrNull {
            it.triggerType == TriggerType.TEXT_REGEX &&
                it.textPattern.isNotBlank() &&
                runCatching { Regex(it.textPattern).containsMatchIn(text) }.getOrDefault(false)
        }?.let { return it }

        return null
    }

    private fun executeBlock(
        project: BotProject,
        session: SandboxSessionState,
        currentBot: ProjectBotAccount,
        block: BotBlock,
        userInput: String,
        visitedIds: Set<String> = emptySet()
    ): SandboxSessionState {
        if (block.id in visitedIds) return session
        val nextVisited = visitedIds + block.id
        val userVars = session.userVars.toMutableMap()
        val activeUsername = session.activeUsernameFor(currentBot.id)
        userVars["username"] = activeUsername
        val sharedVars = session.sharedVars.toMutableMap()
        val extraMsgs = mutableListOf<SandboxMessage>()
        val kind = block.resolvedActionKind()
        var outText = block.messageText.ifBlank { block.caption }.ifBlank { block.title }
        var tag: String? = null

        val isAdminRequired = kind == BlockActionKind.BROADCAST ||
            block.conditionVar == "__ADMIN_ONLY__" ||
            currentBot.id == "bot_admin" ||
            block.targetBotId == "bot_admin"

        if (isAdminRequired && session.role != SandboxTesterRole.ADMIN) {
            extraMsgs += SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = "🚫 Нет доступа: «${block.title}» (@$activeUsername) доступен только с ролью «Админ» (переключите роль сверху в симуляторе).",
                tag = "Admin Check"
            )
            return session.copy(messages = session.messages + extraMsgs)
        }

        // Если тестировщик в роли Админа или задан @username — не выводим заглушки отказа/отсутствия username
        val lowerOut = outText.lowercase()
        val isAccessDeniedStub = lowerOut.contains("нет доступа") || lowerOut.contains("доступ запрещ") ||
            lowerOut.contains("access denied") || lowerOut.contains("только для админ") ||
            lowerOut.contains("no_access") || lowerOut.contains("no access")
        val isNoUsernameStub = lowerOut.contains("no username") || lowerOut.contains("no_username") ||
            lowerOut.contains("нет username") || lowerOut.contains("укажите username")
        val isTechKey = !outText.trim().contains(" ") && (outText.trim().contains("_") || outText.trim().endsWith(":"))

        if (session.role == SandboxTesterRole.ADMIN && isAccessDeniedStub) {
            outText = "Доступ «Админ» (@$activeUsername) подтверждён • Модуль «${block.title}» выполнен."
        } else if (isNoUsernameStub && activeUsername.isNotBlank()) {
            outText = "Авторизован как @$activeUsername • Модуль «${block.title}»."
        } else if (isTechKey) {
            val liveReply = if (block.command.isNotBlank()) {
                com.bot.telegram.constructor.importer.BotImporter.extractLiveReplyForCommand(project.customFiles, block.command)
            } else ""
            outText = liveReply.ifBlank {
                "Модуль «${block.title}» (${currentBot.name}) активен для @$activeUsername."
            }
        }

        when (kind) {
            BlockActionKind.BROADCAST -> {
                tag = "Broadcast (Admin)"
            }
            BlockActionKind.MODERATION -> {
                tag = "Mod: ${block.moderationAction.uppercase()}"
                if (session.role == SandboxTesterRole.ADMIN) {
                    outText = "🛡 Роль «Админ» освобождена от модерации (${block.moderationAction})."
                }
            }
            BlockActionKind.CHECK_SUBSCRIPTION -> {
                tag = "Sub: ${block.subscriptionChannel}"
                if (!session.isChannelSubscribed) {
                    outText = block.alternateBlockId?.takeIf { it.isNotBlank() }
                        ?: "❌ Не найдена подписка на ${block.subscriptionChannel}."
                }
            }
            BlockActionKind.DB_OPERATION, BlockActionKind.BRIDGE_SYNC_VAR -> {
                val varName = block.conditionVar.ifBlank { block.bridgePayloadVar }.ifBlank { "counter" }
                val targetMap = if (block.dbScope == "shared" || kind == BlockActionKind.BRIDGE_SYNC_VAR) sharedVars else userVars
                val curRaw = targetMap[varName] ?: "0"
                val newVal = when (block.dbOperation.lowercase()) {
                    "inc" -> {
                        val base = curRaw.toIntOrNull() ?: 0
                        val delta = block.dbValue.toIntOrNull() ?: 1
                        (base + delta).toString()
                    }
                    "append" -> if (curRaw == "0" || curRaw.isBlank()) block.dbValue else "$curRaw, ${block.dbValue}"
                    else -> block.dbValue
                }
                targetMap[varName] = newVal
                tag = if (targetMap === sharedVars) "Shared DB: $varName=$newVal" else "DB: $varName=$newVal"
            }
            BlockActionKind.PAYMENT_STARS -> {
                val varName = block.conditionVar.ifBlank { "is_vip" }
                userVars[varName] = block.dbValue.ifBlank { "true" }
                tag = "★ Paid ${block.paymentStarsAmount}"
            }
            BlockActionKind.HTTP_API -> {
                val targetVar = block.httpSaveToVar.ifBlank { "api_reply" }
                val simulatedAi = if (block.httpUrl.contains("generativelanguage", true) || block.httpUrl.contains("openai", true)) {
                    "Демо-ответ AI в песочнице для «$userInput»: всё готово к подключению реального API-ключа и токена!"
                } else {
                    "{status: 200, ok: true, method: \"${block.httpMethod}\"}"
                }
                userVars[targetVar] = simulatedAi
                tag = "${block.httpMethod} API -> {$targetVar}"
            }
            BlockActionKind.CUSTOM_CODE -> {
                userVars["answer"] = "42"
                tag = "Custom Code (3D)"
            }
            BlockActionKind.BRIDGE_SEND -> {
                val bots = project.resolvedBotAccounts()
                val targetBot = bots.singleOrNull {
                    it.id != currentBot.id && if (block.bridgeTargetBotId.isNotBlank()) it.id == block.bridgeTargetBotId
                    else it.name.equals(block.bridgeTargetBotName, true)
                } ?: return session.copy(messages = session.messages + SandboxMessage(
                    botId = currentBot.id, botName = currentBot.name, isFromUser = false,
                    text = "Выберите получателя для передачи между ботами.", tag = "Bridge error"))
                val relayText = interpolate(
                    "🔗 [Мост: ${currentBot.name} ➔ ${targetBot.name}]\nОт: @${userVars["username"]} (${userVars["first_name"]})\nСобытие: $userInput",
                    userVars,
                    sharedVars
                )
                extraMsgs += SandboxMessage(
                    botId = targetBot.id,
                    botName = targetBot.name,
                    isFromUser = false,
                    text = relayText,
                    tag = "Bridge Relay"
                )
                outText = "Данные переданы в «${targetBot.name}»! Переключите вкладку бота сверху, чтобы увидеть входящее сообщение."
                tag = "Bridge -> ${targetBot.name}"
            }
            BlockActionKind.TIMER -> tag = "Timer ${block.timerIntervalSec}s"
            BlockActionKind.EDIT_OR_DELETE_MSG -> tag = "Edit In-Place"
            BlockActionKind.STANDARD -> {
                if (block.conditionVar.isNotBlank() && block.conditionVar != "__ADMIN_ONLY__") {
                    val actual = userVars[block.conditionVar] ?: sharedVars[block.conditionVar] ?: "0"
                    val expected = block.conditionExpectedValue
                    val passed = when (block.conditionOperator) {
                        "!=" -> actual != expected
                        ">=" -> (actual.toDoubleOrNull() ?: 0.0) >= (expected.toDoubleOrNull() ?: 0.0)
                        ">" -> (actual.toDoubleOrNull() ?: 0.0) > (expected.toDoubleOrNull() ?: 0.0)
                        "contains" -> actual.contains(expected, ignoreCase = true)
                        else -> actual == expected
                    }
                    if (!passed && !block.alternateBlockId.isNullOrBlank()) {
                        outText = block.alternateBlockId
                    }
                    tag = "If ${block.conditionVar} ${block.conditionOperator} $expected ($passed)"
                }
            }
        }

        val rendered = interpolate(outText, userVars, sharedVars)
        val outMediaKind = when (block.mediaType) {
            MediaType.PHOTO -> SandboxMediaKind.PHOTO
            MediaType.VIDEO, MediaType.ANIMATION -> SandboxMediaKind.VIDEO
            MediaType.AUDIO -> SandboxMediaKind.VOICE
            MediaType.DOCUMENT -> SandboxMediaKind.DOCUMENT
            else -> SandboxMediaKind.TEXT
        }
        extraMsgs.add(
            0,
            SandboxMessage(
                botId = currentBot.id,
                botName = currentBot.name,
                isFromUser = false,
                text = rendered,
                buttons = if (block.hasInlineKeyboard) block.inlineButtons else emptyList(),
                tag = tag,
                mediaKind = outMediaKind,
                mediaTitle = block.caption.ifBlank { block.title }
            )
        )

        val baseSession = session.copy(
            userVars = userVars,
            sharedVars = sharedVars,
            messages = session.messages + extraMsgs,
            activeBlockIds = nextVisited
        )

        // Следуем по соединённым пазлам (yesTargetId / noTargetId)
        val branchFailed = tag?.contains("(false)") == true ||
            (block.resolvedActionKind() == BlockActionKind.CHECK_SUBSCRIPTION && !session.isChannelSubscribed)
        val nextTargetId = if (branchFailed) {
            block.noTargetId?.takeIf { it.isNotBlank() }
        } else {
            block.yesTargetId?.takeIf { it.isNotBlank() } ?: block.nextBlockId?.takeIf { it.isNotBlank() }
        }
        val nextTargetBlock = nextTargetId?.let { tid -> project.blocks.firstOrNull { it.id == tid } }
        return if (nextTargetBlock != null) {
            executeBlock(project, baseSession, currentBot, nextTargetBlock, userInput, nextVisited)
        } else {
            baseSession
        }
    }

    private fun interpolate(
        template: String,
        userVars: Map<String, String>,
        sharedVars: Map<String, String>
    ): String {
        var result = template
        (sharedVars + userVars).forEach { (k, v) ->
            result = result.replace("{$k}", v)
        }
        return result
    }
}
