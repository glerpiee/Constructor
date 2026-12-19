package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.validator.ProjectSecurityValidator

data class ChatAttachment(val name: String, val mime: String, val bytes: ByteArray) {
    val text get() = if (mime == "text/plain") bytes.decodeToString() else null
}

object ChatFiles {
    const val MAX_FILES = 20
    const val TOTAL_MIB = 48
    const val TOTAL_LIMIT = TOTAL_MIB * 1024 * 1024
    const val limitMessage = "Можно прикрепить до $MAX_FILES файлов общим размером $TOTAL_MIB МБ"
    const val LIMIT = 32 * 1024 * 1024
    const val TEXT_LIMIT = 512_000
    internal val ignored = setOf("node_modules", ".git", ".venv", "venv", "__pycache__", ".idea", ".gradle", "build", "dist", "__macosx", "vendor")
    private val source = setOf("py", "pyi", "cpp", "h", "hpp", "cc", "cxx", "c", "txt", "md", "json", "toml", "yaml", "yml", "xml", "html", "css", "csv", "sql", "rst", "kt", "dart", "rs", "go", "js", "ts", "botplugin")
    private val assignment = Regex("""(?i)(\b[\w.-]*(?:token|api[_-]?key|secret|password|authorization|access[_-]?key)\b["']?\s*[:=]\s*)["']?[^\r\n,}]+""")
    private val credential = Regex("""(?i)\b(?:[0-9]{6,14}:[A-Za-z0-9_-]{25,}|sk-[a-zA-Z0-9_-]{12,}|AIza[a-zA-Z0-9_-]{30,}|gh[pousr]_[a-zA-Z0-9_]{20,}|Bearer\s+[\w./+-]{10,})""")
    private val privateKey = Regex("""(?s)-----BEGIN [^-]*PRIVATE KEY-----.*?-----END [^-]*PRIVATE KEY-----""")
    fun redact(text: String, secrets: Collection<String> = emptyList()): String {
        var clean = secrets.filter { it.isNotBlank() }.fold(text) { acc, token -> acc.replace(token, "[hidden]") }
        clean = privateKey.replace(clean, "[hidden]")
        clean = credential.replace(clean, "[hidden]")
        return assignment.replace(clean) { match ->
            val value = match.value.removePrefix(match.groupValues[1]).trim()
            if (value.startsWith("os.getenv(") || value.startsWith("os.environ") || value.startsWith("std::getenv(") || value.startsWith("getenv(")) match.value
            else match.groupValues[1] + "\"[hidden]\""
        }
    }
    fun sourcePath(path: String): Boolean {
        val parts = path.lowercase().split('/')
        val leaf = parts.last()
        return ProjectSecurityValidator.isProjectPath(path) && parts.none { it in ignored || it.startsWith('.') } &&
            listOf("credential", "secret", "private_key", "id_rsa", "vps_config", "token.", "keychain", "assistant.json").none { it in leaf } &&
            leaf.substringAfterLast('.') in source
    }
}
