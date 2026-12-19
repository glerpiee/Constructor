package com.bot.telegram.constructor.runtime

import com.bot.telegram.constructor.model.BotProject
import java.io.File

object BotProjectPaths {
    private fun checkedDirectory(root: File, id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) { "Некорректный идентификатор проекта" }
        return com.bot.telegram.constructor.util.ZipArchive.resolveInside(root, id)
    }

    private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    private val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    fun getAppDataRoot(): File {
        val base = when {
            isWindows -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    ?: File(System.getProperty("user.home"), "AppData/Roaming").absolutePath
                File(appData, "BotConstructor")
            }
            isMac -> File(System.getProperty("user.home"), "Library/Application Support/BotConstructor")
            else -> {
                val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    ?: File(System.getProperty("user.home"), ".local/share").absolutePath
                File(xdg, "BotConstructor")
            }
        }
        return base.apply { mkdirs() }
    }

    private val appSupportRoot: File = File(getAppDataRoot(), "projects").apply { mkdirs() }

    fun getProjectsRoot(): File = appSupportRoot

    fun getProjectDir(project: BotProject): File = getProjectDir(project.id)

    fun getProjectDir(projectId: String): File {
        val dir = checkedDirectory(appSupportRoot, projectId)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getTermuxProjectPath(projectId: String): String = getProjectDir(projectId).absolutePath

    fun getTermuxVenvPath(projectId: String): String = File(getProjectDir(projectId), ".venv").absolutePath

    fun getTermuxPythonBin(projectId: String): String {
        val rel = if (isWindows) "Scripts/python.exe" else "bin/python"
        return File(getTermuxVenvPath(projectId), rel).absolutePath
    }
}
