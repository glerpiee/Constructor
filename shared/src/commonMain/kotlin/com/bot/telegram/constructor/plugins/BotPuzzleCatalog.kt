package com.bot.telegram.constructor.plugins

import com.bot.telegram.constructor.model.*

data class PuzzleCatalogItem(
    val id: String,
    val tab: PuzzlePaletteTab,
    val titleRu: String,
    val titleEn: String,
    val badge: String,
    val helpSummaryRu: String,
    val helpSummaryEn: String,
    val helpExampleRu: String,
    val helpExampleEn: String,
    val createBlock: () -> BotBlock
)

data class CreatorPathStage(
    val stepNumber: Int,
    val badgeRu: String,
    val badgeEn: String,
    val titleRu: String,
    val titleEn: String,
    val subtitleRu: String,
    val subtitleEn: String,
    val flowStepsRu: List<String>,
    val flowStepsEn: List<String>,
    val createProject: (language: BotLanguage) -> BotProject
)

/**
 * Единая библиотека пазлов «Рабочая машинка» (4 вкладки Material 3)
 * и 3 ступени мотивационного обучения «Путь создателя».
 */
object BotPuzzleCatalog {

    val allPuzzles: List<PuzzleCatalogItem> = listOf(
        // ==================== 1. СОБЫТИЯ ====================
        PuzzleCatalogItem(
            id = "ev_command",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Команда (/start, /menu)",
            titleEn = "Command (/start, /menu)",
            badge = "/cmd",
            helpSummaryRu = "Запускает сценарий, когда пользователь отправляет команду со слэшем (например /start или /help).",
            helpSummaryEn = "Triggers when the user sends a slash command like /start or /help.",
            helpExampleRu = "Главное приветствие при первом открытии бота.",
            helpExampleEn = "Welcome screen when opening the bot for the first time.",
            createBlock = {
                BotBlock(
                    title = "Команда /start",
                    category = BlockCategory.TRIGGER,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "start",
                    messageText = "👋 Привет! Я твой умный Telegram-бот. Выбери действие ниже:",
                    hasInlineKeyboard = true,
                    inlineButtons = listOf(
                        listOf(InlineButtonItem(text = "📌 Возможности", value = "menu_features"))
                    ),
                    helpSummary = "Срабатывает при отправке команды /start или любой другой команды.",
                    helpExample = "Входная точка любого бота: встречает пользователя и показывает кнопки меню."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "ev_text",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Текст / Шаблон (Regex)",
            titleEn = "Text / Regex Match",
            badge = "Aa",
            helpSummaryRu = "Реагирует на точное сообщение пользователя, ключевое слово или регулярное выражение.",
            helpSummaryEn = "Reacts to an exact phrase, keyword, or regular expression.",
            helpExampleRu = "Ответ на слово «Цена», «Помощь» или номер телефона.",
            helpExampleEn = "Replies when user sends 'Price', 'Help', or a phone number.",
            createBlock = {
                BotBlock(
                    title = "Реакция на текст",
                    category = BlockCategory.TRIGGER,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.TEXT_EXACT,
                    textPattern = "Привет",
                    messageText = "Рад тебя видеть! Нажми /start, чтобы открыть меню.",
                    helpSummary = "Ловит конкретный текст от пользователя и сразу запускает ответ.",
                    helpExample = "Реагирует на кнопки Reply-клавиатуры или живые вопросы клиента."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "ev_callback",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Нажатие Inline-кнопки",
            titleEn = "Inline Button Click",
            badge = "Tap",
            helpSummaryRu = "Срабатывает при нажатии на прозрачную Inline-кнопку под сообщением (по её callback_data).",
            helpSummaryEn = "Runs when user taps an inline button beneath a message using callback_data.",
            helpExampleRu = "Пользователь нажал «Подробнее» — бот показал карточку товара.",
            helpExampleEn = "User clicks 'Details' -> bot opens product card.",
            createBlock = {
                BotBlock(
                    title = "Кнопка меню (Callback)",
                    category = BlockCategory.TRIGGER,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "menu_features",
                    messageText = "✨ Вот что умеет бот: приём заявок, оплата Stars и работа с памятью.",
                    helpSummary = "Обрабатывает нажатие встроенной кнопки под постом без лишнего сообщения в чат.",
                    helpExample = "Кнопки «Купить», «Профиль», «Назад» в интерактивном меню."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "ev_media",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Медиа / Фото / Файл",
            titleEn = "Media / Photo / File",
            badge = "Media",
            helpSummaryRu = "Отправка или приём фотографий, видео, стикеров, документов и голосовых сообщений.",
            helpSummaryEn = "Handles photos, videos, documents, stickers, or audio files.",
            helpExampleRu = "Бот присылает каталог в PDF или принимает скриншот оплаты.",
            helpExampleEn = "Bot sends a PDF guide or receives payment screenshot.",
            createBlock = {
                BotBlock(
                    title = "Отправить фото и подпись",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "show_photo",
                    mediaType = MediaType.PHOTO,
                    mediaSource = "https://picsum.photos/800/480",
                    caption = "🖼 Готовая карточка с медиа-контентом.",
                    helpSummary = "Отправляет фото, файл, видеозаметку или альбом с форматированным HTML-описанием.",
                    helpExample = "Показ превью курса, чека, товара или инструкции в PDF."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "ev_payment_stars",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Оплата (Telegram Stars / Pay)",
            titleEn = "Telegram Stars / Payments",
            badge = "★ Pay",
            helpSummaryRu = "Встроенная оплата цифровых товаров звёздами Telegram Stars (XTR) без комиссий сторонних касс.",
            helpSummaryEn = "Native Telegram Stars (XTR) checkout for digital goods & subscriptions.",
            helpExampleRu = "Покупка VIP-статуса за 50 ★ с моментальной активацией в базе.",
            helpExampleEn = "Unlock VIP tier for 50 Stars and update user DB automatically.",
            createBlock = { TelegramStarsPlugin.providePuzzles().first().createBlock() }
        ),
        PuzzleCatalogItem(
            id = "ev_timer",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Таймер и события групп",
            titleEn = "Scheduled Timer & Group Events",
            badge = "Timer",
            helpSummaryRu = "Автоматический запуск по расписанию каждые N секунд или реакция на вход нового участника в чат.",
            helpSummaryEn = "Runs automatically every N seconds or on group join/leave events.",
            helpExampleRu = "Ежечасная проверка напоминаний или авто-приветствие новичка в группе.",
            helpExampleEn = "Periodic digest or greeting every new group member.",
            createBlock = { ModerationTimerPlugin.providePuzzles().first().createBlock() }
        ),

        // ==================== 2. ЛОГИКА И ПАМЯТЬ ====================
        PuzzleCatalogItem(
            id = "lg_condition",
            tab = PuzzlePaletteTab.LOGIC_MEMORY,
            titleRu = "Условие (Если / То / Иначе)",
            titleEn = "Condition (If / Then / Else)",
            badge = "If/Else",
            helpSummaryRu = "Проверяет значение переменной или роль пользователя и выбирает нужную ветку сценария.",
            helpSummaryEn = "Checks a variable value or user role and branches the flow.",
            helpExampleRu = "Если points >= 50 — выдать промокод, иначе предложить набрать баллы.",
            helpExampleEn = "If points >= 50 -> grant coupon, else ask to earn more.",
            createBlock = {
                BotBlock(
                    title = "Условие (Если / То)",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "bonus",
                    conditionVar = "points",
                    conditionOperator = ">=",
                    conditionExpectedValue = "20",
                    messageText = "🎉 У тебя уже {points} баллов — держи секретный бонус!",
                    alternateBlockId = "Пока у тебя {points} баллов. Нужно минимум 20!",
                    helpSummary = "Сравнивает переменную из памяти (==, !=, >=, contains) и ветвит ответ бота.",
                    helpExample = "Разделение меню для VIP и новичков, или квесты по количеству баллов."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "lg_db",
            tab = PuzzlePaletteTab.LOGIC_MEMORY,
            titleRu = "База данных (Баланс / Счётчик)",
            titleEn = "Database (Variables / Counters)",
            badge = "DB",
            helpSummaryRu = "Встроенная база данных пользователя, бота или общая БД проекта: set / + / списки.",
            helpSummaryEn = "Built-in persistent user/bot/shared variable storage.",
            helpExampleRu = "Увеличивать счётчик {points} при клике или сохранять имя клиента.",
            helpExampleEn = "Increment {points} or store customer preferences.",
            createBlock = { CrmDatabasePlugin.providePuzzles().first().createBlock() }
        ),
        PuzzleCatalogItem(
            id = "lg_sub_check",
            tab = PuzzlePaletteTab.LOGIC_MEMORY,
            titleRu = "Проверка подписки на канал",
            titleEn = "Check Channel Subscription",
            badge = "Sub",
            helpSummaryRu = "Проверяет, состоит ли пользователь в указанном @канале перед выдачей награды.",
            helpSummaryEn = "Checks whether the user is subscribed to a @channel.",
            helpExampleRu = "Подпишись на @creatorconstructor и получи доступ к закрытому боту.",
            helpExampleEn = "Require @channel membership before unlocking content.",
            createBlock = { CrmDatabasePlugin.providePuzzles()[1].createBlock() }
        ),

        // ==================== 3. ИНТЕГРАЦИИ И КОД ====================
        PuzzleCatalogItem(
            id = "int_http_ai",
            tab = PuzzlePaletteTab.INTEGRATIONS_CODE,
            titleRu = "HTTP / AI Запрос (Нейросети)",
            titleEn = "HTTP / AI API Request",
            badge = "HTTP/AI",
            helpSummaryRu = "Отправляет запрос во внешний сервис (Gemini, OpenAI, CRM, Webhook) и сохраняет ответ в переменную.",
            helpSummaryEn = "Calls external REST/AI endpoints and captures output into a variable.",
            helpExampleRu = "Бот-консультант отвечает вопросом пользователя через Gemini Flash.",
            helpExampleEn = "AI support bot answering users with live API call.",
            createBlock = { AiHttpBridgePlugin.providePuzzles().first().createBlock() }
        ),
        PuzzleCatalogItem(
            id = "int_custom_code",
            tab = PuzzlePaletteTab.INTEGRATIONS_CODE,
            titleRu = "Свой код (3D Переворот пазла)",
            titleEn = "Custom Code (3D Flip)",
            badge = "Code 3D",
            helpSummaryRu = "Переверни этот пазл (кнопка «Код 3D»), чтобы написать свою логику на Python или C++ прямо внутри блока.",
            helpSummaryEn = "Flip this puzzle card in 3D to edit inline Python/C++ handler code directly.",
            helpExampleRu = "Уникальная формула расчёта, парсинг сложного JSON или кастомная криптография.",
            helpExampleEn = "Custom formula, parser, or signature generator inline inside a block.",
            createBlock = {
                BotBlock(
                    title = "Кастомный код (3D Flip)",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.INTEGRATIONS_CODE,
                    actionKind = BlockActionKind.CUSTOM_CODE,
                    triggerType = TriggerType.COMMAND,
                    command = "calc",
                    customCodeSnippet = "# Этот код встроится прямо в обработчик:\nresult = 21 * 2\nuser_vars['answer'] = str(result)",
                    messageText = "⚙️ Расчёт кастомного кода выполнен! Результат: {answer}",
                    helpSummary = "Даёт полный контроль: пиши произвольный Python-код внутри визуального пазла.",
                    helpExample = "Любая нестандартная бизнес-логика без выхода из конструктора."
                )
            }
        ),

        // ==================== 4. ДЕЙСТВИЯ ====================
        PuzzleCatalogItem(
            id = "act_message_kb",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Сообщение и динамическая клавиатура",
            titleEn = "Message & Dynamic Keyboard",
            badge = "Msg+KB",
            helpSummaryRu = "Отправляет красивое HTML-сообщение с любыми подстановками {переменных} и рядом Inline/Reply кнопок.",
            helpSummaryEn = "Sends formatted message with variable interpolation and interactive buttons.",
            helpExampleRu = "Личный кабинет: «Привет, {first_name}! Твои баллы: {points}».",
            helpExampleEn = "Profile message: 'Hi {first_name}, balance: {points}'.",
            createBlock = {
                BotBlock(
                    title = "Профиль с кнопками",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "profile",
                    messageText = "👤 <b>Профиль пользователя</b>\nИмя: {first_name}\nБаллы: <b>{points}</b>\nVIP: {is_vip}",
                    hasInlineKeyboard = true,
                    inlineButtons = listOf(
                        listOf(
                            InlineButtonItem(text = "➕ Заработать +10", value = "earn_bonus"),
                            InlineButtonItem(text = "⭐️ VIP (50 ★)", value = "pay_vip_stars")
                        )
                    ),
                    helpSummary = "Показывает сообщение пользователю и крепит к нему кнопки дальнейших шагов.",
                    helpExample = "Личный кабинет, карточка товара или опросник."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_edit_delete",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Редактировать / Удалить сообщение",
            titleEn = "Edit / Delete Message",
            badge = "Edit/Del",
            helpSummaryRu = "Обновляет текст уже отправленного сообщения или удаляет его, чтобы чат оставался чистым.",
            helpSummaryEn = "Edits an existing message in place or deletes clutter messages.",
            helpExampleRu = "Плавная пагинация страниц каталога без спама новыми сообщениями.",
            helpExampleEn = "Smooth catalog pagination updating one message cleanly.",
            createBlock = {
                BotBlock(
                    title = "Редактировать сообщение",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.EDIT_OR_DELETE_MSG,
                    triggerType = TriggerType.CALLBACK_QUERY,
                    callbackDataTrigger = "page_next",
                    editOrDeleteAction = "edit",
                    messageText = "🔄 Сообщение обновлено на месте без засорения чата! (Страница 2/2)",
                    helpSummary = "Меняет текст/кнопки текущего сообщения (edit_text) или удаляет его.",
                    helpExample = "Листание страниц меню, обновление статуса заказа прямо в том же сообщении."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_moderation",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Модерация чата (Мут / Бан)",
            titleEn = "Group Moderation",
            badge = "Mod",
            helpSummaryRu = "Удаление спама, предупреждения и ограничение прав пользователей в группах.",
            helpSummaryEn = "Deletes spam, warns, mutes or bans rule-breakers in groups.",
            helpExampleRu = "Авто-мут на 1 час за запрещённые ссылки.",
            helpExampleEn = "Auto-mute chat spammers automatically.",
            createBlock = { ModerationTimerPlugin.providePuzzles()[1].createBlock() }
        ),
        PuzzleCatalogItem(
            id = "act_broadcast",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Массовая рассылка (Только Админ)",
            titleEn = "Mass Broadcast (Admin)",
            badge = "Mail",
            helpSummaryRu = "Отправляет уведомление всем пользователям из базы бота (доступно роли Админа).",
            helpSummaryEn = "Sends announcement to all saved users (Admin role protected).",
            helpExampleRu = "Команда /broadcast для отправки новости или акции по всей базе.",
            helpExampleEn = "/broadcast command for product launch announcements.",
            createBlock = {
                BotBlock(
                    title = "Массовая рассылка",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.BROADCAST,
                    triggerType = TriggerType.COMMAND,
                    command = "broadcast",
                    messageText = "📣 [Рассылка всем пользователям]: Новое обновление уже доступно!",
                    helpSummary = "Рассылает текст или пост по всем chat_id, сохранённым в БД бота.",
                    helpExample = "Админ вводит /broadcast -> все подписчики получают новость."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_photo",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Фото / Изображение",
            titleEn = "Photo / Image",
            badge = "Photo",
            helpSummaryRu = "Отправляет фото по URL или локальному пути с подписью и кнопками.",
            helpSummaryEn = "Sends an image by URL or file path with caption and buttons.",
            helpExampleRu = "Карточка товара, баннер или чек.",
            helpExampleEn = "Product card, banner, or receipt.",
            createBlock = {
                BotBlock(
                    title = "Отправить фото",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "photo",
                    mediaType = MediaType.PHOTO,
                    mediaSource = "https://picsum.photos/800/600",
                    caption = "Актуальная карточка предложения",
                    messageText = "Изображение отправлено с подписью.",
                    helpSummary = "Отправляет фотографию с подписью и клавиатурой.",
                    helpExample = "Каталог товаров или презентация."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_audio",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Аудио / Голосовое",
            titleEn = "Audio / Voice",
            badge = "Audio",
            helpSummaryRu = "Отправляет аудиофайл или голосовое сообщение (.ogg / .mp3) пользователю.",
            helpSummaryEn = "Sends an audio track or voice note (.ogg / .mp3).",
            helpExampleRu = "Голосовое приветствие или аудиоурок.",
            helpExampleEn = "Voice welcome or audio lesson.",
            createBlock = {
                BotBlock(
                    title = "Аудио / Голосовое",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "voice",
                    mediaType = MediaType.VOICE,
                    mediaSource = "media/welcome_voice.ogg",
                    caption = "Голосовое приветствие (0:15)",
                    messageText = "Аудиосообщение доставлено.",
                    helpSummary = "Отправляет голосовое или аудиозапись.",
                    helpExample = "Подкаст, инструкция или озвучка."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_video",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Видео / Кружок",
            titleEn = "Video / Video Note",
            badge = "Video",
            helpSummaryRu = "Отправляет видеоролик или Telegram-кружок (.mp4) с подписью.",
            helpSummaryEn = "Sends a video clip or circular video note (.mp4).",
            helpExampleRu = "Видео-инструкция для новых клиентов.",
            helpExampleEn = "Onboarding video guide.",
            createBlock = {
                BotBlock(
                    title = "Отправить видео",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "video",
                    mediaType = MediaType.VIDEO,
                    mediaSource = "media/demo_guide.mp4",
                    caption = "Краткий видеообзор функций",
                    messageText = "Видеоролик отправлен.",
                    helpSummary = "Отправка видео или кружка.",
                    helpExample = "Обучающий ролик или обзор."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_document",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Файл / Документ",
            titleEn = "File / Document",
            badge = "File",
            helpSummaryRu = "Отправляет PDF, архив или таблицу пользователю.",
            helpSummaryEn = "Sends a PDF, archive, or spreadsheet document.",
            helpExampleRu = "Прайс-лист, договор или счёт.",
            helpExampleEn = "Price list, contract, or invoice.",
            createBlock = {
                BotBlock(
                    title = "Отправить файл",
                    category = BlockCategory.MESSAGE,
                    paletteTab = PuzzlePaletteTab.ACTIONS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "file",
                    mediaType = MediaType.DOCUMENT,
                    mediaSource = "docs/price_list.pdf",
                    caption = "Актуальный прайс-лист (PDF)",
                    messageText = "Документ прикреплён и отправлен.",
                    helpSummary = "Отправляет документ в чат.",
                    helpExample = "Выдача PDF-чека или инструкции."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "ev_user_input",
            tab = PuzzlePaletteTab.EVENTS,
            titleRu = "Ввод данных (Число / Email / Дата)",
            titleEn = "User Input (Number / Email / Date)",
            badge = "Input",
            helpSummaryRu = "Ожидает ввод от пользователя (число, почта, телефон, дата) и сохраняет в переменную FSM.",
            helpSummaryEn = "Waits for structured user input and stores it in FSM state.",
            helpExampleRu = "Сбор заявки: имя, сумма, email.",
            helpExampleEn = "Lead capture: name, amount, email.",
            createBlock = {
                BotBlock(
                    title = "Запрос данных (FSM)",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.EVENTS,
                    actionKind = BlockActionKind.STANDARD,
                    triggerType = TriggerType.COMMAND,
                    command = "apply",
                    waitForUserInput = true,
                    fsmStateName = "await_user_input",
                    messageText = "Введите ваш Email или сумму для расчёта:",
                    helpSummary = "Переводит пользователя в шаг ожидания ввода.",
                    helpExample = "Форма заявки или калькулятор."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "int_shell_script",
            tab = PuzzlePaletteTab.INTEGRATIONS_CODE,
            titleRu = "Серверный скрипт / CLI (VPS)",
            titleEn = "Server Script / CLI (VPS)",
            badge = "CLI",
            helpSummaryRu = "Выполняет Python или Bash скрипт на сервере (мониторинг, парсинг, бэкапы).",
            helpSummaryEn = "Runs a Python or shell script on VPS (monitoring, parsing, backups).",
            helpExampleRu = "Команда /status показывает нагрузку сервера и аптайм.",
            helpExampleEn = "/status command returns server uptime and load.",
            createBlock = {
                BotBlock(
                    title = "Серверный скрипт",
                    category = BlockCategory.LOGIC,
                    paletteTab = PuzzlePaletteTab.INTEGRATIONS_CODE,
                    actionKind = BlockActionKind.CUSTOM_CODE,
                    triggerType = TriggerType.COMMAND,
                    command = "status",
                    customCodeSnippet = "import platform, time\nuser_vars['sys'] = platform.system()\nuser_vars['ts'] = str(int(time.time()))",
                    messageText = "Сервер: {sys} • Статус: Online (ts={ts})",
                    helpSummary = "Выполнение серверного скрипта из блока.",
                    helpExample = "Мониторинг VPS или запуск фоновой задачи."
                )
            }
        ),
        PuzzleCatalogItem(
            id = "act_bridge_send",
            tab = PuzzlePaletteTab.ACTIONS,
            titleRu = "Бридж: Отправить от имени [Бот]",
            titleEn = "Bridge: Send via Target Bot",
            badge = "Bridge",
            helpSummaryRu = "Плагин «Бриджер ботов»: пересылает событие или отправляет сообщение от имени второго/админского бота проекта.",
            helpSummaryEn = "Multi-Bot Bridge: dispatches a message using another bot role in your project.",
            helpExampleRu = "Заказ в Клиентском боте мгновенно приходит менеджеру в Админ-бот.",
            helpExampleEn = "Customer order triggers instant notification in Admin Bot.",
            createBlock = { BotBridgerPlugin.providePuzzles().first().createBlock() }
        )
    )

    fun forTab(tab: PuzzlePaletteTab): List<PuzzleCatalogItem> = allPuzzles.filter { it.tab == tab }

    /**
     * Мотивационная документация «Путь создателя»: 3 ступени с готовыми рабочими шаблонами.
     */
    val creatorStages: List<CreatorPathStage> = listOf(
        CreatorPathStage(
            stepNumber = 1,
            badgeRu = "Ступень 1 • Старт за 2 минуты",
            badgeEn = "Stage 1 • 2-Min Start",
            titleRu = "Бот-помощник с меню и кнопками",
            titleEn = "Helper Bot with Menu & Buttons",
            subtitleRu = "Идеально для старта: пользователь жмёт /start, видит приветствие и нажимает интерактивные кнопки без перезагрузки чата.",
            subtitleEn = "Perfect start: user runs /start, gets an interactive greeting with instant inline buttons.",
            flowStepsRu = listOf("Команда /start", "Inline-меню", "Ответ на клики", "Редактирование на месте"),
            flowStepsEn = listOf("/start Command", "Inline Menu", "Button Callbacks", "In-Place Edit"),
            createProject = { lang ->
                val p = BotProject.createDefault(
                    name = "Ступень 1: Бот-помощник",
                    botToken = "",
                    language = lang,
                    templateId = if (lang == BotLanguage.CPP) "cpp_project" else "python_basic"
                )
                p.copy(
                    description = "Стартовый бот с главным меню, FAQ и обновлением сообщений",
                    commands = listOf(
                        BotCommandItem(command = "start", description = "Открыть главное меню"),
                        BotCommandItem(command = "help", description = "Помощь")
                    ),
                    blocks = listOf(
                        BotBlock(
                            title = "Команда /start — Главное меню",
                            category = BlockCategory.TRIGGER,
                            paletteTab = PuzzlePaletteTab.EVENTS,
                            triggerType = TriggerType.COMMAND,
                            command = "start",
                            messageText = "👋 Привет! Я твой бот-помощник.\nНажимай на кнопки ниже — я отвечаю мгновенно:",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(
                                    InlineButtonItem(text = "📌 О проекте", value = "stage1_about"),
                                    InlineButtonItem(text = "⚡ Частые вопросы", value = "stage1_faq")
                                ),
                                listOf(
                                    InlineButtonItem(text = "🔄 Обновить карточку", value = "stage1_refresh")
                                )
                            )
                        ),
                        BotBlock(
                            title = "Кнопка: О проекте",
                            category = BlockCategory.MESSAGE,
                            paletteTab = PuzzlePaletteTab.ACTIONS,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage1_about",
                            messageText = "🚀 Этот бот собран из визуальных пазлов в Constructor 1.2 и работает даже в оффлайн-песочнице!"
                        ),
                        BotBlock(
                            title = "Кнопка: Частые вопросы",
                            category = BlockCategory.MESSAGE,
                            paletteTab = PuzzlePaletteTab.ACTIONS,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage1_faq",
                            messageText = "❓ FAQ:\n1. Можно тестировать без токена!\n2. Поддерживаются Python, C++ и реальный Telegram API."
                        ),
                        BotBlock(
                            title = "Обновление карточки на месте",
                            category = BlockCategory.MESSAGE,
                            paletteTab = PuzzlePaletteTab.ACTIONS,
                            actionKind = BlockActionKind.EDIT_OR_DELETE_MSG,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage1_refresh",
                            editOrDeleteAction = "edit",
                            messageText = "✅ Карточка обновлена аккуратно в одном сообщении (без лишнего спама)!"
                        )
                    )
                )
            }
        ),
        CreatorPathStage(
            stepNumber = 2,
            badgeRu = "Ступень 2 • Машина с памятью",
            badgeEn = "Stage 2 • Memory Machine",
            titleRu = "Память, проверка подписки и баллы",
            titleEn = "Database, Sub Check & Points",
            subtitleRu = "Добавляем встроенную базу данных и логику: бот запоминает баллы, проверяет подписку на канал и открывает награды по условию.",
            subtitleEn = "Adds user DB variables, channel subscription verification, and conditional rewards.",
            flowStepsRu = listOf("Команда /start", "Проверка @канала", "База данных (+10)", "Условие >= 20 баллов"),
            flowStepsEn = listOf("/start Trigger", "Channel Sub Gate", "DB Points (+10)", "If/Else Check"),
            createProject = { lang ->
                val p = BotProject.createDefault(
                    name = "Ступень 2: Бонусная Машина",
                    botToken = "",
                    language = lang,
                    templateId = if (lang == BotLanguage.CPP) "cpp_project" else "python_basic"
                )
                p.copy(
                    description = "Бот с базой баллов, проверкой подписки и условиями",
                    commands = listOf(
                        BotCommandItem(command = "start", description = "Запуск"),
                        BotCommandItem(command = "profile", description = "Мои баллы"),
                        BotCommandItem(command = "bonus", description = "Забрать награду")
                    ),
                    blocks = listOf(
                        BotBlock(
                            title = "Приветствие и профиль",
                            category = BlockCategory.TRIGGER,
                            paletteTab = PuzzlePaletteTab.EVENTS,
                            triggerType = TriggerType.COMMAND,
                            command = "start",
                            messageText = "🎯 <b>Бонусная система</b>\nПроверь подписку, заработай баллы и открой секретную награду:",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(InlineButtonItem(text = "✅ Проверить подписку", value = "stage2_check_sub")),
                                listOf(InlineButtonItem(text = "🪙 +10 баллов в БД", value = "stage2_add_points")),
                                listOf(InlineButtonItem(text = "🎁 Проверить награду (/bonus)", value = "stage2_reward"))
                            )
                        ),
                        BotBlock(
                            title = "Проверка подписки на @creatorconstructor",
                            category = BlockCategory.LOGIC,
                            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                            actionKind = BlockActionKind.CHECK_SUBSCRIPTION,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage2_check_sub",
                            subscriptionChannel = "@creatorconstructor",
                            messageText = "✅ Отлично! Подписка подтверждена — можешь копить баллы.",
                            alternateBlockId = "⚠️ Ты пока не подписан на @creatorconstructor (включи тумблер подписки в симуляторе)."
                        ),
                        BotBlock(
                            title = "Начислить +10 баллов в базу данных",
                            category = BlockCategory.LOGIC,
                            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                            actionKind = BlockActionKind.DB_OPERATION,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage2_add_points",
                            conditionVar = "points",
                            dbScope = "user",
                            dbOperation = "inc",
                            dbValue = "10",
                            messageText = "🪙 Начислено +10! В твоей базе сейчас: <b>{points}</b> баллов."
                        ),
                        BotBlock(
                            title = "Условие: Хватает ли баллов на награду?",
                            category = BlockCategory.LOGIC,
                            paletteTab = PuzzlePaletteTab.LOGIC_MEMORY,
                            actionKind = BlockActionKind.STANDARD,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage2_reward",
                            conditionVar = "points",
                            conditionOperator = ">=",
                            conditionExpectedValue = "20",
                            messageText = "🏆 Поздравляем! У тебя {points} баллов — награда открыта: промокод START2026!",
                            alternateBlockId = "⏳ Сейчас {points} баллов. Нужно минимум 20 — нажми «+10 баллов» ещё раз!"
                        )
                    )
                )
            }
        ),
        CreatorPathStage(
            stepNumber = 3,
            badgeRu = "Ступень 3 • Профи 24/7",
            badgeEn = "Stage 3 • Pro Multi-Bot",
            titleRu = "AI API + Оплата Stars + Бриджер Ботов",
            titleEn = "AI API + Stars Pay + Multi-Bot Bridge",
            subtitleRu = "Боевая связка: Клиентский бот принимает запрос через AI и оплату Telegram Stars, а Админ-бот мгновенно получает лид через плагин Бриджер Ботов.",
            subtitleEn = "Production architecture: Client Bot handles AI & Stars Pay while Admin Bot gets leads via Bot Bridger.",
            flowStepsRu = listOf("AI / HTTP запрос", "Оплата 50 Stars", "Бридж -> Админ-бот", "Токен и VPS 24/7"),
            flowStepsEn = listOf("AI HTTP Call", "50 Stars Pay", "Bridge -> Admin Bot", "Token & VPS 24/7"),
            createProject = { lang ->
                val p = BotProject.createDefault(
                    name = "Ступень 3: Связка Клиент+Админ",
                    botToken = "",
                    language = lang,
                    templateId = if (lang == BotLanguage.CPP) "cpp_project" else "python_basic"
                )
                p.copy(
                    description = "Мульти-бот система с AI API, оплатой Stars и Бриджером Ботов",
                    botAccounts = listOf(
                        ProjectBotAccount(
                            id = "bot_primary",
                            name = "Клиентский бот",
                            roleLabel = "Витрина и AI",
                            botToken = "",
                            runMode = BotRunMode.SANDBOX,
                            isPrimary = true
                        ),
                        ProjectBotAccount(
                            id = "bot_admin",
                            name = "Админ-бот",
                            roleLabel = "CRM Менеджера",
                            botToken = "",
                            runMode = BotRunMode.SANDBOX,
                            isPrimary = false
                        )
                    ),
                    sharedVariables = mapOf("shared_orders" to "0"),
                    commands = listOf(
                        BotCommandItem(command = "start", description = "Витрина Клиента"),
                        BotCommandItem(command = "ask", description = "Спросить AI"),
                        BotCommandItem(command = "broadcast", description = "Рассылка (Админ)")
                    ),
                    blocks = listOf(
                        BotBlock(
                            title = "Клиентская витрина (/start)",
                            category = BlockCategory.TRIGGER,
                            paletteTab = PuzzlePaletteTab.EVENTS,
                            triggerType = TriggerType.COMMAND,
                            command = "start",
                            messageText = "🌟 <b>PRO-витрина</b>\nСпроси нейросеть, оплати 50 ★ или отправь заявку сразу менеджеру в Админ-бот:",
                            hasInlineKeyboard = true,
                            inlineButtons = listOf(
                                listOf(InlineButtonItem(text = "🤖 Спросить AI (/ask)", value = "stage3_ai")),
                                listOf(InlineButtonItem(text = "⭐️ Оплатить VIP 50 ★", value = "pay_vip_stars")),
                                listOf(InlineButtonItem(text = "📨 Заявка в Админ-бот", value = "bridge_forward_order"))
                            )
                        ),
                        BotBlock(
                            title = "Внешний AI API запрос",
                            category = BlockCategory.LOGIC,
                            paletteTab = PuzzlePaletteTab.INTEGRATIONS_CODE,
                            actionKind = BlockActionKind.HTTP_API,
                            triggerType = TriggerType.CALLBACK_QUERY,
                            callbackDataTrigger = "stage3_ai",
                            httpMethod = "POST",
                            httpUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
                            httpBodyTemplate = "{\"prompt\": \"Дай короткий совет по запуску Telegram-бота\"}",
                            httpSaveToVar = "ai_reply",
                            messageText = "🤖 <b>AI Ассистент:</b>\n{ai_reply}"
                        ),
                        TelegramStarsPlugin.providePuzzles().first().createBlock(),
                        BotBridgerPlugin.providePuzzles().first().createBlock(),
                        BotBridgerPlugin.providePuzzles()[1].createBlock()
                    )
                )
            }
        )
    )
}
