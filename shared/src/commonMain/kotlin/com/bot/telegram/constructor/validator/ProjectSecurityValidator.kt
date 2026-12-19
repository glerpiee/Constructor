package com.bot.telegram.constructor.validator

import com.bot.telegram.constructor.model.BotLanguage


/**
 * Валидатор безопасности файловой системы проектов.
 * Строго ограничивает стек технологий двумя разрешенными языками: Python и C++.
 * Блокирует исполнение и генерацию файлов сторонних языков (JS, PHP, C#, Java, Go и др.).
 */
object ProjectSecurityValidator {

    val ALLOWED_SOURCE_EXTENSIONS = setOf(
        "py", "pyw", "pyi",                  // Python
        "cpp", "c", "cc", "cxx", "h", "hpp"  // C / C++
    )

    val ALLOWED_RESOURCE_EXTENSIONS = setOf(
        "json", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties",
        "txt", "md", "rst", "log", "csv", "tsv",
        "sql", "sqlite", "sqlite3", "db",
        "html", "htm", "xml", "css",
        "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "tgs",
        "pem", "crt", "key", "cert",
        "sh", "env"
    )

    val ALLOWED_CONFIG_FILENAMES = setOf(
        "requirements.txt",
        "Makefile",
        "makefile",
        "CMakeLists.txt",
        "start.sh",
        "stop.sh",
        "run_termux.sh",
        ".env",
        ".env.example",
        ".gitignore",
        ".dockerignore",
        "Dockerfile",
        "Procfile",
        "LICENSE",
        "README",
        "README.md",
        "bot.pid",
        "bot.log"
    )

    fun isProjectPath(path: String): Boolean = path.length in 1..512 && !path.startsWith('/') &&
        path.none { it.isISOControl() || it == '\\' || it == ':' } &&
        path.split('/').all { it.isNotBlank() && it != "." && it != ".." && it != ".git" && !it.endsWith('.') && !it.endsWith(' ') }

    data class ValidationResult(
        val isAllowed: Boolean,
        val errorMessage: String? = null,
        val rejectedFiles: List<String> = emptyList()
    )

    /**
     * Проверяет файлы проекта перед экспортом на диск и запуском в среде Linux.
     */
    fun validateProjectFiles(files: Map<String, String>): ValidationResult {
        val rejected = mutableListOf<String>()

        for (filePath in files.keys) {
            if (!isProjectPath(filePath)) {
                rejected.add(filePath)
                continue
            }
            if (filePath.startsWith(".venv/") || filePath.contains("/.venv/") ||
                filePath.startsWith("venv/") || filePath.contains("/venv/") ||
                filePath.contains("/__pycache__/")
            ) {
                continue
            }
            val fileName = filePath.substringAfterLast('/')
            if (ALLOWED_CONFIG_FILENAMES.contains(fileName) || fileName.startsWith("__init__") || fileName.startsWith(".")) {
                continue
            }

            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty() && (ALLOWED_SOURCE_EXTENSIONS.contains(ext) || ALLOWED_RESOURCE_EXTENSIONS.contains(ext))) {
                continue
            }

            val forbiddenExts = setOf(
                "exe", "msi", "apk", "dex", "jar", "bat", "cmd", "vbs", "ps1",
                "js", "mjs", "cjs", "ts", "jsx", "tsx", "php", "phtml",
            )
            if (forbiddenExts.contains(ext)) {
                rejected.add(filePath)
            }
        }

        return if (rejected.isEmpty()) {
            ValidationResult(isAllowed = true)
        } else {
            ValidationResult(
                isAllowed = false,
                errorMessage = "Обнаружены запрещенные файлы: ${rejected.joinToString(", ")}. В приложении разрешены исключительно проекты на Python (.py) и C++ (.cpp, .c, .h, .hpp).",
                rejectedFiles = rejected
            )
        }
    }

    /**
     * Проверяет допустимость языка программирования.
     */
    fun isLanguageSupported(language: BotLanguage): Boolean {
        return language == BotLanguage.PYTHON || language == BotLanguage.CPP
    }
}
