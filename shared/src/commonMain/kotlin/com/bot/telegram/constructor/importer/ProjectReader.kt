package com.bot.telegram.constructor.importer

import com.bot.telegram.constructor.model.BotProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

internal expect fun readZip(data: ByteArray, name: String): BotProject

suspend fun readProject(entry: ProjectEntry): BotProject = withContext(Dispatchers.IO) {
    when {
        entry.directory -> ProjectTree.fromDirectory(entry)
        entry.name.endsWith(".zip", true) -> readZip(entry.read(64 * 1024 * 1024), entry.name.dropLast(4))
        else -> ProjectTree().apply { add(entry.name, entry::read) }.parse(entry.name.substringBeforeLast('.'))
    }
}
