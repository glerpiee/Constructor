package com.bot.telegram.constructor.importer

import android.content.ContentResolver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile

class AndroidDirectory(private val file: DocumentFile, private val resolver: ContentResolver) : ProjectEntry {
    override val name by lazy { requireNotNull(file.name) { "Не удалось получить имя документа" } }
    override val directory by lazy { file.isDirectory }
    override fun children(): List<ProjectEntry> = file.listFiles().map { AndroidDirectory(it, resolver) }
    override fun read(maxBytes: Int) = requireNotNull(resolver.openInputStream(file.uri)) {
        "Нет доступа к $name"
    }.use { ProjectInput.bytes(it, maxBytes) }
}

@Composable
actual fun rememberProjectDirectoryPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onResult(runCatching {
            AndroidDirectory(requireNotNull(DocumentFile.fromTreeUri(context, uri)), context.contentResolver)
        })
    }
    return { picker.launch(null) }
}

@Composable
actual fun rememberDocumentPicker(onResult: (Result<ProjectEntry>) -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onResult(runCatching {
            AndroidDirectory(requireNotNull(DocumentFile.fromSingleUri(context, uri)), context.contentResolver)
        })
    }
    return { picker.launch(arrayOf("*/*")) }
}
