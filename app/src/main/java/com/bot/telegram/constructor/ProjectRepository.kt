package com.bot.telegram.constructor

import com.bot.telegram.constructor.model.withViewport
import android.content.Context
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject
import com.google.gson.Gson
import kotlinx.coroutines.sync.withLock
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CustomPlugin(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val codeSnippet: String = "",
    val isEnabled: Boolean = true
)

class ProjectRepository(private val context: Context) {

    private val gson: Gson = com.bot.telegram.constructor.model.WorkspaceFiles.gson
    private val writeLock = kotlinx.coroutines.sync.Mutex()
    private val projectsFile = File(context.filesDir, "bot_projects.json")
    private val prefs = context.getSharedPreferences("bot_constructor_prefs", Context.MODE_PRIVATE)

    private val _projectsFlow = MutableStateFlow<List<BotProject>>(emptyList())
    val projectsFlow = _projectsFlow.asStateFlow()

    private val store = com.bot.telegram.constructor.model.ProjectStore(projectsFile)

    init {
        loadProjectsSync()
    }

    private fun loadProjectsSync() {
        _projectsFlow.value = store.load()
    }

    private fun saveProjectsToFile(list: List<BotProject>) = store.save(list)

    suspend fun mergeProjects(incoming: List<BotProject>) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val replacements = incoming.associateBy { it.id }
            val current = _projectsFlow.value
            val existing = current.mapTo(mutableSetOf()) { it.id }
            val merged = incoming.filterNot { it.id in existing } + current.map { replacements[it.id] ?: it }
            saveProjectsToFile(merged)
            _projectsFlow.value = merged
        }
    }

    suspend fun saveViewport(id: String, x: Float, y: Float, zoom: Float, density: Float) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val projects = _projectsFlow.value.toMutableList()
            val index = projects.indexOfFirst { it.id == id }
            if (index < 0) return@withLock
            val current = projects[index]
            val next = current.withViewport(x, y, zoom, density)
            if (next == current) return@withLock
            projects[index] = next
            saveProjectsToFile(projects)
            _projectsFlow.value = projects
        }
    }

    suspend fun saveProject(project: BotProject) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val current = _projectsFlow.value.toMutableList()
            val index = current.indexOfFirst { it.id == project.id }
            val updated = project.copy(updatedAt = System.currentTimeMillis())
            if (index >= 0) {
                current[index] = updated
            } else {
                current.add(0, updated)
            }
            saveProjectsToFile(current)
            _projectsFlow.value = current
        }
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val current = _projectsFlow.value.filter { it.id != id }
            saveProjectsToFile(current)
            _projectsFlow.value = current
        }
    }

    fun getProjectsSync(): List<BotProject> = _projectsFlow.value

    fun getProject(id: String): BotProject? {
        return _projectsFlow.value.find { it.id == id }
    }

    // --- Theme & Appearance Configuration ---
    fun getThemeMode(): String = prefs.getString("theme_mode", "system") ?: "system"
    fun saveThemeMode(mode: String) {
        prefs.edit().putString("theme_mode", mode).apply()
    }

    fun getColorPreset(): String = prefs.getString("color_preset", "dynamic") ?: "dynamic"
    fun saveColorPreset(preset: String) {
        prefs.edit().putString("color_preset", preset).apply()
    }

    fun hasSeenGuide(): Boolean = prefs.getBoolean("has_seen_guide", false)
    fun setSeenGuide(seen: Boolean) {
        prefs.edit().putBoolean("has_seen_guide", seen).apply()
    }

    fun getBotAvatarFile(botId: String): File {
        val dir = File(context.filesDir, "bot_avatars").apply { mkdirs() }
        return File(dir, "$botId.img")
    }

    fun saveBotAvatarFromUri(botId: String, uri: android.net.Uri): Boolean {
        return try {
            val dest = getBotAvatarFile(botId)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            }
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    fun clearBotAvatar(botId: String) {
        try {
            getBotAvatarFile(botId).delete()
        } catch (_: Exception) {}
    }

    // --- Plugins Configuration ---
    fun isPluginEnabled(pluginId: String, defaultVal: Boolean = false): Boolean {
        return prefs.getBoolean("plugin_$pluginId", defaultVal)
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        prefs.edit().putBoolean("plugin_$pluginId", enabled).apply()
    }

    // --- Custom User Plugins ---
    fun getCustomPlugins(): List<CustomPlugin> {
        val json = prefs.getString("custom_plugins_json", "[]") ?: "[]"
        return try {
            val type = object : TypeToken<List<CustomPlugin>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveCustomPlugin(plugin: CustomPlugin) {
        val current = getCustomPlugins().toMutableList()
        val index = current.indexOfFirst { it.id == plugin.id }
        if (index >= 0) {
            current[index] = plugin
        } else {
            current.add(plugin)
        }
        prefs.edit().putString("custom_plugins_json", gson.toJson(current)).apply()
    }

    fun deleteCustomPlugin(id: String) {
        val current = getCustomPlugins().filter { it.id != id }
        prefs.edit().putString("custom_plugins_json", gson.toJson(current)).apply()
    }

    fun toggleCustomPlugin(id: String, isEnabled: Boolean) {
        val current = getCustomPlugins().map {
            if (it.id == id) it.copy(isEnabled = isEnabled) else it
        }
        prefs.edit().putString("custom_plugins_json", gson.toJson(current)).apply()
    }

    // --- Plugins Persistence ---
    private val pluginsFile = File(context.filesDir, "plugins.json")

    fun loadPlugins(): List<com.bot.telegram.constructor.model.PluginDefinition> {
        val stored: List<com.bot.telegram.constructor.model.PluginDefinition> = if (!pluginsFile.exists()) emptyList() else try {
            val json = pluginsFile.readText(Charsets.UTF_8)
            val type = object : TypeToken<List<com.bot.telegram.constructor.model.PluginDefinition>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
        val ensured = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(stored)
        if (!pluginsFile.exists() || ensured != stored) {
            com.bot.telegram.constructor.model.WorkspaceFiles.replace(pluginsFile, gson.toJson(ensured))
        }
        return ensured
    }

    fun savePlugins(plugins: List<com.bot.telegram.constructor.model.PluginDefinition>) {
        val ensured = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(plugins)
        com.bot.telegram.constructor.model.WorkspaceFiles.replace(pluginsFile, gson.toJson(ensured))
    }

    // --- Backup & Restore ---
    data class BackupData(
        val version: String = "1.0",
        val timestamp: Long = System.currentTimeMillis(),
        val projects: List<BotProject>? = null,
        val settings: Map<String, Any?>? = null,
        val plugins: List<com.bot.telegram.constructor.model.PluginDefinition>? = null
    )

    fun createBackupJson(includeBots: Boolean, includeSettings: Boolean, includePlugins: Boolean): String {
        val projects = if (includeBots) getProjectsSync() else null
        val settings = if (includeSettings) {
            mapOf(
                "pref_lang" to prefs.getString("pref_lang", "ru"),
                "pref_color_preset" to prefs.getString("pref_color_preset", "dynamic"),
                "pref_app_icon" to prefs.getString("pref_app_icon", "default"),
                "pref_dark_theme" to prefs.getBoolean("pref_dark_theme", true)
            )
        } else null
        val plugins = if (includePlugins) loadPlugins() else null

        val backup = BackupData(
            projects = projects,
            settings = settings,
            plugins = plugins
        )
        return gson.toJson(backup)
    }

    suspend fun restoreBackupJson(backupJson: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val backup = gson.fromJson(backupJson, BackupData::class.java) ?: return@withContext false
            backup.projects?.let { restoredProjects ->
                writeLock.withLock {
                    saveProjectsToFile(restoredProjects)
                    _projectsFlow.value = restoredProjects
                }
            }
            backup.settings?.let { s ->
                val editor = prefs.edit()
                (s["pref_lang"] as? String)?.let { editor.putString("pref_lang", it) }
                (s["pref_color_preset"] as? String)?.let { editor.putString("pref_color_preset", it) }
                (s["pref_app_icon"] as? String)?.let { editor.putString("pref_app_icon", it) }
                (s["pref_dark_theme"] as? Boolean)?.let { editor.putBoolean("pref_dark_theme", it) }
                editor.apply()
            }
            backup.plugins?.let { p ->
                savePlugins(p)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun loadAppearanceState(): com.bot.telegram.constructor.ui.theme.AppAppearanceState {
        return com.bot.telegram.constructor.ui.theme.AppAppearanceState(
            backgroundMode = com.bot.telegram.constructor.ui.theme.AppBackgroundMode.fromKey(prefs.getString("bg_mode", "standard")),
            customPrimaryColorArgb = prefs.getLong("bg_primary_argb", 0xFF191C2B),
            customSecondaryColorArgb = prefs.getLong("bg_secondary_argb", 0xFF0E1017),
            customPhotoPath = prefs.getString("bg_photo_path", null)?.ifBlank { null },
            photoDimmer = prefs.getFloat("bg_photo_dimmer", 0.45f),

            reduceMotion = prefs.getBoolean("reduce_motion", false),
            amoled = prefs.getBoolean("amoled", false),
            textScale = prefs.getFloat("text_scale", 1f).coerceIn(0.85f, 1.3f),
            dynamicFromBackground = prefs.getBoolean("dynamic_from_bg", true),
            customSeedArgb = if (prefs.contains("custom_seed_argb")) prefs.getLong("custom_seed_argb", 0L) else null,
        )
    }

    fun saveAppearanceState(state: com.bot.telegram.constructor.ui.theme.AppAppearanceState) {
        val editor = prefs.edit()
            .putString("bg_mode", state.backgroundMode.storageKey)
            .putLong("bg_primary_argb", state.customPrimaryColorArgb)
            .putLong("bg_secondary_argb", state.customSecondaryColorArgb)
            .putString("bg_photo_path", state.customPhotoPath.orEmpty())
            .putFloat("bg_photo_dimmer", state.photoDimmer)
            .putBoolean("reduce_motion", state.reduceMotion)
            .putBoolean("amoled", state.amoled)
            .putFloat("text_scale", state.textScale)
            .putBoolean("dynamic_from_bg", state.dynamicFromBackground)
        val customSeed = state.customSeedArgb
        if (customSeed != null) editor.putLong("custom_seed_argb", customSeed)
        else editor.remove("custom_seed_argb")
        editor.apply()
    }

    fun saveBackgroundPhotoFromUri(uri: android.net.Uri): String? {
        return try {
            // Alternate slots so Compose observes every selection, even with the same URI.
            val slot = if (prefs.getString("bg_photo_path", null)?.endsWith("custom_wallpaper.img") == true)
                "custom_wallpaper_alt.img" else "custom_wallpaper.img"
            val dest = File(context.filesDir, slot)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            }
                ?: return null
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(dest.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) dest.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }

    // --- ZIP Export ---
    suspend fun exportProjectToZip(project: BotProject, outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val allFiles = CodeGenerator.getAllProjectFiles(project)
        ZipOutputStream(outputStream).use { zip ->
            for ((filePath, content) in allFiles) {
                val entry = ZipEntry(filePath)
                zip.putNextEntry(entry)
                if (content.startsWith("data:base64,")) {
                    val bytes = android.util.Base64.decode(content.removePrefix("data:base64,"), android.util.Base64.DEFAULT)
                    zip.write(bytes)
                } else {
                    zip.write(content.toByteArray(Charsets.UTF_8))
                }
                zip.closeEntry()
            }
        }
    }
}
