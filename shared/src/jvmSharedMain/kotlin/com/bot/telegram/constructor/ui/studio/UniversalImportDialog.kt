package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.importer.ImportPreviewReport
import com.bot.telegram.constructor.importer.ImportSource
import com.bot.telegram.constructor.importer.ImportedProjectBundle
import com.bot.telegram.constructor.importer.UniversalImporter
import java.io.File

/**
 * Диалог универсального импорта: Import -> Analyze -> Preview -> Confirm -> Import.
 */
@Composable
actual fun UniversalImportDialog(
    isRu: Boolean,
    onImported: (com.bot.telegram.constructor.model.BotProject) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0=Folder, 1=ZIP, 2=File, 3=Git
    var pathInput by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<ImportPreviewReport?>(null) }
    var selectedFiles by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isRu) "Универсальный импорт проекта (UPM)" else "Universal Project Import (UPM)")
        },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 540.dp).heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        0 to (if (isRu) "Папка" else "Folder"),
                        1 to "ZIP",
                        2 to (if (isRu) "Файл" else "File"),
                        3 to "Git"
                    ).forEach { (idx, lbl) ->
                        FilterChip(selected = mode == idx, onClick = { mode = idx; preview = null; errorMsg = null }, label = { Text(lbl, fontSize = 11.sp) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = { pathInput = it },
                        label = {
                            Text(
                                when (mode) {
                                    0 -> if (isRu) "Путь к папке проекта" else "Project directory path"
                                    1 -> if (isRu) "Путь к .zip архиву" else "ZIP archive path"
                                    2 -> if (isRu) "Путь к исходному файлу" else "Source file path"
                                    else -> if (isRu) "URL или путь к Git-репозиторию" else "Git repository URL/path"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (mode in 1..2) {
                        OutlinedButton(onClick = {
                            PuzzleProjectIO.pickLocalFile(if (isRu) "Выберите файл" else "Select file", saveMode = false)?.let { pathInput = it }
                        }) { Text(if (isRu) "Обзор" else "Browse", fontSize = 11.sp) }
                    }
                    Button(onClick = {
                        errorMsg = null
                        val src = when (mode) {
                            0 -> ImportSource.LocalDirectory(File(pathInput.trim()))
                            1 -> ImportSource.ZipArchive(File(pathInput.trim()))
                            2 -> ImportSource.SingleFile(File(pathInput.trim()))
                            else -> ImportSource.GitRepository(pathInput.trim())
                        }
                        UniversalImporter.analyzeForPreview(src)
                            .onSuccess { rep ->
                                preview = rep
                                selectedFiles = rep.directoryStructure.toSet()
                            }
                            .onFailure { err ->
                                errorMsg = err.message ?: "Ошибка анализа"
                            }
                    }) {
                        Text(if (isRu) "Анализ" else "Analyze")
                    }
                }

                errorMsg?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                preview?.let { rep ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${rep.projectName} • Совместимость: ${rep.compatibilityScorePercent}%", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Языки: ${rep.detectedLanguages.ifEmpty { listOf("не определены") }.joinToString(", ")} | Файлов: ${rep.fileCount}", fontSize = 11.5.sp)
                            Text("Точки входа: ${rep.entryPoints.ifEmpty { listOf("—") }.joinToString(", ")}", fontSize = 11.5.sp)
                            Text("Классы: ${rep.classesCount} | Функции: ${rep.functionsCount} | Обработчики: ${rep.handlersCount}", fontSize = 11.5.sp)
                            Text("Зависимости: ${rep.dependencies.ifEmpty { listOf("—") }.joinToString(", ")}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (rep.supportedComponents.isNotEmpty()) {
                                Text("Поддерживается: ${rep.supportedComponents.joinToString(", ")}", fontSize = 11.sp, color = Color(0xFF30D158))
                            }
                            if (rep.unresolvedConstructs.isNotEmpty()) {
                                Text("Динамические/неизвестные конструкции: ${rep.unresolvedConstructs.size}", fontSize = 11.sp, color = Color(0xFFFF9F0A))
                            }
                            rep.potentialIssues.forEach { issue ->
                                Text("⚠ $issue", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Text(if (isRu) "Файлы для импорта (${selectedFiles.size}/${rep.directoryStructure.size}):" else "Files to import:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    rep.directoryStructure.take(40).forEach { rel ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = rel in selectedFiles,
                                onCheckedChange = { chk ->
                                    selectedFiles = if (chk) selectedFiles + rel else selectedFiles - rel
                                }
                            )
                            Text(rel, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = preview != null && selectedFiles.isNotEmpty(),
                onClick = {
                    val rep = preview ?: return@Button
                    UniversalImporter.confirmImport(rep, selectedRelativePaths = selectedFiles)
                        .onSuccess { bundle -> onImported(bundle.botProject) }
                        .onFailure { err -> errorMsg = err.message ?: "Ошибка импорта" }
                }
            ) {
                Text(if (isRu) "Подтвердить импорт" else "Confirm Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRu) "Отмена" else "Cancel")
            }
        }
    )
}
