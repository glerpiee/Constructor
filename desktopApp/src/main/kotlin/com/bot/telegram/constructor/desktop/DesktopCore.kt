package com.bot.telegram.constructor.desktop

import com.bot.telegram.constructor.model.withViewport
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotLogFormatter
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.PluginDefinition
import com.bot.telegram.constructor.runtime.BotProjectPaths
import com.google.gson.Gson
import kotlinx.coroutines.sync.withLock
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.OutputStream
import java.net.URI
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.prefs.Preferences
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class BotRunStatus {
    STOPPED, STARTING, RUNNING, PAUSED, ERROR
}

data class DesktopBotRuntimeState(
    val projectId: String,
    val projectName: String,
    val status: BotRunStatus = BotRunStatus.STOPPED,
    val pid: Long = -1L,
    val startedAt: Long = 0L,
    val logs: List<String> = emptyList(),
    val activityHistory: List<Float> = listOf(0.15f, 0.25f, 0.2f, 0.45f, 0.35f, 0.6f, 0.5f)
)

object DesktopPlatform {
    private val osName = System.getProperty("os.name").orEmpty().lowercase()
    val isWindows: Boolean = osName.contains("win")
    val isMac: Boolean = osName.contains("mac")
    val isLinux: Boolean = !isWindows && !isMac
    val osArch: String = System.getProperty("os.arch").orEmpty().ifBlank { "x64" }

    val displayRuntimeLabel: String
        get() = when {
            isWindows -> "Windows ($osArch)"
            isMac -> if (osArch in setOf("arm64", "aarch64")) "macOS · Apple Silicon" else "macOS · Intel x64"
            else -> "Linux ($osArch)"
        }
}

class DesktopRepository {
    private val gson: Gson = com.bot.telegram.constructor.model.WorkspaceFiles.gson
    private val rootDir = BotProjectPaths.getAppDataRoot()
    private val writeLock = kotlinx.coroutines.sync.Mutex()
    private val projectsFile = File(rootDir, "bot_projects.json")
    private val pluginsFile = File(rootDir, "plugins.json")
    private val prefs: Preferences = Preferences.userRoot().node("com/bot/telegram/constructor/desktop")

    private val _projectsFlow = MutableStateFlow<List<BotProject>>(emptyList())
    val projectsFlow: StateFlow<List<BotProject>> = _projectsFlow.asStateFlow()

    init {
        loadProjectsSync()
    }

    private fun loadProjectsSync() {
        if (!projectsFile.exists()) {
            _projectsFlow.value = emptyList()
            saveProjectsToFile(emptyList())
            return
        }
        try {
            val json = projectsFile.readText(Charsets.UTF_8)
            val type = object : TypeToken<List<BotProject>>() {}.type
            val list: List<BotProject>? = gson.fromJson(json, type)
            _projectsFlow.value = list ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            _projectsFlow.value = emptyList()
        }
    }

    private fun saveProjectsToFile(list: List<BotProject>) {
        com.bot.telegram.constructor.model.WorkspaceFiles.replace(projectsFile, gson.toJson(list))
    }

    suspend fun saveViewport(id: String, x: Float, y: Float, zoom: Float, density: Float) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val projects = _projectsFlow.value.toMutableList()
            val index = projects.indexOfFirst { it.id == id }
            if (index < 0) return@withLock
            val current = projects[index]
            val next = current.withViewport(x, y, zoom, density)
            if (next == current) return@withLock
            projects[index] = next
            saveProjectsToFile(projects)
            _projectsFlow.value = projects
        }
    }

    suspend fun saveProject(project: BotProject) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val current = _projectsFlow.value.toMutableList()
            val idx = current.indexOfFirst { it.id == project.id }
            val updated = project.copy(updatedAt = System.currentTimeMillis())
            if (idx >= 0) current[idx] = updated else current.add(0, updated)
            saveProjectsToFile(current)
            _projectsFlow.value = current
        }
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val current = _projectsFlow.value.filter { it.id != id }
            saveProjectsToFile(current)
            _projectsFlow.value = current
            runCatching { BotProjectPaths.getProjectDir(id).deleteRecursively() }
        }
    }

    fun loadPlugins(): List<PluginDefinition> {
        val stored: List<PluginDefinition> = if (!pluginsFile.exists()) emptyList() else try {
            val json = pluginsFile.readText(Charsets.UTF_8)
            val type = object : TypeToken<List<PluginDefinition>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val ensured = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(stored)
        if (!pluginsFile.exists() || ensured != stored) {
            com.bot.telegram.constructor.model.WorkspaceFiles.replace(pluginsFile, gson.toJson(ensured))
        }
        return ensured
    }

    fun savePlugins(list: List<PluginDefinition>) {
        val ensured = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(list)
        com.bot.telegram.constructor.model.WorkspaceFiles.replace(pluginsFile, gson.toJson(ensured))
    }

    suspend fun exportProjectToZip(project: BotProject, outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val allFiles = CodeGenerator.getAllProjectFiles(project)
        ZipOutputStream(outputStream).use { zip ->
            for ((filePath, content) in allFiles) {
                zip.putNextEntry(ZipEntry(filePath))
                if (content.startsWith("data:base64,")) {
                    val bytes = Base64.getDecoder().decode(content.removePrefix("data:base64,"))
                    zip.write(bytes)
                } else {
                    zip.write(content.toByteArray(Charsets.UTF_8))
                }
                zip.closeEntry()
            }
        }
    }

    fun writeProjectFilesToDisk(project: BotProject): File {
        val projectDir = BotProjectPaths.getProjectDir(project)
        projectDir.mkdirs()
        val allFiles = CodeGenerator.getAllProjectFiles(project)
        for ((fileName, fileContent) in allFiles) {
            val f = com.bot.telegram.constructor.util.ZipArchive.resolveInside(projectDir,fileName)
            f.parentFile?.mkdirs()
            if (fileContent.startsWith("data:base64,")) {
                val bytes = Base64.getDecoder().decode(fileContent.removePrefix("data:base64,"))
                f.writeBytes(bytes)
            } else {
                f.writeText(fileContent, Charsets.UTF_8)
            }
            if (fileName.endsWith(".sh")) f.setExecutable(true, false)
        }
        return projectDir
    }

    fun getThemeMode(): String = prefs.get("theme_mode", "system")
    fun saveThemeMode(mode: String) = prefs.put("theme_mode", mode)

    fun getColorPreset(): String = prefs.get("color_preset", "dynamic")
    fun saveColorPreset(preset: String) = prefs.put("color_preset", preset)



    fun isRuntimeSetupEnabled(): Boolean = prefs.getBoolean("runtime_setup_enabled", false)
    fun saveRuntimeSetupEnabled(enabled: Boolean) = prefs.putBoolean("runtime_setup_enabled", enabled)

    fun isLiteGraphicsMode(): Boolean = prefs.getBoolean("lite_graphics_mode", false)
    fun saveLiteGraphicsMode(enabled: Boolean) = prefs.putBoolean("lite_graphics_mode", enabled)



    fun getWindowPlacement(): String = prefs.get("window_placement", "Floating")
    fun saveWindowPlacement(placement: String) = prefs.put("window_placement", placement)

    fun getWindowWidth(): Float = prefs.getFloat("window_width", 1120f)
    fun getWindowHeight(): Float = prefs.getFloat("window_height", 780f)
    fun saveWindowSize(w: Float, h: Float) {
        prefs.putFloat("window_width", w)
        prefs.putFloat("window_height", h)
    }

    fun getCornerRounding(): Float = prefs.getFloat("corner_rounding", 22f)
    fun saveCornerRounding(value: Float) = prefs.putFloat("corner_rounding", value)

    fun getAppLanguage(): String = prefs.get("app_language", "ru")
    fun saveAppLanguage(lang: String) = prefs.put("app_language", lang)

    fun getAppIconKey(): String = prefs.get("app_icon_key", "default")
    fun saveAppIconKey(key: String) = prefs.put("app_icon_key", key)

    fun loadAppearanceState(): com.bot.telegram.constructor.ui.theme.AppAppearanceState {
        return com.bot.telegram.constructor.ui.theme.AppAppearanceState(
            backgroundMode = com.bot.telegram.constructor.ui.theme.AppBackgroundMode.fromKey(prefs.get("bg_mode", "standard")),
            customPrimaryColorArgb = prefs.getLong("bg_primary_argb", 0xFF191C2B),
            customSecondaryColorArgb = prefs.getLong("bg_secondary_argb", 0xFF0E1017),
            customPhotoPath = prefs.get("bg_photo_path", "").ifBlank { null },
            photoDimmer = prefs.getFloat("bg_photo_dimmer", 0.45f),

            reduceMotion = prefs.getBoolean("reduce_motion", false),
            amoled = prefs.getBoolean("amoled", false),
            textScale = prefs.getFloat("text_scale", 1f).coerceIn(0.85f, 1.3f),
            dynamicFromBackground = prefs.getBoolean("dynamic_from_bg", true),
            customSeedArgb = prefs.getLong("custom_seed_argb", -1L).takeIf { it != -1L },
        )
    }

    fun saveAppearanceState(state: com.bot.telegram.constructor.ui.theme.AppAppearanceState) {
        prefs.put("bg_mode", state.backgroundMode.storageKey)
        prefs.putLong("bg_primary_argb", state.customPrimaryColorArgb)
        prefs.putLong("bg_secondary_argb", state.customSecondaryColorArgb)
        prefs.put("bg_photo_path", state.customPhotoPath.orEmpty())
        prefs.putFloat("bg_photo_dimmer", state.photoDimmer)
        prefs.putBoolean("reduce_motion", state.reduceMotion)
        prefs.putBoolean("amoled", state.amoled)
        prefs.putFloat("text_scale", state.textScale)
        prefs.putBoolean("dynamic_from_bg", state.dynamicFromBackground)
        val customSeed = state.customSeedArgb
        if (customSeed != null) prefs.putLong("custom_seed_argb", customSeed)
        else prefs.remove("custom_seed_argb")
    }

    fun hasSeenGuide(): Boolean = prefs.getBoolean("has_seen_guide", false)
    fun setSeenGuide(seen: Boolean) = prefs.putBoolean("has_seen_guide", seen)

    private fun persistMemoryField(key: String, value: String) {
        runCatching {
            val memFile = File(rootDir, "app_memory.json")
            val current = if (memFile.exists()) {
                gson.fromJson<MutableMap<String, String>>(memFile.readText(), object : TypeToken<MutableMap<String, String>>() {}.type)
                    ?: mutableMapOf()
            } else mutableMapOf()
            current[key] = value
            memFile.writeText(gson.toJson(current), Charsets.UTF_8)
        }
    }

    fun getBotAvatarFile(botId: String): File {
        val dir = File(rootDir, "avatars").apply { mkdirs() }
        return File(dir, "$botId.img")
    }

    fun saveBotAvatar(botId: String, sourceFile: File) {
        runCatching {
            val dest = getBotAvatarFile(botId)
            sourceFile.copyTo(dest, overwrite = true)
        }
    }

    fun clearBotAvatar(botId: String) {
        runCatching { getBotAvatarFile(botId).delete() }
    }
}

object DesktopBotManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processes = ConcurrentHashMap<String, Process>()

    private val _runningBots = MutableStateFlow<Map<String, DesktopBotRuntimeState>>(emptyMap())
    val runningBots: StateFlow<Map<String, DesktopBotRuntimeState>> = _runningBots.asStateFlow()

    fun clearLogs(projectId: String) {
        val cur = _runningBots.value[projectId] ?: return
        _runningBots.value = _runningBots.value + (projectId to cur.copy(logs = emptyList()))
    }

    fun startBot(project: BotProject, repo: DesktopRepository) {
        stopBot(project.id)
        scope.launch {
            val isRu = repo.getAppLanguage() == "ru"
            val logs = mutableListOf(
                BotLogFormatter.stamp(
                    "Constructor",
                    if (isRu) "Подготовка окружения для «${project.name}»..."
                    else "Preparing local runtime for '${project.name}'..."
                ),
                BotLogFormatter.stamp(
                    "INFO",
                    if (isRu) "Рабочая папка: ${BotProjectPaths.getProjectDir(project).absolutePath}"
                    else "Working dir: ${BotProjectPaths.getProjectDir(project).absolutePath}"
                )
            )
            updateState(
                DesktopBotRuntimeState(
                    projectId = project.id,
                    projectName = project.name,
                    status = BotRunStatus.STARTING,
                    startedAt = System.currentTimeMillis(),
                    logs = logs.toList()
                )
            )

            try {
                val projectDir = repo.writeProjectFilesToDisk(project)
                val files = CodeGenerator.getAllProjectFiles(project)
                val command: List<String> = when (project.language) {
                    BotLanguage.PYTHON -> {
                        val pythonBin = findPython3()
                        val entryFile = files.keys.find { it == "main.py" }
                            ?: files.keys.find { it == "bot.py" || it == "app.py" || it == "run.py" }
                            ?: files.keys.find { it.endsWith(".py") && !it.contains("__init__") }
                            ?: "main.py"

                        val venvDir = File(projectDir, ".venv")
                        val venvPython = File(venvDir, if (DesktopPlatform.isWindows) "Scripts/python.exe" else "bin/python")
                        val reqFile = File(projectDir, "requirements.txt")
                        val needAutoVenv = repo.isRuntimeSetupEnabled() || (reqFile.exists() && reqFile.readText().isNotBlank())
                        if (needAutoVenv && !venvPython.exists()) {
                            appendLog(project.id, "[INFO] Создание изолированного .venv ($pythonBin)...", isRu)
                            val venvProc = ProcessBuilder(pythonBin, "-m", "venv", ".venv")
                                .directory(projectDir)
                                .redirectErrorStream(true)
                                .start()
                            venvProc.inputStream.bufferedReader().forEachLine { appendLog(project.id, it, isRu) }
                            check(venvProc.waitFor() == 0) { "Не удалось создать .venv" }
                        }

                        if (needAutoVenv && reqFile.exists() && reqFile.readText().isNotBlank() && venvPython.exists()) {
                            appendLog(project.id, "[INFO] Установка зависимостей (--prefer-binary)...", isRu)
                            val pipProc = ProcessBuilder(
                                venvPython.absolutePath, "-m", "pip", "install", "--prefer-binary", "-r", "requirements.txt"
                            ).directory(projectDir).redirectErrorStream(true).start()
                            pipProc.inputStream.bufferedReader().forEachLine { appendLog(project.id, it, isRu) }
                            check(pipProc.waitFor() == 0) { "Не удалось установить зависимости" }
                        } else if (!repo.isRuntimeSetupEnabled()) {
                            appendLog(
                                project.id,
                                if (isRu) "[WARNING] Изолированное окружение .venv не включено. Включите его в Настройки -> Constructor Runtime."
                                else "[WARNING] Isolated .venv runtime is disabled. Enable it in Settings -> Constructor Runtime.",
                                isRu
                            )
                        }

                        val activePy = venvPython.takeIf { it.exists() }?.absolutePath ?: pythonBin
                        appendLog(project.id, "[SUCCESS] Запуск $entryFile...", isRu)
                        listOf(activePy, "-u", entryFile)
                    }
                    BotLanguage.CPP -> {
                        val entryFile = files.keys.find { it == "main.cpp" }
                            ?: files.keys.find { it.endsWith(".cpp") || it.endsWith(".cc") }
                            ?: "main.cpp"
                        val outBin = File(projectDir, if (DesktopPlatform.isWindows) "bot_bin.exe" else "bot_bin").absolutePath
                        val compiler = findCppCompiler()
                        appendLog(project.id, "[INFO] Компиляция C++ ($compiler, $entryFile)...", isRu)
                        val link = if ("telegram.hpp" in files && "graph.json" in files)
                            listOf(if (DesktopPlatform.isWindows) "-lwinhttp" else "-lcurl") else emptyList()
                        val compile = ProcessBuilder(listOf(compiler,"-std=c++20","-O2","./$entryFile","-o",outBin) + link)
                            .directory(projectDir).redirectErrorStream(true).start()
                        compile.inputStream.bufferedReader().forEachLine { appendLog(project.id, it, isRu) }
                        val exit = compile.waitFor()
                        if (exit != 0) {
                            appendLog(project.id, "[ERROR] Ошибка компиляции C++ (код $exit)", isRu)
                            markStatus(project.id, BotRunStatus.ERROR)
                            return@launch
                        }
                        appendLog(project.id, "[SUCCESS] Сборка C++ завершена успешно.", isRu)
                        listOf(outBin)
                    }
                }

                val pb = ProcessBuilder(command)
                    .directory(projectDir)
                    .redirectErrorStream(true)

                pb.environment()["PYTHONUNBUFFERED"] = "1"
                pb.environment()["PYTHONIOENCODING"] = "utf-8"

                // Подгружаем переменные из .env (включая CLIENT_BOT_TOKEN, ADMIN_BOT_TOKEN и др.)
                val envFile = File(projectDir, ".env")
                if (envFile.exists()) {
                    envFile.readLines().forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
                            val key = trimmed.substringBefore("=").trim()
                            val value = trimmed.substringAfter("=").trim().trim('"').trim('\'')
                            pb.environment()[key] = value
                        }
                    }
                }

                val process = pb.start()
                processes[project.id] = process
                val pid = runCatching { process.pid() }.getOrDefault(-1L)
                updateState(
                    _runningBots.value[project.id]?.copy(
                        status = BotRunStatus.RUNNING,
                        pid = pid
                    ) ?: DesktopBotRuntimeState(project.id, project.name, BotRunStatus.RUNNING, pid)
                )

                process.inputStream.bufferedReader().use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        appendLog(project.id, line ?: "", isRu)
                    }
                }

                val code = process.waitFor()
                processes.remove(project.id)
                appendLog(
                    project.id,
                    if (code == 0) {
                        if (isRu) "[Constructor] Процесс завершён корректно (код 0)"
                        else "[Constructor] Process exited cleanly (code 0)"
                    } else {
                        if (isRu) "[ERROR] Процесс завершился с ошибкой (код $code). Проверьте сообщения выше."
                        else "[ERROR] Process exited with error (code $code). Check messages above."
                    },
                    isRu
                )
                markStatus(project.id, if (code == 0) BotRunStatus.STOPPED else BotRunStatus.ERROR)
            } catch (e: Exception) {
                appendLog(project.id, "[ERROR] ${e.localizedMessage ?: e.javaClass.simpleName}", isRu)
                markStatus(project.id, BotRunStatus.ERROR)
            }
        }
    }

    fun pauseBot(projectId: String) {
        val p = processes[projectId] ?: return
        if (DesktopPlatform.isWindows) {
            appendLog(projectId, "[WARNING] Пауза SIGSTOP не поддерживается в Windows; используйте кнопку Стоп.")
            return
        }
        runCatching {
            val pid = p.pid()
            ProcessBuilder("kill", "-STOP", pid.toString()).start().waitFor()
            appendLog(projectId, "[Constructor] Бот поставлен на паузу (SIGSTOP)")
            markStatus(projectId, BotRunStatus.PAUSED)
        }
    }

    fun resumeBot(projectId: String) {
        val p = processes[projectId] ?: return
        if (DesktopPlatform.isWindows) return
        runCatching {
            val pid = p.pid()
            ProcessBuilder("kill", "-CONT", pid.toString()).start().waitFor()
            appendLog(projectId, "[Constructor] Работа бота возобновлена (SIGCONT)")
            markStatus(projectId, BotRunStatus.RUNNING)
        }
    }

    fun stopBot(projectId: String) {
        val p = processes.remove(projectId)
        if (p != null && p.isAlive) {
            runCatching {
                val pid = p.pid()
                if (DesktopPlatform.isWindows) {
                    ProcessBuilder("taskkill", "/PID", pid.toString(), "/T", "/F").start().waitFor()
                } else {
                    ProcessBuilder("kill", "-CONT", pid.toString()).start().waitFor()
                }
            }
            runCatching { p.descendants().forEach { it.destroyForcibly() } }
            p.destroy()
            if (p.isAlive) p.destroyForcibly()
            appendLog(projectId, "[Constructor] Бот остановлен")
        }
        markStatus(projectId, BotRunStatus.STOPPED)
    }

    private fun updateState(state: DesktopBotRuntimeState) {
        _runningBots.value = _runningBots.value + (state.projectId to state)
    }

    private fun markStatus(projectId: String, status: BotRunStatus) {
        val cur = _runningBots.value[projectId] ?: return
        _runningBots.value = _runningBots.value + (projectId to cur.copy(status = status))
    }

    private fun appendLog(projectId: String, line: String, isRu: Boolean = true) {
        val cur = _runningBots.value[projectId] ?: return
        val formatted = BotLogFormatter.formatLine(line, isRu)
        if (formatted.isEmpty()) return
        val nextLogs = (cur.logs + formatted).takeLast(500)
        val pulse = (0.25f + (line.length % 65) / 100f).coerceIn(0.15f, 0.95f)
        val nextHistory = (cur.activityHistory.drop(1) + pulse)
        _runningBots.value = _runningBots.value + (projectId to cur.copy(logs = nextLogs, activityHistory = nextHistory))
    }

    fun findPython3(): String {
        if (DesktopPlatform.isWindows) {
            val winCandidates = mutableListOf("py", "python", "python3")
            val localApp = System.getenv("LOCALAPPDATA").orEmpty()
            if (localApp.isNotBlank()) {
                listOf("Python313", "Python312", "Python311", "Python310").forEach { ver ->
                    winCandidates.add("$localApp\\Programs\\Python\\$ver\\python.exe")
                }
            }
            return winCandidates.firstOrNull { cand ->
                cand.contains("\\") && File(cand).exists() || !cand.contains("\\") && runCatching {
                    val p = ProcessBuilder(cand, "--version").redirectErrorStream(true).start()
                    p.waitFor() == 0
                }.getOrDefault(false)
            } ?: "python"
        }
        val candidates = listOf("/opt/homebrew/bin/python3", "/usr/local/bin/python3", "/usr/bin/python3", "python3")
        return candidates.firstOrNull { path ->
            path == "python3" || File(path).exists()
        } ?: "python3"
    }

    fun findCppCompiler(): String {
        val candidates = if (DesktopPlatform.isWindows) {
            listOf("g++", "clang++")
        } else {
            listOf("clang++", "g++")
        }
        return candidates.firstOrNull { cmd ->
            runCatching { ProcessBuilder(cmd, "--version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)
        } ?: candidates.first()
    }

    fun getPythonVersion(): String = runCatching {
        val bin = findPython3()
        val cmd = if (DesktopPlatform.isWindows && bin == "py") listOf("py", "-3", "--version") else listOf(bin, "--version")
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        if (p.waitFor() == 0 && out.isNotBlank()) out else "Python (не найден)"
    }.getOrDefault("Python (не найден)")

    fun getClangVersion(): String = runCatching {
        val comp = findCppCompiler()
        val p = ProcessBuilder(comp, "--version").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readLine()?.trim()
        if (p.waitFor() == 0 && !out.isNullOrBlank()) out else comp
    }.getOrDefault("C++ Compiler")
}

object DesktopUtils {
    fun copyToClipboard(text: String) {
        runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            clipboard.setContents(StringSelection(text), null)
        }
    }

    fun openUrl(url: String) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            } else if (DesktopPlatform.isWindows) {
                ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
            } else if (DesktopPlatform.isMac) {
                ProcessBuilder("open", url).start()
            } else {
                ProcessBuilder("xdg-open", url).start()
            }
        }
    }

    fun pickFile(title: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
        dialog.isVisible = true
        val dir = dialog.directory ?: return null
        val file = dialog.file ?: return null
        return File(dir, file)
    }

    fun saveFile(title: String, defaultName: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
        dialog.file = defaultName
        dialog.isVisible = true
        val dir = dialog.directory ?: return null
        val file = dialog.file ?: return null
        return File(dir, file)
    }
}
