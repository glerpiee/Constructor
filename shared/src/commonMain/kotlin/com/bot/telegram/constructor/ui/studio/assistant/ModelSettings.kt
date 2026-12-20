package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.motion.ExpandableSection
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.theme.LocalCompactWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface ModelPage {
    data object Profiles : ModelPage
    data object Prompts : ModelPage
    data class Edit(val profile: ModelProfile) : ModelPage
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelSettings(ai: AssistantController, ru: Boolean, maxHeight: Dp) {
    val colors = MaterialTheme.colorScheme
    if (LocalCompactWindow.current) {
        if (ai.settings) ModalBottomSheet(
            onDismissRequest = { ai.settings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            modifier = Modifier.statusBarsPadding().testTag("model-sheet"),
            containerColor = colors.surfaceContainerHigh,
        ) {
            ModelPanel(ai, ru, Modifier.fillMaxWidth().navigationBarsPadding().imePadding())
        }
    } else {
        ExpandableSection(ai.settings, from = Alignment.Bottom) {
            Card(
                modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth().heightIn(max = maxHeight).testTag("model-card"),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
                shape = MaterialTheme.shapes.large,
            ) {
                ModelPanel(ai, ru, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ModelPanel(ai: AssistantController, ru: Boolean, modifier: Modifier) {
    fun l(r: String, e: String) = if (ru) r else e
    if (ai.loading) {
        LinearProgressIndicator(modifier.padding(24.dp))
        return
    }
    var page by remember {
        mutableStateOf<ModelPage>(if (ai.addingModel || ai.library.profiles.isEmpty()) ModelPage.Edit(ModelProfile()) else ModelPage.Profiles)
    }
    val title = when (page) {
        ModelPage.Prompts -> l("Инструкции для ИИ", "AI instructions")
        is ModelPage.Edit -> l("Подключение модели", "Connect a model")
        ModelPage.Profiles -> l("Модели и агенты", "Models and agents")
    }
    Column(modifier.semantics { paneTitle = title }.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            IconButton({ ai.settings = false }, Modifier.testTag("close-model")) {
                Icon(Icons.Default.Close, l("Закрыть настройки модели", "Close model settings"))
            }
        }
        MaterialTabContent(page, Modifier.fillMaxWidth().weight(1f, fill = false)) { target ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (target) {
                    is ModelPage.Edit -> ProfileEditor(ai, target.profile, ru) { page = ModelPage.Profiles }
                    ModelPage.Prompts -> PromptEditor(ai, ru) { page = ModelPage.Profiles }
                    ModelPage.Profiles -> ProfileList(ai, ru) { page = it }
                }
            }
        }
    }
}

@Composable
private fun ModelField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    type: KeyboardType = KeyboardType.Text,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = change, modifier = modifier.fillMaxWidth(),
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true,
        visualTransformation = if (type == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next, autoCorrectEnabled = false),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtocolPicker(protocol: Protocol, desktop: Boolean, ru: Boolean, modifier: Modifier, select: (Protocol) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = it }, modifier) {
        OutlinedTextField(
            value = protocol.title, onValueChange = {}, readOnly = true, singleLine = true,
            label = { Text(if (ru) "Протокол" else "Protocol") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).testTag("protocol"),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Protocol.entries.forEach { option ->
                if (desktop || !option.cli) DropdownMenuItem(
                    text = { Text(option.title) },
                    onClick = { expanded = false; select(option) },
                    trailingIcon = { if (protocol == option) Icon(Icons.Default.Check, null) },
                )
            }
        }
    }
}

@Composable
private fun ProfileEditor(ai: AssistantController, edit: ModelProfile, ru: Boolean, back: () -> Unit) {
    fun l(r: String, e: String) = if (ru) r else e
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var protocol by remember(edit.id) { mutableStateOf(edit.protocol) }
    var endpoint by remember(edit.id) { mutableStateOf(edit.baseUrl) }
    var model by remember(edit.id) { mutableStateOf(edit.model) }
    var name by remember(edit.id) { mutableStateOf(edit.label) }
    // Secrets belong only to this editor, never to a saved UI state bundle.
    var token by remember(edit.id) { mutableStateOf("") }
    var password by remember(edit.id) { mutableStateOf("") }
    var keep by remember(edit.id) { mutableStateOf(true) }
    var waiting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val existing = ai.library.profiles.any { it.id == edit.id }
    val retain = existing && protocol == edit.protocol && endpoint.trim() == edit.baseUrl && keep && token.isBlank()
    val compact = LocalCompactWindow.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (!compact && maxWidth >= 476.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) 2 else 1
        val cell = Modifier.width(if (columns == 1) maxWidth else (maxWidth - 12.dp) / 2)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = columns) {
            if (protocol == Protocol.CHAT) {
                var presets by remember { mutableStateOf(false) }
                Box(cell) {
                    OutlinedButton({ presets = true }, Modifier.fillMaxWidth(), enabled = !waiting) {
                        Text(l("Выбрать провайдера", "Choose provider"))
                    }
                    DropdownMenu(presets, { presets = false }) {
                        mapOf("OpenAI" to Protocol.CHAT.base,
                            "OpenRouter" to "https://openrouter.ai/api/v1",
                            "DeepSeek" to "https://api.deepseek.com/v1",
                            "Mistral" to "https://api.mistral.ai/v1",
                            "LM Studio" to "http://127.0.0.1:1234/v1").forEach { (provider, url) ->
                            DropdownMenuItem(text = { Text(provider) }, onClick = {
                                presets = false
                                if (endpoint != url) {
                                    token = ""
                                    password = ""
                                    keep = false
                                    model = ""
                                    endpoint = url
                                    name = provider
                                }
                            })
                        }
                    }
                }
            }
            ProtocolPicker(protocol, ai.desktop, ru, cell) { next ->
                if (protocol != next) {
                    protocol = next
                    endpoint = next.base
                    model = ""
                    token = ""
                    password = ""
                    keep = false
                    error = null
                }
            }
            if (!protocol.cli) ModelField(l("Адрес API", "API URL"), endpoint, cell.testTag("profile-url"), KeyboardType.Uri) {
                endpoint = it.take(1000)
            }
            ModelField(if (protocol.cli) l("Модель или по умолчанию", "Model or default") else l("Модель", "Model"),
                model, cell.testTag("profile-model")) { model = it.take(256) }
            if (!protocol.cli) ModelField(if (retain) l("Новый ключ API", "Replace API key") else l("Ключ API", "API key"),
                token, cell.testTag("profile-key"), KeyboardType.Password) { token = it.take(5000) }
            ModelField(l("Название профиля", "Profile name"), name, cell.testTag("profile-label")) { name = it.take(80) }
            if (!protocol.cli && token.isNotBlank()) ModelField(l("Пароль для ключа", "Key password"),
                password, cell.testTag("profile-password"), KeyboardType.Password) { password = it }
        }
    }
    if (protocol.cli) Text(l("Используется авторизация установленного CLI. Запросы выполняются в отдельной папке.",
        "Uses the installed CLI and its sign-in in a separate working folder."), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    else if (retain) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(l("Пустое поле сохранит текущий ключ.", "Leave blank to keep the current key."), Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        TextButton({ keep = false }) { Text(l("Забыть ключ", "Forget API key")) }
    } else if (token.isNotBlank()) Text(l("Ключ действует до закрытия приложения. Чтобы сохранить его, задайте пароль от 8 символов.",
        "The key stays in memory for this session. Set a password of at least 8 characters to save it."),
        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    error?.let { Text(it, color = cs.error, style = MaterialTheme.typography.bodyMedium) }
    if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (existing) TextButton({
            if (deleting) { ai.removeProfile(edit.id); back() } else deleting = true
        }, enabled = !waiting && !ai.disabled) {
            Text(if (deleting) l("Удалить профиль?", "Delete profile?") else l("Удалить", "Delete"), color = cs.error)
        }
        TextButton(back, enabled = !waiting) { Text(l("Все модели", "All models")) }
        Button(
            onClick = {
                waiting = true
                scope.launch {
                    try {
                        val next = ModelProfile(edit.id, protocol, endpoint.trim(), model.trim(), name.trim())
                        ai.saveProfile(next, token.trim(), password, keep)
                        ai.settings = ai.locked
                        if (ai.locked) back()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (e: Exception) {
                        error = (e as? IllegalArgumentException)?.message ?: l("Проверьте адрес и пароль", "Check URL and password")
                    } finally {
                        waiting = false
                    }
                }
            },
            modifier = Modifier.testTag("save-model"),
            enabled = !waiting && !ai.disabled && (protocol.cli || model.isNotBlank() && endpoint.isNotBlank()),
        ) { Text(l("Сохранить и выбрать", "Save and select")) }
    }
}

@Composable
private fun ProfileList(ai: AssistantController, ru: Boolean, show: (ModelPage) -> Unit) {
    fun l(r: String, e: String) = if (ru) r else e
    if (ai.locked) {
        val scope = rememberCoroutineScope()
        var password by remember(ai.profile?.id) { mutableStateOf("") }
        var error by remember(ai.profile?.id) { mutableStateOf(false) }
        var waiting by remember { mutableStateOf(false) }
        ModelField(l("Пароль для ключа", "Key password"), password, type = KeyboardType.Password) { password = it; error = false }
        if (error) Text(l("Проверьте пароль", "Check password"), color = MaterialTheme.colorScheme.error)
        Button({
            waiting = true
            scope.launch {
                try {
                    ai.unlock(password)
                    ai.settings = ai.locked
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    error = true
                } finally { waiting = false }
            }
        }, enabled = !waiting && password.isNotEmpty()) { Text(l("Разблокировать", "Unlock")) }
    }
    ai.library.profiles.forEach { profile ->
        key(profile.id) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SheetRow(profile.title, profile.protocol.title, selected = profile.id == ai.profile?.id) {
                        ai.switchProfile(profile.id)
                        ai.settings = ai.locked
                    }
                }
                IconButton({ show(ModelPage.Edit(profile)) }) { Icon(Icons.Default.Edit, l("Редактировать", "Edit")) }
            }
        }
    }
    SheetRow(l("Добавить модель", "Add model"), icon = Icons.Default.Add) { show(ModelPage.Edit(ModelProfile())) }
    SheetRow(l("Инструкции по задачам", "Task prompts"), icon = Icons.Default.Tune) { show(ModelPage.Prompts) }
}

@Composable
private fun PromptEditor(ai: AssistantController, ru: Boolean, back: () -> Unit) {
    fun l(r: String, e: String) = if (ru) r else e
    var task by remember { mutableStateOf(ai.chat.task) }
    var value by remember(task) { mutableStateOf(ai.library.prompts[task.name] ?: task.guide) }
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) {
            Text(task.title(ru))
            Icon(Icons.Default.ExpandMore, null)
        }
        DropdownMenu(expanded, { expanded = false }) {
            AssistantTask.entries.forEach { option ->
                DropdownMenuItem({ Text(option.title(ru)) }, { task = option; expanded = false })
            }
        }
    }
    OutlinedTextField(value, { value = it.take(6000) }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
        label = { Text(l("Промпт задачи", "Task prompt")) })
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
        TextButton(back) { Text(l("Все модели", "All models")) }
        TextButton({ value = task.guide }) { Text(l("Сбросить", "Reset")) }
        Button({ ai.prompt(task, value); back() }) { Text(l("Сохранить", "Save")) }
    }
}
