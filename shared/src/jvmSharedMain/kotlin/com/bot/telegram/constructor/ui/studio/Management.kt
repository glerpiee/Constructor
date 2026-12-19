package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.*
import java.io.File
import com.bot.telegram.constructor.platform.newId

@Composable
actual fun ProjectManagementDialog(
    project: BotProject,
    isRu: Boolean,
    onUpdateProject: (BotProject) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isRu) "Управление проектом" else "Project Storage", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = null) }
                }

                FilledTonalButton(
                    onClick = {
                        val saved = PuzzleProjectIO.saveProjectFiles(project, PuzzleProjectIO.appProjectsRoot())
                        onToast(if (isRu) "Сохранено в Projects: ${saved.parentFile?.name ?: saved.name}" else "Saved to Projects")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderSpecial, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRu) "Сохранить в папку Projects" else "Save to Projects Folder", modifier = Modifier.weight(1f))
                }

                FilledTonalButton(
                    onClick = {
                        val downloads = File(System.getProperty("user.home") ?: ".", "Downloads")
                        val saved = PuzzleProjectIO.saveProjectFiles(project, downloads)
                        onToast(if (isRu) "Сохранено в Загрузки: ${saved.parentFile?.name ?: saved.name}" else "Saved to Downloads")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRu) "Сохранить в Downloads" else "Save to Downloads", modifier = Modifier.weight(1f))
                }

                FilledTonalButton(
                    onClick = {
                        val chosen = PuzzleProjectIO.pickLocalFile(
                            title = if (isRu) "Экспорт архива проекта (.zip)" else "Export Project Archive (.zip)",
                            saveMode = true,
                            defaultFileName = "${project.name.replace(" ", "_")}.zip"
                        )
                        if (chosen != null) {
                            val ok = PuzzleProjectIO.exportProjectArchive(project, File(chosen))
                            onToast(if (ok) (if (isRu) "Архив проекта сохранён!" else "Archive exported!") else "Export failed")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRu) "Экспортировать архив (.zip с медиа)" else "Export Archive (.zip)", modifier = Modifier.weight(1f))
                }

                OutlinedButton(
                    onClick = {
                        val chosen = PuzzleProjectIO.pickLocalFile(
                            title = if (isRu) "Импорт архива проекта (.zip)" else "Import Project Archive (.zip)",
                            saveMode = false
                        )
                        if (chosen != null) {
                            val imported = PuzzleProjectIO.importProjectArchive(File(chosen))
                            if (imported != null) {
                                onUpdateProject(imported)
                                onToast(if (isRu) "Проект импортирован: ${imported.name}" else "Project imported!")
                                onDismiss()
                            } else {
                                onToast(if (isRu) "Не удалось прочитать архив" else "Failed to import archive")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRu) "Импортировать архив проекта (.zip)" else "Import Project Archive (.zip)", modifier = Modifier.weight(1f))
                }

                OutlinedButton(
                    onClick = {
                        val recovered = PuzzleProjectIO.recoverProject(project)
                        onUpdateProject(recovered)
                        onToast(if (isRu) "Проект проверен и восстановлен без потери пазлов" else "Project recovered safely")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRu) "Режим восстановления проекта" else "Recover Corrupted Project", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
