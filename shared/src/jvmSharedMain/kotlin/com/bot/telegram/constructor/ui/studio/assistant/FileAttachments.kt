package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.validator.ProjectSecurityValidator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

fun InputStream.bounded(max: Int): ByteArray {
val out = ByteArrayOutputStream()
val buffer = ByteArray(8192)
while (true) {
    val read = read(buffer)
    if (read < 0) break
    require(out.size() + read <= max) { "Данные превышают допустимый размер" }
    out.write(buffer, 0, read)
}
return out.toByteArray()
}

fun ChatFiles.read(name: String, stream: InputStream): ChatAttachment {
    val leaf = name.substringAfterLast('/').substringAfterLast('\\').take(128)
    val type = when (leaf.substringAfterLast('.').lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "pdf" -> "application/pdf"
        "zip" -> return archive(leaf, stream)
        else -> { require(sourcePath(leaf)) { "Выберите исходный код, ZIP, текст, PDF, фото или видео" }; "text/plain" }
    }
    val bytes = stream.bounded(if (type == "text/plain") TEXT_LIMIT else LIMIT)
    require(bytes.isNotEmpty()) { "Пустой файл" }
    return if (type == "text/plain") plain(leaf, bytes) else ChatAttachment(leaf, type, bytes)
}
private fun ChatFiles.plain(name: String, bytes: ByteArray): ChatAttachment {
    val value = bytes.toString(Charsets.UTF_8)
    require('\u0000' !in value && '\ufffd' !in value) { "Нужен текст в UTF-8" }
    return ChatAttachment(name, "text/plain", redact(value).toByteArray())
}
private fun ChatFiles.archive(name: String, stream: InputStream): ChatAttachment {
    val text = StringBuilder()
    var count = 0
    var budget = 48 * 1024 * 1024
    ZipInputStream(stream.bounded(LIMIT).inputStream()).use { zip ->
        while (true) {
            val item = zip.nextEntry ?: break
            require(++count <= 512) { "Слишком много файлов в архиве" }
            if (item.isDirectory) continue
            require(ProjectSecurityValidator.isProjectPath(item.name)) { "Недопустимый путь в архиве" }
            val source = sourcePath(item.name)
            val bytes = zip.bounded(if (source) minOf(TEXT_LIMIT, budget) else budget)
            budget -= bytes.size
            if (source) {
                text.appendLine("--- " + item.name).appendLine(plain(item.name, bytes).text)
                require(text.length <= TEXT_LIMIT) { "Оставьте в ZIP только нужные исходники" }
            }
        }
    }
    require(text.isNotEmpty()) { "В архиве нет исходников" }
    return ChatAttachment(name, "text/plain", text.toString().toByteArray())
}
fun ChatFiles.folder(dir: File): ChatAttachment {
    val text = StringBuilder()
    val root = dir.canonicalFile
    val files = root.walkTopDown().maxDepth(10).onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) && it.name.lowercase() !in ignored }
    var scanned = 0
    for (item in files) {
        require(++scanned <= 1200) { "Выберите папку с исходниками бота" }
        if (!item.isFile || java.nio.file.Files.isSymbolicLink(item.toPath())) continue
        val path = item.relativeTo(root).invariantSeparatorsPath
        if (!sourcePath(path)) continue
        val bytes = item.inputStream().use { it.bounded(TEXT_LIMIT) }
        text.appendLine("--- $path").appendLine(plain(path, bytes).text)
        require(text.length <= TEXT_LIMIT) { "Слишком большой проект. Выберите отдельные файлы" }
    }
    require(text.isNotEmpty()) { "Нет исходных файлов" }
    return ChatAttachment(dir.name, "text/plain", text.toString().toByteArray())
}
