package com.bot.telegram.constructor.editing

import com.bot.telegram.constructor.intelligence.ProjectIntelligenceEngine
import com.bot.telegram.constructor.intelligence.PythonAstAnalyzer
import com.bot.telegram.constructor.upm.UniversalProjectModel
import com.bot.telegram.constructor.upm.UpmRepository
import com.bot.telegram.constructor.upm.UpmSymbol
import com.google.gson.GsonBuilder
import java.io.File

/**
 * Safe Editing Engine: точечные структурные патчи Python без перезаписи всего AST,
 * обнаружение конфликтов, unified diff, проверка синтаксиса, backup и последовательный откат.
 */
object SafeEditingEngine {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun isStructurallyEditable(relativePath: String): Boolean =
        relativePath.lowercase().endsWith(".py")

    fun findFunctionsAndMethods(upm: UniversalProjectModel, filePath: String? = null): List<UpmSymbol> =
        upm.symbols.filter { sym ->
            sym.kind in setOf("function", "async_function", "method", "handler", "route") &&
                (filePath == null || sym.sourceRef?.filePath == filePath)
        }

    fun findClasses(upm: UniversalProjectModel, filePath: String? = null): List<UpmSymbol> =
        upm.symbols.filter { sym ->
            sym.kind == "class" && (filePath == null || sym.sourceRef?.filePath == filePath)
        }

    fun findDependentSymbols(upm: UniversalProjectModel, symbol: UpmSymbol): List<String> {
        val byTarget = upm.edges.filter {
            it.targetId == symbol.id ||
                it.targetId == "call::${symbol.name}" ||
                it.targetId.endsWith("::${symbol.qualname}") ||
                it.targetId.endsWith(".${symbol.name}")
        }.map { it.sourceId }
        return byTarget.distinct()
    }

    fun buildReplaceSymbolPatch(
        projectDir: File,
        symbol: UpmSymbol,
        newSymbolCode: String,
        origin: PatchOrigin = PatchOrigin.USER_CODE,
        reason: String = "Изменение символа ${symbol.qualname}"
    ): Result<CodePatch> = runCatching {
        val ref = symbol.sourceRef ?: error("У символа '${symbol.qualname}' отсутствует ссылка на исходный код.")
        require(isStructurallyEditable(ref.filePath)) {
            "Структурное редактирование поддерживается только для Python; файл '${ref.filePath}' доступен только для просмотра."
        }
        val file = File(projectDir, ref.filePath)
        require(file.exists()) { "Файл не найден: ${ref.filePath}" }
        val bytes = file.readBytes()
        val lines = splitLinesPreserveContent(bytes.toString(Charsets.UTF_8))
        val startIdx = (ref.startLine - 1).coerceIn(0, lines.size)
        val endIdx = ref.endLine.coerceIn(startIdx, lines.size)
        val originalSnippet = lines.subList(startIdx, endIdx).joinToString("\n")
        val replacementLines = splitLinesPreserveContent(newSymbolCode.trimEnd('\n'))
        val newEndLine = ref.startLine + replacementLines.size - 1

        CodePatch(
            targetFile = ref.filePath,
            originalRange = LineRange(ref.startLine, ref.endLine),
            modifiedRange = LineRange(ref.startLine, newEndLine),
            originalSnippet = originalSnippet,
            replacementSnippet = replacementLines.joinToString("\n"),
            reason = reason,
            origin = origin,
            affectedSymbolIds = listOf(symbol.id),
            expectedFileSha256 = UpmRepository.computeSha256(bytes)
        )
    }

    fun buildUpdateFunctionBodyPatch(
        projectDir: File,
        symbol: UpmSymbol,
        newBodyCode: String,
        origin: PatchOrigin = PatchOrigin.USER_CODE,
        reason: String = "Изменение тела функции ${symbol.qualname}"
    ): Result<CodePatch> = runCatching {
        val ref = symbol.sourceRef ?: error("У символа отсутствует sourceRef.")
        require(isStructurallyEditable(ref.filePath)) {
            "Структурное редактирование поддерживается только для Python."
        }
        val file = File(projectDir, ref.filePath)
        val lines = splitLinesPreserveContent(file.readText(Charsets.UTF_8))
        val slice = lines.subList(ref.startLine - 1, ref.endLine.coerceAtMost(lines.size))
        val defRelIdx = slice.indexOfFirst { it.trimStart().startsWith("def ") || it.trimStart().startsWith("async def ") }
        require(defRelIdx >= 0) { "Не найден заголовок def/async def для '${symbol.qualname}'." }
        val headerIndent = slice[defRelIdx].takeWhile { it == ' ' || it == '\t' }
        val bodyIndent = headerIndent + "    "
        val normalizedBody = splitLinesPreserveContent(newBodyCode.trim('\n')).joinToString("\n") { ln ->
            if (ln.isBlank()) "" else if (ln.startsWith(bodyIndent)) ln else bodyIndent + ln.trimStart()
        }
        val rebuilt = (slice.take(defRelIdx + 1) + splitLinesPreserveContent(normalizedBody)).joinToString("\n")
        buildReplaceSymbolPatch(projectDir, symbol, rebuilt, origin, reason).getOrThrow()
    }

    fun buildUpdateFunctionParamsPatch(
        projectDir: File,
        symbol: UpmSymbol,
        newParamsList: String,
        origin: PatchOrigin = PatchOrigin.USER_CODE,
        reason: String = "Изменение параметров ${symbol.qualname}"
    ): Result<CodePatch> = runCatching {
        val ref = symbol.sourceRef ?: error("У символа отсутствует sourceRef.")
        require(isStructurallyEditable(ref.filePath)) {
            "Структурное редактирование поддерживается только для Python."
        }
        val file = File(projectDir, ref.filePath)
        val lines = splitLinesPreserveContent(file.readText(Charsets.UTF_8))
        val slice = lines.subList(ref.startLine - 1, ref.endLine.coerceAtMost(lines.size)).toMutableList()
        val defRelIdx = slice.indexOfFirst { it.trimStart().startsWith("def ") || it.trimStart().startsWith("async def ") }
        require(defRelIdx >= 0) { "Не найден заголовок функции." }
        val header = slice[defRelIdx]
        val openIdx = header.indexOf('(')
        val closeIdx = header.lastIndexOf(')')
        require(openIdx >= 0 && closeIdx > openIdx) { "Не удалось разобрать список параметров в одной строке." }
        slice[defRelIdx] = header.substring(0, openIdx + 1) + newParamsList + header.substring(closeIdx)
        buildReplaceSymbolPatch(projectDir, symbol, slice.joinToString("\n"), origin, reason).getOrThrow()
    }

    fun buildAddFunctionOrMethodPatch(
        projectDir: File,
        relativeFilePath: String,
        newFunctionCode: String,
        targetClass: UpmSymbol? = null,
        origin: PatchOrigin = PatchOrigin.USER_CODE,
        reason: String = "Добавление функции/метода"
    ): Result<CodePatch> = runCatching {
        require(isStructurallyEditable(relativeFilePath)) {
            "Структурное добавление поддерживается только для Python."
        }
        val file = File(projectDir, relativeFilePath)
        require(file.exists()) { "Файл не найден: $relativeFilePath" }
        val bytes = file.readBytes()
        val lines = splitLinesPreserveContent(bytes.toString(Charsets.UTF_8))

        val insertAfterLine: Int
        val formattedSnippet: String
        if (targetClass?.sourceRef != null) {
            insertAfterLine = targetClass.sourceRef.endLine
            val classLines = lines.subList(targetClass.sourceRef.startLine - 1, targetClass.sourceRef.endLine.coerceAtMost(lines.size))
            val classIndent = classLines.firstOrNull()?.takeWhile { it == ' ' || it == '\t' } ?: ""
            val methodIndent = classIndent + "    "
            formattedSnippet = "\n" + splitLinesPreserveContent(newFunctionCode.trim('\n')).joinToString("\n") { ln ->
                if (ln.isBlank()) "" else if (ln.startsWith(methodIndent)) ln else methodIndent + ln
            }
        } else {
            insertAfterLine = lines.size
            formattedSnippet = (if (lines.lastOrNull()?.isNotBlank() == true) "\n\n" else "\n") + newFunctionCode.trim('\n')
        }

        val repLines = splitLinesPreserveContent(formattedSnippet)
        val startLine = insertAfterLine + 1
        CodePatch(
            targetFile = relativeFilePath,
            originalRange = LineRange(startLine, startLine - 1),
            modifiedRange = LineRange(startLine, startLine + repLines.size - 1),
            originalSnippet = "",
            replacementSnippet = formattedSnippet,
            reason = reason,
            origin = origin,
            affectedSymbolIds = listOfNotNull(targetClass?.id),
            expectedFileSha256 = UpmRepository.computeSha256(bytes)
        )
    }

    fun buildDeleteSymbolPatch(
        projectDir: File,
        symbol: UpmSymbol,
        origin: PatchOrigin = PatchOrigin.USER_CODE,
        reason: String = "Удаление ${symbol.qualname}"
    ): Result<CodePatch> = runCatching {
        val ref = symbol.sourceRef ?: error("У символа отсутствует sourceRef.")
        require(isStructurallyEditable(ref.filePath)) {
            "Структурное удаление поддерживается только для Python."
        }
        val file = File(projectDir, ref.filePath)
        val bytes = file.readBytes()
        val lines = splitLinesPreserveContent(bytes.toString(Charsets.UTF_8))
        val originalSnippet = lines.subList(ref.startLine - 1, ref.endLine.coerceAtMost(lines.size)).joinToString("\n")
        CodePatch(
            targetFile = ref.filePath,
            originalRange = LineRange(ref.startLine, ref.endLine),
            modifiedRange = LineRange(ref.startLine, ref.startLine - 1),
            originalSnippet = originalSnippet,
            replacementSnippet = "",
            reason = reason,
            origin = origin,
            affectedSymbolIds = listOf(symbol.id),
            expectedFileSha256 = UpmRepository.computeSha256(bytes)
        )
    }

    fun buildRenameSymbolPatches(
        projectDir: File,
        upm: UniversalProjectModel,
        symbol: UpmSymbol,
        newName: String,
        origin: PatchOrigin = PatchOrigin.USER_CODE
    ): Result<List<CodePatch>> = runCatching {
        require(newName.matches(Regex("[a-zA-Z_][a-zA-Z0-9_]*"))) {
            "Некорректный идентификатор Python: '$newName'"
        }
        val ref = symbol.sourceRef ?: error("У символа отсутствует sourceRef.")
        require(isStructurallyEditable(ref.filePath)) { "Переименование поддерживается только для Python." }

        val targetFiles = (listOf(ref.filePath) + upm.files.filter { it.language == "python" }.map { it.relativePath }).distinct()
        val wordRegex = Regex("""\b${Regex.escape(symbol.name)}\b""")
        val patches = mutableListOf<CodePatch>()

        for (rel in targetFiles) {
            val f = File(projectDir, rel)
            if (!f.exists()) continue
            val bytes = f.readBytes()
            val text = bytes.toString(Charsets.UTF_8)
            if (!wordRegex.containsMatchIn(text)) continue
            val lines = splitLinesPreserveContent(text)
            lines.forEachIndexed { idx, line ->
                if (wordRegex.containsMatchIn(line)) {
                    val lnNum = idx + 1
                    patches += CodePatch(
                        targetFile = rel,
                        originalRange = LineRange(lnNum, lnNum),
                        modifiedRange = LineRange(lnNum, lnNum),
                        originalSnippet = line,
                        replacementSnippet = wordRegex.replace(line, newName),
                        reason = "Переименование '${symbol.name}' -> '$newName'",
                        origin = origin,
                        affectedSymbolIds = listOf(symbol.id),
                        expectedFileSha256 = UpmRepository.computeSha256(bytes)
                    )
                }
            }
        }
        patches
    }

    fun previewPatch(
        projectDir: File,
        patch: CodePatch,
        upm: UniversalProjectModel? = null
    ): SafeEditPreview {
        if (!isStructurallyEditable(patch.targetFile)) {
            return SafeEditPreview(
                canApply = false,
                conflictDetected = false,
                unifiedDiff = "",
                affectedFiles = listOf(patch.targetFile),
                dependentSymbolIds = emptyList(),
                potentialConsequences = listOf("Структурное редактирование поддерживается только для Python."),
                syntaxValid = false,
                syntaxErrors = listOf("Неподдерживаемый язык для структурного патча: ${patch.targetFile}")
            )
        }

        val file = File(projectDir, patch.targetFile)
        if (!file.exists()) {
            return SafeEditPreview(
                canApply = false,
                conflictDetected = true,
                conflictReason = "Целевой файл не найден: ${patch.targetFile}",
                unifiedDiff = "",
                affectedFiles = listOf(patch.targetFile),
                dependentSymbolIds = emptyList(),
                potentialConsequences = emptyList(),
                syntaxValid = false
            )
        }

        val bytes = file.readBytes()
        val curSha = UpmRepository.computeSha256(bytes)
        val originalText = bytes.toString(Charsets.UTF_8)
        val lines = splitLinesPreserveContent(originalText)

        // Проверка конфликта (SHA или изменение исходного фрагмента)
        var conflict = false
        var conflictReason: String? = null
        if (patch.expectedFileSha256 != null && patch.expectedFileSha256 != curSha) {
            conflict = true
            conflictReason = "Файл '${patch.targetFile}' был изменён после анализа (SHA-256 не совпадает)."
        } else if (patch.originalRange.endLine >= patch.originalRange.startLine) {
            val startIdx = (patch.originalRange.startLine - 1).coerceIn(0, lines.size)
            val endIdx = patch.originalRange.endLine.coerceIn(startIdx, lines.size)
            val actualSnippet = lines.subList(startIdx, endIdx).joinToString("\n")
            if (actualSnippet != patch.originalSnippet) {
                conflict = true
                conflictReason = "Исходный фрагмент строк ${patch.originalRange.startLine}..${patch.originalRange.endLine} изменился."
            }
        }

        val proposedText = spliceLines(originalText, patch)
        val diff = buildUnifiedDiff(patch.targetFile, originalText, proposedText)
        val syntaxErrors = checkPythonSyntax(proposedText, patch.targetFile)
        val syntaxValid = syntaxErrors.isEmpty()

        val deps = if (upm != null) {
            patch.affectedSymbolIds.flatMap { sid ->
                upm.symbols.firstOrNull { it.id == sid }?.let { findDependentSymbols(upm, it) }.orEmpty()
            }.distinct()
        } else emptyList()

        val consequences = buildList {
            if (conflict) add(conflictReason ?: "Конфликт изменений.")
            if (!syntaxValid) add("Обнаружены синтаксические ошибки в новом коде.")
            if (deps.isNotEmpty()) add("Затронуты зависимые компоненты (${deps.size}): ${deps.take(5).joinToString(", ")}")
            if (patch.replacementSnippet.isBlank() && patch.originalSnippet.isNotBlank()) add("Символ будет удалён из файла.")
        }

        return SafeEditPreview(
            canApply = !conflict && syntaxValid,
            conflictDetected = conflict,
            conflictReason = conflictReason,
            unifiedDiff = diff,
            affectedFiles = listOf(patch.targetFile),
            dependentSymbolIds = deps,
            potentialConsequences = consequences,
            syntaxValid = syntaxValid,
            syntaxErrors = syntaxErrors,
            originalCode = originalText,
            proposedCode = proposedText
        )
    }

    fun applyPatch(
        projectDir: File,
        patch: CodePatch,
        upm: UniversalProjectModel? = null,
        confirmedByUser: Boolean = true
    ): SafeEditResult {
        if (!confirmedByUser) {
            val prev = previewPatch(projectDir, patch, upm)
            return SafeEditResult(
                applied = false,
                patch = patch,
                unifiedDiff = prev.unifiedDiff,
                syntaxValid = prev.syntaxValid,
                syntaxErrors = prev.syntaxErrors,
                warning = "Требуется явное подтверждение пользователя."
            )
        }

        val prev = previewPatch(projectDir, patch, upm)
        if (!prev.canApply) {
            return SafeEditResult(
                applied = false,
                patch = patch,
                unifiedDiff = prev.unifiedDiff,
                syntaxValid = prev.syntaxValid,
                syntaxErrors = prev.syntaxErrors,
                warning = prev.conflictReason ?: prev.syntaxErrors.firstOrNull() ?: "Невозможно безопасно применить патч."
            )
        }

        val target = File(projectDir, patch.targetFile)
        val preBytes = target.readBytes()
        val preSha = UpmRepository.computeSha256(preBytes)

        val backupDir = File(projectDir, ".constructor_backups").apply { mkdirs() }
        val backupFile = File(backupDir, "${patch.patchId}_${target.name}.bak")
        backupFile.writeBytes(preBytes)

        val postBytes = prev.proposedCode.toByteArray(Charsets.UTF_8)
        target.writeBytes(postBytes)
        val postSha = UpmRepository.computeSha256(postBytes)

        val entry = PatchHistoryEntry(
            patch = patch,
            backupFilePath = backupFile.absolutePath,
            prePatchSha256 = preSha,
            postPatchSha256 = postSha
        )
        appendHistory(projectDir, entry)

        val updatedUpm = ProjectIntelligenceEngine().analyzeDirectory(
            projectDir,
            projectId = upm?.projectId ?: projectDir.name,
            projectName = upm?.projectName ?: projectDir.name
        )

        return SafeEditResult(
            applied = true,
            patch = patch,
            unifiedDiff = prev.unifiedDiff,
            syntaxValid = true,
            updatedUpm = updatedUpm,
            backupPath = backupFile.absolutePath,
            historyEntryId = entry.entryId
        )
    }

    fun loadHistory(projectDir: File): List<PatchHistoryEntry> {
        val histFile = File(projectDir, ".constructor_backups/patch_history.json")
        if (!histFile.exists()) return emptyList()
        return runCatching {
            gson.fromJson(histFile.readText(Charsets.UTF_8), Array<PatchHistoryEntry>::class.java).toList()
        }.getOrDefault(emptyList())
    }

    fun rollbackLast(projectDir: File): Boolean {
        val history = loadHistory(projectDir).toMutableList()
        val idx = history.indexOfLast { !it.rolledBack }
        if (idx < 0) return false
        val entry = history[idx]
        val backup = File(entry.backupFilePath)
        val target = File(projectDir, entry.patch.targetFile)
        if (!backup.exists()) return false
        target.parentFile?.mkdirs()
        target.writeBytes(backup.readBytes())
        history[idx] = entry.copy(rolledBack = true)
        saveHistory(projectDir, history)
        return true
    }

    private fun appendHistory(projectDir: File, entry: PatchHistoryEntry) {
        val history = loadHistory(projectDir) + entry
        saveHistory(projectDir, history)
    }

    private fun saveHistory(projectDir: File, history: List<PatchHistoryEntry>) {
        val histFile = File(projectDir, ".constructor_backups/patch_history.json")
        histFile.parentFile?.mkdirs()
        histFile.writeText(gson.toJson(history), Charsets.UTF_8)
    }

    private fun splitLinesPreserveContent(text: String): List<String> =
        if (text.isEmpty()) emptyList() else text.split("\n")

    private fun spliceLines(originalText: String, patch: CodePatch): String {
        val hadTrailingNewline = originalText.endsWith("\n")
        val lines = splitLinesPreserveContent(originalText.removeSuffix("\n")).toMutableList()
        val startIdx = (patch.originalRange.startLine - 1).coerceIn(0, lines.size)
        val endIdx = if (patch.originalRange.endLine < patch.originalRange.startLine) {
            startIdx
        } else {
            patch.originalRange.endLine.coerceIn(startIdx, lines.size)
        }
        val repLines = if (patch.replacementSnippet.isEmpty()) emptyList() else splitLinesPreserveContent(patch.replacementSnippet)
        val resultLines = lines.subList(0, startIdx) + repLines + lines.subList(endIdx, lines.size)
        val joined = resultLines.joinToString("\n")
        return if (hadTrailingNewline && joined.isNotEmpty()) "$joined\n" else joined
    }

    fun buildUnifiedDiff(filePath: String, oldText: String, newText: String) = SourceDiff.buildUnifiedDiff(filePath, oldText, newText)

    fun checkPythonSyntax(source: String, filename: String = "<patch>"): List<String> {
        val py = PythonAstAnalyzer.resolvePythonExecutable()
        val script = """
import ast, json, sys
src = sys.stdin.read()
try:
    ast.parse(src, filename=sys.argv[1])
    print("[]")
except SyntaxError as e:
    print(json.dumps([f"Line {e.lineno}: {e.msg}"]))
""".trimIndent()
        val pb = ProcessBuilder(py, "-c", script, filename)
        val proc = pb.start()
        proc.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(source) }
        val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        val code = proc.waitFor()
        if (code != 0 || out.isBlank()) return listOf("Не удалось проверить синтаксис Python (exit=$code)")
        return runCatching {
            gson.fromJson(out, Array<String>::class.java).toList()
        }.getOrDefault(emptyList())
    }
}
