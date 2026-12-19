package com.bot.telegram.constructor.editing

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.upm.UniversalProjectModel

enum class PatchOrigin {
    USER_CODE,
    VISUAL_EDITOR,
    BOT_BRIDGER_ADAPTER,
    AUTO_FIX
}

data class LineRange(
    val startLine: Int, // 1-based inclusive
    val endLine: Int    // 1-based inclusive (if endLine < startLine -> pure insertion before startLine)
)

data class CodePatch(
    val patchId: String = newId().take(12),
    val targetFile: String,
    val originalRange: LineRange,
    val modifiedRange: LineRange,
    val originalSnippet: String,
    val replacementSnippet: String,
    val reason: String,
    val origin: PatchOrigin = PatchOrigin.USER_CODE,
    val affectedSymbolIds: List<String> = emptyList(),
    val expectedFileSha256: String? = null,
    val timestamp: Long = currentMillis()
)

data class SafeEditPreview(
    val canApply: Boolean,
    val conflictDetected: Boolean,
    val conflictReason: String? = null,
    val unifiedDiff: String,
    val affectedFiles: List<String>,
    val dependentSymbolIds: List<String>,
    val potentialConsequences: List<String>,
    val syntaxValid: Boolean,
    val syntaxErrors: List<String> = emptyList(),
    val originalCode: String = "",
    val proposedCode: String = ""
)

data class SafeEditResult(
    val applied: Boolean,
    val patch: CodePatch,
    val unifiedDiff: String,
    val syntaxValid: Boolean,
    val syntaxErrors: List<String> = emptyList(),
    val updatedUpm: UniversalProjectModel? = null,
    val backupPath: String? = null,
    val historyEntryId: String? = null,
    val warning: String? = null
)

data class PatchHistoryEntry(
    val entryId: String = newId().take(12),
    val patch: CodePatch,
    val backupFilePath: String,
    val prePatchSha256: String,
    val postPatchSha256: String,
    val appliedAtMs: Long = currentMillis(),
    val rolledBack: Boolean = false
)
