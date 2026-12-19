package com.bot.telegram.constructor.ui.studio.assistant

import kotlinx.coroutines.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import com.bot.telegram.constructor.ui.studio.assistant.ModelTransport.answer
import com.bot.telegram.constructor.ui.studio.assistant.ModelTransport.payload

internal actual fun validateModelUrl(base: String) {
    val uri = URI(base)
    require(uri.host != null && uri.rawUserInfo == null && uri.fragment == null && uri.rawQuery == null) { "Проверьте адрес сервера" }
    require(uri.scheme == "https" || uri.scheme == "http" && uri.host in setOf("127.0.0.1", "localhost", "[::1]", "10.0.2.2")) {
        "Для внешнего сервера используйте HTTPS. HTTP доступен для localhost."
    }
}

internal actual fun secureButtonUrl(url: String): Boolean = runCatching {
    val uri = URI(url)
    uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null
}.getOrDefault(false)

internal actual suspend fun sendModelRequest(profile: ModelProfile, key: String, input: ModelInput): String = try {
    JvmModelClient.send(profile, key, input)
} catch (e: ModelTimeout) {
    throw e
} catch (e: ModelServiceUnavailable) {
    throw e
} catch (e: java.net.SocketTimeoutException) {
    throw ModelTimeout(e)
} catch (e: java.io.IOException) {
    throw ModelConnectionError(e)
}

internal object JvmModelClient {
    suspend fun send(profile: ModelProfile, key: String, input: ModelInput): String = coroutineScope {
        if (profile.protocol.cli) return@coroutineScope cli(profile, input)
        val connection = URL(profile.endpoint()).openConnection() as HttpURLConnection
        val job = async(Dispatchers.IO) {
            try {
                connection.apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15000
                    readTimeout = 120000
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    if (profile.protocol == Protocol.ANTHROPIC) setRequestProperty("anthropic-version", "2023-06-01")
                    if (key.isNotEmpty()) when (profile.protocol) {
                        Protocol.ANTHROPIC -> setRequestProperty("x-api-key", key)
                        Protocol.GEMINI -> setRequestProperty("x-goog-api-key", key)
                        else -> setRequestProperty("Authorization", "Bearer $key")
                    }
                }
                val request = payload(profile,input).toByteArray()
                connection.setFixedLengthStreamingMode(request.size)
                ensureActive()
                connection.outputStream.use { it.write(request) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    if (status == 503 || status == 502 || status == 504) throw ModelServiceUnavailable(status)
                    throw IllegalArgumentException(when(status) {
                        401,403 -> "HTTP $status · Проверьте ключ и доступ к модели"
                        404 -> "HTTP 404 · Проверьте адрес и название модели"
                        429 -> "HTTP 429 · Превышен лимит запросов"
                        else -> "HTTP $status · Проверьте протокол и типы вложений"
                    })
                }
                val body = connection.inputStream.use { it.bounded(4 * 1024 * 1024).toString(Charsets.UTF_8) }
                answer(profile.protocol, body)
            } finally { connection.disconnect() }
        }
        try { job.await() } finally { if (!job.isCompleted) withContext(NonCancellable + Dispatchers.IO) { connection.disconnect() } }
    }

    internal fun command(profile: ModelProfile, output: File, effort: Reasoning): List<String> {
        val codex = profile.protocol == Protocol.CODEX
        require(codex || profile.protocol == Protocol.CLAUDE)
        require(profile.model.isBlank() || profile.model.matches(Regex("[A-Za-z0-9][A-Za-z0-9:._/-]{0,150}"))) { "Проверьте название модели" }
        val name = if (codex) "codex" else "claude"
        val suffix = if (System.getProperty("os.name").orEmpty().startsWith("Windows")) ".exe" else ""
        val home = System.getProperty("user.home")
        val dirs = System.getenv("PATH").orEmpty().split(File.pathSeparator) + listOf("$home/.local/bin","$home/.npm-global/bin","/opt/homebrew/bin","/usr/local/bin")
        val bin = dirs.filter { File(it).isAbsolute }.map { File(it, name + suffix) }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath ?: name + suffix
        val base = if (codex) listOf(bin, "exec", "--ephemeral", "--skip-git-repo-check", "--ignore-user-config", "--sandbox", "read-only", "--output-last-message", output.absolutePath)
            else listOf(bin, "-p", "--output-format", "text", "--no-session-persistence", "--strict-mcp-config", "--tools", "")
        val tuning = if (codex) listOf("-c", "model_reasoning_effort=\"${effort.parameter}\"") else listOf("--effort", effort.parameter)
        return base + tuning + (if (profile.model.isNotBlank()) listOf("--model", profile.model) else emptyList()) + if (codex) listOf("-") else emptyList()
    }

    private suspend fun cli(profile: ModelProfile, input: ModelInput): String = withContext(Dispatchers.IO) {
        require(input.files.all { it.text != null }) { "CLI принимает текст и исходники. Для медиа выберите API." }
        val temp = java.nio.file.Files.createTempDirectory("constructor-ai-").toFile()
        var proc: Process? = null
        try {
            val output = File(temp,"answer.txt")
            val stdout = File(temp,"stdout.txt")
            val pb = ProcessBuilder(command(profile, output, input.reasoning)).directory(temp).redirectOutput(stdout).redirectError(File(temp,"stderr.txt"))
            pb.environment()["PATH"] = listOf(System.getenv("PATH"),"/opt/homebrew/bin","/usr/local/bin").joinToString(File.pathSeparator)
            val child = pb.start()
            proc = child
            val body = buildString {
                appendLine(input.system)
                input.history.takeLast(14).forEach { appendLine((if (it.user) "User " else "Assistant ") + it.text.take(8000)) }
                appendLine(input.prompt)
            }
            withTimeout(180000) {
                val writer = launch(Dispatchers.IO) { child.outputStream.bufferedWriter().use { it.write(body) } }
                try {
                    while (child.isAlive) { require(stdout.length() <= 4_194_304) { "Ответ CLI слишком большой" }; delay(100) }
                    writer.join()
                } finally { if (child.isAlive) child.destroyForcibly() }
            }
            require(child.exitValue() == 0) { "CLI завершился с ошибкой. Проверьте установку, вход и модель." }
            val answer = if (profile.protocol == Protocol.CODEX) output else stdout
            answer.inputStream().use { it.bounded(4_194_304).toString(Charsets.UTF_8).trim() }.also { require(it.isNotEmpty()) { "CLI не вернул текст" } }
        } finally { if (proc?.isAlive == true) proc.destroyForcibly(); temp.deleteRecursively() }
    }
}
