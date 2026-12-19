package com.bot.telegram.constructor.importer

import androidx.compose.runtime.Composable
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import javax.swing.JFileChooser

class DesktopDirectory(private val file: File) : ProjectEntry {
    override val name get() = file.name
    override val directory get() = Files.isDirectory(file.toPath(), LinkOption.NOFOLLOW_LINKS)
    override fun children(): List<ProjectEntry> {
        require(directory)
        return requireNotNull(file.listFiles()) { "Не удалось открыть папку $name" }
            .filterNot { Files.isSymbolicLink(it.toPath()) }.map(::DesktopDirectory)
    }
    override fun read(maxBytes: Int): ByteArray {
        require(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) { "Недопустимый файл $name" }
        return Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS).use { ProjectInput.bytes(it, maxBytes) }
    }
}

@Composable
actual fun rememberProjectDirectoryPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit = {
    val selection = runCatching {
        val picker = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        if (picker.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) DesktopDirectory(picker.selectedFile) else null
    }
    selection.fold({ if (it != null) onResult(Result.success(it)) }, { onResult(Result.failure(it)) })
}

@Composable
actual fun rememberDocumentPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit = {
    val result = runCatching {
        val dlg = java.awt.FileDialog(null as java.awt.Frame?, "Открыть файл", java.awt.FileDialog.LOAD)
        try {
            dlg.isVisible = true
            dlg.file?.let { DesktopDirectory(File(dlg.directory, it)) }
        } finally { dlg.dispose() }
    }
    result.fold({ if (it != null) onResult(Result.success(it)) }, { onResult(Result.failure(it)) })
}
