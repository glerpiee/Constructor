package com.bot.telegram.constructor.importer

import androidx.compose.runtime.Composable
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.platform.safeFileName
import com.bot.telegram.constructor.validator.ProjectSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/** Platform adapters supply only names, children and a bounded read. No project runs during import. */
interface ProjectEntry {
    val name: String
    val directory: Boolean
    fun children(): List<ProjectEntry>
    fun read(maxBytes: Int): ByteArray
}

@Composable
expect fun rememberProjectDirectoryPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit

/** A single policy for ZIP, Android document trees and desktop directories. */
class ProjectTree {
    private val files = linkedMapOf<String, String>()
    private val paths = mutableSetOf<String>()
    private var seen = 0
    private var bytes = 0
    private val ignored = setOf(".git", "node_modules", ".venv", "venv", "__pycache__", ".idea", ".gradle", "build", "__macosx", ".ds_store", ".pytest_cache", ".mypy_cache")

    fun accepts(path: String): Boolean {
        require(++seen <= 8192) { "В проекте больше 8192 объектов" }
        val parts = path.split('/')
        if (parts.any { it.lowercase() in ignored }) return false
        require(parts.size <= 32 && ProjectSecurityValidator.isProjectPath(path) && parts.all {
            safeFileName(it) == it && it.length <= 255 && it.none { ch -> ch in "<>\"|?*" }
        }) { "Недопустимый путь в проекте — $path" }
        return true
    }

    fun add(path: String, read: (Int) -> ByteArray) {
        if (!accepts(path)) return
        require(paths.add(path.lowercase())) { "Повторяющийся путь в проекте — $path" }
        val budget = minOf(16 * 1024 * 1024, 48 * 1024 * 1024 - bytes)
        val data = read(budget)
        require(data.size <= budget) { "Превышен лимит на файл или на проект — $path" }
        bytes += data.size
        files[path] = if (data.any { it == 0.toByte() } || path.substringAfterLast('.').lowercase() in binary) {
            "data:base64," + Base64.encode(data)
        } else try {
            data.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            "data:base64," + Base64.encode(data)
        }
    }

    fun parse(name: String? = null): BotProject {
        for (path in paths) {
            var parent = path.substringBeforeLast('/', "")
            while (parent.isNotEmpty()) {
                require(parent !in paths) { "Файл и папка имеют одно имя — $parent" }
                parent = parent.substringBeforeLast('/', "")
            }
        }
        if (files.size == 1 && files.keys.single().endsWith(".json", true)) {
            val imported = com.bot.telegram.constructor.bridger.BotBridgerGraphCodec
                .importGraphJsonToProject(files.values.single()).getOrThrow()
            require(imported.blocks.isNotEmpty() && imported.blocks.distinctBy { it.id }.size == imported.blocks.size) {
                "Ожидается граф Constructor с уникальными узлами"
            }
            return imported.copy(id = com.bot.telegram.constructor.platform.newId(), isImported = true)
        }
        return BotImporter.importFiles(files, name)
    }

    companion object {
        private val binary = setOf("db", "sqlite", "sqlite3", "png", "jpg", "jpeg", "gif", "webp", "ico", "tgs", "zip", "tar", "gz", "mp4", "mp3", "ogg", "pdf", "mov")

        suspend fun fromDirectory(root: ProjectEntry, name: String? = null): BotProject = withContext(Dispatchers.IO) {
            require(root.directory) { "Выберите папку проекта" }
            val tree = ProjectTree()
            suspend fun visit(folder: ProjectEntry, prefix: String) {
                for (child in folder.children().sortedBy { it.name }) {
                    currentCoroutineContext().ensureActive()
                    val leaf = child.name
                    require('/' !in leaf && '\\' !in leaf) { "Недопустимое имя файла" }
                    val key = prefix + leaf
                    if (child.directory) {
                        if (tree.accepts(key)) visit(child, "$key/")
                    } else tree.add(key, child::read)
                }
            }
            visit(root, "")
            tree.parse(name?.takeIf { it.isNotBlank() } ?: root.name)
        }
    }
}

@Composable
expect fun rememberDocumentPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit
