package com.bot.telegram.constructor.runtime

import android.content.Context
import android.util.Log
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.BotLogFormatter
import com.bot.telegram.constructor.model.BotProject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

enum class BotStatus {
    STOPPED,
    STARTING,
    RUNNING,
    PAUSED,
    ERROR
}

data class BotRuntimeState(
    val projectId: String,
    val projectName: String,
    val language: String = "Python",
    val pid: Int = -1,
    val status: BotStatus = BotStatus.STOPPED,
    val startedAt: Long = 0L,
    val logs: List<String> = emptyList(),
    val error: String? = null
)

object BotProcessManager {
    private const val TAG = "BotProcessManager"
    private const val MAX_LOG_LINES = 1000

    private val activeProcesses = ConcurrentHashMap<String, Process>()
    private val botScopes = ConcurrentHashMap<String, CoroutineScope>()

    private val _runningBots = MutableStateFlow<Map<String, BotRuntimeState>>(emptyMap())
    val runningBots: StateFlow<Map<String, BotRuntimeState>> = _runningBots.asStateFlow()

    fun isBotRunning(projectId: String): Boolean {
        val state = _runningBots.value[projectId]
        return state?.status == BotStatus.RUNNING
    }

    fun getBotState(projectId: String): BotRuntimeState? = _runningBots.value[projectId]

    fun getLogs(projectId: String): List<String> {
        return _runningBots.value[projectId]?.logs ?: emptyList()
    }

    fun clearLogs(projectId: String) {
        val current = _runningBots.value[projectId] ?: return
        _runningBots.value = _runningBots.value + (projectId to current.copy(logs = emptyList()))
    }

    suspend fun startBot(context: Context, project: BotProject): Result<Int> = withContext(Dispatchers.IO) {
        if (!ConstructorRuntime.isInstalled(context)) {
            return@withContext Result.failure(IllegalStateException("Встроенная среда Linux/Python не установлена"))
        }

        stopBot(context, project.id)

        // 0. Валидация безопасности стека (только Python и C++)
        if (!com.bot.telegram.constructor.validator.ProjectSecurityValidator.isLanguageSupported(project.language)) {
            val errorMsg = "Язык ${project.language.title} не поддерживается. Разрешены только Python и C++."
            return@withContext Result.failure(SecurityException(errorMsg))
        }

        val projectDir = BotProjectPaths.getProjectDir(context, project)
        val termuxPath = BotProjectPaths.getTermuxProjectPath(project.id)

        // 1. Экспортируем все файлы проекта в изолированную директорию
        val projectFiles = try {
            CodeGenerator.getAllProjectFiles(project)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        val securityCheck = com.bot.telegram.constructor.validator.ProjectSecurityValidator.validateProjectFiles(projectFiles)
        if (!securityCheck.isAllowed) {
            return@withContext Result.failure(SecurityException(securityCheck.errorMessage))
        }
        for ((fileName, content) in projectFiles) {
            val file = com.bot.telegram.constructor.util.ZipArchive.resolveInside(projectDir,fileName)
            file.parentFile?.mkdirs()
            if (content.startsWith("data:base64,")) {
                val bytes = android.util.Base64.decode(content.removePrefix("data:base64,"), android.util.Base64.DEFAULT)
                file.writeBytes(bytes)
            } else {
                file.writeText(content, Charsets.UTF_8)
            }
            if (fileName.endsWith(".sh")) {
                file.setExecutable(true, false)
            }
        }

        // Обновляем состояние на STARTING
        val initialLogs = mutableListOf<String>()
        initialLogs.add("[Constructor] Подготовка изолированной среды проекта '${project.name}' (${project.id}).")
        initialLogs.add("[Constructor] Каталог: $termuxPath")
        initialLogs.add("[Constructor] Запуск окружения и бота...")

        val botLangTitle = (project.language ?: com.bot.telegram.constructor.model.BotLanguage.PYTHON).title

        _runningBots.value = _runningBots.value + (project.id to BotRuntimeState(
            projectId = project.id,
            projectName = project.name,
            language = botLangTitle,
            status = BotStatus.STARTING,
            startedAt = System.currentTimeMillis(),
            logs = initialLogs
        ))

        val logFile = File(projectDir, "bot.log")
        val logOutputStream = FileOutputStream(logFile, true)
        var hadNativeBuildError = false
        var buildErrorPkg = "pydantic-core"

        try {
            val cmd = if (File(projectDir, "start.sh").exists()) {
                "bash start.sh"
            } else if (project.language == com.bot.telegram.constructor.model.BotLanguage.CPP) {
                "make && ./bot"
            } else {
                "python3 main.py"
            }

            val process = ConstructorRuntime.executeBashCommand(
                context = context,
                command = cmd,
                workingDir = projectDir
            ) { logLine ->
                if (logLine.contains("maturin", ignoreCase = true) ||
                    logLine.contains("Failed to build", ignoreCase = true) ||
                    logLine.contains("Rust not found", ignoreCase = true) ||
                    logLine.contains("rustup", ignoreCase = true) ||
                    logLine.contains("rustc", ignoreCase = true) ||
                    logLine.contains("metadata-generation-failed", ignoreCase = true)) {
                    hadNativeBuildError = true
                    if (logLine.contains("pydantic", ignoreCase = true)) {
                        buildErrorPkg = "pydantic-core"
                    }
                }
                appendLog(project.id, logLine)
                try {
                    logOutputStream.write((logLine + "\n").toByteArray())
                    logOutputStream.flush()
                } catch (_: Exception) {}
            }

            activeProcesses[project.id] = process

            // Получаем PID (через reflection поля/метода pid)
            val pid = try {
                val field = process.javaClass.getDeclaredField("pid")
                field.isAccessible = true
                field.getInt(process)
            } catch (_: Exception) {
                try {
                    val method = process.javaClass.getMethod("pid")
                    (method.invoke(process) as? Number)?.toInt() ?: -1
                } catch (_: Exception) {
                    -1
                }
            }

            val runningState = BotRuntimeState(
                projectId = project.id,
                projectName = project.name,
                language = botLangTitle,
                pid = pid,
                status = BotStatus.RUNNING,
                startedAt = System.currentTimeMillis(),
                logs = initialLogs + listOf("[Constructor] Процесс запущен (PID: ${if (pid > 0) pid else "активен"})")
            )
            _runningBots.value = _runningBots.value + (project.id to runningState)

            // Запускаем Foreground Service для поддержания процесса в фоне
            BotRuntimeService.startService(context, getActiveBotNames())

            // Отслеживаем завершение процесса
            val scope = CoroutineScope(Dispatchers.IO)
            botScopes[project.id] = scope
            scope.launch {
                try {
                    val exitCode = process.waitFor()
                    if (exitCode != 0 && hadNativeBuildError) {
                        appendLog(project.id, "")
                        val abi = CpuArch.detect().abi
                        appendLog(project.id, "Не удалось собрать $buildErrorPkg для $abi. Проверьте ограничения версий в requirements.txt.")
                        appendLog(project.id, "В комплект входят Python 3.14, aiogram 3.34, Pydantic 2.14 и Telebot 4.38.")
                    }
                    val exitMsg = "[Constructor] Процесс бота завершён (код: $exitCode)"
                    appendLog(project.id, exitMsg)
                    activeProcesses.remove(project.id)

                    val curr = _runningBots.value[project.id]
                    if (curr != null && (curr.status == BotStatus.RUNNING || curr.status == BotStatus.PAUSED)) {
                        _runningBots.value = _runningBots.value + (project.id to curr.copy(
                            status = if (exitCode == 0) BotStatus.STOPPED else BotStatus.ERROR,
                            error = if (exitCode != 0) "Выход с кодом ошибки $exitCode" else null
                        ))
                    }

                    val anyActive = _runningBots.value.values.any { it.status == BotStatus.RUNNING || it.status == BotStatus.PAUSED }
                    if (!anyActive) {
                        BotRuntimeService.stopService(context)
                    } else {
                        BotRuntimeService.updateNotification(context)
                    }
                } catch (_: Exception) {}
                finally {
                    try { logOutputStream.close() } catch (_: Exception) {}
                }
            }

            Result.success(pid)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start bot ${project.name}: ${e.message}", e)
            val errState = BotRuntimeState(
                projectId = project.id,
                projectName = project.name,
                language = botLangTitle,
                status = BotStatus.ERROR,
                logs = initialLogs + listOf("[Constructor] Ошибка запуска: ${e.message}"),
                error = e.localizedMessage
            )
            _runningBots.value = _runningBots.value + (project.id to errState)
            Result.failure(e)
        }
    }

    fun pauseBot(context: Context, projectId: String): Boolean {
        val curr = _runningBots.value[projectId] ?: return false
        if (curr.status != BotStatus.RUNNING) return false
        val pid = curr.pid
        if (pid > 0) {
            try {
                // Send SIGSTOP (19) to process group first, or fallback to pid
                try {
                    android.system.Os.kill(-pid, 19)
                } catch (_: Exception) {
                    android.system.Os.kill(pid, 19)
                }
                appendLog(projectId, "[Constructor] Процесс приостановлен (SIGSTOP).")
                _runningBots.value = _runningBots.value + (projectId to curr.copy(status = BotStatus.PAUSED))
                BotRuntimeService.updateNotification(context)
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pause bot: ${e.message}")
            }
        }
        return false
    }

    fun resumeBot(context: Context, projectId: String): Boolean {
        val curr = _runningBots.value[projectId] ?: return false
        if (curr.status != BotStatus.PAUSED) return false
        val pid = curr.pid
        if (pid > 0) {
            try {
                // Send SIGCONT (18) to process group first, or fallback to pid
                try {
                    android.system.Os.kill(-pid, 18)
                } catch (_: Exception) {
                    android.system.Os.kill(pid, 18)
                }
                appendLog(projectId, "[Constructor] Процесс возобновлён (SIGCONT).")
                _runningBots.value = _runningBots.value + (projectId to curr.copy(status = BotStatus.RUNNING))
                BotRuntimeService.updateNotification(context)
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resume bot: ${e.message}")
            }
        }
        return false
    }

    fun stopBot(context: Context, projectId: String): Boolean {
        val process = activeProcesses.remove(projectId)
        botScopes.remove(projectId)?.cancel()

        val curr = _runningBots.value[projectId]
        val pid = curr?.pid ?: -1

        if (pid > 0) {
            try {
                try {
                    android.system.Os.kill(-pid, 15) // SIGTERM
                } catch (_: Exception) {
                    android.system.Os.kill(pid, 15)
                }
            } catch (_: Exception) {}
        }

        // Проверяем bot.pid внутри изолированной папки проекта
        try {
            val projectDir = BotProjectPaths.getProjectDir(context, projectId)
            val pidFile = File(projectDir, "bot.pid")
            if (pidFile.exists()) {
                val filePid = pidFile.readText().trim().toIntOrNull()
                if (filePid != null && filePid > 0 && filePid != pid) {
                    try {
                        android.system.Os.kill(filePid, 15)
                    } catch (_: Exception) {}
                }
                pidFile.delete()
            }
        } catch (_: Exception) {}

        if (process != null) {
            try {
                process.destroy()
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    process.destroyForcibly()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying process: ${e.message}")
            }
        }

        if (curr != null) {
            val stopLog = "[Constructor] Бот остановлен пользователем."
            _runningBots.value = _runningBots.value + (projectId to curr.copy(
                status = BotStatus.STOPPED,
                pid = -1,
                logs = curr.logs + listOf(stopLog)
            ))
        }

        val anyActive = _runningBots.value.values.any { it.status == BotStatus.RUNNING || it.status == BotStatus.PAUSED }
        if (!anyActive) {
            BotRuntimeService.stopService(context)
        } else {
            BotRuntimeService.updateNotification(context)
        }
        return true
    }

    suspend fun restartBot(context: Context, project: BotProject): Result<Int> {
        stopBot(context, project.id)
        delay(350)
        return startBot(context, project)
    }

    private fun appendLog(projectId: String, line: String) {
        val curr = _runningBots.value[projectId] ?: return
        val formatted = BotLogFormatter.formatLine(line, isRu = true)
        if (formatted.isEmpty()) return
        val combined = curr.logs + formatted
        val newLogs = if (combined.size > MAX_LOG_LINES) combined.takeLast(MAX_LOG_LINES) else combined
        _runningBots.value = _runningBots.value + (projectId to curr.copy(logs = newLogs))
    }

    fun getActiveBotNames(): List<String> {
        return _runningBots.value.values
            .filter { it.status == BotStatus.RUNNING }
            .map { it.projectName }
    }

    fun getSafeProjectDirName(projectName: String, projectId: String): String {
        val cyrToLat = mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo",
            'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
            'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
            'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch",
            'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya"
        )
        val sb = StringBuilder()
        for (ch in projectName.lowercase()) {
            if (ch in 'a'..'z' || ch in '0'..'9') {
                sb.append(ch)
            } else if (ch in cyrToLat) {
                sb.append(cyrToLat[ch])
            } else if (ch == ' ' || ch == '_' || ch == '-') {
                sb.append('_')
            }
        }
        val safe = sb.toString().replace(Regex("_+"), "_").trim('_')
        return if (safe.isNotBlank()) safe else "bot_${projectId.take(8)}"
    }
}
