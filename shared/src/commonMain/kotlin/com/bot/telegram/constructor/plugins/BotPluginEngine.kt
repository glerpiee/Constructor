package com.bot.telegram.constructor.plugins

import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.theme.AppAppearanceState

enum class PluginSettingType {
    TOGGLE,
    TEXT,
    NUMBER
}

data class PluginSettingDescriptor(
    val key: String,
    val labelRu: String,
    val labelEn: String,
    val defaultValue: String,
    val type: PluginSettingType = PluginSettingType.TEXT,
    val hintRu: String = "",
    val hintEn: String = ""
)

data class PluginPuzzleTemplate(
    val pluginId: String,
    val paletteTab: PuzzlePaletteTab,
    val badge: String,
    val createBlock: () -> BotBlock
)

/**
 * Единый мультиплатформенный интерфейс плагина Constructor (Kotlin common).
 * Каждый плагин регистрирует пазлы в палитре конструктора, настройки и код-генерацию.
 */
interface BotPlugin {
    val id: String
    val nameRu: String
    val nameEn: String
    val descriptionRu: String
    val descriptionEn: String
    val version: String
    val author: String
    val categoryRu: String
    val categoryEn: String
    val settingsSchema: List<PluginSettingDescriptor>

    fun providePuzzles(): List<PluginPuzzleTemplate>
    fun generatePythonHelper(settings: Map<String, String>): String = ""
}

/**
 * Системный плагин «Бриджер Ботов» (Multi-Bot Bridge):
 * позволяет подключать 2+ ботов в одном проекте, отправлять сообщения от имени выбранного бота
 * и делить общую базу переменных проекта.
 */
object BotBridgerPlugin : BotPlugin {
    override val id: String = "bot_bridger"
    override val nameRu: String = "Бриджер ботов (Multi-Bot Bridge)"
    override val nameEn: String = "Bot Bridger (Multi-Bot Bridge)"
    override val descriptionRu: String = "Связка 2 и более ботов в одном проекте, отправка от имени выбранного бота и общая БД переменных."
    override val descriptionEn: String = "Link 2+ bots in one project, route messages by target bot role, and share project database variables."
    override val version: String = "2.0.0"
    override val author: String = "Constructor Core"
    override val categoryRu: String = "Мульти-бот"
    override val categoryEn: String = "Multi-Bot"

    override val settingsSchema = listOf(
        PluginSettingDescriptor(
            key = "bridge_prefix",
            labelRu = "Префикс пересылки",
            labelEn = "Relay Prefix",
            defaultValue = "🔗 [Бридж]",
            type = PluginSettingType.TEXT
        ),
        PluginSettingDescriptor(
            key = "sync_shared_db",
            labelRu = "Общая база переменных проекта",
            labelEn = "Sync Shared Project DB",
            defaultValue = "true",
            type = PluginSettingType.TOGGLE
        ),
        PluginSettingDescriptor(
            key = "sandbox_relay",
            labelRu = "Переключать вкладку в симуляторе",
            labelEn = "Live Relay in Sandbox",
            defaultValue = "true",
            type = PluginSettingType.TOGGLE
        )
    )

    override fun providePuzzles(): List<PluginPuzzleTemplate> = listOf(
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.ACTIONS,
            badge = "Bridge",
            createBlock = {
                BotBlock(
                    title = "Отправить от имени другого бота",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.BRIDGE_SEND,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "bridge_forward_order",
                    messageText = "🔔 [Мост] Новая заявка от @{username} ({user_id}) успешно передана!",
                    isBridge = true,
                    forwardToAdmin = true,
                    bridgeTargetBotId = "bot_admin",
                    bridgeTargetBotName = "Админ-бот",
                    helpSummary = "Передаёт событие и данные пользователя в другой бот проекта (например, из Клиентского бота в Админ-бот).",
                    helpExample = "Клиент нажал «Оставить заявку» -> Админ-бот мгновенно получает уведомление со сделкой."
                )
            }
        ),
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
            badge = "Shared DB",
            createBlock = {
                BotBlock(
                    title = "Общая переменная проекта (Bridge DB)",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                    actionKind = BlockActionKind.BRIDGE_SYNC_VAR,
                    triggerType = TriggerType.COMMAND,
                    command = "sync_lead",
                    conditionVar = "shared_leads_count",
                    dbScope = "shared",
                    dbOperation = "inc",
                    dbValue = "1",
                    messageText = "📦 Счётчик общих заявок увеличен: {shared_leads_count}",
                    isBridge = true,
                    bridgePayloadVar = "shared_leads_count",
                    helpSummary = "Читает или обновляет переменную в общей базе проекта, доступной сразу всем связанным ботам.",
                    helpExample = "Клиентский бот увеличивает общий баланс/счётчик заказов, а Админ-бот сразу видит его в статистике."
                )
            }
        )
    )

    override fun generatePythonHelper(settings: Map<String, String>): String {
        val prefix = settings["bridge_prefix"] ?: "🔗 [Бридж]"
        return """
# Helper: Multi-Bot Bridge
BRIDGE_PREFIX = "${prefix.replace("\"", "\\\"")}"
""".trimIndent()
    }
}

object TelegramStarsPlugin : BotPlugin {
    override val id: String = "telegram_stars"
    override val nameRu: String = "Оплата Telegram Stars & Payments"
    override val nameEn: String = "Telegram Stars & Payments"
    override val descriptionRu: String = "Приём цифровых платежей через Telegram Stars (XTR) с мгновенной выдачей доступа."
    override val descriptionEn: String = "Accept digital payments in Telegram Stars (XTR) with instant reward activation."
    override val version: String = "1.4.0"
    override val author: String = "Telegram Official"
    override val categoryRu: String = "Монетизация"
    override val categoryEn: String = "Payments"

    override val settingsSchema = listOf(
        PluginSettingDescriptor(
            key = "currency",
            labelRu = "Валюта счетов",
            labelEn = "Invoice Currency",
            defaultValue = "XTR",
            type = PluginSettingType.TEXT
        ),
        PluginSettingDescriptor(
            key = "auto_unlock_vip",
            labelRu = "Авто-выдача VIP после оплаты",
            labelEn = "Auto Unlock VIP Flag",
            defaultValue = "true",
            type = PluginSettingType.TOGGLE
        )
    )

    override fun providePuzzles(): List<PluginPuzzleTemplate> = listOf(
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.EVENTS,
            badge = "Stars ★",
            createBlock = {
                BotBlock(
                    title = "Оплата (Telegram Stars)",
                    category = BlockCategory.TRIGGER,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.PAYMENT_STARS,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "pay_vip_stars",
                    paymentStarsAmount = 50,
                    paymentItemTitle = "VIP Доступ (30 дней)",
                    conditionVar = "is_vip",
                    dbScope = "user",
                    dbOperation = "set",
                    dbValue = "true",
                    messageText = "⭐️ Оплата 50 Telegram Stars прошла успешно! VIP-доступ активирован.",
                    hasInlineKeyboard = true,
                    inlineButtons = listOf(
                        listOf(InlineButtonItem(text = "⭐️ Оплатить 50 ★", value = "pay_vip_stars"))
                    ),
                    helpSummary = "Выставляет счёт в Telegram Stars (или тестовый чек в песочнице) и срабатывает сразу после оплаты.",
                    helpExample = "Продажа подписки, доната или цифрового файла без сторонних платёжных шлюзов."
                )
            }
        )
    )
}

object AiHttpBridgePlugin : BotPlugin {
    override val id: String = "ai_http_bridge"
    override val nameRu: String = "Нейросети и HTTP / API запросы"
    override val nameEn: String = "AI & HTTP / API Requests"
    override val descriptionRu: String = "Запросы к внешним REST API, вебхукам и нейросетевым моделям с сохранением ответа в переменную."
    override val descriptionEn: String = "Call external REST APIs and AI models and store the response right inside a variable."
    override val version: String = "2.1.0"
    override val author: String = "Constructor Labs"
    override val categoryRu: String = "Интеграции"
    override val categoryEn: String = "Integrations"

    override val settingsSchema = listOf(
        PluginSettingDescriptor(
            key = "api_timeout_sec",
            labelRu = "Таймаут запроса (сек)",
            labelEn = "Request Timeout (sec)",
            defaultValue = "15",
            type = PluginSettingType.NUMBER
        ),
        PluginSettingDescriptor(
            key = "ai_system_prompt",
            labelRu = "Системный промпт AI",
            labelEn = "AI System Prompt",
            defaultValue = "Ты дружелюбный ассистент Telegram-бота.",
            type = PluginSettingType.TEXT
        )
    )

    override fun providePuzzles(): List<PluginPuzzleTemplate> = listOf(
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.INTEGRATIONS_CODE,
            badge = "API / AI",
            createBlock = {
                BotBlock(
                    title = "HTTP / AI Запрос",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.INTEGRATIONS_CODE,
                    actionKind = BlockActionKind.HTTP_API,
                    triggerType = TriggerType.COMMAND,
                    command = "ask",
                    httpMethod = "POST",
                    httpUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
                    httpBodyTemplate = "{\"contents\":[{\"parts\":[{\"text\":\"{text}\"}]}]}",
                    httpSaveToVar = "ai_reply",
                    messageText = "🤖 Ответ AI:\n{ai_reply}",
                    helpSummary = "Выполняет GET/POST запрос к нейросети или внешнему серверу и сохраняет результат в переменную {ai_reply}.",
                    helpExample = "Команда /ask подключает GPT/Gemini или проверяет курс валют с внешнего API."
                )
            }
        )
    )
}

object CrmDatabasePlugin : BotPlugin {
    override val id: String = "crm_database"
    override val nameRu: String = "Память, Баллы и Подписки"
    override val nameEn: String = "Memory, Points & Subscriptions"
    override val descriptionRu: String = "Встроенная база переменных (баланс, очки, списки) и проверка подписки на Telegram-канал."
    override val descriptionEn: String = "Built-in user/bot/shared database variables plus channel membership verification."
    override val version: String = "1.3.0"
    override val author: String = "Constructor Core"
    override val categoryRu: String = "Логика и БД"
    override val categoryEn: String = "Logic & DB"

    override val settingsSchema = listOf(
        PluginSettingDescriptor(
            key = "default_bonus",
            labelRu = "Бонус по умолчанию",
            labelEn = "Default Bonus Points",
            defaultValue = "10",
            type = PluginSettingType.NUMBER
        )
    )

    override fun providePuzzles(): List<PluginPuzzleTemplate> = listOf(
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
            badge = "DB",
            createBlock = {
                BotBlock(
                    title = "База данных: Изменить переменную",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                    actionKind = BlockActionKind.DB_OPERATION,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "earn_bonus",
                    conditionVar = "points",
                    dbScope = "user",
                    dbOperation = "inc",
                    dbValue = "10",
                    messageText = "🪙 Начислено +10 баллов! Текущий баланс: {points}",
                    helpSummary = "Записывает, увеличивает или добавляет значения в личную базу пользователя, базу бота или общую БД проекта.",
                    helpExample = "Счётчик приглашений, баланс внутренней валюты, корзина или анкета пользователя."
                )
            }
        ),
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
            badge = "SubGate",
            createBlock = {
                BotBlock(
                    title = "Проверка подписки на канал",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                    actionKind = BlockActionKind.CHECK_SUBSCRIPTION,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "check_sub",
                    subscriptionChannel = "@my_channel",
                    messageText = "✅ Подписка на @my_channel подтверждена! Доступ открыт.",
                    alternateBlockId = "❌ Подпишитесь на @my_channel, чтобы получить бонус.",
                    helpSummary = "Проверяет статус getChatMember в канале: пропускает подписанных или просит подписаться.",
                    helpExample = "Выдача бонус-материалов или 100 баллов только после подписки на канал автора."
                )
            }
        )
    )
}

object ModerationTimerPlugin : BotPlugin {
    override val id: String = "mod_timer"
    override val nameRu: String = "Модерация, Таймер и Рассылки"
    override val nameEn: String = "Moderation, Timers & Broadcast"
    override val descriptionRu: String = "Таймеры по расписанию, очистка чата/мут нарушителей и рассылки подписчикам."
    override val descriptionEn: String = "Interval timers, group moderation actions (mute/ban/delete), and mass broadcasts."
    override val version: String = "1.2.0"
    override val author: String = "Constructor Team"
    override val categoryRu: String = "Автоматизация"
    override val categoryEn: String = "Automation"

    override val settingsSchema = listOf(
        PluginSettingDescriptor(
            key = "warn_limit",
            labelRu = "Лимит предупреждений",
            labelEn = "Max Warns",
            defaultValue = "3",
            type = PluginSettingType.NUMBER
        )
    )

    override fun providePuzzles(): List<PluginPuzzleTemplate> = listOf(
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.EVENTS,
            badge = "Timer",
            createBlock = {
                BotBlock(
                    title = "Таймер расписания",
                    category = BlockCategory.TRIGGER,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.TIMER,
                    triggerType = TriggerType.COMMAND,
                    command = "tick",
                    timerIntervalSec = 60,
                    messageText = "⏰ Фоновая задача по таймеру (каждые 60 сек) выполнена!",
                    helpSummary = "Запускает сценарий автоматически через заданный интервал секунд (напоминания, отчёты, авто-проверки).",
                    helpExample = "Каждые 3600 секунд проверять курс или отправлять сводку дня в Админ-бот."
                )
            }
        ),
        PluginPuzzleTemplate(
            pluginId = id,
            paletteTab = PuzzlePaletteTab.ACTIONS,
            badge = "Admin",
            createBlock = {
                BotBlock(
                    title = "Модерация чата (Мут / Бан / Удаление)",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.MODERATION,
                    triggerType = TriggerType.TEXT_REGEX,
                    textPattern = "(?i).*(реклама|спам|http://).*",
                    moderationAction = "mute",
                    messageText = "🛡 Нарушение правил! Пользователь временно ограничен (mute).",
                    helpSummary = "Автоматически удаляет сообщение, выдаёт предупреждение, мутит или банит нарушителя в группе.",
                    helpExample = "Фильтр стоп-слов или ссылок в группе поддержки."
                )
            }
        )
    )
}

/**
 * Центральный движок плагинов (commonMain / shared).
 */
object BotPluginEngine {
    val builtInPlugins: List<BotPlugin> = listOf(
        BotBridgerPlugin,
        TelegramStarsPlugin,
        AiHttpBridgePlugin,
        CrmDatabasePlugin,
        ModerationTimerPlugin
    )

    fun toDefinition(plugin: BotPlugin, enabled: Boolean = true): PluginDefinition {
        val defaultMap = plugin.settingsSchema.associate { it.key to it.defaultValue }
        return PluginDefinition(
            id = plugin.id,
            pluginKey = plugin.id,
            name = plugin.nameRu,
            description = plugin.descriptionRu,
            version = plugin.version,
            author = plugin.author,
            isEnabled = enabled,
            blockTemplates = plugin.providePuzzles().map { it.createBlock() },
            isCustomImported = false,
            settings = defaultMap
        )
    }

    fun findBuiltIn(pluginDef: PluginDefinition): BotPlugin? {
        if (pluginDef.isCustomImported) return null
        builtInPlugins.firstOrNull { it.id == pluginDef.pluginKey || it.id == pluginDef.id }?.let { return it }
        if (pluginDef.pluginKey.isNotBlank()) return null
        val name = pluginDef.name.trim()
        return when {
            name.equals("BotBridge (Связка двух ботов)", true) -> BotBridgerPlugin
            else -> builtInPlugins.firstOrNull { it.nameRu.equals(name, true) || it.nameEn.equals(name, true) }
        }
    }

    fun catalogKey(plugin: PluginDefinition): String = when {
        plugin.isCustomImported -> "custom/${plugin.id}"
        else -> findBuiltIn(plugin)?.id ?: plugin.pluginKey.ifBlank { plugin.name.trim().lowercase() }
    }

    /** Prefer the configurable implementation while keeping the original record and its settings. */
    fun distinctCatalog(plugins: List<PluginDefinition>): List<PluginDefinition> =
        plugins.groupBy(::catalogKey).values.map { matches ->
            matches.firstOrNull { it.pluginKey.isNotBlank() } ?: matches.first()
        }

    fun allSystemCatalogDefinitions(): List<PluginDefinition> = distinctCatalog(
        builtInPlugins.map { toDefinition(it, enabled = true) } + PluginDefinition.catalogPlugins(),
    )

    /**
     * Системные плагины предустановлены и всегда активны. Сохранённые пользователем
     * настройки и id переиспользуются, отсутствующие системные модули добавляются,
     * пользовательские (импортированные/созданные ИИ) плагины сохраняются.
     */
    fun ensureSystemPlugins(stored: List<PluginDefinition>): List<PluginDefinition> {
        val system = allSystemCatalogDefinitions().map { it.copy(isEnabled = true) }
        val systemKeys = system.map(::catalogKey).toSet()
        val storedByKey = stored.groupBy(::catalogKey)
        val mergedSystem = system.map { sys ->
            val prior = storedByKey[catalogKey(sys)].orEmpty().firstOrNull()
            if (prior == null) sys else sys.copy(
                id = prior.id.ifBlank { sys.id },
                settings = sys.resolvedSettings() + prior.resolvedSettings(),
                isEnabled = true,
            )
        }
        val user = stored.filter { catalogKey(it) !in systemKeys }.map { it.copy(isEnabled = true) }
        return mergedSystem + distinctCatalog(user)
    }

    /**
     * Возвращает все активные супер-пазлы из включённых плагинов, распределённые по вкладкам палитры.
     */
    fun getActivePluginBlocks(installedPlugins: List<PluginDefinition>): List<BotBlock> {
        val result = mutableListOf<BotBlock>()
        distinctCatalog(installedPlugins).filter { it.isEnabled }.forEach { def ->
            val enginePlugin = findBuiltIn(def)
            if (enginePlugin != null) {
                enginePlugin.providePuzzles().forEach { desc ->
                    result.add(desc.createBlock())
                }
            }
            def.blockTemplates.forEach { tpl ->
                if (result.none { it.title == tpl.title && it.resolvedActionKind() == tpl.resolvedActionKind() }) {
                    result.add(tpl)
                }
            }
        }
        return result
    }
}

