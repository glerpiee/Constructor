package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.bridger.BotBridgerGraphCodec
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.util.ZipArchive
import com.google.gson.GsonBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import com.bot.telegram.constructor.platform.newId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ProjectSaveTarget {
    APP_PROJECTS,
    DOWNLOADS,
    CUSTOM_FOLDER,
    ZIP_ARCHIVE
}

object PuzzleProjectIO {
    private val gson = com.bot.telegram.constructor.model.WorkspaceFiles.gson

    fun appProjectsRoot(): File {
        val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: System.getProperty("java.io.tmpdir") ?: "."
        val dir = File(home, ".botconstructor/projects")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun projectFolder(projectId: String): File {
        val dir = File(appProjectsRoot(), projectId.ifBlank { "default" })
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun projectMediaFolder(projectId: String): File {
        val dir = File(projectFolder(projectId), "media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolveMediaFile(projectId: String, relativePath: String): File {
        val f = File(relativePath)
        if (f.isAbsolute && f.exists()) return f
        return File(projectFolder(projectId), relativePath)
    }

    fun detectMediaType(fileName: String): MediaType {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "webp", "bmp" -> MediaType.PHOTO
            "gif" -> MediaType.ANIMATION
            "mp4", "mov", "mkv", "avi", "webm" -> MediaType.VIDEO
            "ogg", "opus" -> MediaType.VOICE
            "mp3", "wav", "m4a", "flac", "aac" -> MediaType.AUDIO
            else -> MediaType.DOCUMENT
        }
    }

    fun pickLocalFile(title: String, saveMode: Boolean = false, defaultFileName: String = ""): String? {
        return runCatching {
            val fdClass = Class.forName("java.awt.FileDialog")
            val frameClass = Class.forName("java.awt.Frame")
            val modeInt = if (saveMode) 1 else 0 // FileDialog.SAVE = 1, LOAD = 0
            val ctor = fdClass.getConstructor(frameClass, String::class.java, Int::class.javaPrimitiveType)
            val fd = ctor.newInstance(null, title, modeInt)
            if (saveMode && defaultFileName.isNotBlank()) {
                fdClass.getMethod("setFile", String::class.java).invoke(fd, defaultFileName)
            }
            fdClass.getMethod("setVisible", Boolean::class.javaPrimitiveType).invoke(fd, true)
            val dir = fdClass.getMethod("getDirectory").invoke(fd) as? String
            val file = fdClass.getMethod("getFile").invoke(fd) as? String
            if (dir != null && file != null) "$dir$file" else null
        }.getOrNull()
    }

    fun importMediaIntoProject(projectId: String, sourcePath: String): MediaAttachmentItem? {
        val src = File(sourcePath)
        if (!src.exists() || !src.isFile) return null
        val mediaDir = projectMediaFolder(projectId)
        val safeName = "${System.currentTimeMillis().toString().takeLast(6)}_${src.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
        val dst = File(mediaDir, safeName)
        runCatching { src.copyTo(dst, overwrite = true) }.getOrNull() ?: return null
        val relPath = "media/$safeName"
        return MediaAttachmentItem(
            mediaType = detectMediaType(src.name),
            relativePath = relPath,
            displayName = src.name
        )
    }

    fun saveProjectFiles(project: BotProject, targetDir: File): File {
        if (!targetDir.exists()) targetDir.mkdirs()
        val projDir = File(targetDir, project.name.replace(Regex("[^a-zA-Z0-9а-яА-Я._-]"), "_").ifBlank { project.id })
        if (!projDir.exists()) projDir.mkdirs()
        val jsonFile = File(projDir, "project.json")
        jsonFile.writeText(gson.toJson(project))
        File(projDir, "graph_definition.json").writeText(BotBridgerGraphCodec.exportProjectToGraphJson(project))
        val srcMedia = projectMediaFolder(project.id)
        if (srcMedia.exists()) {
            val dstMedia = File(projDir, "media")
            if (!dstMedia.exists()) dstMedia.mkdirs()
            srcMedia.listFiles()?.forEach { f ->
                if (f.isFile) runCatching { f.copyTo(File(dstMedia, f.name), overwrite = true) }
            }
        }
        return jsonFile
    }

    fun exportProjectArchive(project: BotProject, zipFile: File): Boolean {
        return runCatching {
            zipFile.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("project.json"))
                zos.write(gson.toJson(project).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("graph_definition.json"))
                zos.write(BotBridgerGraphCodec.exportProjectToGraphJson(project).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                val mediaDir = projectMediaFolder(project.id)
                if (mediaDir.exists()) {
                    mediaDir.listFiles()?.forEach { file ->
                        if (file.isFile) {
                            zos.putNextEntry(ZipEntry("media/${file.name}"))
                            FileInputStream(file).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    fun importProjectArchive(zipFile: File): BotProject? {
        return runCatching {
            var loadedProject: BotProject? = null
            val stagingDir = File(zipFile.parentFile ?: File(requireNotNull(System.getProperty("java.io.tmpdir"))), "extract_${newId()}")
            try {
                ZipArchive.extractSafely(
                    zipFile = zipFile,
                    targetDir = stagingDir,
                    maxEntries = 2000,
                    maxEntryBytes = 16L * 1024L * 1024L,
                    maxTotalBytes = 128L * 1024L * 1024L
                )
                val projectFile = File(stagingDir, "project.json")
                if (projectFile.isFile && projectFile.length() <= 4L * 1024L * 1024L) {
                    loadedProject = gson.fromJson(projectFile.readText(Charsets.UTF_8), BotProject::class.java)
                }
                val recovered = loadedProject?.let { recoverProject(it.copy(id = newId())) }
                    ?: return null
                val mediaSource = File(stagingDir, "media")
                if (mediaSource.isDirectory) {
                    val mediaDir = projectMediaFolder(recovered.id)
                    val root = mediaDir.canonicalFile
                    mediaSource.listFiles()?.forEach { file ->
                        if (!file.isFile) return@forEach
                        val safeName = ZipArchive.safeFileName(file.name) ?: return@forEach
                        val dst = File(root, safeName).canonicalFile
                        if (dst.parentFile?.canonicalPath != root.path) return@forEach
                        file.copyTo(dst, overwrite = true)
                    }
                }
                recovered
            } finally {
                stagingDir.deleteRecursively()
            }
        }.getOrNull()
    }

    /**
     * Восстановление повреждённого проекта: никогда не удаляет блоки,
     * сохраняет неизвестные типы и чинит битые ID / координаты.
     */
    fun recoverProject(project: BotProject): BotProject {
        val safeBlocks = project.blocks.mapIndexed { idx, blk ->
            val safeId = blk.id.ifBlank { newId() }
            val safeX = if (blk.posX.isNaN() || blk.posX.isInfinite()) 80f + (idx % 2) * 340f else blk.posX
            val safeY = if (blk.posY.isNaN() || blk.posY.isInfinite()) 80f + (idx / 2) * 230f else blk.posY
            val recoveredStatus = if (!blk.rawUnknownType.isNullOrBlank()) PuzzleNodeStatus.UNKNOWN_TYPE else blk.statusOverride
            blk.copy(
                id = safeId,
                posX = safeX,
                posY = safeY,
                statusOverride = recoveredStatus,
                version = blk.version.coerceAtLeast(1)
            )
        }
        return project.copy(
            blocks = safeBlocks,
            cameraZoom = if (project.cameraZoom.isNaN() || project.cameraZoom <= 0f) 1f else project.cameraZoom.coerceIn(0.45f, 1.85f),
            cameraOffsetX = if (project.cameraOffsetX.isNaN()) 0f else project.cameraOffsetX,
            cameraOffsetY = if (project.cameraOffsetY.isNaN()) 0f else project.cameraOffsetY,
            schemaVersion = 2
        )
    }

    /**
     * Базовая проверка синтаксиса Python и контроль безопасности для изолированной среды.
     */
    fun checkPythonSyntax(code: String): List<String> {
        if (code.isBlank()) return emptyList()
        val issues = mutableListOf<String>()
        var paren = 0
        var bracket = 0
        var brace = 0
        val lines = code.lines()

        lines.forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed

            if (line.contains("os.system(") || line.contains("subprocess.") || line.contains("eval(") || line.contains("exec(")) {
                issues.add("Строка ${idx + 1}: Запрещённый вызов в песочнице (ограничение безопасности)")
            }
            if ((line.startsWith("def ") || line.startsWith("if ") || line.startsWith("elif ") ||
                    line.startsWith("else") || line.startsWith("for ") || line.startsWith("while ") ||
                    line.startsWith("try") || line.startsWith("except")) && !line.endsWith(":") && !line.contains("#")
            ) {
                issues.add("Строка ${idx + 1}: Ожидается двоеточие ':' в конце заголовка")
            }
            rawLine.forEach { ch ->
                when (ch) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    '{' -> brace++
                    '}' -> brace--
                }
            }
        }
        if (paren != 0) issues.add("Несбалансированные круглые скобки '()'")
        if (bracket != 0) issues.add("Несбалансированные квадратные скобки '[]'")
        if (brace != 0) issues.add("Несбалансированные фигурные скобки '{}'")
        return issues
    }
}
