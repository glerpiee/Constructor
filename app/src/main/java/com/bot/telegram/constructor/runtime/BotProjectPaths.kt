package com.bot.telegram.constructor.runtime

import android.content.Context
import com.bot.telegram.constructor.model.BotProject
import java.io.File

/**
 * Единый менеджер изолированных путей проектов ботов.
 * Каждый бот хранится строго в своей персональной папке /data/data/com.termux/files/projects/<bot_id>/
 * с изолированным окружением .venv, логами и зависимостями.
 */
object BotProjectPaths {
    private fun checkedDirectory(root: File, id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) { "Некорректный идентификатор проекта" }
        return com.bot.telegram.constructor.util.ZipArchive.resolveInside(root, id)
    }


    const val TERMUX_PROJECTS_ROOT = "/data/data/com.termux/files/projects"

    /**
     * Возвращает абсолютную директорию проекта на файловой системе хоста Android.
     */
    fun getProjectDir(context: Context, project: BotProject): File {
        return getProjectDir(context, project.id, project.name)
    }

    /**
     * Возвращает или создает директорию проекта по bot_id с поддержкой миграции старых папок.
     */
    fun getProjectDir(context: Context, projectId: String, projectName: String? = null): File {
        val projectsDir = ConstructorRuntime.getProjectsDir(context)
        projectsDir.mkdirs()

        val idDir = checkedDirectory(projectsDir,projectId)
        if (idDir.exists()) {
            return idDir
        }

        // Проверяем легаси-директорию по названию проекта, если она существовала
        if (!projectName.isNullOrBlank()) {
            val legacyName = BotProcessManager.getSafeProjectDirName(projectName, projectId)
            val legacyDir = File(projectsDir, legacyName)
            if (legacyDir.exists() && legacyDir.isDirectory) {
                try {
                    if (legacyDir.renameTo(idDir)) {
                        return idDir
                    }
                } catch (_: Exception) {}
                return legacyDir
            }
        }

        idDir.mkdirs()
        return idDir
    }

    /**
     * Возвращает абсолютный путь к проекту внутри среды PRoot/Termux.
     * Пример: /data/data/com.termux/files/projects/a1b2c3d4-e5f6-...
     */
    fun getTermuxProjectPath(projectId: String): String {
        return "$TERMUX_PROJECTS_ROOT/$projectId"
    }

    /**
     * Возвращает путь к изолированному виртуальному окружению внутри Termux.
     */
    fun getTermuxVenvPath(projectId: String): String {
        return "${getTermuxProjectPath(projectId)}/.venv"
    }

    /**
     * Возвращает путь к исполняемому Python внутри изолированного venv.
     */
    fun getTermuxPythonBin(projectId: String): String {
        return "${getTermuxVenvPath(projectId)}/bin/python"
    }
}
