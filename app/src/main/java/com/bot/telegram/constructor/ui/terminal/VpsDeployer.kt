package com.bot.telegram.constructor.ui.terminal

import android.content.Context
import android.util.Base64
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.runtime.ConstructorRuntime
import com.bot.telegram.constructor.ui.components.VpsDeployScript
import com.bot.telegram.constructor.ui.components.VpsSetupRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

/** Executes the VPS wizard steps inside the Android Linux runtime over SSH. */
object VpsDeployerAndroid {
    suspend fun deploy(
        context: Context,
        request: VpsSetupRequest,
        isRu: Boolean,
        onLine: suspend (String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!ConstructorRuntime.isInstalled(context)) {
            onLine(if (isRu) "[ОШИБКА] Сначала установите среду Linux и Python." else "[ERROR] Install Linux and Python first.")
            return@withContext false
        }
        // /data/data/com.termux/cache inside proot is bound to <cacheDir>/termux
        val staging = File(File(context.cacheDir, "termux"), "vps_deploy")
        runCatching { staging.deleteRecursively() }
        staging.mkdirs()
        val project = request.project
        if (project != null) {
            val files = try {
                CodeGenerator.getAllProjectFiles(project)
            } catch (e: Exception) {
                onLine((if (isRu) "[ОШИБКА] " else "[ERROR] ") + (e.message ?: "Code generation failed"))
                return@withContext false
            }
            for ((name, content) in files) {
                val target = com.bot.telegram.constructor.util.ZipArchive.resolveInside(staging, name)
                target.parentFile?.mkdirs()
                if (content.startsWith("data:base64,")) {
                    target.writeBytes(Base64.decode(content.removePrefix("data:base64,"), Base64.DEFAULT))
                } else {
                    target.writeText(content, Charsets.UTF_8)
                }
                if (name.endsWith(".sh")) target.setExecutable(true, false)
            }
        }
        val script = if (project == null) VpsDeployScript.localServerOnlyScript(request, isRu)
        else VpsDeployScript.localDeployScript(request, isRu)
        File(staging, "deploy_vps.sh").apply {
            writeText(script, Charsets.UTF_8)
            setExecutable(true, false)
        }
        val proc = try {
            ConstructorRuntime.executeBashCommand(
                context,
                "cd /data/data/com.termux/cache/vps_deploy && bash deploy_vps.sh",
                ConstructorRuntime.getHomeDir(context),
            )
        } catch (e: Exception) {
            onLine((if (isRu) "[ОШИБКА] " else "[ERROR] ") + (e.message ?: "Не удалось запустить скрипт"))
            return@withContext false
        }
        proc.outputStream.close()
        val reader = kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> runBlocking { onLine(line.take(512)) } }
                }
            }
        }
        try {
            val started = android.os.SystemClock.elapsedRealtime()
            while (!proc.waitFor(250, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                if (android.os.SystemClock.elapsedRealtime() - started > 20 * 60 * 1000L) {
                    onLine(if (isRu) "[ОШИБКА] Истекло время ожидания мастера VPS" else "[ERROR] VPS wizard timed out")
                    proc.destroyForcibly()
                    return@withContext false
                }
            }
            reader.join(1500)
            val code = proc.exitValue()
            if (code == 0) true else {
                onLine((if (isRu) "[ОШИБКА] Скрипт завершился с кодом $code" else "[ERROR] Script exited with code $code"))
                false
            }
        } finally {
            if (proc.isAlive) proc.destroyForcibly()
        }
    }
}
