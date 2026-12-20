package com.bot.telegram.constructor.generator

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.model.*

/** Shared wire format for the built-in runner, Python and native C++ bots. */
data class GraphReply(val method: String, val payload: Map<String, Any>)
data class GraphRule(val id: String, val type: String, val pattern: String, val send: GraphReply?, val next: String?)
class GraphProgram(val nodes: List<GraphRule>, val links: Map<String,String>, val commands: List<Map<String,String>>) {
    private val index by lazy { nodes.associateBy { it.id } }
    fun json(): String = encodeJson(
        mapOf("nodes" to nodes, "links" to links, "commands" to commands)
    )
    fun route(value: String, callback: Boolean = false): List<GraphReply> {
        val command = value.takeWhile { it != '@' && !it.isWhitespace() }
        var target = links[value]?.takeIf { callback } ?: nodes.firstOrNull { rule ->
            rule.pattern.isNotBlank() && when (rule.type) {
                "CALLBACK_QUERY" -> callback && rule.pattern == value
                "COMMAND" -> !callback && command.equals("/" + rule.pattern,true)
                "TEXT_EXACT" -> !callback && value.equals(rule.pattern,true)
                "TEXT_REGEX" -> !callback && runCatching { Regex(rule.pattern).containsMatchIn(value) }.getOrDefault(false)
                else -> false
            }
        }?.id
        val result = mutableListOf<GraphReply>()
        val seen = mutableSetOf<String>()
        while (target != null && seen.size < 64 && seen.add(target)) {
            val step = index[target] ?: break
            step.send?.let(result::add)
            target = step.next
        }
        return result
    }
    companion object {
        const val TEMPLATE = "python_graph"
        fun supports(project: BotProject): Boolean = !project.hasCustomCode && project.blocks.isNotEmpty() &&
            project.resolvedBotAccounts().size == 1 && project.blocks.all { b ->
                b.resolvedActionKind()==BlockActionKind.STANDARD && !b.forwardToAdmin && !b.usesBridge() && !b.waitForUserInput &&
                    b.conditionVar.isBlank() && b.customCodeSnippet.isBlank() && b.attachments.isEmpty() && b.mediaType!=MediaType.MEDIA_GROUP &&
                    (b.mediaType == MediaType.TEXT_ONLY || b.mediaSource.startsWith("https://") || b.mediaSource.matches(Regex("[A-Za-z0-9_-]{18,}")))
            }
        fun compile(project: BotProject): GraphProgram {
            val links = linkedMapOf<String,String>()
            val active = project.blocks.filter { it.statusOverride != PuzzleNodeStatus.DISABLED }
            val ids = active.map { it.id }.toSet()
            val nodes = active.map { b ->
                val pattern = when (b.triggerType) {
                    TriggerType.COMMAND -> b.command.trim().trimStart('/')
                    TriggerType.CALLBACK_QUERY -> b.callbackDataTrigger
                    else -> b.textPattern
                }
                val params = linkedMapOf<String,Any>()
                val media = when (b.mediaType) {
                    MediaType.AUDIO -> "Audio" to "audio"
                    MediaType.ANIMATION -> "Animation" to "animation"
                    MediaType.DOCUMENT -> "Document" to "document"
                    MediaType.PHOTO -> "Photo" to "photo"
                    MediaType.STICKER -> "Sticker" to "sticker"
                    MediaType.VIDEO -> "Video" to "video"
                    MediaType.VIDEO_NOTE -> "VideoNote" to "video_note"
                    MediaType.VOICE -> "Voice" to "voice"
                    else -> null
                }?.takeIf { b.mediaSource.isNotBlank() }
                if (media != null) {
                    params[media.second]=b.mediaSource
                    if (b.mediaType !in setOf(MediaType.STICKER,MediaType.VIDEO_NOTE)) b.caption.ifBlank { b.messageText }.takeIf { it.isNotBlank() }?.let { params["caption"]=it }
                } else if (b.messageText.isNotBlank()) params["text"]=b.messageText
                if (params.isNotEmpty() && ("caption" in params || "text" in params)) when (b.parseMode) {
                    ParseMode.HTML -> params["parse_mode"]="HTML"
                    ParseMode.MARKDOWN_V2 -> params["parse_mode"]="MarkdownV2"
                    ParseMode.NONE -> Unit
                }
                val markup = if (b.hasInlineKeyboard && b.inlineButtons.isNotEmpty()) {
                    val rows = b.inlineButtons.filter { it.isNotEmpty() }.map { row -> row.map { button ->
                        val item = linkedMapOf<String,Any>("text" to button.text)
                        when (button.type) {
                            ButtonActionType.CALLBACK_DATA -> {
                                val data = button.callbackKey()
                                item["callback_data"] = data
                                button.targetBlockId?.takeIf { it.isNotBlank() }?.let { target ->
                                    require(target in ids) { "Missing or disabled button target: $target" }
                                    require(data !in links || links[data] == target) { "Ambiguous callback: $data" }
                                    links[data] = target
                                }
                            }
                            ButtonActionType.URL -> item["url"]=button.value
                            ButtonActionType.WEB_APP -> item["web_app"]=mapOf("url" to (button.webAppUrl ?: button.value))
                            ButtonActionType.SWITCH_INLINE_QUERY -> item["switch_inline_query"]=button.value
                        }
                        item
                    } }
                    mapOf("inline_keyboard" to rows)
                } else if (b.hasReplyKeyboard && b.replyButtons.isNotEmpty()) {
                    val rows = b.replyButtons.map { row -> row.map { button ->
                        val item = linkedMapOf<String,Any>("text" to button.text)
                        if (button.requestContact) item["request_contact"]=true
                        if (button.requestLocation) item["request_location"]=true
                        if (button.requestPoll) item["request_poll"]=emptyMap<String,String>()
                        item
                    } }
                    mapOf("keyboard" to rows,"resize_keyboard" to b.resizeKeyboard,"one_time_keyboard" to b.oneTimeKeyboard)
                } else null
                if (markup != null) {
                    if (params.isEmpty()) params["text"]=b.title.ifBlank { "…" }
                    params["reply_markup"]=markup
                }
                val reply = if(params.isEmpty()) null else GraphReply("send"+(media?.first ?: "Message"),params)
                val next = b.yesTargetId?.takeIf { it.isNotBlank() } ?: b.nextBlockId?.takeIf { it.isNotBlank() }
                require(next == null || next in ids) { "Missing or disabled target: $next" }
                GraphRule(b.id,b.triggerType.name,pattern,reply,next)
            }
            val commands = project.commandsFor(active).filter { it.isEnabled && it.command.matches(Regex("[a-z0-9_]{1,32}")) }
                .distinctBy { it.command }.take(100).map { mapOf("command" to it.command, "description" to it.description.ifBlank { it.command }.take(100)) }
            return GraphProgram(nodes,links,commands)
        }
        fun files(project: BotProject): Map<String,String> {
            val cpp = project.language==BotLanguage.CPP
            val files = linkedMapOf<String,String>()
            fun resource(path: String) {
                files[path] = loadTemplate(path)
            }
            resource(project.language.defaultFileName)
            files["graph.json"] = compile(project).json()
            if (cpp) {
                resource("telegram.hpp")
                resource("vendor/json.hpp")
                resource("vendor/LICENSE.txt")
                files["Makefile"]="CXX ?= c++\nLDLIBS ?= -lcurl\nbot: main.cpp telegram.hpp vendor/json.hpp\n\t$(CXX) -O2 -std=c++20 main.cpp -o bot $(LDLIBS)\n"
            }
            return files
        }
    }
}
