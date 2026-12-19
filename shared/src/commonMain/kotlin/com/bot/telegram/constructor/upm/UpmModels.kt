package com.bot.telegram.constructor.upm

import com.bot.telegram.constructor.platform.*

const val UPM_FORMAT_VERSION = 1

enum class AnalysisConfidence {
    PROVEN,
    INFERRED,
    DYNAMIC_UNKNOWN
}

enum class AnalysisStatus {
    RESOLVED,
    PARTIAL,
    UNRESOLVED,
    SYNTAX_ERROR
}

data class SourceRef(
    val filePath: String,
    val startLine: Int,
    val endLine: Int,
    val startCol: Int = 0,
    val endCol: Int = 0
)

data class UpmFileRecord(
    val relativePath: String,
    val language: String,
    val sha256: String,
    val lineCount: Int,
    val lastModifiedMs: Long,
    val status: AnalysisStatus = AnalysisStatus.RESOLVED,
    val errorMessage: String? = null
)

data class UpmSymbol(
    val id: String,
    val kind: String, // "module" | "class" | "function" | "async_function" | "method" | "handler" | "route" | "database" | "api_call" | "config" | "dynamic"
    val name: String,
    val qualname: String,
    val language: String,
    val signature: String = "",
    val docstring: String = "",
    val bases: List<String> = emptyList(),
    val decorators: List<String> = emptyList(),
    val sourceRef: SourceRef? = null,
    val confidence: AnalysisConfidence = AnalysisConfidence.PROVEN,
    val status: AnalysisStatus = AnalysisStatus.RESOLVED,
    val metadata: Map<String, String> = emptyMap()
)

data class UpmEdge(
    val id: String,
    val sourceId: String,
    val targetId: String,
    val kind: String, // "imports" | "relative_imports" | "calls" | "inherits" | "handles_event" | "registers_route" | "reads_db" | "calls_api"
    val confidence: AnalysisConfidence = AnalysisConfidence.PROVEN,
    val evidence: String = "",
    val sourceRef: SourceRef? = null
)

data class UniversalProjectModel(
    val schemaVersion: Int = UPM_FORMAT_VERSION,
    val projectId: String,
    val projectName: String,
    val rootPath: String,
    val detectedLanguages: List<String> = emptyList(),
    val projectType: String = "generic",
    val entryPoints: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val missingDependencies: List<String> = emptyList(),
    val files: List<UpmFileRecord> = emptyList(),
    val symbols: List<UpmSymbol> = emptyList(),
    val edges: List<UpmEdge> = emptyList(),
    val unresolvedConstructs: List<UpmSymbol> = emptyList(),
    val circularDependencies: List<List<String>> = emptyList(),
    val diagnostics: List<String> = emptyList(),
    val analyzedAtMs: Long = currentMillis()
)

data class UpmDiffReport(
    val addedFiles: List<String>,
    val modifiedFiles: List<String>,
    val removedFiles: List<String>
) {
    val hasChanges: Boolean get() = addedFiles.isNotEmpty() || modifiedFiles.isNotEmpty() || removedFiles.isNotEmpty()
}
