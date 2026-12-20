package com.bot.telegram.constructor.plugins

import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.theme.AppAppearanceState
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class WorkspaceBackupPackage(
    val formatVersion: String = "2.0",
    val exportedAt: Long = System.currentTimeMillis(),
    val projects: List<BotProject> = emptyList(),
    val plugins: List<PluginDefinition> = emptyList(),
    val appearance: AppAppearanceState? = null
)

/**
 * Переносимый упаковщик пользовательских плагинов (.botplugin JSON / ZIP) и бэкапов.
 * Одинаково работает на Windows, macOS, Linux и Android.
 */
object BotPluginPackager {
    private val gson: Gson = com.bot.telegram.constructor.model.WorkspaceFiles.gson

    fun exportPluginAsJson(plugin: PluginDefinition): String =
        gson.toJson(plugin.copy(packageFormatVersion = "1.0"))

    fun exportProjectBlocksAsPlugin(
        name: String,
        author: String,
        description: String,
        blocks: List<BotBlock>
    ): PluginDefinition {
        return PluginDefinition(
            id = "pkg_${UUID.randomUUID().toString().take(8)}",
            name = name.ifBlank { "Custom Puzzle Pack" },
            description = description.ifBlank { "Пользовательский набор пазлов (.botplugin)" },
            version = "1.0.0",
            author = author.ifBlank { "Creator" },
            isEnabled = true,
            blockTemplates = blocks.map { it.copy(id = UUID.randomUUID().toString()) },
            isCustomImported = true,
            packageFormatVersion = "1.0"
        )
    }

    fun exportPluginToBytes(plugin: PluginDefinition, asZipArchive: Boolean = true): ByteArray {
        val manifestJson = exportPluginAsJson(plugin)
        if (!asZipArchive) return manifestJson.toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("blocks.json"))
            zos.write(gson.toJson(plugin.blockTemplates).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    fun importPluginFromBytes(bytes: ByteArray): Result<PluginDefinition> = runCatching {
        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (!isZip) {
            val raw = bytes.toString(Charsets.UTF_8)
            val parsed = gson.fromJson(raw, PluginDefinition::class.java)
                ?: throw IllegalArgumentException("Empty .botplugin JSON")
            if (parsed.name.isBlank()) throw IllegalArgumentException("Missing plugin name")
            return@runCatching parsed.copy(isCustomImported = true, isEnabled = true)
        }

        var manifestPlugin: PluginDefinition? = null
        var fallbackBlocks: List<BotBlock> = emptyList()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.lowercase()
                val text = zis.readBytes().toString(Charsets.UTF_8)
                when {
                    entryName.endsWith("manifest.json") || entryName.endsWith(".botplugin") -> {
                        manifestPlugin = gson.fromJson(text, PluginDefinition::class.java)
                    }
                    entryName.endsWith("blocks.json") -> {
                        val arr = gson.fromJson(text, Array<BotBlock>::class.java)
                        if (arr != null) fallbackBlocks = arr.toList()
                    }
                }
                entry = zis.nextEntry
            }
        }

        val resolved = manifestPlugin ?: PluginDefinition(
            name = "Imported .botplugin",
            description = "Пакет пазлов",
            blockTemplates = fallbackBlocks
        )
        if (resolved.blockTemplates.isEmpty() && fallbackBlocks.isNotEmpty()) {
            resolved.copy(blockTemplates = fallbackBlocks, isCustomImported = true, isEnabled = true)
        } else {
            resolved.copy(isCustomImported = true, isEnabled = true)
        }
    }

    fun exportWorkspaceBackupJson(
        projects: List<BotProject>,
        plugins: List<PluginDefinition>,
        appearance: AppAppearanceState
    ): String {
        return gson.toJson(
            WorkspaceBackupPackage(
                projects = projects,
                plugins = plugins,
                appearance = appearance
            )
        )
    }

    fun parseWorkspaceBackupJson(json: String): Result<WorkspaceBackupPackage> = runCatching {
        val root = com.google.gson.JsonParser.parseString(json).asJsonObject
        require(root.get("formatVersion")?.asString == "2.0" && root.get("projects")?.isJsonArray == true && root.get("plugins")?.isJsonArray == true) { "Invalid workspace backup or unsupported version" }
        val backup = gson.fromJson(json, WorkspaceBackupPackage::class.java)
            ?: throw IllegalArgumentException("Invalid backup file")
        require(backup.projects.all { !it.id.isNullOrBlank() && it.blocks != null && it.commands != null && it.customFiles != null } &&
            backup.projects.distinctBy { it.id }.size == backup.projects.size) { "Invalid or duplicate project" }
        backup
    }
}
