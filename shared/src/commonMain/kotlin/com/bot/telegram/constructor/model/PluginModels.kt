package com.bot.telegram.constructor.model

import com.bot.telegram.constructor.platform.*


data class PluginDefinition(
    val id: String = newId(),
    val name: String,
    val description: String,
    val version: String = "1.0.0",
    val author: String = "Community",
    val isEnabled: Boolean = true,
    val blockTemplates: List<BotBlock> = emptyList(),
    val isCustomImported: Boolean = false,
    val pluginKey: String = "",
    val settings: Map<String, String>? = null,
    val packageFormatVersion: String = "1.0"
) {
    fun resolvedSettings(): Map<String, String> = settings ?: emptyMap()

    companion object {
        fun defaultPlugins(): List<PluginDefinition> = emptyList()

        fun allBundledDefaults(): List<PluginDefinition> {
            return listOf(
                PluginDefinition(
                    name = "ZIP & Bot Porting Engine",
                    description = "Автоматическая адаптация стороннего исходного кода Python и ZIP-архивов под систему блоков-пазлов Constructor с полным сохранением исходников",
                    version = "1.0.0",
                    author = "Constructor Core",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Адаптер кода (Code Adapter)",
                            category = BlockCategory.LOGIC,
                            triggerType = TriggerType.COMMAND,
                            command = "adapter",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "Модуль авто-адаптации внешнего Python-кода и ZIP архивов активен."
                        ),
                        BotBlock(
                            title = "Интеграция Bridge (2 бота)",
                            category = BlockCategory.LOGIC,
                            triggerType = TriggerType.COMMAND,
                            command = "bridge",
                            isBridge = true,
                            actionKind = BlockActionKind.BRIDGE_SEND,
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "Шлюз между двумя ботами (BOT1_TOKEN и BOT2_TOKEN) активен."
                        )
                    )
                ),
                PluginDefinition(
                    name = "BotBridge (Связка двух ботов)",
                    description = "Пересылка лидов, заказов и сообщений из одного бота в другого админ-бота по Bot API или Webhook",
                    version = "1.0.0",
                    author = "Constructor Team",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Пересылка во второй бот (BotBridge)",
                            category = BlockCategory.LOGIC,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "bridge_send_to_second_bot",
                            isBridge = true,
                            actionKind = BlockActionKind.BRIDGE_SEND,
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "Заявка отправлена менеджеру во второй бот!",
                            forwardToAdmin = true
                        )
                    )
                ),
                PluginDefinition(
                    name = "Telegraph Longread Pro",
                    description = "Расширенные статьи Telegra.ph с Instant View, форматированием и кнопками возврата",
                    version = "2.1.0",
                    author = "Constructor Team",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Статья Telegraph Pro",
                            category = BlockCategory.MESSAGE,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "plugin_telegraph",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "📖 Ознакомьтесь с подробным руководством в Telegraph:\nhttps://telegra.ph/Bot-Constructor-Guide",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(
                                    InlineButtonItem(text = "🔗 Читать статью", type = ButtonActionType.URL, value = "https://telegra.ph/Bot-Constructor-Guide")
                                )
                            )
                        )
                    )
                ),
                PluginDefinition(
                    name = "Telegram Stars & Payments",
                    description = "Шаблоны цифровых платежей и покупки подписок через Telegram Stars",
                    version = "1.2.0",
                    author = "Official Telegram",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Оплата Telegram Stars",
                            category = BlockCategory.MESSAGE,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "plugin_pay_stars",
                            mediaType = MediaType.PHOTO,
                            mediaSource = "https://picsum.photos/800/500",
                            caption = "🌟 Оформите подписку за 50 Telegram Stars!",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(
                                    InlineButtonItem(text = "⭐️ Оплатить 50 Stars", type = ButtonActionType.CALLBACK_DATA, value = "pay_50_stars")
                                )
                            )
                        )
                    )
                ),
                PluginDefinition(
                    name = "Media Gallery & Video Note",
                    description = "Отправка круглых видео (видеозаметок) и медиагрупп",
                    version = "1.0.4",
                    author = "Constructor Community",
                    isEnabled = false,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Круглое видео (Video Note)",
                            category = BlockCategory.MESSAGE,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "plugin_videonote",
                            mediaType = MediaType.VIDEO_NOTE,
                            mediaSource = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                            caption = "Круглая видеозаметка от автора"
                        )
                    )
                )
            )
        }

        fun catalogPlugins(): List<PluginDefinition> {
            return allBundledDefaults().map { it.copy(isEnabled = true) } + listOf(
                PluginDefinition(
                    name = "Gemini AI Assistant",
                    description = "Интеллектуальные ответы нейросетью Google Gemini 1.5 Flash с памятью контекста диалога",
                    version = "2.0.1",
                    author = "Google DeepMind",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Ответ нейросети (Gemini AI)",
                            category = BlockCategory.LOGIC,
                            triggerType = TriggerType.COMMAND,
                            command = "ai",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "🤖 Анализирую вопрос через Gemini 1.5 Flash..."
                        )
                    )
                ),
                PluginDefinition(
                    name = "CryptoPay & TON Payments",
                    description = "Приём платежей в криптовалюте TON, Notcoin и USDT через официальный @CryptoBot API",
                    version = "1.5.0",
                    author = "TON Community",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Оплата в криптовалюте (CryptoPay)",
                            category = BlockCategory.MESSAGE,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "plugin_cryptopay",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "💎 Оплатите заказ с помощью криптовалюты TON или USDT!"
                        )
                    )
                ),
                PluginDefinition(
                    name = "User Analytics & CRM Leads",
                    description = "Сбор контактных данных клиентов, сохранение лидов в SQLite и экспорт статистики в Excel",
                    version = "1.3.4",
                    author = "Constructor Labs",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Захват контакта в CRM",
                            category = BlockCategory.LOGIC,
                            triggerType = TriggerType.COMMAND,
                            command = "lead",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "✅ Ваши контакты сохранены в базу CRM!"
                        )
                    )
                ),
                PluginDefinition(
                    name = "Telegram WebApp Mini-App",
                    description = "Открытие интерактивного WebApp внутри Telegram и двусторонний обмен данными с Python",
                    version = "1.1.0",
                    author = "Telegram Official",
                    isEnabled = true,
                    blockTemplates = listOf(
                        BotBlock(
                            title = "Открыть WebApp Mini-App",
                            category = BlockCategory.MESSAGE,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "plugin_webapp",
                            mediaType = MediaType.TEXT_ONLY,
                            messageText = "🌐 Нажмите кнопку ниже для запуска веб-интерфейса:",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(
                                    InlineButtonItem(text = "🚀 Запустить Mini App", type = ButtonActionType.URL, value = "https://telegram.org")
                                )
                            )
                        )
                    )
                )
            )
        }
    }
}
