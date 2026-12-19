package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.platform.currentMillis
import com.bot.telegram.constructor.platform.newId

enum class Protocol(val title: String, val base: String, val route: String) {
    CHAT("OpenAI Compatible", "https://api.openai.com/v1", "/chat/completions"),
    RESPONSES("OpenAI Responses", "https://api.openai.com/v1", "/responses"),
    ANTHROPIC("Anthropic", "https://api.anthropic.com/v1", "/messages"),
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta", "/models/"),
    OLLAMA("Ollama", "http://127.0.0.1:11434", "/api/chat"),
    CODEX("Codex CLI", "", ""), CLAUDE("Claude CLI", "", "");
    val cli get() = this == CODEX || this == CLAUDE
}

enum class Reasoning(val label: String, val parameter: String) {
    LOW("Low", "low"), MEDIUM("Med", "medium"), HIGH("High", "high")
}

@androidx.compose.runtime.Immutable
data class ModelProfile(
    val id: String = newId(), val protocol: Protocol = Protocol.CHAT,
    val baseUrl: String = protocol.base, val model: String = "", val label: String = "", val encryptedKey: String = "",
) {
    val title get() = label.ifBlank { model.ifBlank { protocol.title } }
    fun endpoint(): String {
        require(!protocol.cli)
        val base = baseUrl.trim().trimEnd('/')
        validateModelUrl(base)
        require(model.isNotBlank() && model.length <= 256 && model.none { it.isISOControl() }) { "Укажите модель" }
        return when {
            protocol == Protocol.GEMINI -> {
                require(model.matches(Regex("[A-Za-z0-9_.-]+"))) { "Проверьте название модели Gemini" }
                if (base.endsWith(":generateContent")) base else base.removeSuffix("/models") + "/models/$model:generateContent"
            }
            base.endsWith(protocol.route) -> base
            protocol == Protocol.OLLAMA && base.endsWith("/api") -> "$base/chat"
            else -> base + protocol.route
        }
    }
}

enum class AssistantTask(val ru: String, val en: String, val guide: String) {
    ASK("Обсудить", "Chat", "Explain in plain language. For a build request propose a project using the given schema."),
    PYTHON("Бот на Python", "Python bot", "Create a working Python Telegram bot. Prefer the graph for menus and callbacks. For custom features include main.py, requirements.txt and local modules. Read BOT_TOKEN from the environment."),
    CPP("Бот на C++", "C++ bot", "Create a C++20 Telegram bot. Prefer a graph for the built-in polling runtime. For native code supply complete main.cpp and headers. Read BOT_TOKEN from the environment."),
    GRAPH("Собрать цепочки", "Organize graph", "Organize handlers into logical chains. Preserve existing ids. Use buttons with targets for menus and next for sequential replies. Return the complete graph."),
    EDIT("Изменить проект", "Edit project", "Revise the supplied project. Preserve handlers, user content and language. Include the complete changed files, or all nodes when editing the graph. Explain the change."),
    IMPORT("Адаптировать бота", "Adapt bot", "Convert attached sources into a new importable bot. Preserve commands, callbacks and structure. Include a graph and any custom code required for unsupported behavior."),
    PLUGIN("Создать плагин", "Create plugin", "Create a reusable plugin with descriptive block templates and working buttons. Use action plugin. Include default replies and callbacks. No installation scripts."),
    BUILD("Проверить сборку", "Review build", "Review the entry point, runtime, dependencies and Telegram handlers. Propose complete corrected files if needed. Explain deployment requirements. Never claim to have run builds.");
    fun title(ru: Boolean) = if (ru) this.ru else en
}

data class ChatMessage(
    val user: Boolean = false, val text: String = "", val attachments: List<String> = emptyList(),
    val provider: String = "", val review: String? = null, val baseRevision: Long? = null,
    val applied: Boolean = false, val id: String = newId(),
)
data class Conversation(
    val id: String = newId(), val projectId: String? = null,
    val task: AssistantTask = AssistantTask.ASK, val turns: List<ChatMessage> = emptyList(),
    val reasoning: Reasoning = Reasoning.MEDIUM,
    val modified: Long = currentMillis(), val providerId: String? = null,
    val pinned: Boolean = false,
    val omitHistory: Boolean = false,
) {
    val title get() = turns.firstOrNull { it.user }?.text?.lineSequence()?.firstOrNull()?.take(72).orEmpty()
}
data class AssistantLibrary(
    val profiles: List<ModelProfile> = emptyList(), val selected: String? = null,
    val prompts: Map<String, String> = emptyMap(), val conversations: List<Conversation> = emptyList(),
    val current: String? = null,
) {
    val profile get() = profiles.firstOrNull { it.id == selected } ?: profiles.firstOrNull()
}

val LocalOpenAssistant = androidx.compose.runtime.staticCompositionLocalOf<(com.bot.telegram.constructor.model.BotProject?, AssistantTask) -> Unit> { { _, _ -> } }
