package com.bot.telegram.constructor.importer

import com.bot.telegram.constructor.intelligence.ProjectIntelligenceEngine
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.upm.*
import com.bot.telegram.constructor.util.ZipArchive
import com.google.gson.GsonBuilder
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class ImportSource {
    data class LocalDirectory(val directory: File) : ImportSource()
    data class ZipArchive(val zipFile: File) : ImportSource()
    data class SingleFile(val file: File) : ImportSource()
    data class GitRepository(val repoUrlOrPath: String) : ImportSource()
}

data class ImportSecretFinding(
    val filePath: String,
    val line: Int,
    val kind: String,
    val maskedValue: String
)

data class ImportPreviewReport(
    val sourceDescription: String,
    val projectName: String,
    val stagingDir: File,
    val directoryStructure: List<String>,
    val detectedLanguages: List<String>,
    val fileCount: Int,
    val entryPoints: List<String>,
    val dependencies: List<String>,
    val missingDependencies: List<String>,
    val classesCount: Int,
    val functionsCount: Int,
    val handlersCount: Int,
    val supportedComponents: List<String>,
    val unresolvedConstructs: List<String>,
    val detectedSecrets: List<ImportSecretFinding>,
    val potentialIssues: List<String>,
    val compatibilityScorePercent: Int,
    val upmPreview: UniversalProjectModel
)

data class ImportManifest(
    val projectId: String,
    val sourceDescription: String,
    val importedAtMs: Long,
    val fileChecksums: Map<String, String>,
    val selectedFilesCount: Int
)

data class ImportedProjectBundle(
    val botProject: BotProject,
    val upm: UniversalProjectModel,
    val workspaceDir: File,
    val upmSnapshotFile: File,
    val manifestFile: File
)

/**
 * Безопасный универсальный импортер проектов (папка, ZIP, одиночный файл, Git)
 * с обязательным предпросмотром до импорта, защитой от ZIP Slip/симлинков и построением UPM.
 */
object UniversalImporter {
    const val MAX_ZIP_ENTRIES = 5000
    const val MAX_ZIP_ENTRY_BYTES = 10L * 1024L * 1024L
    const val MAX_ZIP_TOTAL_BYTES = 50L * 1024L * 1024L
    const val CLONE_TIMEOUT_MINUTES = 5L
    private val ALLOWED_CLONE_SCHEMES = setOf("http", "https", "ssh", "git", "file")
    private val SCP_STYLE = Regex("""^[A-Za-z0-9._-]+@[A-Za-z0-9._-]+:.+$""")

    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val secretPatterns = listOf(
        "Telegram Bot Token" to Regex("""\b\d{8,11}:[A-Za-z0-9_-]{35}\b"""),
        "OpenAI / API Key" to Regex("""\bsk-[A-Za-z0-9]{20,}\b"""),
        "GitHub Token" to Regex("""\bghp_[A-Za-z0-9]{20,}\b"""),
        "Google API Key" to Regex("""\bAIza[0-9A-Za-z_-]{35}\b""")
    )

    fun analyzeForPreview(
        source: ImportSource,
        maxZipTotalBytes: Long = MAX_ZIP_TOTAL_BYTES
    ): Result<ImportPreviewReport> = runCatching {
        val stagingRoot = Files.createTempDirectory("bc_import_stage_").toFile()
        val issues = mutableListOf<String>()
        val sourceDesc: String
        val projectName: String

        when (source) {
            is ImportSource.LocalDirectory -> {
                require(source.directory.exists() && source.directory.isDirectory) {
                    "Директория не существует: ${source.directory.absolutePath}"
                }
                sourceDesc = "folder:${source.directory.absolutePath}"
                projectName = source.directory.name.ifBlank { "ImportedProject" }
                copyDirectorySafely(source.directory, stagingRoot, issues)
            }
            is ImportSource.SingleFile -> {
                require(source.file.exists() && source.file.isFile) {
                    "Файл не найден: ${source.file.absolutePath}"
                }
                require(!Files.isSymbolicLink(source.file.toPath())) {
                    "Символические ссылки запрещены при импорте: ${source.file.name}"
                }
                sourceDesc = "file:${source.file.absolutePath}"
                projectName = source.file.nameWithoutExtension.ifBlank { "ImportedFile" }
                source.file.copyTo(File(stagingRoot, source.file.name), overwrite = true)
            }
            is ImportSource.ZipArchive -> {
                require(source.zipFile.exists() && source.zipFile.isFile) {
                    "ZIP-архив не найден: ${source.zipFile.absolutePath}"
                }
                sourceDesc = "zip:${source.zipFile.name}"
                projectName = source.zipFile.nameWithoutExtension.ifBlank { "ImportedZip" }
                extractZipSafely(source.zipFile, stagingRoot, maxZipTotalBytes, issues)
            }
            is ImportSource.GitRepository -> {
                val raw = source.repoUrlOrPath.trim()
                require(raw.isNotBlank()) { "Пустой URL или путь Git-репозитория." }
                sourceDesc = "git:$raw"
                projectName = raw.trimEnd('/').substringAfterLast('/').removeSuffix(".git").ifBlank { "GitProject" }
                cloneGitSafely(raw, stagingRoot)
                // Удаляем .git из staging, чтобы не тащить внутреннюю историю в рабочую копию
                File(stagingRoot, ".git").deleteRecursively()
            }
        }

        val engine = ProjectIntelligenceEngine()
        val upm = engine.analyzeDirectory(stagingRoot, projectId = UUID.randomUUID().toString(), projectName = projectName)
        val secrets = scanSecrets(stagingRoot, upm.files.map { it.relativePath })
        if (secrets.isNotEmpty()) {
            issues += "Обнаружены возможные секреты/токены: ${secrets.size} (будут замаскированы в отчёте)."
        }
        if (upm.circularDependencies.isNotEmpty()) {
            issues += "Циклические импорты: ${upm.circularDependencies.size}"
        }
        if (upm.missingDependencies.isNotEmpty()) {
            issues += "Не указаны в requirements.txt: ${upm.missingDependencies.joinToString(", ")}"
        }
        issues += upm.diagnostics

        val classesCount = upm.symbols.count { it.kind == "class" }
        val functionsCount = upm.symbols.count { it.kind in setOf("function", "async_function", "method") }
        val handlersCount = upm.symbols.count { it.kind == "handler" }

        val supported = buildList {
            if ("python" in upm.detectedLanguages) add("Python AST & Импорты")
            if (handlersCount > 0) add("Telegram-обработчики ($handlersCount)")
            if (upm.edges.any { it.kind == "reads_db" }) add("Операции с БД / SQLite")
            if (upm.edges.any { it.kind == "calls_api" }) add("Внешние HTTP / Telegram API")
            if (isEmpty() && upm.files.isNotEmpty()) add("Редактирование исходных файлов")
        }

        val score = computeCompatibilityScore(upm, issues)

        ImportPreviewReport(
            sourceDescription = sourceDesc,
            projectName = projectName,
            stagingDir = stagingRoot,
            directoryStructure = upm.files.map { it.relativePath },
            detectedLanguages = upm.detectedLanguages,
            fileCount = upm.files.size,
            entryPoints = upm.entryPoints,
            dependencies = upm.dependencies,
            missingDependencies = upm.missingDependencies,
            classesCount = classesCount,
            functionsCount = functionsCount,
            handlersCount = handlersCount,
            supportedComponents = supported,
            unresolvedConstructs = upm.unresolvedConstructs.map { "${it.name} (${it.sourceRef?.filePath}:${it.sourceRef?.startLine})" },
            detectedSecrets = secrets,
            potentialIssues = issues.distinct(),
            compatibilityScorePercent = score,
            upmPreview = upm
        )
    }

    fun confirmImport(
        preview: ImportPreviewReport,
        targetProjectsRoot: File = defaultImportedProjectsRoot(),
        selectedRelativePaths: Set<String>? = null
    ): Result<ImportedProjectBundle> = runCatching {
        val projectId = preview.upmPreview.projectId
        val projectDir = File(targetProjectsRoot, projectId)
        val workspaceDir = File(projectDir, "workspace").apply { mkdirs() }

        val chosen = selectedRelativePaths ?: preview.directoryStructure.toSet()
        val checksums = linkedMapOf<String, String>()
        val customFiles = linkedMapOf<String, String>()

        chosen.sorted().forEach { rel ->
            val src = File(preview.stagingDir, rel)
            val dst = File(workspaceDir, rel)
            if (src.exists() && src.isFile && dst.canonicalPath.startsWith(workspaceDir.canonicalPath + File.separator)) {
                dst.parentFile?.mkdirs()
                val bytes = src.readBytes()
                dst.writeBytes(bytes)
                checksums[rel] = UpmRepository.computeSha256(bytes)
                if (bytes.size <= 256 * 1024 && isTextFile(rel)) {
                    customFiles[rel] = bytes.toString(Charsets.UTF_8)
                }
            }
        }

        val finalUpm = ProjectIntelligenceEngine().analyzeDirectory(
            workspaceDir,
            projectId = projectId,
            projectName = preview.projectName
        )
        val upmFile = UpmRepository.saveSnapshot(finalUpm, File(projectDir, "upm_snapshot.json"))
        val manifest = ImportManifest(
            projectId = projectId,
            sourceDescription = preview.sourceDescription,
            importedAtMs = System.currentTimeMillis(),
            fileChecksums = checksums,
            selectedFilesCount = checksums.size
        )
        val manifestFile = File(projectDir, "import_manifest.json").apply {
            writeText(gson.toJson(manifest), Charsets.UTF_8)
        }

        val botLang = if ("python" in finalUpm.detectedLanguages) BotLanguage.PYTHON else BotLanguage.PYTHON
        val entryName = finalUpm.entryPoints.firstOrNull() ?: customFiles.keys.firstOrNull { it.endsWith(".py") } ?: "main.py"
        val starterBlock = BotBlock(
            id = UUID.randomUUID().toString(),
            title = "Точка входа ($entryName)",
            category = BlockCategory.TRIGGER,
            triggerType = TriggerType.COMMAND,
            command = "start",
            messageText = "Импортированный проект '${preview.projectName}' (${finalUpm.files.size} файлов). Оригинальная структура сохранена в UPM.",
            posX = 120f,
            posY = 120f
        )

        val botProject = BotProject(
            id = projectId,
            name = preview.projectName,
            description = "Universal Import (${preview.sourceDescription}) • UPM v${finalUpm.schemaVersion}",
            language = botLang,
            blocks = listOf(starterBlock),
            hasCustomCode = true,
            customFiles = customFiles,
            isImported = true
        )

        ImportedProjectBundle(
            botProject = botProject,
            upm = finalUpm,
            workspaceDir = workspaceDir,
            upmSnapshotFile = upmFile,
            manifestFile = manifestFile
        )
    }

    private fun copyDirectorySafely(sourceDir: File, targetDir: File, issues: MutableList<String>) {
        val srcRoot = sourceDir.canonicalFile
        val dstRoot = targetDir.canonicalFile
        val ignored = setOf(".git", ".venv", "venv", "__pycache__", "node_modules", ".gradle", "build")

        sourceDir.walkTopDown()
            .onEnter { dir ->
                if (dir.name in ignored) return@onEnter false
                if (Files.isSymbolicLink(dir.toPath())) {
                    issues += "Пропущена символическая ссылка на каталог: ${dir.name}"
                    return@onEnter false
                }
                true
            }
            .filter { it.isFile }
            .forEach { file ->
                if (Files.isSymbolicLink(file.toPath())) {
                    issues += "Пропущена символическая ссылка: ${file.name}"
                    return@forEach
                }
                val rel = file.canonicalFile.relativeToOrNull(srcRoot)
                if (rel == null) {
                    issues += "Пропущен файл за пределами корня: ${file.name}"
                    return@forEach
                }
                val dst = File(dstRoot, rel.path).canonicalFile
                if (!dst.path.startsWith(dstRoot.path + File.separator)) {
                    issues += "Пропущен небезопасный путь: ${rel.path}"
                    return@forEach
                }
                dst.parentFile?.mkdirs()
                file.copyTo(dst, overwrite = true)
            }
    }

    private fun extractZipSafely(
        zipFile: File,
        targetDir: File,
        maxTotalBytes: Long,
        issues: MutableList<String>
    ) {
        ZipArchive.extractSafely(
            zipFile = zipFile,
            targetDir = targetDir,
            maxEntries = MAX_ZIP_ENTRIES,
            maxEntryBytes = MAX_ZIP_ENTRY_BYTES,
            maxTotalBytes = maxTotalBytes,
            issues = issues
        )
    }

    private fun cloneGitSafely(repoUrlOrPath: String, targetDir: File) {
        val normalized = normalizeCloneSource(repoUrlOrPath)
        val pb = ProcessBuilder(
            "git", "clone", "--depth", "1", "--", normalized, targetDir.absolutePath
        )
        pb.redirectErrorStream(true)
        val proc = pb.start()
        // Читаем ввод параллельно с ожиданием, иначе заполненный pipe-буфер вешает процесс.
        val output = StringBuilder()
        val readerThread = Thread {
            runCatching {
                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < 64 * 1024) output.appendLine(line)
                }
            }
        }.apply { isDaemon = true; start() }
        val finished = proc.waitFor(CLONE_TIMEOUT_MINUTES, TimeUnit.MINUTES)
        if (!finished) {
            proc.destroyForcibly()
            readerThread.join(2000)
            error("git clone не завершился за $CLONE_TIMEOUT_MINUTES мин. и был прерван.")
        }
        readerThread.join(5000)
        val code = proc.exitValue()
        if (code != 0) {
            error("Ошибка git clone (exit=$code): $output")
        }
    }

    /** Допускает только http(s)/ssh/git-URL и существующий локальный путь. */
    private fun normalizeCloneSource(raw: String): String {
        val value = raw.trim()
        require(value.isNotEmpty()) { "Не указан источник проекта." }
        require(!value.startsWith("-")) { "Источник не может начинаться с дефиса." }
        val scheme = value.substringBefore("://", "").lowercase()
        if (scheme.isNotEmpty()) {
            require(scheme in ALLOWED_CLONE_SCHEMES) { "Схема '$scheme' не поддерживается." }
            return value
        }
        // scp-подобный синтаксис git@host:path
        if (SCP_STYLE.matches(value)) return value
        val local = File(value)
        require(local.exists()) { "Локальный путь не найден: $value" }
        return local.canonicalPath
    }

    private fun scanSecrets(rootDir: File, relPaths: List<String>): List<ImportSecretFinding> {
        val findings = mutableListOf<ImportSecretFinding>()
        for (rel in relPaths) {
            if (!isTextFile(rel)) continue
            val f = File(rootDir, rel)
            if (!f.exists() || f.length() > 512 * 1024) continue
            f.readLines(Charsets.UTF_8).forEachIndexed { idx, line ->
                secretPatterns.forEach { (kind, regex) ->
                    regex.find(line)?.let { m ->
                        val raw = m.value
                        val masked = if (raw.length > 10) raw.take(4) + "****" + raw.takeLast(4) else "****"
                        findings += ImportSecretFinding(rel, idx + 1, kind, masked)
                    }
                }
            }
        }
        return findings
    }

    private fun computeCompatibilityScore(upm: UniversalProjectModel, issues: List<String>): Int {
        if (upm.files.isEmpty()) return 0
        var score = if ("python" in upm.detectedLanguages) 85 else 45
        if (upm.entryPoints.isNotEmpty()) score += 10
        if (upm.files.any { it.status == AnalysisStatus.SYNTAX_ERROR }) score -= 25
        if (upm.unresolvedConstructs.isNotEmpty()) score -= 10
        if (upm.missingDependencies.isNotEmpty()) score -= 10
        if (issues.any { "ZIP" in it }) score -= 10
        return score.coerceIn(5, 100)
    }

    private fun isTextFile(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in setOf("py", "kt", "kts", "java", "js", "ts", "json", "md", "txt", "env", "yml", "yaml", "toml", "ini", "sh")
            || path.endsWith(".env")
    }

    fun defaultImportedProjectsRoot(): File {
        val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: System.getProperty("java.io.tmpdir") ?: "."
        return File(home, ".botconstructor/imported_projects").apply { mkdirs() }
    }
}
