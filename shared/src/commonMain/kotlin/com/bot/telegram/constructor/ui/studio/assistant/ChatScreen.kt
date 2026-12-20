package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.ui.components.ConstructorMark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.BotLogo
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.components.MarkdownText
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import kotlinx.coroutines.delay

@Composable
fun ChatScreen(
    ai: AssistantController, projects: List<BotProject>, ru: Boolean, pick: () -> Unit,
    open: (BotProject) -> Unit, save: suspend (BotProject) -> Unit,
    install: suspend (PluginDefinition) -> Unit, installed: () -> Unit,
    modifier: Modifier = Modifier,
    bound: BotProject? = null,
    close: (() -> Unit)? = null,
) {
    fun l(r:String,e:String)=if(ru) r else e
    val cs = MaterialTheme.colorScheme
    val project = bound ?: projects.firstOrNull { it.id == ai.chat.projectId }
    val list = rememberLazyListState()
    val reduced = LocalReduceMotion.current
    var showProjects by remember { mutableStateOf(false) }
    var plainText by remember { mutableStateOf(false) }
    var seen by remember(ai.chat.id) { mutableStateOf(ai.chat.turns.lastOrNull()?.id) }
    var entering by remember(ai.chat.id) { mutableStateOf<String?>(null) }
    val newest = ai.chat.turns.lastOrNull()
    LaunchedEffect(ai.chat.id, newest?.id, reduced) {
        entering = newest?.id?.takeIf { !reduced && it != seen && (ai.sending || !newest.user) }
        seen = newest?.id
        if (entering != null) {
            delay(550)
            entering = null
        }
    }
    val focus = LocalFocusManager.current
    val profile = ai.profile
    val isBlank = ai.chat.turns.isEmpty()
    val task = ai.chat.task
    LaunchedEffect(project?.id) { ai.findUndo(project) }
    LaunchedEffect(ai.chat.id, newest?.id, ai.sending) {
        if (!isBlank) {
            // Keep the reading position if the user scrolled up while waiting.
            if (entering != null && newest?.user == false && list.canScrollForward &&
                (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) < ai.chat.turns.lastIndex - 1) return@LaunchedEffect
            val last = ai.chat.turns.lastIndex + if (ai.sending) 1 else 0
            if (reduced || last < 2) list.scrollToItem(last) else list.animateScrollToItem(last)
        }
    }
    fun submit() {
        if (ai.sending) ai.cancel() else if (profile == null || ai.locked) ai.settings = true
        else { if(!ai.desktop) focus.clearFocus(); ai.send(project,ru) }
    }
    ChatNavigation(ai, ru, projects, bound, modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) { wide, historyVisible, toggleHistory ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val short = maxHeight < 360.dp
            val modelHeight = (maxHeight - if (short) 168.dp else 236.dp).coerceIn(116.dp, 432.dp)
            Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 20.dp else 8.dp,
                vertical = if (short) 0.dp else 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 52.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { focus.clearFocus(); ai.settings = false; toggleHistory() },
                        modifier = Modifier.testTag("open-history"),
                    ) {
                        Icon(
                            if (historyVisible) Icons.AutoMirrored.Filled.MenuOpen else Icons.Default.Menu,
                            l("Показать или скрыть историю и проекты", "Show or hide history and projects"),
                        )
                    }
                    TaskMenu(ai, ru, bound, project, Modifier.weight(1f)) { showProjects = true }
                    if (!wide) {
                        IconButton({ ai.newChat(project = bound) }, enabled = !ai.disabled) {
                            Icon(Icons.Default.EditNote, l("Новый чат", "New chat"))
                        }
                    }
                    BotActionMenu(l("Меню чата","Chat menu")) { close ->
                        BotActionMenuItem(l("Модели и агенты","Models and agents"),Icons.Default.Tune) {close();ai.settings=true}
                        BotActionMenuItem(if (ai.chat.omitHistory) l("Включить историю в запрос", "Include chat history")
                            else l("Не отправлять историю", "Exclude chat history"), Icons.Default.History) { close(); ai.toggleContext() }
                        BotActionMenuItem(if (plainText) l("Показать Markdown", "Render Markdown")
                            else l("Простой текст", "Plain text"), Icons.Default.TextFields) { close(); plainText = !plainText }
                        if (bound == null && project!=null) BotActionMenuItem(l("Открыть редактор","Open editor"),Icons.Default.AccountTree) {close();open(project)}
                        if (project!=null && ai.undo?.id==project.id) BotActionMenuItem(l("Отменить правки ИИ","Undo AI edits"),Icons.AutoMirrored.Filled.Undo) {close();ai.confirmUndo=true}
                    }
                    if (close != null) IconButton(close) { Icon(Icons.Default.Close, l("Закрыть панель", "Close panel")) }
                }
                if (ai.loading) com.bot.telegram.constructor.ui.components.motion.Working(if (ru) "Загрузка чатов" else "Loading chats")
                if (project != null && !short) Row(Modifier.padding(vertical = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (bound == null) AssistChip(onClick = { showProjects = true },
                        label = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(ConstructorMark, null, Modifier.size(18.dp)) })
                    else Text(project.name, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
                Column(Modifier.widthIn(max = 744.dp).fillMaxSize().padding(bottom = if (short) 0.dp else 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isBlank) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().testTag("empty-chat"), contentAlignment = Alignment.Center) {
                            val availableHeight = maxHeight
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (availableHeight >= 122.dp) BotLogo(if (wide) Modifier.size(108.dp, 85.dp) else Modifier.size(86.dp, 68.dp))
                                if (availableHeight >= 38.dp) Text(l("Что будем создавать?", "What shall we create?"),
                                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
                            items(ai.chat.turns, key = { it.id }, contentType = { it.user }) { msg ->
                                Column(Modifier.fillMaxWidth(),horizontalAlignment=if(msg.user) Alignment.End else Alignment.Start) {
                                    val bubble: @Composable () -> Unit = {
                                        Surface(Modifier.widthIn(max = if (msg.user) 600.dp else 764.dp).wrapContentHeight(), shape=MaterialTheme.shapes.large,
                                            color=if(msg.user) cs.primaryContainer else cs.surfaceContainer,contentColor=if(msg.user) cs.onPrimaryContainer else cs.onSurface) {
                                            Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                                if(!msg.user) Text(msg.provider,style=MaterialTheme.typography.labelMedium,color=cs.primary)
                                                if(msg.attachments.isNotEmpty()) Text(msg.attachments.joinToString(" · "),style=MaterialTheme.typography.labelMedium)
                                                SelectionContainer {
                                                    if (plainText) Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                                    else MarkdownText(msg.text, style = MaterialTheme.typography.bodyMedium)
                                                }
                                                if (msg.user && msg.attachments.isEmpty() && ai.draft.isEmpty() && !ai.disabled) {
                                                    TextButton({ ai.draft = msg.text }) { Text(l("В черновик", "Reuse message")) }
                                                }
                                                if (msg.review!=null) {
                                                    if(msg.applied) Text(l("Изменения сохранены","Changes saved"), style=MaterialTheme.typography.labelLarge,color=cs.primary)
                                                    else BotButton({ai.inspect(msg,project)},enabled=!ai.disabled,variant=BotButtonVariant.Tonal) {Text(l("Посмотреть изменения","Review changes"))}
                                                }
                                            }
                                        }
                                    }
                                    if (msg.user) SendPopIn(animate = msg.id == entering) { bubble() }
                                    else ReplyReveal(animate = msg.id == entering) { bubble() }
                                }
                            }
                            if (ai.sending) item(key = "pending", contentType = "pending") {
                                ChatProgressCard(ru = ru, onDiscuss = {
                                    ai.cancel()
                                    ai.draft = l("Давай обсудим: ", "Let's discuss: ") + ai.chat.turns.lastOrNull()?.text.orEmpty()
                                })
                            }
                        }
                    }
                    val banner = ai.statusBanner ?: ai.notice
                    banner?.let { error ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = if (ai.statusBanner != null) cs.errorContainer else Color.Transparent,
                            contentColor = if (ai.statusBanner != null) cs.onErrorContainer else cs.error,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (ai.statusBanner != null) {
                                    IconButton({ ai.send(project, ru) }, enabled = !ai.disabled && ai.draft.isNotBlank()) {
                                        Icon(Icons.Default.Refresh, l("Повторить отправку", "Retry"))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                }
                                Text(error, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                IconButton({ ai.notice = null; ai.statusBanner = null }) {
                                    Icon(Icons.Default.Close, l("Закрыть", "Dismiss"), Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Column(Modifier.widthIn(max = 660.dp).fillMaxWidth()) {
                        if (ai.chat.omitHistory) Text(l("История не отправляется", "History excluded"),
                            style = MaterialTheme.typography.labelMedium, color = cs.primary)
                        ModelSettings(ai, ru, modelHeight)
                        ChatComposer(ai, ru, short, !showProjects, pick, ::submit)
                    }
                }
            }
        }
    }
    if(showProjects && bound == null) StudioSheet(l("Проект для чата","Chat project"),ru,{showProjects=false}) {
        LazyColumn(Modifier.weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            item { SheetRow(l("Без проекта","No project"),icon=Icons.Default.ChatBubbleOutline,selected=project==null){ ai.selectTask(AssistantTask.ASK,null);showProjects=false } }
            items(projects, key = { it.id }, contentType = { "bot" }) { p -> SheetRow(p.name,p.language.title, ConstructorMark,p.id==project?.id) {
                ai.selectTask(if(task==AssistantTask.BUILD || task==AssistantTask.GRAPH) task else AssistantTask.EDIT,p.id);showProjects=false
            } }
        }
        Text(l("В запрос войдут выбранные блоки и исходники. Проверьте их на личные данные перед отправкой.","Requests include the selected project's nodes and sources. Check them for personal data before sending."),style=MaterialTheme.typography.bodySmall,color=cs.onSurfaceVariant)
    }
    ai.review?.let { change -> ProposalReview(change,ru,ai.busy,{if(!ai.busy) ai.review=null}) {ai.apply(project,save,install,open,installed)} }
    if(ai.confirmUndo) AlertDialog(onDismissRequest={ai.confirmUndo=false},title={Text(l("Восстановить проект?","Restore project?"))},
        text={Text(l("Вернётся версия до последнего изменения ИИ. Более поздние правки будут заменены.","Restores the version before the last AI edit and replaces later edits."))},
        confirmButton={TextButton({ai.restore(save,open)}) {Text(l("Восстановить","Restore"))}}, dismissButton={TextButton({ai.confirmUndo=false}){Text(l("Отмена","Cancel"))}})
}

@Composable
private fun TaskMenu(
    ai: AssistantController,
    ru: Boolean,
    bound: BotProject?,
    project: BotProject?,
    modifier: Modifier = Modifier,
    chooseProject: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box(modifier) {
        TextButton(
            onClick = { focus.clearFocus(); expanded = true }, enabled = !ai.disabled,
            modifier = Modifier.testTag("task-menu").semantics { selected = expanded },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Text(ai.chat.task.title(ru), Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded, { expanded = false }) {
            AssistantTask.entries.forEach { mode ->
                if (bound != null && mode in listOf(AssistantTask.PYTHON, AssistantTask.CPP, AssistantTask.IMPORT)) return@forEach
                DropdownMenuItem(
                    text = { Text(mode.title(ru)) },
                    leadingIcon = { Icon(mode.icon(), null) },
                    trailingIcon = { if (ai.chat.task == mode) Icon(Icons.Default.Check, null) },
                    onClick = {
                        expanded = false
                        ai.selectTask(mode)
                        if (project == null && mode in listOf(AssistantTask.GRAPH, AssistantTask.EDIT, AssistantTask.BUILD)) chooseProject()
                    },
                )
            }
            if (bound == null) {
                HorizontalDivider()
                BotActionMenuItem(if (ru) "Выбрать бота" else "Choose bot", ConstructorMark) {
                    expanded = false
                    chooseProject()
                }
            }
        }
    }
}

internal fun AssistantTask.icon(): ImageVector = when(this) {
    AssistantTask.PYTHON -> Icons.Default.Code
    AssistantTask.CPP -> Icons.Default.DataObject
    AssistantTask.IMPORT -> Icons.Default.UploadFile
    AssistantTask.PLUGIN -> Icons.Default.Extension
    AssistantTask.ASK -> Icons.Default.Forum
    AssistantTask.GRAPH -> Icons.Default.AccountTree
    AssistantTask.EDIT -> Icons.Default.Edit
    AssistantTask.BUILD -> Icons.Default.Build
}
