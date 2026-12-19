package com.bot.telegram.constructor.ui.studio

import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.validator.ProjectSecurityValidator
import kotlin.io.encoding.Base64

/** One selection and undo stack per document, preserved when switching tabs. */
@Stable
internal class SourceBuffer(initial: String) {
    var value by mutableStateOf(TextFieldValue(initial)); private set
    private val previous = mutableStateListOf<TextFieldValue>()
    private val next = mutableStateListOf<TextFieldValue>()
    val canUndo get() = previous.isNotEmpty()
    val canRedo get() = next.isNotEmpty()
    fun edit(v: TextFieldValue) {
        if (v.text != value.text) {
            previous.add(value)
            while (previous.size > (1_500_000 / value.text.length.coerceAtLeast(1)).coerceIn(2,60)) previous.removeAt(0)
            next.clear()
        }
        value = v
    }
    fun undo() { if (canUndo) { next.add(value); value = previous.removeAt(previous.lastIndex) } }
    fun redo() { if (canRedo) { previous.add(value); value = next.removeAt(next.lastIndex) } }
    fun insert(text: String) {
        val start = value.selection.min
        edit(TextFieldValue(value.text.replaceRange(start, value.selection.max, text), TextRange(start + text.length)))
    }
    fun find(query: String, reverse: Boolean = false): Boolean {
        if (query.isEmpty()) return false
        val text = value.text
        val index = if (reverse) text.lastIndexOf(query, value.selection.min - 1, true).takeIf { it >= 0 }
            ?: text.lastIndexOf(query, ignoreCase = true)
        else text.indexOf(query, value.selection.max, true).takeIf { it >= 0 } ?: text.indexOf(query,ignoreCase = true)
        if (index < 0) return false
        value = TextFieldValue(text,TextRange(index,index+query.length))
        return true
    }
}

@Stable
internal class SourceSession(project: BotProject, originals: Map<String,String>) {
    var project by mutableStateOf(project)
        private set
    var originals by mutableStateOf(originals)
        private set

    fun markSaved(saved: BotProject) {
        project = saved
        originals = saved.customFiles
    }
    val buffers = mutableStateMapOf<String, SourceBuffer>()
    private val binary = mutableStateMapOf<String,String>()
    init {
        originals.forEach { (name,contents) ->
            if (contents.startsWith("data:base64,") || name == "vendor/json.hpp" || contents.length > 1000000) binary[name] = contents else buffers[name] = SourceBuffer(contents)
        }
        if (buffers.isEmpty()) buffers[project.language.defaultFileName] = SourceBuffer("")
    }
    val files get() = buffers.keys.sortedWith(compareBy({ it != project.language.defaultFileName }, { it.startsWith('.') }, { it }))
    var name by mutableStateOf(files.first()); private set
    val active get() = buffers.getValue(name)
    val dirty get() = buffers.any { (path, editor) -> editor.value.text != originals[path] } || binary.any { (path,data) -> originals[path] != data }
    fun select(path: String) { if (path in buffers) name = path }
    fun snapshot(): Map<String,String> = buffers.mapValues { it.value.value.text } + binary
    fun add(file: String, bytes: ByteArray) {
        require(ProjectSecurityValidator.isProjectPath(file) && ProjectSecurityValidator.validateProjectFiles(mapOf(file to "")).isAllowed) { "Недопустимое имя файла" }
        require((binary.keys + buffers.keys).none { it.equals(file, ignoreCase = true) }) { "Файл уже есть в проекте" }
        require(bytes.size <= 16 * 1024 * 1024) { "Файл больше 16 МБ" }
        val isBinary = bytes.take(512).any { it == 0.toByte() } || file.substringAfterLast('.').lowercase() in setOf("db","sqlite","sqlite3","png","jpg","jpeg","webp","gif","tgs","zip","gz","tar","pdf","mp4","ogg")
        if (isBinary) binary[file] = "data:base64," + Base64.encode(bytes)
        else {
            require(bytes.size <= 1_000_000) { "Текстовый файл больше 1 МБ" }
            val text = bytes.decodeToString()
            require('\ufffd' !in text) { "Нужен текст в UTF-8" }
            buffers[file] = SourceBuffer(text)
            name = file
        }
    }
}
