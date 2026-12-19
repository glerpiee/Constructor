package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.PluginDefinition
import com.bot.telegram.constructor.ui.theme.LocalCompactWindow
import com.bot.telegram.constructor.ui.components.BotLogo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatNavigation(
    ai: AssistantController,
    ru: Boolean,
    projects: List<BotProject>,
    bound: BotProject?,
    modifier: Modifier = Modifier,
    content: @Composable (wide: Boolean, historyVisible: Boolean, toggleHistory: () -> Unit) -> Unit,
) {
    val reduced = com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion.current
    var deletion by remember { mutableStateOf<Conversation?>(null) }
    var wideExpanded by rememberSaveable { mutableStateOf(true) }
    BoxWithConstraints(modifier.onPreviewKeyEvent { key ->
        when {
            key.type != KeyEventType.KeyDown -> false
            key.key == Key.Escape && ai.history -> { ai.history = false; true }
            key.key == Key.N && (key.isCtrlPressed || key.isMetaPressed) && !ai.disabled -> {
                ai.newChat(project = bound)
                true
            }
            else -> false
        }
    }) {
        val wide = maxWidth >= 840.dp && bound == null
        val historyVisible = if (wide) wideExpanded else ai.history
        val toggleHistory: () -> Unit = {
            if (wide) wideExpanded = !wideExpanded else ai.history = !ai.history
        }
        val history: @Composable (Boolean) -> Unit = { closeAfterSelect ->
            ChatHistory(ai, ru, projects, bound, wide, closeAfterSelect, onClose = {
                if (wide) wideExpanded = false else ai.history = false
            }) { deletion = it }
        }
        val historyWidth = (maxWidth * .24f).coerceIn(240.dp, 296.dp)
        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = wide && wideExpanded,
                enter = if (reduced) androidx.compose.animation.EnterTransition.None else expandHorizontally() + fadeIn(),
                exit = if (reduced) androidx.compose.animation.ExitTransition.None else shrinkHorizontally() + fadeOut(),
            ) {
                Surface(
                    modifier = Modifier.width(historyWidth).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    content = { history(false) },
                )
            }
            Box(Modifier.weight(1f)) { content(wide, historyVisible, toggleHistory) }
        }
        if (!wide && ai.history) {
            if (LocalCompactWindow.current) {
                ModalBottomSheet(
                    onDismissRequest = { ai.history = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    modifier = Modifier.statusBarsPadding().testTag("history-sheet"),
                ) {
                    Box(Modifier.fillMaxHeight(.90f).navigationBarsPadding().imePadding()) { history(true) }
                }
            } else {
                BasicAlertDialog(onDismissRequest = { ai.history = false }) {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Box(Modifier.fillMaxHeight(.85f).padding(12.dp)) { history(true) }
                    }
                }
            }
        }
    }
    deletion?.let { item ->
        AlertDialog(onDismissRequest = { deletion = null },
            title = { Text(if (ru) "Удалить переписку?" else "Delete conversation?") },
            text = { Text(item.title) },
            confirmButton = {
                TextButton({ ai.delete(item, bound); deletion = null }, enabled = !ai.disabled) {
                    Text(if (ru) "Удалить" else "Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ deletion = null }) { Text(if (ru) "Отмена" else "Cancel") } })
    }
}

@Composable
private fun ChatHistory(
    ai: AssistantController, ru: Boolean, projects: List<BotProject>, bound: BotProject?,
    wide: Boolean, closeAfterSelect: Boolean, onClose: () -> Unit, delete: (Conversation) -> Unit,
) {
    val (pinned, recent) = remember(ai.library.conversations, bound?.id) {
        ai.library.conversations.filter { bound == null || bound.id == it.projectId }
            .sortedByDescending { it.modified }.partition { it.pinned }
    }
    val cs = MaterialTheme.colorScheme
    val newTitle = if (ru) "Новый чат" else "New chat"
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotLogo(Modifier.size(28.dp, 22.dp))
            Text("Constructor AI", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ ai.newChat(project = bound) }, enabled = !ai.disabled, modifier = Modifier.testTag("new-conversation")) {
                Icon(Icons.Default.EditNote, null)
                Spacer(Modifier.width(10.dp))
                Text(newTitle, style = MaterialTheme.typography.titleMedium)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            fun heading(title: String) = item(key = "section-$title", contentType = "heading") {
                Text(title, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp),
                    color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
            fun threads(records: List<Conversation>) = items(records, key = { "chat-${it.id}" }, contentType = { "thread" }) { record ->
                var menu by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NavigationDrawerItem(modifier = Modifier.weight(1f), selected = record.id == ai.chat.id,
                        label = { Text(record.title.ifBlank { newTitle }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = { ai.activate(record) })
                    Box {
                        IconButton({ menu = true }, enabled = !ai.disabled) {
                            Icon(Icons.Default.MoreVert, if (ru) "Действия с чатом" else "Chat actions")
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(if (record.pinned) (if (ru) "Открепить" else "Unpin")
                                else (if (ru) "Закрепить" else "Pin")) }, leadingIcon = { Icon(Icons.Default.PushPin, null) },
                                onClick = { menu = false; ai.togglePin(record.id) })
                            DropdownMenuItem(text = { Text(if (ru) "Удалить" else "Delete", color = cs.error) },
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, null) }, onClick = { menu = false; delete(record) })
                        }
                    }
                }
            }
            if (pinned.isNotEmpty()) {
                heading(if (ru) "Закреплённые" else "Pinned")
                threads(pinned)
            }
            heading(if (ru) "Проекты" else "Projects")
            if (projects.isEmpty()) item(contentType = "empty") { Text(if (ru) "Нет проектов" else "No projects", Modifier.padding(16.dp), color = cs.onSurfaceVariant) }
            items(projects, key = { "bot-${it.id}" }, contentType = { "project" }) { project ->
                NavigationDrawerItem(selected = ai.chat.projectId == project.id,
                    icon = { Icon(Icons.Default.FolderOpen, null) },
                    label = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        if (!ai.disabled) {
                            ai.newChat(AssistantTask.EDIT, project)
                            if (closeAfterSelect) onClose()
                        }
                    })
            }
            heading(if (ru) "Недавние" else "Recent")
            if (recent.isEmpty()) item(contentType = "empty") { Text(if (ru) "Нет недавних чатов" else "No recent chats", Modifier.padding(16.dp), color = cs.onSurfaceVariant) }
            threads(recent)
        }
    }
}

@Composable
fun EditorAssistantPanel(
    ai: AssistantController,
    project: BotProject,
    ru: Boolean,
    pick: () -> Unit,
    save: suspend (BotProject) -> Unit,
    install: suspend (PluginDefinition) -> Unit,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val title = if (ru) "Нейросеть" else "AI assistant"
    val reduced = com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion.current
    AnimatedVisibility(
        visible = ai.editorPanel,
        enter = if (reduced) androidx.compose.animation.EnterTransition.None else fadeIn() +
            androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.spring(.88f, 520f)) { it / 5 },
        exit = if (reduced) androidx.compose.animation.ExitTransition.None else fadeOut() +
            androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.spring(1f, 690f)) { it / 5 },
    ) {
    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.CenterEnd) {
        val margin = if (maxWidth < 620.dp) 0.dp else 12.dp
        Box(Modifier.matchParentSize().background(cs.scrim.copy(alpha = .24f)).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = dismiss,
        ))
        Surface(
            modifier = Modifier.padding(margin).widthIn(max = 552.dp).fillMaxSize().semantics { paneTitle = title }
                .testTag("editor-assistant").onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && it.key == Key.Escape && !ai.history && !ai.settings) { dismiss(); true } else false
                },
            shape = if (margin == 0.dp) androidx.compose.ui.graphics.RectangleShape else MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant),
        ) {
            ChatScreen(ai, listOf(project), ru, pick, {}, save, install,
                installed = { ai.notice = if (ru) "Плагин добавлен" else "Plugin added" },
                bound = project, close = dismiss)
        }
    }
    }
}
