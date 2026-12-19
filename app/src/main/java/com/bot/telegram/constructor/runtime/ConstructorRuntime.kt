package com.bot.telegram.constructor.runtime

import android.content.Context
import java.security.MessageDigest
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.Executors

data class RuntimeInfo(
    val isInstalled: Boolean,
    val arch: String,
    val bashVersion: String,
    val pythonVersion: String,
    val baseDir: File
)

object ConstructorRuntime {
    private const val TAG = "ConstructorRuntime"
    private const val PREFS_NAME = "constructor_runtime_prefs"
    private const val KEY_RUNTIME_ENABLED = "pref_runtime_enabled"
    private val executor = Executors.newCachedThreadPool()

    fun getBaseDir(context: Context): File = File(context.filesDir, "constructor_runtime")
    fun getBinDir(context: Context): File = File(getBaseDir(context), "bin")
    fun getUsrDir(context: Context): File = File(getBaseDir(context), "usr")
    fun getEtcDir(context: Context): File = File(getBaseDir(context), "etc")
    fun getHomeDir(context: Context): File = File(getBaseDir(context), "home")
    fun getTmpDir(context: Context): File = File(getBaseDir(context), "tmp")
    fun getRootfsDir(context: Context): File = File(getBaseDir(context), "rootfs")
    fun getPackagesDir(context: Context): File = File(getBaseDir(context), "packages")
    fun getProjectsDir(context: Context): File = File(getBaseDir(context), "projects")
    fun getRunScript(context: Context): File = File(getBinDir(context), "run.sh")

    fun isRuntimeEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_RUNTIME_ENABLED, false)
    }

    fun setRuntimeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RUNTIME_ENABLED, enabled)
            .apply()
    }

    fun isInstalled(context: Context): Boolean {
        val prefix = getUsrDir(context)
        val arch = runCatching { CpuArch.detect() }.getOrNull() ?: return false
        val marker = File(prefix, ".constructor-abi")
        val correct = if (marker.isFile) marker.readText() == arch.abi else matchesAbi(File(prefix, "bin/bash"), arch)
        return correct && listOf("bin/bash", "bin/python3.14", "bin/pip", "bin/ssh").all { File(prefix, it).isFile }
    }

    fun uninstallRuntime(context: Context): Boolean {
        val baseDir = getBaseDir(context)
        if (!baseDir.exists()) return true

        // Сохраняем пользовательские проекты
        val projectsDir = getProjectsDir(context)
        val tempProjectsBackup = File(context.cacheDir, "projects_backup_${System.currentTimeMillis()}")
        if (projectsDir.exists() && projectsDir.isDirectory) {
            projectsDir.copyRecursively(tempProjectsBackup, overwrite = true)
        }

        // Удаляем среду
        val deleted = baseDir.deleteRecursively()

        // Восстанавливаем проекты
        if (tempProjectsBackup.exists()) {
            val newProjectsDir = getProjectsDir(context)
            newProjectsDir.mkdirs()
            tempProjectsBackup.copyRecursively(newProjectsDir, overwrite = true)
            tempProjectsBackup.deleteRecursively()
        }

        context.getSharedPreferences("universal_runtime_installer", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("runtime_installed", false)
            .apply()

        return deleted
    }

    fun getProotBinary(context: Context) = File(context.applicationInfo.nativeLibraryDir, "libproot.so")
    fun getProotLoader(context: Context) = File(context.applicationInfo.nativeLibraryDir, "libproot-loader.so")
    fun getDetectedArch(): String = CpuArch.detect().run { "$abi ($linuxArch)" }

    internal fun matchesAbi(file: File, arch: CpuArch): Boolean {
        if (!file.isFile) return false
        val head = ByteArray(20)
        return runCatching {
            java.io.DataInputStream(file.inputStream()).use { it.readFully(head) }
            head[0].toInt() == 127 && head[1].toInt() == 69 && head[2].toInt() == 76 && head[3].toInt() == 70 &&
                head[4].toInt() == (if (arch.is64Bit) 2 else 1) && head[5].toInt() == 1 &&
                (head[18].toInt() and 255) == arch.elfMachine && head[19].toInt() == 0
        }.getOrDefault(false)
    }

    internal fun checkNativeFiles(context: Context, arch: CpuArch) {
        val native = context.applicationInfo.nativeLibraryDir
        for (name in listOf("proot", "proot-loader", "busybox", "busybox-core", "python3", "python3.14", "talloc", "pydantic_core", "android-shmem")) {
            val file = File(native, "lib$name.so")
            check(matchesAbi(file, arch) && file.canExecute()) { "В APK отсутствует рабочий $name для ${arch.abi}" }
        }
    }

    private fun prepareWheels(context: Context): File {
        val root = getPackagesDir(context).apply { mkdirs() }
        val manifest = context.assets.open("wheels.sha256").bufferedReader().use { it.readText() }
        val target = File(root, "wheels")
        val marker = File(target, "installed.sha256")
        val entries = manifest.lineSequence().filter { it.isNotBlank() }.associate { it.substringAfter("  ") to it.take(64) }
        if (marker.isFile && marker.readText() == manifest && entries.keys.all { File(target, it).isFile }) return target
        target.mkdirs()
        for ((name, expected) in entries) {
            val file = File(target,name)
            val bytes = context.assets.open("wheels/$name").use { it.readBytes() }
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
            check(digest == expected) { "Повреждён пакет $name" }
            val temp = File.createTempFile("wheel-", ".tmp", target)
            try {
                temp.writeBytes(bytes)
                android.system.Os.rename(temp.path, file.path)
            } finally { temp.delete() }
        }
        target.listFiles()?.filter { it.extension == "whl" && it.name !in entries }?.forEach { it.delete() }
        marker.writeText(manifest)
        return target
    }

    @Synchronized
    fun ensureRunScript(context: Context): File {
        val rdir = getBaseDir(context)
        val runScript = getRunScript(context)
        val binDir = getBinDir(context)
        binDir.mkdirs()
        getTmpDir(context).mkdirs()
        getHomeDir(context).mkdirs()
        getProjectsDir(context).mkdirs()

        val cache = File(context.cacheDir, "termux")
        File(cache, "apt/archives/partial").mkdirs()
        val prootBin = getProotBinary(context).absolutePath
        val prootLoader = getProotLoader(context).absolutePath
        val nativeLibDir = context.applicationInfo.nativeLibraryDir

        val libDir = File(rdir,"lib").apply { mkdirs() }
        val wheels = prepareWheels(context)
        val nativeLinks = mapOf("libtalloc.so.2" to "libtalloc.so", "libbusybox.so.1.38.0" to "libbusybox-core.so")
        for ((name, native) in nativeLinks) {
            val link = File(libDir, name)
            val target = File(nativeLibDir, native).absolutePath
            if (runCatching { android.system.Os.readlink(link.path) }.getOrNull() != target) {
                java.nio.file.Files.deleteIfExists(link.toPath())
                android.system.Os.symlink(target, link.absolutePath)
            }
        }
        val appDataDir = context.applicationInfo.dataDir
        val pkgName = context.packageName
        val dataBinds = if (appDataDir == "/data/data/$pkgName") {
            "-b $appDataDir"
        } else {
            "-b $appDataDir -b /data/data/$pkgName"
        }

        val scriptContent = """
#!/system/bin/sh
RDIR="${rdir.absolutePath}"
export PROOT_TMP_DIR="${'$'}RDIR/tmp"
export PROOT_LOADER="$prootLoader"
export PROOT_NO_SECCOMP=1
export LD_LIBRARY_PATH="$nativeLibDir:${'$'}RDIR/lib:${'$'}RDIR/usr/lib"
export PREFIX="/data/data/com.termux/files/usr"
export HOME="/data/data/com.termux/files/home"
export PATH="${'$'}PREFIX/bin:${'$'}RDIR/usr/bin:${'$'}RDIR/bin:/system/bin:${'$'}PATH"
export TMPDIR="${'$'}PREFIX/tmp"
export TERM=xterm-256color
export LANG=en_US.UTF-8
export SSL_CERT_FILE="/data/data/com.termux/files/usr/etc/tls/cert.pem"
export REQUESTS_CA_BUNDLE="/data/data/com.termux/files/usr/etc/tls/cert.pem"
export PIP_PREFER_BINARY=1
export CONSTRUCTOR_NATIVE_LIB="$nativeLibDir"
export CONSTRUCTOR_WHEELS="${wheels.absolutePath}"
export PIP_FIND_LINKS="${wheels.absolutePath}"
export PIP_NO_INPUT=1
export PIP_DISABLE_PIP_VERSION_CHECK=1

/system/bin/mkdir -p "${'$'}RDIR/tmp" "${'$'}RDIR/usr/tmp" "${'$'}RDIR/home" "${'$'}RDIR/projects"

BINDS="-b ${cache.absolutePath}:/data/data/com.termux/cache -b ${rdir.absolutePath}/usr:/data/data/com.termux/files/usr -b ${rdir.absolutePath}/home:/data/data/com.termux/files/home -b ${rdir.absolutePath}/projects:/data/data/com.termux/files/projects -b ${rdir.absolutePath}/tmp:${'$'}PREFIX/tmp -b ${rdir.absolutePath}/tmp:/tmp $dataBinds -b /system -b /dev -b /proc -b /sys"

BINDS="${'$'}BINDS -b $nativeLibDir/libbusybox.so:${'$'}PREFIX/bin/busybox"
if [ -e "${'$'}RDIR/usr/bin/python3.14" ]; then
    BINDS="${'$'}BINDS -b $nativeLibDir/libpython3.so:${'$'}PREFIX/bin/python3.14"
fi
if [ -d /apex ]; then
  BINDS="${'$'}BINDS -b /apex"
fi

exec "$prootBin" ${'$'}BINDS "${'$'}@"
""".trimIndent()

        if (!runScript.isFile || runScript.readText()!=scriptContent) com.bot.telegram.constructor.model.WorkspaceFiles.replace(runScript,scriptContent)
        return runScript
    }

    fun executeBashCommand(
        context: Context,
        command: String,
        workingDir: File = getHomeDir(context),
        onOutput: ((String) -> Unit)? = null
    ): Process {
        val runScript = ensureRunScript(context)
        val nativeLibDir = context.applicationInfo.nativeLibraryDir

        val pb = ProcessBuilder(
            "/system/bin/sh",
            runScript.absolutePath,
            "/data/data/com.termux/files/usr/bin/bash",
            "-c",
            command
        )
        pb.directory(workingDir)
        pb.redirectErrorStream(true)

        val env = pb.environment()
        env["PROOT_NO_SECCOMP"] = "1"
        env["PROOT_TMP_DIR"] = getTmpDir(context).absolutePath
        env["PROOT_LOADER"] = getProotLoader(context).absolutePath
        env["LD_LIBRARY_PATH"] = "$nativeLibDir:${File(getUsrDir(context), "lib").absolutePath}"
        env["PREFIX"] = "/data/data/com.termux/files/usr"
        env["HOME"] = "/data/data/com.termux/files/home"
        env["PATH"] = "${File(getUsrDir(context), "bin").absolutePath}:${getBinDir(context).absolutePath}:/system/bin"
        env["TMPDIR"] = getTmpDir(context).absolutePath
        env["TERM"] = "xterm-256color"
        env["SSL_CERT_FILE"] = "/data/data/com.termux/files/usr/etc/tls/cert.pem"
        env["REQUESTS_CA_BUNDLE"] = "/data/data/com.termux/files/usr/etc/tls/cert.pem"

        val process = pb.start()

        if (onOutput != null) {
            executor.execute {
                try {
                    val reader = BufferedReader(InputStreamReader(process.inputStream))
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        line?.let { onOutput(it) }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Process output stream closed: ${e.message}")
                }
            }
        }

        return process
    }

    fun getRuntimeInfo(context: Context): RuntimeInfo {
        if (!isInstalled(context)) {
            return RuntimeInfo(
                isInstalled = false,
                arch = getDetectedArch(),
                bashVersion = "Не установлен",
                pythonVersion = "Не установлен",
                baseDir = getBaseDir(context)
            )
        }

        var pyVer = "Не удалось проверить Python"
        var bashVer = "Не удалось проверить Bash"
        try {
            val proc = executeBashCommand(context, "python3 --version")
            val output = BufferedReader(InputStreamReader(proc.inputStream)).readText().trim()
            proc.waitFor()
            if (proc.exitValue()==0 && output.isNotBlank()) pyVer = output
        } catch (_: Exception) {}

        try {
            val proc = executeBashCommand(context, "bash --version | head -n 1")
            val output = BufferedReader(InputStreamReader(proc.inputStream)).readText().trim()
            proc.waitFor()
            if (proc.exitValue()==0 && output.isNotBlank()) bashVer = output
        } catch (_: Exception) {}

        return RuntimeInfo(
            isInstalled = true,
            arch = getDetectedArch(),
            bashVersion = bashVer,
            pythonVersion = pyVer,
            baseDir = getBaseDir(context)
        )
    }
}
