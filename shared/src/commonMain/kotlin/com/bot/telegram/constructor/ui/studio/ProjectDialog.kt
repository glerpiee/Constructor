package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.ui.components.motion.Operations
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.importer.*
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.controls.BotSegmentedControl
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.validator.ProjectSecurityValidator
import kotlinx.coroutines.*

internal fun newBot(name: String, token: String, language: BotLanguage, framework: Int, ru: Boolean): BotProject {
    require(name.isNotBlank() && name.length <= 100 && name.none { it.isISOControl() }) { "Проверьте название проекта" }
    require(token.length <= 200 && token.none { it.isWhitespace() || it.isISOControl() }) { "Проверьте токен" }
    val template = when {
        language == BotLanguage.CPP -> "cpp_project"
        framework == 1 -> "python_bot"
        else -> "python_basic"
    }
    val project = BotProject.createDefault(name, token, language, template)
    if (framework == 2) return project
    val intro = BotBlock(title = if (ru) "Приветствие" else "Greeting", command = "start",
        category = BlockCategory.TRIGGER, triggerType = TriggerType.COMMAND,
        messageText = if (ru) "Здравствуйте! Чем могу помочь?" else "Hello! How can I help?")
    return project.copy(blocks = listOf(intro), commands = listOf(BotCommandItem(command = "start", description = intro.title, targetBlockId = intro.id)))
}

@Composable
fun ProjectDialog(
    ru: Boolean,
    startImport: Boolean,
    dismiss: () -> Unit,
    save: suspend (BotProject) -> Unit,
    onAssistant: (BotLanguage, String) -> Unit,
    modifier: Modifier = Modifier,
    dropped: ProjectEntry? = null,
    back: @Composable (() -> Unit) -> Unit = {},
) {
    fun l(r: String, en: String) = if (ru) r else en
    var importing by rememberSaveable { mutableStateOf(startImport) }
    var language by rememberSaveable { mutableStateOf(BotLanguage.PYTHON) }
    var framework by rememberSaveable { mutableIntStateOf(0) }
    var title by rememberSaveable { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var paste by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<BotProject?>(null) }
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var operation by remember { mutableStateOf<Job?>(null) }
    val enabled = !saving && !loading
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }

    val cs = MaterialTheme.colorScheme
    fun request(block: suspend () -> BotProject) {
        if (loading || saving) return
        loading = true
        failure = null
        selected = null
        operation = scope.launch {
            try {
                val result = Operations.track(l("Импорт", "Import"), true) {
                    withContext(Dispatchers.IO) {
                        val parsed = block()
                        ensureActive()
                        val report = ProjectSecurityValidator.validateProjectFiles(parsed.customFiles)
                        require(report.isAllowed) { report.errorMessage.orEmpty() }
                        parsed.onCanvas(1f)
                    }
                }
                selected = result
                title = result.name.take(100)
                paste = false
            } catch (cancel: CancellationException) { throw cancel }
            catch (ex: Exception) { failure = ex.message ?: l("Не удалось прочитать проект", "Could not read the project") }
            finally { loading = false }
        }
    }
    fun picked(entry: Result<ProjectEntry>) = request { readProject(entry.getOrThrow()) }
    val folder = rememberProjectDirectoryPicker(::picked)
    val file = rememberDocumentPicker(::picked)
    LaunchedEffect(dropped) {
        if (dropped != null) {
            importing = true
            picked(Result.success(dropped))
        }
    }
    fun submit() {
        if (loading || saving) return
        val imported = importing
        val name = title.trim()
        val source = code
        val preview = selected
        val typed = paste
        if (imported && typed) {
            request {
                val lang = BotImporter.detectLanguage(source, "")
                BotImporter.importFiles(mapOf(lang.defaultFileName to source), name.ifBlank { "Bot" })
            }
            return
        }
        saving = true
        failure = null
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val project = when {
                        !imported -> newBot(name, token.trim(), language, framework, ru)
                        else -> requireNotNull(preview).copy(name = name.ifBlank { preview.name })
                    }
                    val validation = ProjectSecurityValidator.validateProjectFiles(project.customFiles)
                    require(validation.isAllowed) { validation.errorMessage.orEmpty() }
                    project
                }
                Operations.track(l("Сохранение проекта", "Save project")) { save(result) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { failure = error.message ?: l("Не удалось сохранить проект", "Could not save the project") }
            finally { saving = false }
        }
    }
    com.bot.telegram.constructor.ui.components.motion.ContainerTransform(dismiss, !saving, modifier, back) { close ->
        Box(Modifier.fillMaxSize().testTag("project-dialog")) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (importing) l("Импорт проекта", "Import project") else l("Создать проект", "Create project"),
                    style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BotSegmentedControl(listOf(l("Создать", "Create"), l("Импорт", "Import")), if (importing) 1 else 0,
                        { importing = it == 1; failure = null }, Modifier.fillMaxWidth(), enabled)
                    if (importing) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(folder, Modifier.weight(1f).testTag("import-folder"), enabled, contentPadding = PaddingValues(8.dp)) {
                                Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(l("Папка", "Folder"))
                            }
                            OutlinedButton(file, Modifier.weight(1f).testTag("import-file"), enabled, contentPadding = PaddingValues(8.dp)) {
                                Icon(Icons.Default.UploadFile, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(l("ZIP или файл", "ZIP or file"))
                            }
                        }
                        selected?.takeIf { !paste }?.let { bot ->
                            val count = bot.resolvedBotAccounts().size
                            ListItem(
                                headlineContent = { Text(bot.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Text(listOfNotNull(bot.language.title, l("Файлов — ", "Files — ") + bot.customFiles.size,
                                        if (count > 1) "Bridger · $count" else null).joinToString("  ·  "))
                                },
                                leadingContent = { Icon(Icons.Default.CheckCircle, null, tint = cs.primary) },
                                colors = ListItemDefaults.colors(containerColor = cs.surfaceContainerHighest),
                            )
                        }
                        selected?.takeIf { !paste }?.let { preview ->
                            val unknown = preview.blocks.count { it.actionKind == BlockActionKind.CUSTOM_CODE }
                            Text(l("Блоков: ", "Blocks: ") + preview.blocks.size + "  ·  Custom Code: " + unknown,
                                style = MaterialTheme.typography.titleSmall)
                            preview.blocks.take(5).forEach { node ->
                                Text("• " + node.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (preview.hasCustomCode) Text(l(
                                "Схема показывает распознанные обработчики. При запуске используется исходный код. Проверьте его перед запуском.",
                                "The diagram shows recognized handlers. The original source runs. Review it before starting."),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        TextButton({ paste = !paste; failure = null }, enabled = enabled) {
                            Text(if (paste) l("Вернуться к файлам", "Back to files") else l("Вставить код", "Paste source code"))
                        }
                        if (paste) OutlinedTextField(code, { code = it.take(1_000_000) }, Modifier.fillMaxWidth().testTag("paste-source"), enabled,
                            label = { Text("Python / C++") }, minLines = 3, maxLines = 7)
                    }
                    if (!importing || selected != null || paste) {
                        OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("project-name"),
                            enabled, singleLine = true, label = { Text(l("Название", "Project name")) })
                        LaunchedEffect(importing, selected?.id) { if (!importing) focus.requestFocus() }
                    }
                    if (!importing) {
                        BotSegmentedControl(listOf("Python", "C++20"), if (language == BotLanguage.CPP) 1 else 0,
                            { language = if (it == 1) BotLanguage.CPP else BotLanguage.PYTHON; framework = 0 }, Modifier.fillMaxWidth(), enabled)
                        if (language == BotLanguage.PYTHON) {
                            BotSegmentedControl(listOf("Telebot", "Aiogram 3", l("Пустой", "Empty")), framework,
                                { framework = it }, Modifier.fillMaxWidth(), enabled)
                        } else {
                            BotSegmentedControl(listOf(l("Шаблон", "Template"), l("Пустой", "Empty")), if (framework == 2) 1 else 0,
                                { framework = it * 2 }, Modifier.fillMaxWidth(), enabled)
                        }
                        OutlinedTextField(token, { token = it.trim().take(200) }, Modifier.fillMaxWidth(), enabled,
                            singleLine = true, label = { Text(l("Токен, если есть", "Token, optional")) },
                            visualTransformation = PasswordVisualTransformation(),
                            supportingText = { Text(l("Без токена можно тестировать в симуляторе.", "Use the simulator without a token.")) })
                        TextButton({ onAssistant(language, title) }, enabled = enabled) {
                            Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l("Создать по описанию", "Create from a prompt"))
                        }
                    }
                    if (!enabled) com.bot.telegram.constructor.ui.components.motion.Working(if (saving) l("Сохранение проекта", "Saving project") else l("Анализ файлов", "Analyzing files"))
                    failure?.let { message ->
                        Card(colors = CardDefaults.cardColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer)) {
                            Text(message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
                    TextButton({ operation?.cancel(); close() }, enabled = !saving) { Text(l("Отмена", "Cancel")) }
                    Button(::submit, enabled = enabled && when {
                        !importing -> title.isNotBlank()
                        paste -> code.isNotBlank()
                        else -> selected != null
                    }, modifier = Modifier.testTag("confirm-project")) {
                        Text(if (importing && paste) l("Анализ", "Analyze") else if (importing) l("Импортировать", "Import") else l("Создать", "Create"))
                    }
                }
            }
        }
    }
}
