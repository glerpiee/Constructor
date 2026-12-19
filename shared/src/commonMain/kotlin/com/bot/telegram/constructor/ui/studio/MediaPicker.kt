package com.bot.telegram.constructor.ui.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.bot.telegram.constructor.importer.rememberDocumentPicker
import com.bot.telegram.constructor.model.MediaAttachmentItem
import com.bot.telegram.constructor.platform.newId
import kotlinx.coroutines.*
import kotlin.io.encoding.Base64

@Composable
internal fun rememberMediaPicker(
    projectId: String,
    includeData: Boolean = true,
    onResult: (Result<MediaAttachmentItem>) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onResult)
    val activeId by rememberUpdatedState(projectId)
    return rememberDocumentPicker { picked ->
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = picked.getOrThrow()
                    val name = file.name
                    val suffix = name.substringAfterLast('.', "").lowercase().takeIf {
                        it.length in 1..12 && it.all { c -> c.isLetterOrDigit() }
                    }?.let { ".$it" }.orEmpty()
                    val id = newId()
                    MediaAttachmentItem(id, PuzzleCode.detectMediaType(name), "media/$id$suffix", name,
                        payload = if (includeData) Base64.encode(file.read(16 * 1024 * 1024)) else null)
                }
            }
            if (activeId == projectId) current(result)
        }
    }
}
