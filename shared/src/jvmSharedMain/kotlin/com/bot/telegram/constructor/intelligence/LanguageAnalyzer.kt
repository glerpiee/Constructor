package com.bot.telegram.constructor.intelligence

import com.bot.telegram.constructor.upm.*
import java.io.File
import java.util.UUID

data class LanguageAnalysisResult(
    val languageId: String,
    val files: List<UpmFileRecord> = emptyList(),
    val symbols: List<UpmSymbol> = emptyList(),
    val edges: List<UpmEdge> = emptyList(),
    val unresolvedConstructs: List<UpmSymbol> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val missingDependencies: List<String> = emptyList(),
    val entryPoints: List<String> = emptyList(),
    val circularDependencies: List<List<String>> = emptyList(),
    val diagnostics: List<String> = emptyList(),
    val detectedProjectType: String? = null
)

interface LanguageAnalyzer {
    val languageId: String
    fun supportsFile(relativePath: String): Boolean
    fun analyzeProject(rootDir: File, relativeFiles: List<String>): LanguageAnalysisResult
}

/**
 * Координатор статического анализа проекта без исполнения исходного кода.
 * Поддерживает подключение независимых анализаторов для разных языков.
 */
class ProjectIntelligenceEngine(
    private val analyzers: List<LanguageAnalyzer> = listOf(PythonAstAnalyzer())
) {
    private val ignoredDirs = setOf(".venv", "venv", "__pycache__", ".git", ".gradle", "build", "node_modules", ".idea")

    fun collectProjectFiles(rootDir: File): List<File> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        return rootDir.walkTopDown()
            .onEnter { dir -> dir.name !in ignoredDirs && !dir.name.startsWith(".") }
            .filter { it.isFile }
            .sortedBy { it.invariantSeparatorsPath }
            .toList()
    }

    fun analyzeDirectory(rootDir: File, projectId: String = UUID.randomUUID().toString(), projectName: String = rootDir.name): UniversalProjectModel {
        val rootNorm = rootDir.canonicalFile
        val allFiles = collectProjectFiles(rootNorm)
        val relPaths = allFiles.map { it.canonicalFile.relativeTo(rootNorm).invariantSeparatorsPath }

        val detectedLanguages = mutableListOf<String>()
        val allFileRecords = mutableListOf<UpmFileRecord>()
        val allSymbols = mutableListOf<UpmSymbol>()
        val allEdges = mutableListOf<UpmEdge>()
        val allUnresolved = mutableListOf<UpmSymbol>()
        val allDeps = linkedSetOf<String>()
        val allMissingDeps = linkedSetOf<String>()
        val allEntryPoints = linkedSetOf<String>()
        val allCycles = mutableListOf<List<String>>()
        val allDiagnostics = mutableListOf<String>()
        var projectType = "generic"

        for (analyzer in analyzers) {
            val matched = relPaths.filter { analyzer.supportsFile(it) }
            if (matched.isEmpty()) continue
            detectedLanguages += analyzer.languageId
            val res = analyzer.analyzeProject(rootNorm, matched)
            allFileRecords += res.files
            allSymbols += res.symbols
            allEdges += res.edges
            allUnresolved += res.unresolvedConstructs
            allDeps += res.dependencies
            allMissingDeps += res.missingDependencies
            allEntryPoints += res.entryPoints
            allCycles += res.circularDependencies
            allDiagnostics += res.diagnostics
            if (!res.detectedProjectType.isNullOrBlank()) {
                projectType = res.detectedProjectType
            }
        }

        // Остальные файлы (не покрытые анализаторами) тоже фиксируются в UPM без потери структуры
        val analyzedPaths = allFileRecords.map { it.relativePath }.toSet()
        allFiles.forEach { f ->
            val rel = f.canonicalFile.relativeTo(rootNorm).invariantSeparatorsPath
            if (rel !in analyzedPaths) {
                val bytes = f.readBytes()
                val ext = f.extension.lowercase()
                val lang = when (ext) {
                    "kt", "kts" -> "kotlin"
                    "java" -> "java"
                    "js", "mjs", "cjs" -> "javascript"
                    "ts", "tsx" -> "typescript"
                    "json" -> "json"
                    "md" -> "markdown"
                    else -> "other"
                }
                allFileRecords += UpmFileRecord(
                    relativePath = rel,
                    language = lang,
                    sha256 = UpmRepository.computeSha256(bytes),
                    lineCount = bytes.count { it == '\n'.code.toByte() } + 1,
                    lastModifiedMs = f.lastModified(),
                    status = AnalysisStatus.PARTIAL
                )
            }
        }

        return UniversalProjectModel(
            schemaVersion = UPM_FORMAT_VERSION,
            projectId = projectId,
            projectName = projectName,
            rootPath = rootNorm.absolutePath,
            detectedLanguages = detectedLanguages.distinct(),
            projectType = projectType,
            entryPoints = allEntryPoints.toList(),
            dependencies = allDeps.toList().sorted(),
            missingDependencies = allMissingDeps.toList().sorted(),
            files = allFileRecords.sortedBy { it.relativePath },
            symbols = allSymbols,
            edges = allEdges,
            unresolvedConstructs = allUnresolved,
            circularDependencies = allCycles,
            diagnostics = allDiagnostics
        )
    }
}
