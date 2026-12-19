package com.bot.telegram.constructor.desktop

import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.runtime.BotProjectPaths
import com.bot.telegram.constructor.ui.components.VpsDeployScript
import com.bot.telegram.constructor.ui.components.VpsSetupRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/** Executes the VPS wizard steps on the desktop by running the generated bash deploy script. */
object DesktopVpsDeployer {
    suspend fun deploy(
        request: VpsSetupRequest,
        isRu: Boolean,
        onLine: suspend (String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        if (DesktopPlatform.isWindows) {
            onLine(if (isRu) "[ОШИБКА] Для мастера VPS нужен bash (macOS/Linux или Git Bash)." else "[ERROR] The VPS wizard requires bash (macOS/Linux or Git Bash).")
            return@withContext false
        }
        val staging = File(BotProjectPaths.getAppDataRoot(), "vps_deploy")
        runCatching { staging.deleteRecursively() }
        staging.mkdirs()
        val project = request.project
        if (project != null) {
            val files = try {
                CodeGenerator.getAllProjectFiles(project)
            } catch (e: Exception) {
                onLine((if (isRu) "[ОШИБКА] " else "[ERROR] ") + (e.localizedMessage ?: "Code generation failed"))
                return@withContext false
            }
            for ((name, content) in files) {
                val target = com.bot.telegram.constructor.util.ZipArchive.resolveInside(staging, name)
                target.parentFile?.mkdirs()
                if (content.startsWith("data:base64,")) {
                    target.writeBytes(Base64.getDecoder().decode(content.removePrefix("data:base64,")))
                } else {
                    target.writeText(content, Charsets.UTF_8)
                }
                if (name.endsWith(".sh")) target.setExecutable(true, false)
            }
        }
        val script = if (project == null) VpsDeployScript.localServerOnlyScript(request, isRu)
        else VpsDeployScript.localDeployScript(request, isRu)
        val scriptFile = File(staging, "deploy_vps.sh").apply {
            writeText(script, Charsets.UTF_8)
            setExecutable(true, false)
        }
        val proc = try {
            ProcessBuilder("bash", scriptFile.absolutePath)
                .directory(staging)
                .redirectErrorStream(true)
                .apply { environment()["TERM"] = "xterm-256color" }
                .start()
        } catch (e: Exception) {
            onLine((if (isRu) "[ОШИБКА] " else "[ERROR] ") + (e.localizedMessage ?: "Failed to start bash"))
            return@withContext false
        }
        runCatching { proc.outputStream.close() }
        val reader = kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        kotlinx.coroutines.runBlocking { onLine(line.take(512)) }
                    }
                }
            }
        }
        try {
            val finished = proc.waitFor(20, java.util.concurrent.TimeUnit.MINUTES)
            if (!finished) {
                onLine(if (isRu) "[ОШИБКА] Истекло время ожидания мастера VPS" else "[ERROR] VPS wizard timed out")
                proc.destroyForcibly()
                return@withContext false
            }
            reader.join(2000)
            val code = proc.exitValue()
            if (code == 0) true else {
                onLine(if (isRu) "[ОШИБКА] Скрипт завершился с кодом $code" else "[ERROR] Script exited with code $code")
                false
            }
        } catch (cancelled: CancellationException) {
            proc.destroyForcibly()
            throw cancelled
        } finally {
            if (proc.isAlive) proc.destroyForcibly()
        }
    }
}
