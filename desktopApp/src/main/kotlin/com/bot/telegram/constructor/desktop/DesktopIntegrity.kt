package com.bot.telegram.constructor.desktop

import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.runtime.BotProjectPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Full environment integrity check and package update for the desktop terminal:
 * verifies base tools and Python stdlib, repairs the managed runtime venv and
 * upgrades pip + bot packages, then refreshes dependencies of project venvs.
 */
object DesktopIntegrity {
    private suspend fun runCommand(
        cmd: List<String>,
        dir: File? = null,
        timeoutSec: Long = 120,
        onLine: (suspend (String) -> Unit)? = null,
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        if (dir != null) pb.directory(dir)
        pb.environment()["TERM"] = "dumb"
        val proc = try {
            pb.start()
        } catch (e: Exception) {
            return@withContext -1 to (e.localizedMessage ?: "Failed to start process")
        }
        runCatching { proc.outputStream.close() }
        val output = StringBuilder()
        val reader = kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(output) { output.appendLine(line) }
                        if (onLine != null) runBlocking { onLine(line.take(400)) }
                    }
                }
            }
        }
        val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!finished) proc.destroyForcibly()
        reader.join(2000)
        val code = if (finished) runCatching { proc.exitValue() }.getOrDefault(-1) else -1
        code to synchronized(output) { output.toString() }
    }

    suspend fun verifyAndUpdate(
        projects: List<BotProject>,
        isRu: Boolean,
        onLine: suspend (String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        fun l(ru: String, en: String) = if (isRu) ru else en
        try {
            onLine(l("[Проверка] Проверка целостности окружения...", "[Check] Verifying environment integrity..."))
            var ok = true
            val python = runCatching { DesktopBotManager.findPython3() }.getOrDefault("").ifBlank { "python3" }
            val compiler = runCatching { DesktopBotManager.findCppCompiler() }.getOrDefault("").ifBlank { "clang++" }

            val bashCmd = if (DesktopPlatform.isWindows) listOf("cmd.exe", "/c", "ver")
            else listOf("bash", "-lc", "bash --version | head -n 1")
            val probes = listOf(
                Triple("bash", bashCmd, true),
                Triple("python3", listOf(python, "--version"), true),
                Triple("pip", listOf(python, "-m", "pip", "--version"), false),
                Triple("compiler", listOf(compiler, "--version"), true),
                Triple("git", listOf("git", "--version"), false),
                Triple("ssh", listOf("ssh", "-V"), false),
            )
            for ((label, cmd, required) in probes) {
                val (code, out) = runCommand(cmd, null, 30)
                val first = out.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().take(160)
                if (code == 0) {
                    onLine(l("[Проверка] $label: ", "[Check] $label: ") + first.ifBlank { l("OK", "OK") })
                } else if (required) {
                    ok = false
                    onLine(l("[Ошибка] $label не найден или не работает", "[Error] $label is missing or broken") + (if (first.isNotBlank()) " · $first" else ""))
                } else {
                    onLine(l("[Предупреждение] $label недоступен — некоторые функции могут не работать", "[Warning] $label is not available — some features may not work"))
                }
            }

            val (pyCode, pyOut) = runCommand(
                listOf(python, "-c", "import ssl, sqlite3, venv, json, urllib.request; print('Python runtime OK')"),
                null, 60,
            )
            if (pyCode == 0) {
                onLine(l("[Проверка] Библиотеки Python (ssl, sqlite3, venv): OK", "[Check] Python libraries (ssl, sqlite3, venv): OK"))
            } else {
                ok = false
                onLine(l("[Ошибка] Проверка библиотек Python не пройдена: ", "[Error] Python library check failed: ") + pyOut.trim().take(200))
            }

            val root = BotProjectPaths.getAppDataRoot()
            if (root.isDirectory && root.canWrite()) {
                onLine(l("[Проверка] Каталог данных доступен для записи: ", "[Check] Data folder is writable: ") + root.absolutePath)
            } else {
                ok = false
                onLine(l("[Ошибка] Каталог данных недоступен для записи: ", "[Error] Data folder is not writable: ") + root.absolutePath)
            }

            // Managed runtime venv: create if needed, then upgrade pip and core bot packages.
            val runtimeVenv = File(File(root, "runtime"), "venv")
            val venvPython = File(runtimeVenv, if (DesktopPlatform.isWindows) "Scripts/python.exe" else "bin/python")
            if (!venvPython.isFile) {
                onLine(l("[Пакеты] Создание окружения Constructor Runtime...", "[Packages] Creating Constructor Runtime environment..."))
                val (code, out) = runCommand(listOf(python, "-m", "venv", runtimeVenv.absolutePath), null, 240, onLine = { line -> onLine(line) })
                if (code != 0) {
                    ok = false
                    onLine(l("[Ошибка] Не удалось создать окружение: ", "[Error] Failed to create environment: ") + out.trim().takeLast(200))
                }
            }
            if (venvPython.isFile) {
                onLine(l("[Пакеты] Обновление pip, setuptools и wheel...", "[Packages] Updating pip, setuptools and wheel..."))
                var (code, _) = runCommand(
                    listOf(venvPython.absolutePath, "-m", "pip", "install", "--disable-pip-version-check", "--upgrade", "pip", "setuptools", "wheel"),
                    null, 600, onLine = { line -> onLine(line) },
                )
                if (code != 0) {
                    ok = false
                    onLine(l("[Ошибка] Не удалось обновить pip (код $code)", "[Error] Failed to update pip (code $code)"))
                }
                onLine(l("[Пакеты] Обновление базовых пакетов ботов...", "[Packages] Updating core bot packages..."))
                val (pkgCode, _) = runCommand(
                    listOf(
                        venvPython.absolutePath, "-m", "pip", "install", "--disable-pip-version-check",
                        "--upgrade", "--prefer-binary", "pyTelegramBotAPI", "python-dotenv", "requests",
                    ),
                    null, 900, onLine = { line -> onLine(line) },
                )
                if (pkgCode != 0) {
                    ok = false
                    onLine(l("[Ошибка] Не удалось обновить пакеты (код $pkgCode)", "[Error] Failed to update packages (code $pkgCode)"))
                } else {
                    onLine(l("[Пакеты] Базовые пакеты обновлены.", "[Packages] Core packages updated."))
                }
            }

            // Refresh per-project virtual environments.
            for (project in projects) {
                val projectDir = BotProjectPaths.getProjectDir(project)
                val projectPython = File(projectDir, if (DesktopPlatform.isWindows) ".venv/Scripts/python.exe" else ".venv/bin/python")
                if (!projectPython.isFile) continue
                onLine(l("[Пакеты] ${project.name}: обновление зависимостей...", "[Packages] ${project.name}: updating dependencies..."))
                val (pipCode, _) = runCommand(
                    listOf(projectPython.absolutePath, "-m", "pip", "install", "--disable-pip-version-check", "--upgrade", "pip"),
                    projectDir, 300, onLine = { line -> onLine(line) },
                )
                if (pipCode != 0) onLine(l("[Предупреждение] ${project.name}: pip не обновлён", "[Warning] ${project.name}: pip was not updated"))
                val requirements = File(projectDir, "requirements.txt")
                if (requirements.isFile && requirements.readText().isNotBlank()) {
                    val (reqCode, _) = runCommand(
                        listOf(projectPython.absolutePath, "-m", "pip", "install", "--disable-pip-version-check", "--upgrade", "--prefer-binary", "-r", requirements.absolutePath),
                        projectDir, 900, onLine = { line -> onLine(line) },
                    )
                    if (reqCode != 0) {
                        ok = false
                        onLine(l("[Ошибка] ${project.name}: не удалось обновить зависимости (код $reqCode)", "[Error] ${project.name}: failed to update dependencies (code $reqCode)"))
                    }
                }
            }

            val message = if (ok) l("[Constructor] Проверка завершена успешно.", "[Constructor] Verification completed successfully.")
            else l("[Constructor] Проверка завершилась с ошибками.", "[Constructor] Verification finished with errors.")
            onLine(message)
            ok
        } catch (failure: Exception) {
            onLine((if (isRu) "[Ошибка] " else "[Error] ") + (failure.localizedMessage ?: failure::class.simpleName.orEmpty()))
            false
        }
    }
}
