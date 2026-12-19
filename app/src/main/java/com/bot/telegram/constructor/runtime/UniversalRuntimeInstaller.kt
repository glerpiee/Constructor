package com.bot.telegram.constructor.runtime

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.bot.telegram.constructor.util.ZipArchive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.*
import java.net.HttpURLConnection
import java.net.URL

sealed class InstallState {
    object Idle : InstallState()
    data class Downloading(val progress: Float, val status: String, val speed: String = "") : InstallState()
    data class Extracting(val progress: Float, val status: String) : InstallState()
    data class Configuring(val step: String) : InstallState()
    data class Verifying(val status: String) : InstallState()
    data class Completed(val pythonVersion: String, val bashVersion: String) : InstallState()
    data class Error(val message: String) : InstallState()
}

enum class CpuArch(
    val abi: String,
    val linuxArch: String,
    val bootstrapArch: String,
    val is64Bit: Boolean,
    val elfMachine: Int,
) {
    ARM64("arm64-v8a", "aarch64", "aarch64", true, 183),
    ARMV7("armeabi-v7a", "armhf", "arm", false, 40),
    X86_64("x86_64", "x86_64", "x86_64", true, 62),
    X86("x86", "i686", "i686", false, 3);

    val debArch: String get() = bootstrapArch
    val rootfsName: String get() = "bootstrap-$bootstrapArch.zip"

    companion object {
        fun select(abis: List<String>, process64: Boolean): CpuArch = abis.firstNotNullOfOrNull { abi ->
            entries.firstOrNull { it.is64Bit == process64 && it.abi == abi.lowercase() }
        } ?: error("Нет совместимого пакета для ${abis.joinToString()} (${if (process64) 64 else 32} бит)")

        fun detect(): CpuArch = select(Build.SUPPORTED_ABIS.toList(), android.os.Process.is64Bit())
    }
}

object UniversalRuntimeInstaller {
    private const val TAG = "RuntimeInstaller"
    private const val SYMLINK_SEPARATOR = "←"
    private const val PREFS_NAME = "constructor_runtime_prefs"
    private const val KEY_INSTALLED = "runtime_installed"

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    fun resetState() {
        _installState.value = InstallState.Idle
    }

    private val installing = Mutex()
    private const val bootstrapVersion = "2026.12.13-r1%2Bapt.android-7"
    private val sha256 = mapOf(
        "aarch64" to "0a8e54d74183e906585d81e00fb12366b0ded42deb1ff19d43ca3250cb5d1639",
        "arm" to "eb4a2297e43b8985d474a46e3eaf8300ad563aa8f0c6b9e4b3619510b11677a7",
        "i686" to "4a8c673edf316b2aa9bb41ae2d6d2f367737077576a63755d1fba1688e56f788",
        "x86_64" to "bc203962f5e4ce5d2874ad4ec8cbec645b1de46fd2c6d638e6cfa4384edde51b",
    )

    suspend fun installRuntime(context: Context, forceReinstall: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        installing.withLock { installRuntimeLocked(context, forceReinstall) }
    }

    private suspend fun installRuntimeLocked(context: Context, forceReinstall: Boolean): Boolean {
            val app = context.applicationContext
            val base = ConstructorRuntime.getBaseDir(app).apply { mkdirs() }
            val prefix = ConstructorRuntime.getUsrDir(app)
            val staging = File(base,"usr-staging")
            val previous = File(base,"usr-previous")
            if (!prefix.exists() && previous.isDirectory) check(previous.renameTo(prefix))
            var swapped = false
            try {
                val arch = CpuArch.detect()
                ConstructorRuntime.checkNativeFiles(app, arch)
                val bin = ConstructorRuntime.getBinDir(app).apply { mkdirs() }
                val home = ConstructorRuntime.getHomeDir(app).apply { mkdirs() }
                val tmp = ConstructorRuntime.getTmpDir(app).apply { mkdirs() }
                ConstructorRuntime.getProjectsDir(app).mkdirs()
                ConstructorRuntime.getEtcDir(app).mkdirs()
                val abiMarker = File(prefix, ".constructor-abi")
                val incompatible = if (abiMarker.isFile) abiMarker.readText() != arch.abi else
                    File(prefix,"bin/bash").let { it.isFile && !ConstructorRuntime.matchesAbi(it, arch) }
                if (forceReinstall || incompatible || !File(prefix,"bin/bash").isFile) {
                    val name = arch.bootstrapArch
                    val dest = File(tmp, arch.rootfsName)
                    val expected = sha256.getValue(name)
                    if (!dest.isFile || digest(dest) != expected) {
                        val endpoint = "https://github.com/termux/termux-packages/releases/download/bootstrap-$bootstrapVersion/bootstrap-$name.zip"
                        _installState.value = InstallState.Downloading(0f, "Загрузка пакетов для " + arch.abi)
                        downloadFile(endpoint, dest) { progress, downloaded, _ ->
                            _installState.value = InstallState.Downloading(progress,"Загружено " + downloaded / 1048576 + " МБ")
                        }
                    }
                    check(digest(dest)==expected) { "Контрольная сумма пакета не совпала" }
                    currentCoroutineContext().ensureActive()
                    _installState.value = InstallState.Extracting(.05f,"Распаковка Bash")
                    clearFolder(staging)
                    extractBootstrapZip(dest, staging) { progress, status -> _installState.value = InstallState.Extracting(progress,status) }
                    check(File(staging,"bin/bash").isFile) { "В архиве нет Bash" }
                    clearFolder(previous)
                    if (prefix.exists()) check(prefix.renameTo(previous)) { "Не удалось сохранить прежнюю версию среды" }
                    if (!staging.renameTo(prefix)) {
                        if (previous.exists()) previous.renameTo(prefix)
                        error("Не удалось установить пакет")
                    }
                    swapped = true
                    dest.delete()
                }
                if (!File(home, ".bashrc").exists()) File(home,".bashrc").writeText("export TERM=xterm-256color\n")
                ConstructorRuntime.ensureRunScript(app)
                _installState.value = InstallState.Verifying("Проверка Bash")
                val bash = execute(app,"bash --version",25).lineSequence().firstOrNull { it.contains("bash",true) }
                    ?: error("Не удалось проверить Bash")
                if (!File(prefix,"bin/python3").exists() || !File(prefix,"bin/ssh").exists() || !File(prefix,"bin/pip").exists()) {
                    _installState.value = InstallState.Configuring("Установка Python, pip и OpenSSH")
                    execute(app, "export DEBIAN_FRONTEND=noninteractive; " +
                        "dpkg --force-confdef --force-confold --configure -a && apt-get update && " +
                        "apt-get -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold -y --no-install-recommends install python python-pip python-ensurepip-wheels openssh", 600)
                }
                val python = execute(app,"python3 --version && python3 -m pip --version",45).lineSequence().firstOrNull { it.startsWith("Python ") }
                    ?: error("Не удалось проверить Python")
                execute(app, "ssh -V && busybox true && python3 -c 'import ssl,sqlite3,venv,sys; assert sys.version_info[:2] == (3, 14)'", 40)
                abiMarker.writeText(arch.abi)
                require(bin.isDirectory && ConstructorRuntime.isInstalled(app)) { "Установка не завершена" }
                context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putBoolean(KEY_INSTALLED,true).apply()
                _installState.value = InstallState.Completed(python, bash)
                swapped = false
                clearFolder(previous)
                return true
            } catch (e: CancellationException) {
                _installState.value=InstallState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG,"Runtime installation failed",e)
                _installState.value = InstallState.Error(e.message.orEmpty().takeLast(360).ifBlank { "Не удалось установить среду" })
                return false
            } finally {
                if (swapped && previous.isDirectory) {
                    clearFolder(prefix)
                    check(previous.renameTo(prefix)) { "Прежняя среда сохранена в usr-previous" }
                }
                clearFolder(staging)
            }
    }

    /**
     * Полная проверка целостности среды (нативные библиотеки, базовые бинарники,
     * состояние dpkg) и обновление установленных пакетов через apt/dnf.
     */
    suspend fun verifyAndUpdatePackages(context: Context, onLine: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        installing.withLock {
            val app = context.applicationContext
            try {
                _installState.value = InstallState.Verifying("Проверка целостности среды")
                onLine("[Проверка] Проверка целостности среды...")
                val arch = CpuArch.detect()
                ConstructorRuntime.checkNativeFiles(app, arch)
                val prefix = ConstructorRuntime.getUsrDir(app)
                val required = listOf("bin/bash", "bin/python3", "bin/pip", "bin/ssh", "bin/tar")
                val missing = required.filter { !File(prefix, it).exists() }
                if (missing.isNotEmpty()) {
                    onLine("[Проверка] Обнаружены повреждения, отсутствуют: " + missing.joinToString(", "))
                    onLine("[Проверка] Переустановка базовой среды...")
                    check(installRuntimeLocked(app, forceReinstall = true)) { "Не удалось восстановить среду" }
                    onLine("[Проверка] Базовая среда восстановлена")
                } else {
                    onLine("[Проверка] Базовые компоненты на месте: bash, python3, pip, ssh, tar")
                }
                onLine("[Проверка] Проверка целостности пакетов dpkg...")
                var code = streamCommand(app, "export DEBIAN_FRONTEND=noninteractive; dpkg --configure -a", 300, onLine)
                if (code != 0) onLine("[Проверка] dpkg --configure завершился с кодом $code, исправляем...")
                code = streamCommand(app, "export DEBIAN_FRONTEND=noninteractive; apt-get -f install -y", 600, onLine)
                if (code != 0) onLine("[Проверка] apt-get -f install завершился с кодом $code")
                onLine("[Пакеты] Обновление списков и установленных пакетов...")
                code = streamCommand(app, "export DEBIAN_FRONTEND=noninteractive; " +
                    "apt-get update && " +
                    "apt-get -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold -y upgrade && " +
                    "apt-get -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold -y --no-install-recommends " +
                    "install python python-pip python-ensurepip-wheels openssh tar", 1800, onLine)
                if (code != 0) error("Не удалось обновить пакеты (код $code)")
                onLine("[Проверка] Проверка Python, pip, SSH и Bash...")
                code = streamCommand(app, "ssh -V && busybox true && python3 --version && python3 -m pip --version && " +
                    "python3 -c 'import ssl,sqlite3,venv; print(\"Python runtime OK\")' && bash --version | head -n 1", 90, onLine)
                if (code != 0) error("Проверка среды не пройдена (код $code)")
                File(prefix, ".constructor-abi").writeText(arch.abi)
                if (!File(ConstructorRuntime.getHomeDir(app), ".bashrc").exists()) {
                    File(ConstructorRuntime.getHomeDir(app), ".bashrc").writeText("export TERM=xterm-256color\n")
                }
                ConstructorRuntime.ensureRunScript(app)
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_INSTALLED, true).apply()
                _installState.value = InstallState.Idle
                onLine("[Constructor] Целостность подтверждена, пакеты обновлены.")
                true
            } catch (e: CancellationException) {
                _installState.value = InstallState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Runtime verification failed", e)
                _installState.value = InstallState.Error(e.message.orEmpty().takeLast(360).ifBlank { "Ошибка проверки среды" })
                onLine("[Ошибка] " + (e.message ?: "Не удалось проверить целостность"))
                false
            }
        }
    }

    private suspend fun streamCommand(context: Context, command: String, timeoutSec: Long, onLine: (String) -> Unit): Int {
        val proc = ConstructorRuntime.executeBashCommand(context, command)
        proc.outputStream.close()
        val reader = kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> onLine(line.take(512)) }
                }
            }
        }
        try {
            val started = android.os.SystemClock.elapsedRealtime()
            while (!proc.waitFor(250, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                check(android.os.SystemClock.elapsedRealtime() - started < timeoutSec * 1000) { "Истекло время ожидания команды" }
            }
            reader.join(1500)
            return proc.exitValue()
        } finally {
            if (proc.isAlive) proc.destroyForcibly()
        }
    }

    private fun digest(file: File): String {
        val sha = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                sha.update(buffer,0,n)
            }
        }
        return sha.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }
    private fun clearFolder(path: File) {
        if (!java.nio.file.Files.exists(path.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        java.nio.file.Files.walk(path.toPath()).use { files -> files.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) } }
    }
    private suspend fun execute(context: Context, command: String, timeout: Long): String {
        val proc = ConstructorRuntime.executeBashCommand(context, command)
        proc.outputStream.close()
        val lines = StringBuilder()
        val reader = kotlin.concurrent.thread(isDaemon=true) {
            runCatching { proc.inputStream.bufferedReader().useLines { stream -> stream.forEach { line ->
                synchronized(lines) {
                    lines.appendLine(line.take(512))
                    if (lines.length > 16000) lines.delete(0,8000)
                }
            } } }
        }
        try {
            val started = android.os.SystemClock.elapsedRealtime()
            while (!proc.waitFor(250,java.util.concurrent.TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                check(android.os.SystemClock.elapsedRealtime()-started < timeout*1000) { "Истекло время ожидания среды" }
            }
            reader.join(1500)
            val output = synchronized(lines) { lines.toString().trim() }
            check(proc.exitValue()==0) { output.takeLast(340).ifBlank { "Среда завершила команду с ошибкой" } }
            return output
        } finally { if (proc.isAlive) proc.destroyForcibly() }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            val canon = if (file.parent == null) file else File(file.parentFile?.canonicalFile, file.name)
            canon.canonicalFile != canon.absoluteFile
        } catch (_: Exception) {
            false
        }
    }

    private fun extractBootstrapZip(
        zipFile: File,
        usrDir: File,
        onProgress: (Float, String) -> Unit
    ) {
        val symlinkLines = mutableListOf<String>()
        var extracted = 0
        ZipArchive.extractSafely(
            stream = BufferedInputStream(FileInputStream(zipFile), 65536),
            targetDir = usrDir,
            maxEntryBytes = 32L * 1024 * 1024,
            onPreview = { name, bytes ->
                if (name == "SYMLINKS.txt") {
                    bytes.toString(Charsets.UTF_8).lineSequence().forEach { if (it.isNotBlank()) symlinkLines.add(it) }
                }
                extracted++
                if (extracted % 250 == 0) {
                    onProgress(0.5f, "Распаковка: ${name.substringAfterLast('/')}")
                }
            },
            maxPreviewBytes = 256 * 1024
        )

        // Права: исполняемые файлы и .so
        usrDir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeToOrNull(usrDir)?.invariantSeparatorsPath ?: return@forEach
            f.setReadable(true, true)
            if (rel.startsWith("bin/") || rel.startsWith("libexec/") || rel.startsWith("lib/apt/") || rel.startsWith("lib/dpkg/") || rel.contains(".so")) {
                f.setExecutable(true, true)
            }
        }

        // Создаём симлинки из SYMLINKS.txt
        for (line in symlinkLines) {
            val separatorIndex = line.indexOf(SYMLINK_SEPARATOR)
            if (separatorIndex <= 0) continue
            val target = line.substring(0, separatorIndex).trim()
            val linkRel = line.substring(separatorIndex + SYMLINK_SEPARATOR.length).trim()
            if (target.isBlank() || linkRel.isBlank()) continue
            val linkFile = runCatching { ZipArchive.resolveInside(usrDir, linkRel) }.getOrNull() ?: continue
            linkFile.parentFile?.mkdirs()
            try {
                if (linkFile.exists() || isSymlink(linkFile)) linkFile.delete()
                android.system.Os.symlink(target, linkFile.absolutePath)
            } catch (_: Exception) {
                try {
                    val resolved = File(linkFile.parentFile, target)
                    if (resolved.exists() && resolved.isFile) {
                        resolved.copyTo(linkFile, overwrite = true)
                        linkFile.setExecutable(true, false)
                    }
                } catch (_: Exception) {}
            }
        }

        onProgress(0.95f, "Базовая среда распакована")
    }

    private fun downloadFile(
        urlStr: String,
        dest: File,
        onProgress: (Float, Long, Long) -> Unit
    ) {
        var currentUrl = urlStr
        var conn: HttpURLConnection? = null
        for (hop in 0 until 8) {
            val url = URL(currentUrl)
            require(url.protocol == "https")
            val candidate = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 45000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "BotConstructor/1.0")
                setRequestProperty("Accept", "*/*")
            }
            val code = candidate.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = candidate.getHeaderField("Location") ?: throw IOException("Redirect without Location ($code)")
                candidate.disconnect()
                currentUrl = URL(url, loc).toString()
                continue
            }
            if (code !in 200..299) {
                candidate.disconnect()
                throw IOException("Ошибка загрузки пакета HTTP $code")
            }
            conn = candidate
            break
        }
        val activeConn = conn ?: throw IOException("Too many redirects for $urlStr")
        try {
            val total = activeConn.contentLengthLong.coerceAtLeast(1L)
            activeConn.inputStream.use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(16384)
                    var bytesRead: Int
                    var downloaded = 0L
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        require(downloaded + bytesRead <= 64L * 1024 * 1024)
                        output.write(buffer, 0, bytesRead)
                        downloaded += bytesRead
                        onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f), downloaded, total)
                    }
                }
            }
        } finally {
            activeConn.disconnect()
        }
    }
}
