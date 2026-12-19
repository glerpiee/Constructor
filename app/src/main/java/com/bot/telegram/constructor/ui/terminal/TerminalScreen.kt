package com.bot.telegram.constructor.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.runtime.ConstructorRuntime
import com.bot.telegram.constructor.runtime.UniversalRuntimeInstaller
import com.bot.telegram.constructor.ui.components.TerminalTabs
import com.bot.telegram.constructor.ui.components.VpsSetupWizard
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.theme.botStatusSuccess
import kotlinx.coroutines.*

private const val PROMPT = "constructor@android:~$ "

private class TerminalPage(val id: Int) {
    val lines = mutableStateListOf<String>()
    val scroll = LazyListState()
    var field by mutableStateOf(TextFieldValue())
    var running by mutableStateOf(false)
    var process by mutableStateOf<Process?>(null)
    var lastCommand = ""

    fun insert(value: String) {
        val start = field.selection.min
        val text = field.text.replaceRange(start, field.selection.max, value)
        field = TextFieldValue(text, TextRange(start + value.length))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    isRu: Boolean,
    onBack: () -> Unit,
    onInstallRequest: () -> Unit,
    projects: List<BotProject> = emptyList(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installState by UniversalRuntimeInstaller.installState.collectAsState()
    val installed by produceState(false, installState) {
        value = withContext(Dispatchers.IO) { ConstructorRuntime.isInstalled(context) }
    }
    val pages = remember { mutableStateListOf(TerminalPage(1)) }
    var nextId by remember { mutableIntStateOf(2) }
    var selected by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var showVpsWizard by remember { mutableStateOf(false) }
    val active = pages[selected]
    val colors = MaterialTheme.colorScheme
    val architecture = remember { ConstructorRuntime.getDetectedArch() }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(Unit) {
        onDispose { pages.forEach { it.process?.destroy() } }
    }

    fun verifyAndUpdate() {
        val page = active
        if (page.running || checking || !installed) return
        page.lines.add((if (isRu) "Проверка целостности и обновление пакетов..." else "Verifying integrity and updating packages..."))
        page.running = true
        checking = true
        scope.launch {
            var ok = false
            try {
                ok = UniversalRuntimeInstaller.verifyAndUpdatePackages(context) { line ->
                    mainHandler.post {
                        page.lines.add(line)
                        if (page.lines.size > 5000) page.lines.removeRange(0, 500)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mainHandler.post {
                    page.lines.add((if (isRu) "Ошибка проверки: " else "Verification error: ") + (failure.localizedMessage ?: ""))
                }
            } finally {
                mainHandler.post {
                    page.running = false
                    checking = false
                    page.lines.add(
                        if (ok) (if (isRu) "[Constructor] Проверка завершена успешно." else "[Constructor] Verification completed.")
                        else (if (isRu) "[Constructor] Проверка завершилась с ошибками." else "[Constructor] Verification failed.")
                    )
                }
            }
        }
    }

    fun send() {
        val page = active
        val command = page.field.text.trim()
        if (command.isEmpty() || page.running || !installed) return
        page.field = TextFieldValue()
        if (command == "clear") {
            page.lines.clear()
            return
        }
        page.lastCommand = command
        page.lines.add(PROMPT + command)
        page.running = true
        scope.launch {
            var launched: Process? = null
            try {
                withContext(Dispatchers.IO) {
                    val process = ConstructorRuntime.executeBashCommand(
                        context, command, ConstructorRuntime.getHomeDir(context),
                    )
                    launched = process
                    withContext(Dispatchers.Main) { page.process = process }
                    process.inputStream.bufferedReader().use { reader ->
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            withContext(Dispatchers.Main) {
                                page.lines.add(line)
                                if (page.lines.size > 5000) page.lines.removeRange(0, 500)
                            }
                        }
                    }
                    process.waitFor()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                page.lines.add((if (isRu) "Ошибка выполнения" else "Command failed") + " · " + failure.localizedMessage)
            } finally {
                launched?.takeIf { it.isAlive }?.destroy()
                page.process = null
                page.running = false
            }
        }
    }

    Scaffold(
        modifier = Modifier.statusBarsPadding().navigationBarsPadding().imePadding(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Column {
                        Text(if (isRu) "Терминал" else "Terminal", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (installed) architecture else if (isRu) "Среда не установлена" else "Runtime missing",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (installed) botStatusSuccess() else colors.error,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, if (isRu) "Назад" else "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showVpsWizard = true }, enabled = !active.running) {
                        Icon(Icons.Default.Dns, if (isRu) "Мастер VPS" else "VPS wizard")
                    }
                    IconButton(onClick = ::verifyAndUpdate, enabled = installed && !active.running && !checking) {
                        if (checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(
                            Icons.AutoMirrored.Filled.FactCheck,
                            if (isRu) "Проверить целостность и обновить пакеты" else "Verify integrity and update packages",
                        )
                    }
                    IconButton(onClick = { active.process?.destroy() }, enabled = active.process != null) {
                        Icon(Icons.Default.Stop, if (isRu) "Прервать" else "Stop")
                    }
                    IconButton(onClick = { active.lines.clear() }, enabled = active.lines.isNotEmpty()) {
                        Icon(Icons.Default.DeleteOutline, if (isRu) "Очистить" else "Clear")
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = colors.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (installed) {
                        TerminalKeys(active)
                        OutlinedTextField(
                            value = active.field, onValueChange = { active.field = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(if (isRu) "Введите команду" else "Enter a command") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            trailingIcon = {
                                IconButton(onClick = ::send, enabled = active.field.text.isNotBlank() && !active.running) {
                                    Icon(Icons.AutoMirrored.Filled.Send, if (isRu) "Выполнить" else "Run")
                                }
                            },
                        )
                    } else {
                        Button(onClick = onInstallRequest, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isRu) "Установить Linux и Python" else "Install Linux and Python")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            TerminalTabs(
                titles = pages.map { (if (isRu) "Терминал " else "Terminal ") + it.id },
                selected = selected, isRu = isRu, onSelect = { selected = it },
                onAdd = { pages.add(TerminalPage(nextId++)); selected = pages.lastIndex },
                onClose = { pages.removeAt(selected); selected = selected.coerceAtMost(pages.lastIndex) },
                closeEnabled = !active.running,
            )
            MaterialTabContent(active, Modifier.weight(1f).fillMaxWidth()) { page ->
                LaunchedEffect(page.lines.size) {
                    if (page.lines.isNotEmpty()) page.scroll.scrollToItem(page.lines.lastIndex)
                }
                LazyColumn(Modifier.fillMaxSize(), state = page.scroll, contentPadding = PaddingValues(16.dp)) {
                    if (page.lines.isEmpty()) item {
                        Text(
                            if (installed) {
                                if (isRu) "Введите команду ниже. Стрелка вверх вернёт последнюю команду."
                                else "Enter a command below. Use the up arrow to recall the previous command."
                            } else {
                                if (isRu) "Для выполнения команд установите среду Linux и Python на устройство."
                                else "Install the Linux and Python environment on this device to run commands."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        )
                    }
                    items(page.lines) { line ->
                        val color = when {
                            line.startsWith(PROMPT) -> colors.primary
                            line.startsWith("Ошибка") || line.startsWith("Command failed") || line.contains("ERROR", true) -> colors.error
                            line.startsWith("[Constructor]") -> botStatusSuccess()
                            else -> colors.onSurface
                        }
                        Text(line, color = color, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    }
                }
            }
        }
    }

    if (showVpsWizard) {
        VpsSetupWizard(
            isRu = isRu,
            projects = projects,
            onDismiss = { showVpsWizard = false },
            deploy = { request, log -> VpsDeployerAndroid.deploy(context, request, isRu, log) },
            onCopy = { script ->
                runCatching {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm.setPrimaryClip(ClipData.newPlainText("VPS deploy", script))
                    Toast.makeText(context, if (isRu) "Скрипт скопирован" else "Script copied", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
private fun TerminalKeys(page: TerminalPage) {
    val keys = remember { listOf("ESC", "TAB", "↑", "↓", "←", "→", "CTRL", "ALT", "SHIFT") + (1..12).map { "F$it" } }
    var modifierKey by remember(page.id) { mutableStateOf<String?>(null) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { key ->
            if (key == "CTRL" || key == "ALT" || key == "SHIFT") {
                FilterChip(
                    selected = modifierKey == key,
                    onClick = { modifierKey = if (modifierKey == key) null else key },
                    label = { Text(key) },
                )
            } else {
                OutlinedButton(
                    onClick = {
                        val input = page.field
                        when (key) {
                            "ESC" -> { page.field = TextFieldValue(); page.process?.destroy() }
                            "TAB" -> page.insert("\t")
                            "↑" -> page.field = TextFieldValue(page.lastCommand, TextRange(page.lastCommand.length))
                            "↓" -> page.field = TextFieldValue()
                            "←", "→" -> {
                                val step = if (key == "←") -1 else 1
                                val cursor = input.selection.end
                                val target = when (modifierKey) {
                                    "CTRL", "ALT" -> if (step < 0) input.text.lastIndexOf(' ', cursor - 2) + 1
                                        else input.text.indexOf(' ', cursor).let { if (it < 0) input.text.length else it + 1 }
                                    else -> (cursor + step).coerceIn(0, input.text.length)
                                }
                                page.field = input.copy(selection = TextRange(if (modifierKey == "SHIFT") input.selection.start else target, target))
                            }
                            else -> page.insert(key)
                        }
                        modifierKey = null
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) { Text(key) }
            }
        }
    }
}
