package com.bot.telegram.constructor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.generator.LaunchFiles
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.ui.components.controls.BotButton
import com.bot.telegram.constructor.ui.components.controls.BotButtonVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Parameters collected by the in-terminal VPS wizard. */
data class VpsSetupRequest(
    val host: String,
    val user: String = "root",
    val port: String = "22",
    val project: BotProject? = null,
    val installDependencies: Boolean = true,
    val configureSystemd: Boolean = true,
    val openFirewall: Boolean = false,
)

/**
 * Generates the SSH/VPS provisioning and bot deployment commands shared by
 * Android and desktop terminals. All values that reach a shell are validated.
 */
object VpsDeployScript {
    private val safeHost = Regex("^[A-Za-z0-9][A-Za-z0-9._:-]{0,252}$")
    private val safeUser = Regex("^[A-Za-z0-9._-]{1,64}$")

    fun isValidHost(host: String): Boolean = safeHost.matches(host.trim())
    fun isValidUser(user: String): Boolean = safeUser.matches(user.trim())
    fun isValidPort(port: String): Boolean = port.trim().toIntOrNull()?.let { it in 1..65535 } == true

    fun safeId(project: BotProject?): String =
        (project?.id ?: "bot").lowercase()
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("").take(20).ifBlank { "bot" }

    fun appDir(project: BotProject?): String = "/opt/botconstructor/${safeId(project)}"
    fun serviceName(project: BotProject?): String = "botconstructor-${safeId(project)}"
    fun sshTarget(request: VpsSetupRequest): String = "${request.user.trim().ifBlank { "root" }}@${request.host.trim()}"
    fun sshPort(request: VpsSetupRequest): String = request.port.trim().ifBlank { "22" }

    fun entryPoint(project: BotProject?): String {
        if (project == null) return "main.py"
        val files = runCatching { CodeGenerator.getAllProjectFiles(project) }.getOrDefault(emptyMap())
        return LaunchFiles.entryPoint(files, project.language)
    }

    /** Commands executed on the remote server to prepare the host. */
    fun remoteSetup(request: VpsSetupRequest, isRu: Boolean): String = buildString {
        val dir = appDir(request.project)
        appendLine("set -e")
        if (request.installDependencies) {
            appendLine("export DEBIAN_FRONTEND=noninteractive")
            val cpp = request.project?.language == com.bot.telegram.constructor.model.BotLanguage.CPP
            val deb = if (cpp) "g++ libcurl4-openssl-dev" else "python3 python3-pip python3-venv"
            val rpm = if (cpp) "gcc-c++ libcurl-devel" else "python3 python3-pip"
            appendLine(
                "if command -v apt-get >/dev/null 2>&1; then " +
                    "apt-get update -y && apt-get install -y --no-install-recommends $deb git curl ca-certificates; " +
                    "elif command -v dnf >/dev/null 2>&1; then dnf install -y $rpm git curl ca-certificates; " +
                    "elif command -v yum >/dev/null 2>&1; then yum install -y $rpm git curl ca-certificates; " +
                    "else echo 'Install build dependencies manually' >&2; exit 1; fi"
            )
        }
        appendLine("mkdir -p '$dir'")
        if (request.openFirewall) {
            appendLine(
                "if command -v ufw >/dev/null 2>&1; then " +
                    "ufw allow 22/tcp >/dev/null 2>&1 || true; " +
                    "ufw allow 80/tcp >/dev/null 2>&1 || true; " +
                    "ufw allow 443/tcp >/dev/null 2>&1 || true; fi"
            )
            appendLine(
                "if command -v firewall-cmd >/dev/null 2>&1; then " +
                    "firewall-cmd --permanent --add-service=ssh >/dev/null 2>&1 || true; " +
                    "firewall-cmd --permanent --add-service=http >/dev/null 2>&1 || true; " +
                    "firewall-cmd --reload >/dev/null 2>&1 || true; fi"
            )
        }
        appendLine(if (isRu) "echo '[VPS] Сервер подготовлен: $dir'" else "echo '[VPS] Server prepared: $dir'")
    }.trimEnd()

    /** Commands executed on the remote server after the bot files were uploaded. */
    fun remoteConnect(request: VpsSetupRequest, isRu: Boolean): String = buildString {
        val project = request.project
        val dir = appDir(project)
        val svc = serviceName(project)
        appendLine("set -e")
        appendLine("cd '$dir'")
        // start.sh owns language-specific preparation and dependency caching.
        if (request.configureSystemd) {
            val entry = entryPoint(project)
            val execStart = "/bin/bash $dir/start.sh"
            val service = buildString {
                appendLine("[Unit]")
                appendLine("Description=BotConstructor bot ${project?.name ?: "bot"} ($entry)")
                appendLine("After=network-online.target")
                appendLine("Wants=network-online.target")
                appendLine()
                appendLine("[Service]")
                appendLine("Type=simple")
                appendLine("WorkingDirectory=$dir")
                appendLine("EnvironmentFile=-$dir/.env")
                appendLine("ExecStart=$execStart")
                appendLine("Restart=always")
                appendLine("RestartSec=5")
                appendLine()
                appendLine("[Install]")
                appendLine("WantedBy=multi-user.target")
            }
            appendLine("cat > /etc/systemd/system/$svc.service <<'BOTCONSTRUCTOR_UNIT'")
            append(service)
            appendLine("BOTCONSTRUCTOR_UNIT")
            appendLine("systemctl daemon-reload")
            appendLine("systemctl enable $svc")
            appendLine("systemctl restart $svc")
            appendLine("sleep 1")
            appendLine("systemctl is-active --quiet $svc")
        } else {
            appendLine("chmod +x start.sh 2>/dev/null || true")
            appendLine("nohup bash start.sh > bot.log 2>&1 &")
            appendLine("pid=\$!; sleep 1; kill -0 \$pid")
        }
        appendLine(if (isRu) "echo '[VPS] Бот запущен в ${dir}'" else "echo '[VPS] Bot started in ${dir}'")
    }.trimEnd()

    /** Path of the bot folder on the remote server (already shell-quoted). */
    fun remoteAppDir(request: VpsSetupRequest): String = "'" + appDir(request.project) + "'"

    /** Script for preparing the server without uploading a bot. */
    fun localServerOnlyScript(request: VpsSetupRequest, isRu: Boolean): String = buildString {
        val port = sshPort(request)
        appendLine("#!/usr/bin/env bash")
        appendLine("set -euo pipefail")
        appendLine("HOST=\"${request.host.trim()}\"")
        appendLine("USER_NAME=\"${request.user.trim().ifBlank { "root" }}\"")
        appendLine("PORT=\"$port\"")
        appendLine("SSH_OPTS=(-p \"\$PORT\" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=12)")
        appendLine("ssh \"\${SSH_OPTS[@]}\" \"\$USER_NAME@\$HOST\" 'bash -s' <<'BOTCONSTRUCTOR_REMOTE_SETUP'")
        appendLine(remoteSetup(request, isRu))
        appendLine("BOTCONSTRUCTOR_REMOTE_SETUP")
        appendLine(if (isRu) "echo '[VPS] Сервер готов.'" else "echo '[VPS] Server ready.'")
    }

    /**
     * Complete local script that provisions the VPS, uploads the bot files from
     * the current directory and starts the bot. Shown in the wizard preview and
     * executed by the platform deployers.
     */
    fun localDeployScript(request: VpsSetupRequest, isRu: Boolean): String = buildString {
        val port = sshPort(request)
        val target = sshTarget(request)
        val dir = appDir(request.project)
        appendLine("#!/usr/bin/env bash")
        appendLine("set -euo pipefail")
        appendLine("HOST=\"${request.host.trim()}\"")
        appendLine("USER_NAME=\"${request.user.trim().ifBlank { "root" }}\"")
        appendLine("PORT=\"$port\"")
        appendLine("APP_DIR=\"$dir\"")
        appendLine("SSH_OPTS=(-p \"\$PORT\" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=12)")
        appendLine(if (isRu) "echo '[VPS] Подключение к \$USER_NAME@\$HOST...'" else "echo '[VPS] Connecting to \$USER_NAME@\$HOST...'")
        appendLine("ssh \"\${SSH_OPTS[@]}\" \"\$USER_NAME@\$HOST\" 'bash -s' <<'BOTCONSTRUCTOR_REMOTE_SETUP'")
        appendLine(remoteSetup(request, isRu))
        appendLine("BOTCONSTRUCTOR_REMOTE_SETUP")
        appendLine(if (isRu) "echo '[VPS] Загрузка файлов бота...'" else "echo '[VPS] Uploading bot files...'")
        appendLine("tar czf - --exclude='.venv' --exclude='.git' --exclude='deploy_vps.sh' --exclude='bot_db.json' --exclude='bot.log' --exclude='*.tmp' . | ssh \"\${SSH_OPTS[@]}\" \"\$USER_NAME@\$HOST\" \"mkdir -p '\$APP_DIR' && tar xzf - -C '\$APP_DIR'\"")
        appendLine(if (isRu) "echo '[VPS] Установка зависимостей и настройка запуска...'" else "echo '[VPS] Installing dependencies and configuring startup...'")
        appendLine("ssh \"\${SSH_OPTS[@]}\" \"\$USER_NAME@\$HOST\" 'bash -s' <<'BOTCONSTRUCTOR_REMOTE_CONNECT'")
        appendLine(remoteConnect(request, isRu))
        appendLine("BOTCONSTRUCTOR_REMOTE_CONNECT")
        appendLine(if (isRu) "echo '[VPS] Готово: бот подключён и запущен.'" else "echo '[VPS] Done: bot connected and running.'")
    }
}

/**
 * Step-by-step wizard for preparing a VPS and connecting a bot to it, opened
 * right from the terminal. Step 1 collects connection details and options,
 * step 2 previews the generated script, step 3 streams deployment logs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VpsSetupWizard(
    isRu: Boolean,
    projects: List<BotProject>,
    onDismiss: () -> Unit,
    deploy: suspend (VpsSetupRequest, suspend (String) -> Unit) -> Boolean,
    onCopy: ((String) -> Unit)? = null,
    initialHost: String = "",
    initialUser: String = "root",
    initialPort: String = "22",
) {
    fun l(russian: String, english: String) = if (isRu) russian else english
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var host by remember { mutableStateOf(initialHost) }
    var user by remember { mutableStateOf(initialUser) }
    var port by remember { mutableStateOf(initialPort) }
    var projectId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var installDeps by remember { mutableStateOf(true) }
    var systemd by remember { mutableStateOf(true) }
    var firewall by remember { mutableStateOf(false) }
    var projectMenu by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf<Boolean?>(null) }
    val logs = remember { mutableStateListOf<String>() }
    val logScroll = rememberScrollState()

    val selectedProject = projects.firstOrNull { it.id == projectId }
    val hostOk = VpsDeployScript.isValidHost(host)
    val userOk = VpsDeployScript.isValidUser(user)
    val portOk = VpsDeployScript.isValidPort(port)
    val valid = hostOk && userOk && portOk

    fun request() = VpsSetupRequest(
        host = host.trim(),
        user = user.trim().ifBlank { "root" },
        port = port.trim().ifBlank { "22" },
        project = selectedProject,
        installDependencies = installDeps,
        configureSystemd = systemd,
        openFirewall = firewall,
    )

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) runCatching { logScroll.animateScrollTo(logScroll.maxValue) }
    }

    fun startDeploy() {
        if (!valid || running) return
        val req = request()
        step = 2
        running = true
        finished = null
        logs.clear()
        logs.add(if (isRu) "[VPS] Запуск мастера для ${req.host}..." else "[VPS] Starting wizard for ${req.host}...")
        scope.launch {
            val ok = try {
                deploy(req) { line ->
                    withContext(Dispatchers.Main) {
                        logs.add(line)
                        if (logs.size > 600) logs.removeRange(0, 100)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                withContext(Dispatchers.Main) {
                    logs.add((if (isRu) "[ОШИБКА] " else "[ERROR] ") + (failure.localizedMessage ?: failure::class.simpleName.orEmpty()))
                }
                false
            }
            withContext(Dispatchers.Main) {
                finished = ok
                running = false
                logs.add(
                    if (ok) (if (isRu) "[VPS] Команды выполнены." else "[VPS] Commands completed.")
                    else (if (isRu) "[VPS] Мастер завершился с ошибкой. Проверьте лог выше." else "[VPS] Wizard failed. Check the log above.")
                )
            }
        }
    }

    BasicAlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainerHigh,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(0.94f).heightIn(max = 760.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = MaterialTheme.shapes.medium, color = cs.primaryContainer, modifier = Modifier.size(40.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Dns, null, Modifier.size(22.dp), tint = cs.onPrimaryContainer)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(l("Мастер VPS", "VPS Wizard"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            when (step) {
                                0 -> l("Шаг 1 из 3 · Подключение", "Step 1 of 3 · Connection")
                                1 -> l("Шаг 2 из 3 · Проверка плана", "Step 2 of 3 · Review plan")
                                else -> l("Шаг 3 из 3 · Установка и подключение", "Step 3 of 3 · Install & connect")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { if (!running) onDismiss() }, enabled = !running) {
                        Icon(Icons.Default.Close, l("Закрыть", "Close"))
                    }
                }
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        0 -> {
                            Text(
                                l(
                                    "Укажите данные VPS. Мастер подготовит окружение проекта, загрузит бота, настроит автозапуск и подключит его к серверу.",
                                    "Enter VPS details. The wizard prepares the project environment, uploads the bot, configures autostart and connects it to the server."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = host,
                                    onValueChange = { host = it.trim() },
                                    label = { Text(l("IP или домен", "IP or domain")) },
                                    singleLine = true,
                                    isError = host.isNotBlank() && !hostOk,
                                    supportingText = if (host.isNotBlank() && !hostOk) {
                                        { Text(l("Недопустимый адрес", "Invalid address")) }
                                    } else null,
                                    modifier = Modifier.weight(2f),
                                )
                                OutlinedTextField(
                                    value = port,
                                    onValueChange = { port = it.filter(Char::isDigit).take(5) },
                                    label = { Text(l("Порт", "Port")) },
                                    singleLine = true,
                                    isError = !portOk,
                                    modifier = Modifier.width(92.dp),
                                )
                            }
                            OutlinedTextField(
                                value = user,
                                onValueChange = { user = it.trim() },
                                label = { Text(l("Пользователь SSH", "SSH user")) },
                                singleLine = true,
                                isError = user.isNotBlank() && !userOk,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(l("Бот для подключения", "Bot to connect"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                                Box(Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { projectMenu = true },
                                        enabled = projects.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.SmartToy, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            selectedProject?.name ?: l("Нет доступных ботов", "No bots available"),
                                            Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(Icons.Default.ArrowDropDown, null)
                                    }
                                    DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }) {
                                        projects.forEach { project ->
                                            DropdownMenuItem(
                                                text = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                onClick = { projectId = project.id; projectMenu = false },
                                                leadingIcon = { Icon(if (project.id == projectId) Icons.Default.Check else Icons.Default.SmartToy, null) },
                                            )
                                        }
                                    }
                                }
                                if (selectedProject == null) {
                                    Text(
                                        l("Бот не выбран — будет выполнена только подготовка сервера.", "No bot selected — only server preparation will run."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    WizardToggle(
                                        title = l("Установить Python и зависимости", "Install Python and dependencies"),
                                        subtitle = if (request().project?.language == com.bot.telegram.constructor.model.BotLanguage.CPP) "C++20, libcurl, git, curl (apt/dnf/yum)" else l("python3, pip, venv, git, curl (apt/dnf/yum)", "python3, pip, venv, git, curl (apt/dnf/yum)"),
                                        checked = installDeps,
                                        onChange = { installDeps = it },
                                    )
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                                    WizardToggle(
                                        title = l("Настроить автозапуск (systemd)", "Set up autostart (systemd)"),
                                        subtitle = l("Служба перезапускает бота 24/7", "Service restarts the bot 24/7"),
                                        checked = systemd,
                                        onChange = { systemd = it },
                                    )
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                                    WizardToggle(
                                        title = l("Открыть порты 80 и 443", "Open ports 80 and 443"),
                                        subtitle = l("Для вебхуков и Mini App через firewall", "For webhooks and Mini Apps via firewall"),
                                        checked = firewall,
                                        onChange = { firewall = it },
                                    )
                                }
                            }
                            Text(
                                l(
                                    "Понадобится SSH-доступ по ключу (ssh-agent или ~/.ssh/id_*). Команды выполняются на сервере от имени указанного пользователя; для systemd и установки пакетов обычно нужен root или sudo.",
                                    "Requires key-based SSH access (ssh-agent or ~/.ssh/id_*). Commands run on the server as the specified user; systemd and package installation usually need root or sudo."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        1 -> {
                            val req = request()
                            Text(
                                l("Проверьте план. Скрипт будет выполнен через SSH в папке проекта бота.", "Review the plan. The script runs over SSH from the bot project folder."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                            )
                            Surface(shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${req.user}@${req.host}:${req.port}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        l("Каталог на сервере: ", "Server folder: ") + VpsDeployScript.appDir(req.project),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                    Text(
                                        l("Бот: ", "Bot: ") + (req.project?.name ?: l("только подготовка сервера", "server preparation only")),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = cs.surfaceContainerLowest,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SelectionContainer {
                                    Text(
                                        VpsDeployScript.localDeployScript(req, isRu),
                                        Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                    )
                                }
                            }
                        }
                        else -> {
                            val ok = finished
                            if (running) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text(l("Выполняется установка и подключение бота...", "Installing and connecting the bot..."), style = MaterialTheme.typography.bodyMedium)
                                }
                            } else if (ok != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = if (ok) cs.primaryContainer else cs.errorContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null, tint = if (ok) cs.onPrimaryContainer else cs.onErrorContainer)
                                        Text(
                                            if (ok) l("Процесс запущен на VPS. Проверьте подключение в логах.", "Process started on VPS. Check logs for connectivity.")
                                            else l("Не удалось завершить подключение.", "Failed to complete the connection."),
                                            color = if (ok) cs.onPrimaryContainer else cs.onErrorContainer,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = cs.surfaceContainerLowest,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 280.dp).verticalScroll(logScroll).padding(12.dp)) {
                                    logs.forEach { line ->
                                        Text(
                                            line,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                            color = when {
                                                line.contains("ОШИБКА") || line.contains("ERROR") || line.contains("failed", true) -> cs.error
                                                line.startsWith("[VPS]") || line.startsWith("[Constructor]") -> cs.primary
                                                else -> cs.onSurface
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (step) {
                        0 -> {
                            Spacer(Modifier.weight(1f))
                            BotButton(onDismiss, variant = BotButtonVariant.Text) { Text(l("Отмена", "Cancel")) }
                            BotButton({ step = 1 }, enabled = valid, variant = BotButtonVariant.Filled) {
                                Text(l("Далее", "Next"))
                            }
                        }
                        1 -> {
                            BotButton({ step = 0 }, variant = BotButtonVariant.Text) { Text(l("Назад", "Back")) }
                            Spacer(Modifier.weight(1f))
                            if (onCopy != null) {
                                BotButton({ onCopy(VpsDeployScript.localDeployScript(request(), isRu)) }, variant = BotButtonVariant.Outlined) {
                                    Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(l("Копировать скрипт", "Copy script"))
                                }
                            }
                            BotButton(::startDeploy, variant = BotButtonVariant.Filled) {
                                Icon(Icons.Default.RocketLaunch, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(l("Установить и подключить", "Install & connect"))
                            }
                        }
                        else -> {
                            if (running) {
                                Spacer(Modifier.weight(1f))
                                Text(l("Не закрывайте окно...", "Keep this window open..."), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                            } else {
                                if (finished == false) {
                                    BotButton({ step = 1 }, variant = BotButtonVariant.Tonal) { Text(l("Назад", "Back")) }
                                    Spacer(Modifier.weight(1f))
                                    BotButton(::startDeploy, variant = BotButtonVariant.Filled) { Text(l("Повторить", "Retry")) }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                BotButton(onDismiss, variant = BotButtonVariant.Filled) { Text(l("Готово", "Done")) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
