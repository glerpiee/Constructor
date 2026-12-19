package com.bot.telegram.constructor.desktop

import com.bot.telegram.constructor.ui.components.TerminalTabs
import com.bot.telegram.constructor.ui.components.VpsSetupWizard
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.theme.botStatusSuccess
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class DesktopTerminalTab(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    initialDir: String,
) {
    val lines = mutableStateListOf<String>()
    val scroll = LazyListState()
    var field by mutableStateOf(TextFieldValue())
    var running by mutableStateOf(false)
    var process by mutableStateOf<Process?>(null)
    var lastCommand by mutableStateOf("")
    var workingDir by mutableStateOf(initialDir)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopTerminalScreen(
    isRu: Boolean,
    onBack: () -> Unit,
    projects: List<BotProject> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val home = remember { System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: "." }
    val tabs = remember {
        mutableStateListOf(
            DesktopTerminalTab(
                title = if (isRu) "Терминал 1" else "Terminal 1",
                initialDir = home,
            )
        )
    }
    var nextId by remember { mutableIntStateOf(2) }
    var selected by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var showVpsWizard by remember { mutableStateOf(false) }
    val active = tabs[selected.coerceIn(0, tabs.lastIndex)]
    val colors = MaterialTheme.colorScheme
    val platformLabel = remember { DesktopPlatform.displayRuntimeLabel }
    val shellLabel = remember { if (DesktopPlatform.isWindows) "cmd" else "bash" }

    DisposableEffect(Unit) {
        onDispose { tabs.forEach { it.process?.destroy() } }
    }

    fun append(tab: DesktopTerminalTab, line: String) {
        tab.lines.add(line)
        if (tab.lines.size > 5000) tab.lines.removeRange(0, 500)
    }

    fun runCommand(tab: DesktopTerminalTab, raw: String) {
        val command = raw.trim()
        if (command.isEmpty() || tab.running) return
        tab.field = TextFieldValue()
        if (command == "clear" || command == "cls") {
            tab.lines.clear()
            return
        }
        if (command == "help") {
            tab.lastCommand = command
            append(tab, "$ ${tab.workingDir}")
            append(tab, if (isRu) "Свободный терминал: введите любую команду $shellLabel." else "Free terminal: type any $shellLabel command.")
            append(tab, if (isRu) "Система: обновление пакетов (apt/dnf/pacman/brew), установка зависимостей (pip install ...)." else "System: package updates (apt/dnf/pacman/brew), dependency installs (pip install ...).")
            append(tab, if (isRu) "Встроенные команды: cd <папка>, clear, help." else "Built-in commands: cd <folder>, clear, help.")
            append(tab, if (isRu) "Кнопка «Проверка и обновление» перепроверяет целостность среды и обновляет пакеты." else "The 'Verify & update' button checks environment integrity and updates packages.")
            append(tab, if (isRu) "Кнопка «Мастер VPS» устанавливает сервер и подключает к нему бота." else "The 'VPS wizard' button provisions a server and connects a bot to it.")
            return
        }
        if (command == "cd" || command.startsWith("cd ")) {
            tab.lastCommand = command
            val target = command.removePrefix("cd").trim().trim('"', '\'')
            append(tab, "$ ${tab.workingDir}")
            append(tab, "cd $target".trim())
            val dir = when {
                target.isBlank() || target == "~" -> File(home)
                target.startsWith("/") || (target.length > 1 && target[1] == ':') -> File(target)
                target == "-" -> File(home)
                else -> File(tab.workingDir, target)
            }
            val resolved = runCatching { dir.canonicalFile }.getOrElse { dir.absoluteFile }
            if (resolved.isDirectory) {
                tab.workingDir = resolved.path
            } else {
                append(tab, (if (isRu) "cd: нет такого каталога: " else "cd: no such directory: ") + target)
            }
            return
        }
        tab.lastCommand = command
        append(tab, "$ ${tab.workingDir}")
        append(tab, command)
        tab.running = true
        scope.launch {
            var launched: Process? = null
            try {
                withContext(Dispatchers.IO) {
                    val cmd = if (DesktopPlatform.isWindows) listOf("cmd.exe", "/c", command)
                    else listOf("bash", "-lc", command)
                    val workDir = File(tab.workingDir).let { if (it.isDirectory) it else File(home) }
                    val pb = ProcessBuilder(cmd)
                        .directory(workDir)
                        .redirectErrorStream(true)
                    pb.environment()["TERM"] = "xterm-256color"
                    pb.environment()["PYTHONUNBUFFERED"] = "1"
                    val process = pb.start()
                    launched = process
                    runCatching { process.outputStream.close() }
                    withContext(Dispatchers.Main) { tab.process = process }
                    process.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            withContext(Dispatchers.Main) { append(tab, line) }
                        }
                    }
                    val code = process.waitFor()
                    if (code != 0) {
                        withContext(Dispatchers.Main) {
                            append(tab, (if (isRu) "[код выхода: $code]" else "[exit code: $code]"))
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                withContext(Dispatchers.Main) {
                    append(tab, (if (isRu) "Ошибка выполнения: " else "Command failed: ") + (failure.localizedMessage ?: failure::class.simpleName.orEmpty()))
                }
            } finally {
                launched?.takeIf { it.isAlive }?.destroy()
                withContext(Dispatchers.Main) {
                    tab.process = null
                    tab.running = false
                }
            }
        }
    }

    fun verifyAndUpdate(tab: DesktopTerminalTab) {
        if (tab.running || checking) return
        tab.lines.add(if (isRu) "Проверка целостности и обновление пакетов..." else "Verifying integrity and updating packages...")
        tab.running = true
        checking = true
        scope.launch {
            var ok = false
            try {
                ok = DesktopIntegrity.verifyAndUpdate(projects, isRu) { line ->
                    withContext(Dispatchers.Main) { append(tab, line) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                withContext(Dispatchers.Main) {
                    append(tab, (if (isRu) "Ошибка проверки: " else "Verification error: ") + (failure.localizedMessage ?: ""))
                }
            } finally {
                withContext(Dispatchers.Main) {
                    tab.running = false
                    checking = false
                    append(
                        tab,
                        if (ok) (if (isRu) "[Constructor] Проверка завершена успешно." else "[Constructor] Verification completed.")
                        else (if (isRu) "[Constructor] Проверка завершилась с ошибками." else "[Constructor] Verification failed.")
                    )
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isRu) "Назад" else "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(if (isRu) "Терминал" else "Terminal", fontWeight = FontWeight.Bold)
                            Text(
                                text = platformLabel + " · " + active.workingDir,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { showVpsWizard = true },
                            enabled = !checking,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isRu) "Мастер VPS" else "VPS wizard", fontSize = 12.sp, maxLines = 1)
                        }
                        TextButton(
                            onClick = { verifyAndUpdate(active) },
                            enabled = !active.running && !checking,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            if (checking) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (isRu) "Проверка и обновление" else "Verify & update",
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                        IconButton(
                            onClick = { active.process?.destroy() },
                            enabled = active.process != null,
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = if (isRu) "Прервать" else "Stop")
                        }
                        IconButton(
                            onClick = { active.lines.clear() },
                            enabled = active.lines.isNotEmpty() && !active.running,
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = if (isRu) "Очистить" else "Clear")
                        }
                    }
                )
                TerminalTabs(
                    titles = tabs.map { it.title },
                    selected = tabs.indexOf(active),
                    isRu = isRu,
                    onSelect = { index -> if (index in tabs.indices) selected = index },
                    onAdd = {
                        val newTab = DesktopTerminalTab(
                            title = (if (isRu) "Терминал " else "Terminal ") + nextId++,
                            initialDir = home,
                        )
                        tabs.add(newTab)
                        selected = tabs.lastIndex
                    },
                    onClose = {
                        tabs.removeAt(selected)
                        if (tabs.isEmpty()) {
                            tabs.add(DesktopTerminalTab(title = (if (isRu) "Терминал " else "Terminal ") + nextId++, initialDir = home))
                        }
                        selected = selected.coerceIn(0, tabs.lastIndex)
                    },
                    closeEnabled = !active.running,
                )
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (isRu) "Свободный ввод · $shellLabel · ${active.workingDir}"
                            else "Free input · $shellLabel · ${active.workingDir}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = active.field,
                        onValueChange = { active.field = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                if (active.running) (if (isRu) "Команда выполняется..." else "Command is running...")
                                else (if (isRu) "Введите команду ($shellLabel): установка пакетов, обновление системы..." else "Enter a $shellLabel command: install packages, update system...")
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        singleLine = true,
                        enabled = !active.running,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { runCommand(active, active.field.text) }),
                        leadingIcon = {
                            Text("$", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.primary)
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (active.lastCommand.isNotBlank()) {
                                            active.field = TextFieldValue(active.lastCommand, TextRange(active.lastCommand.length))
                                        }
                                    },
                                    enabled = active.lastCommand.isNotBlank() && !active.running,
                                ) {
                                    Icon(Icons.Default.History, contentDescription = if (isRu) "Последняя команда" else "Last command")
                                }
                                IconButton(
                                    onClick = { runCommand(active, active.field.text) },
                                    enabled = active.field.text.isNotBlank() && !active.running,
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = if (isRu) "Выполнить" else "Run")
                                }
                            }
                        },
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                MaterialTabContent(active.id, Modifier.fillMaxSize()) { pageId ->
                    val page = tabs.firstOrNull { it.id == pageId } ?: active
                    LaunchedEffect(page.lines.size) {
                        if (page.lines.isNotEmpty()) {
                            runCatching { page.scroll.animateScrollToItem(page.lines.lastIndex) }
                        }
                    }
                    LazyColumn(
                        state = page.scroll,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        if (page.lines.isEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "=== Constructor $platformLabel Console ===",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = if (isRu) "Домашний каталог: ${page.workingDir}" else "Home folder: ${page.workingDir}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (isRu)
                                            "Свободный терминал: вводите любые системные команды, устанавливайте зависимости и обновляйте пакеты. " +
                                                "Кнопки сверху запускают полную проверку целостности с обновлением пакетов и мастер установки VPS с подключением бота."
                                        else
                                            "Free terminal: type any system command, install dependencies and update packages. " +
                                                "The buttons above run a full integrity check with package updates and the VPS setup wizard that connects a bot.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (isRu) "Примеры: help · cd ~/Desktop · python3 --version · pip install ... · sudo apt update && sudo apt upgrade -y · brew upgrade"
                                        else "Examples: help · cd ~/Desktop · python3 --version · pip install ... · sudo apt update && sudo apt upgrade -y · brew upgrade",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        itemsIndexed(page.lines) { _, line ->
                            val color = when {
                                line.startsWith("$ ") || line.startsWith("constructor@") -> MaterialTheme.colorScheme.primary
                                line.startsWith("[Проверка]") || line.startsWith("[Check]") || line.startsWith("[Пакеты]") || line.startsWith("[Packages]") -> MaterialTheme.colorScheme.primary
                                line.startsWith("Ошибка") || line.startsWith("[Ошибка]") || line.startsWith("Command failed") ||
                                    line.contains("ERROR", true) || line.startsWith("[Error]") || line.startsWith("[код выхода") || line.startsWith("[exit code") -> MaterialTheme.colorScheme.error
                                line.startsWith("[Constructor]") -> botStatusSuccess()
                                line.startsWith("[VPS]") -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            SelectionContainer {
                                Text(
                                    text = line,
                                    color = color,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 18.sp),
                                )
                            }
                        }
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
            deploy = { request, log -> DesktopVpsDeployer.deploy(request, isRu, log) },
            onCopy = { script -> DesktopUtils.copyToClipboard(script) },
        )
    }
}

@Composable
fun DesktopBotLogsDialog(
    project: BotProject,
    runtimeState: DesktopBotRuntimeState?,
    isRu: Boolean,
    onDismiss: () -> Unit
) {
    val logs = runtimeState?.logs ?: emptyList()
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    val (statusText, statusColor) = when (runtimeState?.status) {
        BotRunStatus.RUNNING -> (if (isRu) "● В сети • PID ${runtimeState.pid}" else "● Online • PID ${runtimeState.pid}") to botStatusSuccess()
        BotRunStatus.STARTING -> (if (isRu) "◐ Запуск окружения..." else "◐ Starting...") to MaterialTheme.colorScheme.tertiary
        BotRunStatus.PAUSED -> (if (isRu) "❚❚ На паузе" else "❚❚ Paused") to MaterialTheme.colorScheme.tertiary
        BotRunStatus.ERROR -> (if (isRu) "✕ Ошибка выполнения" else "✕ Error") to MaterialTheme.colorScheme.error
        else -> (if (isRu) "○ Остановлен" else "○ Stopped") to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .widthIn(min = 340.dp, max = 720.dp)
                    .fillMaxWidth(0.84f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isRu) "Логи: ${project.name}" else "Logs: ${project.name}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))

                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().height(360.dp)
                    ) {
                        if (logs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isRu) "Логи пока пусты. Нажмите кнопку запуска." else "No logs yet. Start the bot.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                itemsIndexed(logs) { _, line ->
                                    val sev = BotLogFormatter.classify(line)
                                    val color = when (sev) {
                                        LogSeverity.ERROR -> MaterialTheme.colorScheme.error
                                        LogSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
                                        LogSeverity.TIP -> MaterialTheme.colorScheme.primary
                                        LogSeverity.SUCCESS -> botStatusSuccess()
                                        LogSeverity.SYSTEM -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    if (sev == LogSeverity.TIP || sev == LogSeverity.ERROR || sev == LogSeverity.SUCCESS) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = color.copy(alpha = 0.10f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = line,
                                                color = color,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = line,
                                            color = color,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { DesktopUtils.copyToClipboard(logs.joinToString("\n")) },
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier.weight(1f),

                        ) {
                            Text(if (isRu) "Копировать" else "Copy", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { DesktopBotManager.clearLogs(project.id) },
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier.weight(1f),

                        ) {
                            Text(if (isRu) "Очистить" else "Clear", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),

                        ) {
                            Text(if (isRu) "Закрыть" else "Close", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
