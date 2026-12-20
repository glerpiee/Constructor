package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.ui.components.motion.Operations
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import com.bot.telegram.constructor.ui.components.motion.ExpandableSection
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.components.BotLogo
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.dashboard.StudioHeader
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.*
import com.bot.telegram.constructor.editing.SourceDiff
import com.bot.telegram.constructor.ui.components.BotEditorFiles
import com.bot.telegram.constructor.ui.studio.assistant.*
import com.bot.telegram.constructor.ui.theme.LocalIsDarkTheme
import com.bot.telegram.constructor.validator.ProjectSecurityValidator
import com.bot.telegram.constructor.validator.ProjectValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SourceEditor(
    project: BotProject, ru: Boolean, onSave: suspend (BotProject) -> Unit, onBack: () -> Unit,
    systemBack: @Composable (action: () -> Unit) -> Unit = {},
    picker: @Composable (receive: (String, ByteArray) -> Unit, failure: (String) -> Unit) -> (() -> Unit)
) {
    BotEditorFiles(project, ru, onBack) { files ->
        val session = remember(project.id, files) { SourceSession(project, files) }
        SourceWorkspace(session, ru, onSave, onBack, systemBack, picker)
    }
}

private enum class ExitDestination { BACK, ASSISTANT, STAY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceWorkspace(
    session: SourceSession, ru: Boolean, onSave: suspend (BotProject) -> Unit, onBack: () -> Unit,
    systemBack: @Composable (action: () -> Unit) -> Unit,
    picker: @Composable (receive: (String, ByteArray) -> Unit, failure: (String) -> Unit) -> (() -> Unit)
) {
    val openChat = LocalOpenAssistant.current
    val project = session.project
    val buffer = session.active
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val panes = remember(session) { mutableMapOf<String, SourcePane>() }
    val active = remember(session, session.name) { panes.getOrPut(session.name) { SourcePane() } }
    val focus = active.focus
    val vertical = active.vertical
    val horizontal = active.horizontal
    val lineHeight = with(LocalDensity.current) { 21.sp.toPx() }
    val paths by remember(session) { derivedStateOf { session.files } }
    val dirty by remember(session) { derivedStateOf { session.dirty } }
    var saving by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<ExitDestination?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<Pair<String,String>?>(null) }
    var creating by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    var snippets by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf(false) }
    val pick = picker({ name, bytes ->
        runCatching { session.add(name,bytes) }.fold({ message = if (ru) "Добавлен файл $name" else "Added $name" }, { message = it.message })
    }, { message = it })
    val dark = LocalIsDarkTheme.current
    fun leave(next: ExitDestination, current: BotProject = project) {
        when (next) {
            ExitDestination.ASSISTANT -> openChat(current, AssistantTask.EDIT)
            ExitDestination.BACK -> onBack()
            ExitDestination.STAY -> message = if (ru) "Сохранено" else "Saved"
        }
    }
    fun confirm(next: ExitDestination) {
        if (!saving) { if (dirty) prompt = next else leave(next) }
    }
    fun save(next: ExitDestination) {
        if (saving) return
        if (!dirty) { leave(next); return }
        saving = true
        val updated = project.copy(hasCustomCode=true, customFiles=session.snapshot())
        scope.launch {
            try {
                val check = ProjectSecurityValidator.validateProjectFiles(updated.customFiles)
                require(check.isAllowed) { check.errorMessage.orEmpty() }
                Operations.track(if (ru) "Сохранение кода" else "Save source") { onSave(updated) }
                session.markSaved(updated)
                leave(next,updated)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: if (ru) "Не удалось сохранить проект" else "Could not save project" }
            finally { saving = false }
        }
    }
    fun back() { when { search -> search = false; snippets -> snippets = false; else -> confirm(ExitDestination.BACK) } }
    systemBack(::back)
    fun match(previous: Boolean = false) {
        missing = !buffer.find(query,previous)
        if (!missing) {
            val line = buffer.value.text.take(buffer.value.selection.min).count { it == '\n' }
            scope.launch { vertical.scrollTo(((line - 3).coerceAtLeast(0) * lineHeight).toInt()); horizontal.scrollTo(0) }
            focus.requestFocus()
        }
    }
    fun diff() {
        val now = session.snapshot()
        val old = session.originals
        scope.launch {
            val text = withContext(Dispatchers.Default) {
                now.filter { (name, text) -> old[name] != text }.map { (name, text) ->
                    if (text.startsWith("data:base64,")) "+ $name" else SourceDiff.buildUnifiedDiff(name,old[name].orEmpty(), text)
                }.joinToString("\n")
            }
            report = (if (ru) "Изменения" else "Changes") to text.ifBlank { if (ru) "Изменений нет" else "No changes" }
        }
    }
    fun checkProject() {
        val current = if (dirty) project.copy(hasCustomCode=true,customFiles=session.snapshot()) else project
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) { ProjectValidator.validate(current,ru) }
                report = (if (ru) "Проверка проекта" else "Project check") to result.issues.joinToString("\n\n") { it.title + "\n" + it.description }
                    .ifEmpty { if (ru) "Замечаний нет" else "No issues found" }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "Ошибка проверки" }
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding().onPreviewKeyEvent { event ->
            val ctrl = event.isCtrlPressed || event.isMetaPressed
            when {
                event.type != KeyEventType.KeyDown || saving -> false
                event.key == Key.Escape -> { back(); true }
                ctrl && event.key == Key.S -> { save(ExitDestination.STAY); true }
                ctrl && event.key == Key.F -> { search = true; true }
                ctrl && event.key == Key.Z -> { if (event.isShiftPressed) buffer.redo() else buffer.undo(); true }
                ctrl && event.key == Key.Y -> { buffer.redo(); true }
                else -> false
            }
        },
        topBar = {
            TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotLogo(Modifier.size(24.dp, 19.dp))
                    Column(Modifier.weight(1f)) {
                    Text(project.name, style=MaterialTheme.typography.titleMedium, maxLines=1, overflow=TextOverflow.Ellipsis)
                    Text(project.language.title + if (dirty) (if (ru) "  ·  Изменён" else "  ·  Edited") else (if (ru) "  ·  Код" else "  ·  Code"),
                        style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                } } },
                navigationIcon = {
                    val backText = if (ru) "Назад" else "Back"
                    BotTooltip(backText) {
                        IconButton(::back, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, backText)
                        }
                    }
                },
                actions = {
                    StudioIconButton({ confirm(ExitDestination.ASSISTANT) }, Icons.Default.ChatBubbleOutline, enabled = !saving, size = 42.dp, contentDescription = if (ru) "Обсудить код с ИИ" else "Ask AI")
                    StudioIconButton({ save(ExitDestination.STAY) }, Icons.Default.Save, enabled = dirty && !saving, size = 42.dp,
                        variant = BotButtonVariant.Filled, contentDescription = if (ru) "Сохранить" else "Save",
                        tooltip = if (ru) "Сохранить (Ctrl+S)" else "Save (Ctrl+S)")
                    BotActionMenu(if (ru) "Инструменты" else "Tools", Modifier.padding(end = 10.dp)) { close ->
                        BotActionMenuItem(if (ru) "Новый файл" else "New file", Icons.AutoMirrored.Filled.NoteAdd) { close(); creating = true }
                        BotActionMenuItem(if (ru) "Добавить файл" else "Add file", Icons.Default.AttachFile) { close(); pick() }
                        BotActionMenuItem(if (ru) "Сравнить изменения" else "Review changes", Icons.Default.Difference) { close(); diff() }
                        BotActionMenuItem(if (ru) "Проверить проект" else "Check project", Icons.Default.CheckCircleOutline) { close(); checkProject() }
                        BotActionMenuItem(if (ru) "Скопировать код" else "Copy source", Icons.Default.ContentCopy) {
                            close(); clipboard.setText(AnnotatedString(buffer.value.text)); message = if (ru) "Скопировано" else "Copied"
                        }
                    }
                }, colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent)
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal=12.dp).fillMaxSize()) {
            PrimaryScrollableTabRow(
                selectedTabIndex = paths.indexOf(session.name).coerceAtLeast(0), edgePadding = 0.dp,
                containerColor = colors.surface, modifier = Modifier.testTag("source-tabs"),
            ) {
                paths.forEach { path ->
                    key(path) {
                        val changed = session.buffers[path]?.value?.text != session.originals[path]
                        Tab(
                            selected = path == session.name, onClick = { session.select(path) },
                            text = {
                                Text((if (changed) "• " else "") + path, Modifier.widthIn(max = 240.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace)
                            },
                        )
                    }
                }
            }
            ExpandableSection(search) {
                val searchFocus = remember { FocusRequester() }
                LaunchedEffect(search) { if (search) searchFocus.requestFocus() }
                Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.padding(top=8.dp)) {
                    OutlinedTextField(query,{ query=it; missing=false },Modifier.weight(1f).focusRequester(searchFocus),
                        singleLine=true, isError=missing,placeholder={ Text(if(ru) "Найти" else "Find") },
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                        keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={ match() }))
                    IconButton({ match(true) }) { Icon(Icons.Default.KeyboardArrowUp,if(ru) "Назад" else "Previous") }
                    IconButton({ match() }) { Icon(Icons.Default.KeyboardArrowDown,if(ru) "Вперёд" else "Next") }
                    IconButton({ search=false }) { Icon(Icons.Default.Close,if(ru) "Закрыть" else "Close") }
                }
            }
            message?.let { text -> Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(text,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                IconButton({ message=null }) { Icon(Icons.Default.Close,if(ru) "Скрыть" else "Dismiss") }
            } }
            if (saving) com.bot.telegram.constructor.ui.components.motion.Working(if (ru) "Сохранение" else "Saving")
            MaterialTabContent(session.name, Modifier.weight(1f).fillMaxWidth()) { path ->
                SourceDocument(path, session.buffers.getValue(path), panes.getValue(path), saving || session.name != path, dark)
            }
            SourceTools(buffer,ru,project.language,snippets,{ snippets=!snippets },{ search=!search },{ focus.requestFocus() })
        }
    }
    prompt?.let { next ->
        AlertDialog(onDismissRequest={ prompt=null }, title={ Text(if(ru) "Сохранить правки?" else "Save changes?") },
            text={ Text(when {
                !project.hasCustomCode && ru -> "После сохранения бот будет запускаться из ваших файлов. Дальнейшие изменения графа не заменят этот код."
                !project.hasCustomCode -> "The bot will run from your files. Graph changes will no longer replace this code."
                ru -> "В проекте есть несохранённые изменения."
                else -> "This project has unsaved edits."
            }) },
            confirmButton={ TextButton({ prompt=null; save(next) }) { Text(if(ru) "Сохранить" else "Save") } },
            dismissButton={ TextButton({ prompt=null; leave(next) }) { Text(if(ru) "Без сохранения" else "Discard") } })
    }
    report?.let { (title, text) ->
        AlertDialog(onDismissRequest={report=null},title={Text(title)},text={ SelectionContainer {
            Text(text,Modifier.verticalScroll(rememberScrollState()),fontFamily=FontFamily.Monospace,fontSize=12.sp,lineHeight=18.sp)
        } }, confirmButton={ TextButton({report=null}) { Text(if(ru) "Закрыть" else "Close") } })
    }
    if (creating) {
        var path by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest={creating=false}, title={Text(if (ru) "Новый файл" else "New file")}, text={
            OutlinedTextField(path,{ path=it; error=null },singleLine=true, label={Text(if(ru) "Путь в проекте" else "Path in project")},
                placeholder={Text(if(project.language==BotLanguage.CPP) "include/menu.hpp" else "handlers/menu.py")},
                isError=error!=null, supportingText={error?.let { Text(it) }})
        }, confirmButton={ TextButton({
            runCatching { session.add(path.trim(), byteArrayOf()) }.onSuccess { creating=false }.onFailure { error=it.message }
        },enabled=path.isNotBlank()) { Text(if(ru) "Создать" else "Create") } },
            dismissButton={TextButton({creating=false}) {Text(if(ru) "Отмена" else "Cancel")} })
    }
}

private class SourcePane {
    val focus = FocusRequester()
    val vertical = ScrollState(0)
    val horizontal = ScrollState(0)
}

@Composable
private fun SourceDocument(path: String, buffer: SourceBuffer, pane: SourcePane, readOnly: Boolean, dark: Boolean) {
    val colors = MaterialTheme.colorScheme
    val syntax = remember(path, dark) {
        when (path.substringAfterLast('.').lowercase()) {
            "py", "pyi" -> CodeColors(BotLanguage.PYTHON, dark)
            "cpp", "hpp", "c", "h", "cc", "cxx" -> CodeColors(BotLanguage.CPP, dark)
            else -> VisualTransformation.None
        }
    }
    val lineCount = remember(buffer.value.text) { 1 + buffer.value.text.count { it == '\n' } }
    val lineNumbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 21.sp, color = colors.onSurface)
    Row(Modifier.padding(top = 10.dp).fillMaxSize().clip(MaterialTheme.shapes.medium)
        .background(colors.surfaceContainerLow).verticalScroll(pane.vertical).padding(vertical = 12.dp)) {
        Text(lineNumbers, style = style.copy(color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End),
            modifier = Modifier.padding(horizontal = 10.dp))
        Box(Modifier.weight(1f).padding(end = 10.dp).horizontalScroll(pane.horizontal).pointerHoverIcon(PointerIcon.Text)) {
            BasicTextField(
                value = buffer.value, onValueChange = buffer::edit, textStyle = style, readOnly = readOnly,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                modifier = Modifier.widthIn(min = 230.dp).focusRequester(pane.focus).testTag("source-$path").onPreviewKeyEvent {
                    if (!readOnly && it.type == KeyEventType.KeyDown && it.key == Key.Tab && !it.isShiftPressed && !it.isCtrlPressed) {
                        buffer.insert("    ")
                        true
                    } else false
                }, cursorBrush = SolidColor(colors.primary), visualTransformation = syntax,
            )
        }
    }
}

@Composable
private fun SourceTools(buffer: SourceBuffer, ru: Boolean, language: BotLanguage, expanded: Boolean,
                        toggle: () -> Unit, find: () -> Unit, focus: () -> Unit) {
    fun add(item: String) { buffer.insert(item); focus() }
    @Composable fun key(label: String, item: String = label) {
        AssistChip(onClick = { add(item) }, label = {
            Text(label, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        })
    }
    ExpandableSection(expanded) {
        val snippets = if (language == BotLanguage.PYTHON) listOf("async def ", "await ", "import ", "def ", "return ", "class ", "if ", "else:", "from ", "print()", "try:", "except ")
            else listOf("#include ","std::", "int ","auto ","const ","return ", "void ", "std::string ","if ()", "else ","for ()")
        Row(Modifier.padding(top=6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            snippets.forEach { key(it) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        StudioIconButton(buffer::undo, Icons.AutoMirrored.Filled.Undo,enabled=buffer.canUndo,size=40.dp,contentDescription=if(ru) "Отменить" else "Undo")
        StudioIconButton(buffer::redo, Icons.AutoMirrored.Filled.Redo,enabled=buffer.canRedo,size=40.dp,contentDescription=if(ru) "Повторить" else "Redo")
        StudioIconButton(find, Icons.Default.Search,size=40.dp,contentDescription=if(ru) "Поиск" else "Search")
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            key("Tab", "    ")
            listOf(":","(",")","=","\"","'","[","]","{","}",";","_","/","#","+","-","*","<",">","&","|").forEach { key(it) }
        }
        StudioIconButton(toggle, if(expanded) Icons.Default.KeyboardArrowDown else Icons.Default.Code,
            size=40.dp,contentDescription=if(ru) "Фрагменты кода" else "Snippets")
    }
}
