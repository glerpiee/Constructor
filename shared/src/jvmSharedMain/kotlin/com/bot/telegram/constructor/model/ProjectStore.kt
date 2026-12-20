package com.bot.telegram.constructor.model

import com.google.gson.reflect.TypeToken
import java.io.File

/** Call under the owning repository's write lock after initialization. */
class ProjectStore(private val file: File) {
    private val previous = File(file.parentFile, file.name + ".previous")
    private val type = object : TypeToken<List<BotProject>>() {}.type
    private var unreadable = false

    private fun read(source: File): List<BotProject> {
        val raw = requireNotNull(WorkspaceFiles.gson.fromJson<List<BotProject>>(source.readText(), type))
        require(raw.all { !it.id.isNullOrBlank() } && raw.distinctBy { it.id }.size == raw.size)
        return raw.map { it.copy(language = it.language ?: BotLanguage.PYTHON,
            blocks = it.blocks ?: emptyList(), commands = it.commands ?: emptyList(),
            customFiles = it.customFiles ?: emptyMap()) }
    }

    fun load(): List<BotProject> {
        if (!file.exists() && !previous.exists()) return emptyList()
        return try {
            read(file)
        } catch (failure: Exception) {
            unreadable = true
            failure.printStackTrace()
            runCatching { read(previous) }.getOrDefault(emptyList())
        }
    }

    fun save(projects: List<BotProject>) {
        val json = WorkspaceFiles.gson.toJson(projects)
        if (file.exists()) {
            val destination = if (unreadable) File(file.parentFile, file.name + ".damaged-" + System.currentTimeMillis()) else previous
            if (unreadable) file.copyTo(destination) else WorkspaceFiles.replace(destination, file.readText())
        }
        WorkspaceFiles.replace(file, json)
        unreadable = false
    }
}
