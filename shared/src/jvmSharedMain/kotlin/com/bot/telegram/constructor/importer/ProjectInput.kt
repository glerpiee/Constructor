package com.bot.telegram.constructor.importer

import com.bot.telegram.constructor.model.BotProject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object ProjectInput {
    fun bytes(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        while (true) {
            check(!Thread.currentThread().isInterrupted) { "Чтение отменено" }
            val count = input.read(buffer)
            if (count < 0) break
            require(out.size() + count <= max) { "Максимум 16 МБ на файл и 48 МБ на проект" }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    fun fromZip(input: InputStream, userBotName: String? = null): BotProject {
        val tree = ProjectTree()
        var expanded = 0L
        ZipInputStream(input.buffered()).use { zip ->
            val buffer = ByteArray(8192)
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').removePrefix("./")
                if (!entry.isDirectory) tree.add(name) { limit ->
                    require(entry.size <= limit) { "Слишком большой файл — $name" }
                    bytes(zip, limit).also { expanded += it.size }
                } else tree.accepts(name.trimEnd('/'))
                // Count skipped entries as well. closeEntry alone can inflate an arbitrary volume.
                while (true) {
                    val n = zip.read(buffer)
                    if (n == -1) break
                    expanded += n
                    require(expanded <= 128L * 1024 * 1024) { "Слишком большой архив" }
                }
                require(expanded <= 128L * 1024 * 1024) { "Слишком большой архив" }
                zip.closeEntry()
            }
        }
        return tree.parse(userBotName)
    }
}

internal actual fun readZip(data: ByteArray, name: String): BotProject = ProjectInput.fromZip(data.inputStream(),name)
