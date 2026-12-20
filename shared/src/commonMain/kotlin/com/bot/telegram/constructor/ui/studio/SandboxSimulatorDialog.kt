package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.ButtonActionType
import com.bot.telegram.constructor.sandbox.BotSandboxEngine
import com.bot.telegram.constructor.sandbox.SandboxMediaKind
import com.bot.telegram.constructor.sandbox.SandboxTesterRole

/**
 * Встроенный интерактивный симулятор Telegram без ввода токена (Режим песочницы):
 * - Переключатель роли тестировщика: «Обычный юзер» / «Админ».
 * - Переключение между ботами проекта (для проверки плагина «Бриджер Ботов»).
 * - Эмуляция подписки на канал, база переменных в реальном времени и тест оплаты Telegram Stars.
 */
@Composable
fun InteractiveSandboxDialog(
    project: BotProject,
    isRu: Boolean,
    onConnectTokenClick: () -> Unit,
    activeAccount: String?,
    onActiveBlocksChanged: (Set<String>) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val botAccounts = remember(project) { project.resolvedBotAccounts() }
    var session by remember(project.id) {
        mutableStateOf(BotSandboxEngine.createInitialSession(project))
    }
    val latestHighlight by rememberUpdatedState(onActiveBlocksChanged)
    LaunchedEffect(project.id) {
        snapshotFlow { session.activeBlockIds }.collect { blocks -> latestHighlight(blocks) }
    }
    val account by rememberUpdatedState(activeAccount)
    LaunchedEffect(project.id) {
        snapshotFlow { account }.collect { id ->
            if (id != null && id != session.activeBotId) session = session.switchBot(id)
        }
    }
    var lastInput by remember(project.id, session.activeBotId) { mutableStateOf("") }
    var inputText by remember(project.id, session.activeBotId) { mutableStateOf("") }
    var showDbInspector by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var showMediaAttachBar by remember { mutableStateOf(false) }
    var showWebAppPreview by remember { mutableStateOf(false) }
    var recordingKind by remember { mutableStateOf<SandboxMediaKind?>(null) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var editingMessageId by remember { mutableStateOf<String?>(null) }
    var editingMessageText by remember { mutableStateOf("") }
    var expandedCodeMessageId by remember { mutableStateOf<String?>(null) }

    val webAppHtmlFile = remember(project.customFiles) {
        project.customFiles?.entries?.firstOrNull { (k, v) ->
            k.endsWith(".html", ignoreCase = true) && !v.startsWith("data:base64,")
        }
    }
    val hasWebApp = remember(project.blocks, webAppHtmlFile) {
        webAppHtmlFile != null || project.blocks.any { b ->
            b.inlineButtons.flatten().any { it.type == ButtonActionType.WEB_APP }
        }
    }

    LaunchedEffect(recordingKind) {
        if (recordingKind != null) {
            recordingSeconds = 0
            while (recordingKind != null) {
                kotlinx.coroutines.delay(1000L)
                recordingSeconds++
            }
        }
    }

    val listState = rememberLazyListState()
    val visibleMessages = remember(session.messages, session.activeBotId) {
        session.messages.filter { it.botId == session.activeBotId }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    val reduce = LocalReduceMotion.current
    val sideChatVisible = remember(reduce) { MutableTransitionState(reduce).apply { targetState = true } }
    var collapsed by remember(project.id) { mutableStateOf(false) }
    var shift by remember(project.id) { mutableStateOf(Offset.Zero) }
    var showIdentity by remember { mutableStateOf(false) }
    fun sendText() {
        val text = inputText.trim()
        if (text.isNotEmpty()) {
            lastInput = text
            inputText = ""
            session = BotSandboxEngine.sendUserText(project, session, text)
        }
    }


    BoxWithConstraints(
        modifier.fillMaxSize().zIndex(8f).imePadding().safeDrawingPadding().padding(10.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        val density = LocalDensity.current
        val panelWidth = minOf(maxWidth, if (collapsed) 256.dp else 436.dp)
        val panelHeight = minOf(maxHeight, if (collapsed) 62.dp else 540.dp)
        val maxX = with(density) { (maxWidth - panelWidth).toPx().coerceAtLeast(0f) }
        val maxY = with(density) { (maxHeight - panelHeight).toPx().coerceAtLeast(0f) }
        val handle = Modifier.pointerInput(maxX, maxY) {
            detectDragGestures { change, amount ->
                change.consume()
                shift = Offset(
                    (shift.x.coerceIn(-maxX, 0f) + amount.x).coerceIn(-maxX, 0f),
                    (shift.y.coerceIn(-maxY, 0f) + amount.y).coerceIn(-maxY, 0f),
                )
            }
        }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = sideChatVisible,
                enter = if (reduce) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.slideInHorizontally(
                    initialOffsetX = { it / 2 },
                    animationSpec = androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.scaleIn(
                    initialScale = 0.94f,
                    animationSpec = androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.fadeIn()
            ) {
                Surface(
                    modifier = Modifier.graphicsLayer {
                    translationX = shift.x.coerceIn(-maxX, 0f)
                    translationY = shift.y.coerceIn(-maxY, 0f)
                }.size(panelWidth, panelHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 5.dp,
            ) {
                if (collapsed) {
                    Row(handle.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DragIndicator, null)
                        Text(project.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { collapsed = false }) {
                            Icon(Icons.Default.OpenInFull, if (isRu) "Развернуть чат" else "Restore chat")
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, if (isRu) "Закрыть" else "Close") }
                    }
                } else Column(modifier = Modifier.fillMaxSize()) {
                // Верхняя панель песочницы
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = handle.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                }
                            }
                            Column {
                                Text(
                                    text = project.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isRu) "Симулятор Telegram" else "Telegram simulator",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        var showSimMenu by remember { mutableStateOf(false) }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { collapsed = true }) {
                                Icon(Icons.Default.Remove, if (isRu) "Свернуть чат" else "Minimize chat")
                            }
                            IconButton(onClick = { showIdentity = !showIdentity }) {
                                Icon(Icons.Default.Tune, if (isRu) "Профиль тестировщика" else "Tester profile",
                                    tint = if (showIdentity) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                            Box {
                                IconButton(onClick = { showSimMenu = !showSimMenu }) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = if (isRu) "Меню симулятора" else "Simulator Menu"
                                    )
                                }
                                DropdownMenu(expanded = showSimMenu, onDismissRequest = { showSimMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (isRu) "Повторить сообщение" else "Repeat message") },
                                        enabled = lastInput.isNotBlank(),
                                        onClick = { showSimMenu = false; inputText = lastInput; sendText() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isRu) "Начать сессию заново" else "Restart session") },
                                        onClick = {
                                            showSimMenu = false
                                            inputText = ""
                                            lastInput = ""
                                            session = BotSandboxEngine.createInitialSession(project).switchBot(session.activeBotId)
                                        }
                                    )
                                    if (hasWebApp) DropdownMenuItem(
                                        text = { Text(if (showWebAppPreview) (if (isRu) "Скрыть WebApp" else "Hide WebApp") else "WebApp") },
                                        leadingIcon = { Icon(Icons.Default.Language, null) },
                                        onClick = { showSimMenu = false; showWebAppPreview = !showWebAppPreview },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isRu) "Данные сессии" else "Session data") },
                                        leadingIcon = { Icon(Icons.Default.Storage, null) },
                                        onClick = { showSimMenu = false; showDbInspector = !showDbInspector },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isRu) "Токен и VPS" else "Token and VPS") },
                                        leadingIcon = { Icon(Icons.Default.Key, null) },
                                        onClick = { showSimMenu = false; onDismiss(); onConnectTokenClick() },
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = if (isRu) "Закрыть" else "Close")
                            }
                        }
                    }

                    if (showIdentity || showDbInspector || showWebAppPreview) Column(
                        Modifier.fillMaxWidth().heightIn(max = (panelHeight * .38f).coerceAtLeast(90.dp)).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    if (showIdentity) {
                        BotSegmentedControl(
                            SandboxTesterRole.entries.map { if (it == SandboxTesterRole.ADMIN) (if (isRu) "Админ" else "Admin") else (if (isRu) "Пользователь" else "User") },
                            SandboxTesterRole.entries.indexOf(session.role),
                            { session = session.copy(role = SandboxTesterRole.entries[it]) }, Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isRu) "Подписан на канал" else "Subscribed", Modifier.weight(1f))
                            Switch(session.isChannelSubscribed, { session = session.copy(isChannelSubscribed = it) })
                        }
                    if (botAccounts.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isRu) "Боты проекта:" else "Project Bots:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            botAccounts.forEach { botAcc ->
                                val msgCountForBot = session.messages.count { it.botId == botAcc.id && !it.isFromUser }
                                val envHint = if (botAcc.roleLabel.contains("TOKEN", ignoreCase = true)) {
                                    " • ${botAcc.roleLabel}"
                                } else ""
                                FilterChip(
                                    selected = session.activeBotId == botAcc.id,
                                    onClick = {
                                        session = session.switchBot(botAcc.id)
                                    },
                                    leadingIcon = { Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = {
                                        Text("${botAcc.name}$envHint ($msgCountForBot)", fontSize = 11.5.sp)
                                    },
                                )
                            }
                        }
                    }

                    // Индивидуальная подмена @username под выбранного бота
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val curBotName = botAccounts.firstOrNull { it.id == session.activeBotId }?.name ?: "Бот"
                        val currentUsernameVal = session.botUsernames[session.activeBotId]
                            ?: session.activeUsernameFor(session.activeBotId)
                        OutlinedTextField(
                            value = currentUsernameVal,
                            onValueChange = { raw ->
                                val clean = raw.removePrefix("@").replace(" ", "")
                                session = session.copy(
                                    botUsernames = session.botUsernames + (session.activeBotId to clean)
                                )
                            },
                            singleLine = true,
                            prefix = { Text("@", fontWeight = FontWeight.Bold) },
                            label = {
                                Text(
                                    if (isRu) "Юзернейм для «$curBotName»" else "Username for $curBotName",
                                    fontSize = 11.sp
                                )
                            },
                            textStyle = MaterialTheme.typography.bodySmall,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    }

                    androidx.compose.animation.AnimatedVisibility(visible = showWebAppPreview) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isRu) "🌐 Веб-панель (Mini App / WebApp)" else "🌐 Web Panel (Mini App)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = webAppHtmlFile?.key ?: "Telegram WebApp",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (webAppHtmlFile != null) {
                                    Text(
                                        text = webAppHtmlFile.value.take(360),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            session = BotSandboxEngine.sendUserText(project, session, "webapp_submit:ok")
                                        },
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Text(if (isRu) "Отправить данные из WebApp" else "Send WebApp Data", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(visible = showDbInspector) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    if (isRu) "Память пользователя: ${session.userVars}" else "User DB: ${session.userVars}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    if (isRu) "Общая БД проекта (Bridge): ${session.sharedVars}" else "Shared DB (Bridge): ${session.sharedVars}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Лента сообщений симулятора Telegram
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (visibleMessages.isEmpty()) {
                        item(key = "no-messages", contentType = "empty") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isRu) "В этом боте пока нет входящих сообщений. Проверьте сценарий или перешлите лид через Бриджер ботов."
                                    else "No messages in this bot chat yet. Trigger a bridge action or send a command.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(visibleMessages, key = { _, m -> m.id }, contentType = { _, m -> m.isFromUser }) { idx, msg ->
                        androidx.compose.runtime.key(msg.id) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.isFromUser) Alignment.End else Alignment.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 14.dp,
                                        topEnd = 14.dp,
                                        bottomStart = if (msg.isFromUser) 14.dp else 4.dp,
                                        bottomEnd = if (msg.isFromUser) 4.dp else 14.dp
                                    ),
                                    color = if (msg.isFromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = if (msg.isFromUser) null else BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.widthIn(max = 310.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!msg.tag.isNullOrBlank()) {
                                            Text(
                                                text = msg.tag,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        // Отображение медиа: Фото, Видео, Голосовое, Видеокружок, Файл
                                        if (msg.mediaKind != SandboxMediaKind.TEXT) {
                                            Surface(
                                                shape = if (msg.mediaKind == SandboxMediaKind.VIDEO_NOTE) CircleShape else RoundedCornerShape(12.dp),
                                                color = if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = if (msg.mediaKind == SandboxMediaKind.VIDEO_NOTE) Modifier.size(92.dp) else Modifier.fillMaxWidth()
                                            ) {
                                                if (msg.mediaKind == SandboxMediaKind.VIDEO_NOTE) {
                                                    Column(
                                                        modifier = Modifier.fillMaxSize(),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(26.dp))
                                                        Text("${msg.durationSec}s", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        val mediaIcon = when (msg.mediaKind) {
                                                            SandboxMediaKind.PHOTO -> Icons.Default.Image
                                                            SandboxMediaKind.VIDEO -> Icons.Default.Movie
                                                            SandboxMediaKind.VOICE -> Icons.Default.Mic
                                                            SandboxMediaKind.DOCUMENT -> Icons.AutoMirrored.Filled.InsertDriveFile
                                                            else -> Icons.Default.AttachFile
                                                        }
                                                        Icon(mediaIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                                                        Text(
                                                            text = msg.mediaTitle.ifBlank { msg.text },
                                                            fontSize = 12.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (editingMessageId == msg.id) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = editingMessageText,
                                                    onValueChange = { editingMessageText = it },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = {
                                                        session = BotSandboxEngine.editMessage(session, msg.id, editingMessageText)
                                                        editingMessageId = null
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = "Save", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = if (msg.isEdited) "${msg.text}  (ред.)" else msg.text,
                                                fontSize = 13.5.sp
                                            )
                                        }

                                        // Действия: редактирование, удаление и просмотр исходного кода сообщения
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Edit",
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        editingMessageId = msg.id
                                                        editingMessageText = msg.text
                                                    },
                                                tint = (if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.65f)
                                            )
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Delete",
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        session = BotSandboxEngine.deleteMessage(session, msg.id)
                                                    },
                                                tint = (if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.65f)
                                            )
                                            if (msg.sourceLocation.isNotBlank()) {
                                                Text(
                                                    text = "</> ${msg.sourceLocation.substringAfterLast('/')}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.clickable {
                                                        expandedCodeMessageId = if (expandedCodeMessageId == msg.id) null else msg.id
                                                    }
                                                )
                                            }
                                        }

                                        if (expandedCodeMessageId == msg.id && msg.sourceSnippet.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = msg.sourceLocation,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = msg.sourceSnippet,
                                                        fontSize = 10.5.sp,
                                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (msg.buttons.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.widthIn(max = 360.dp)
                                    ) {
                                        msg.buttons.forEach { row ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                row.forEach { btn ->
                                                    val btnShape = RoundedCornerShape(12.dp)
                                                    Surface(
                                                        onClick = {
                                                            session = BotSandboxEngine.triggerCallback(project, session, btn)
                                                        },
                                                        shape = btnShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier
                                                            .weight(1f)

                                                    ) {
                                                        Box(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                btn.text,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Быстрые команды + поле ввода сообщения
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickCmds = remember(project.blocks, project.commands) {
                        val set = linkedSetOf("/start")
                        project.commands.filter { it.isEnabled }.forEach {
                            set.add("/${it.command.trimStart('/')}")
                        }
                        project.blocks.forEach {
                            if (it.command.isNotBlank()) set.add("/${it.command.trimStart('/')}")
                        }
                        set.toList()
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickCmds.forEach { cmd ->
                            SuggestionChip(
                                onClick = {
                                    session = BotSandboxEngine.sendUserText(project, session, cmd)
                                },
                                label = { Text(cmd, fontSize = 11.5.sp) },
                            )
                        }
                    }

                    // Полоса прикрепления Фото / Видео / Файла (в т.ч. выбор с Рабочего стола на Desktop)
                    AnimatedVisibility(visible = showMediaAttachBar) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = { recordingKind = SandboxMediaKind.VOICE; showMediaAttachBar = false }) { Icon(Icons.Default.Mic, if (isRu) "Голосовое" else "Voice") }
                            IconButton(onClick = { recordingKind = SandboxMediaKind.VIDEO_NOTE; showMediaAttachBar = false }) { Icon(Icons.Default.RadioButtonChecked, if (isRu) "Кружок" else "Video note") }
                            listOf(
                                Triple(SandboxMediaKind.PHOTO, Icons.Default.Photo, Pair(if (isRu) "Фото" else "Photo", "photo.jpg")),
                                Triple(SandboxMediaKind.VIDEO, Icons.Default.Videocam, Pair(if (isRu) "Видео" else "Video", "video.mp4")),
                                Triple(SandboxMediaKind.DOCUMENT, Icons.Default.Description, Pair(if (isRu) "Файл" else "File", "document.pdf"))
                            ).forEach { (kind, mediaIcon, labelPair) ->
                                val label = labelPair.first
                                val pickMedia = rememberMediaPicker(project.id, includeData = false) { result ->
                                    result.onSuccess { item ->
                                        session = BotSandboxEngine.sendUserMedia(project, session,
                                            mediaKind = kind, mediaTitle = item.displayName, mediaPath = item.relativePath)
                                        showMediaAttachBar = false
                                    }.onFailure { mediaError = it.message }
                                }
                                FilledTonalButton(
                                    onClick = pickMedia,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(mediaIcon, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(label, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    // Индикатор записи голосового или видеокружка
                    AnimatedVisibility(visible = recordingKind != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (recordingKind == SandboxMediaKind.VIDEO_NOTE) Icons.Default.Videocam else Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (recordingKind == SandboxMediaKind.VIDEO_NOTE) {
                                            "Запись кружка: 0:${recordingSeconds.toString().padStart(2, '0')}"
                                        } else {
                                            "Запись голосового: 0:${recordingSeconds.toString().padStart(2, '0')}"
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { recordingKind = null }) {
                                        Text(if (isRu) "Отмена" else "Cancel", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            val kind = recordingKind ?: SandboxMediaKind.VOICE
                                            val dur = recordingSeconds.coerceAtLeast(1)
                                            recordingKind = null
                                            session = BotSandboxEngine.sendUserMedia(
                                                project = project,
                                                session = session,
                                                mediaKind = kind,
                                                mediaTitle = if (kind == SandboxMediaKind.VIDEO_NOTE) "video_note.mp4" else "voice.ogg",
                                                durationSec = dur
                                            )
                                        },
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Text(if (isRu) "Отправить" else "Send", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { showMediaAttachBar = !showMediaAttachBar },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = "Attach",
                                tint = if (showMediaAttachBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = inputText, onValueChange = { inputText = it },
                            placeholder = { Text(if (isRu) "Сообщение" else "Message", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendText() }),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f)
                        )
                        StudioIconButton(onClick = ::sendText, icon = Icons.AutoMirrored.Filled.Send,
                            variant = BotButtonVariant.Filled, enabled = inputText.isNotBlank(),
                            contentDescription = if (isRu) "Отправить" else "Send")
                    }
                }
            }
                }
            }
        }

    // Окно имитации оплаты Telegram Stars
    session.pendingInvoice?.let { inv ->
        AlertDialog(
            onDismissRequest = { session = session.copy(pendingInvoice = null) },
            icon = { Icon(Icons.Default.Stars, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(if (isRu) "Оплата Telegram Stars (Тест)" else "Telegram Stars Checkout") },
            text = {
                Text(
                    if (isRu) "Товар: «${inv.title}»\nК оплате: ${inv.starsAmount} ★\nВ песочнице списание реальных звёзд не происходит."
                    else "Item: '${inv.title}'\nAmount: ${inv.starsAmount} ★\nSimulated checkout — zero real Stars charged."
                )
            },
            confirmButton = {
                Button(onClick = {
                    session = BotSandboxEngine.confirmPendingStarsPayment(project, session)
                }) {
                    Text(if (isRu) "Оплатить ${inv.starsAmount} ★" else "Pay ${inv.starsAmount} ★")
                }
            },
            dismissButton = {
                TextButton(onClick = { session = session.copy(pendingInvoice = null) }) {
                    Text(if (isRu) "Отмена" else "Cancel")
                }
            }
        )
    }
    mediaError?.let { error ->
        AlertDialog(onDismissRequest = { mediaError = null }, text = { Text(error) }, confirmButton = {
            TextButton(onClick = { mediaError = null }) { Text("OK") }
        })
    }
}
