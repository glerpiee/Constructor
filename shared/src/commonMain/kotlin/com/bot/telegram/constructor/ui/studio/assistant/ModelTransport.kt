package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.platform.encodeJson
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.*

internal data class ModelInput(
    val system: String, val history: List<ChatMessage>, val prompt: String, val files: List<ChatAttachment> = emptyList(),
    val reasoning: Reasoning = Reasoning.MEDIUM,
)

internal object ModelTransport {
    private fun json(vararg pairs: Pair<String, Any>): Map<String, Any> = mapOf(*pairs)
    fun payload(profile: ModelProfile, input: ModelInput): String {
        val protocol = profile.protocol
        val model = profile.model
        val instructions = input.system + effortInstruction(profile, input.reasoning)
        val all = input.history.takeLast(14).map { it.user to it.text.take(8500) } + (true to input.prompt)
        val media = input.files.filterNot { it.mime == "text/plain" }
        val history = all.mapIndexed { index, (user, text) ->
            val role = if (user) "user" else "assistant"
            val files = if (index == all.lastIndex) media else emptyList()
            val parts = files.map { file ->
                val mime = file.mime
                val data = Base64.encode(file.bytes)
                val image = mime.startsWith("image/")
                val pdf = mime == "application/pdf"
                val encoded = "data:$mime;base64,$data"
                val unsupported = "Формат $mime не поддерживается этим подключением. Для видео выберите Gemini."
                when (protocol) {
                    Protocol.CHAT -> { require(image) { unsupported }; json("type" to "image_url", "image_url" to json("url" to encoded)) }
                    Protocol.RESPONSES -> {
                        require(image || pdf) { unsupported }
                        if (image) json("type" to "input_image", "image_url" to encoded)
                        else json("type" to "input_file", "filename" to file.name, "file_data" to encoded)
                    }
                    Protocol.ANTHROPIC -> {
                        require(image || pdf) { unsupported }
                        json("type" to if (pdf) "document" else "image", "source" to json("type" to "base64", "media_type" to mime, "data" to data))
                    }
                    Protocol.GEMINI -> json("inline_data" to json("mime_type" to mime, "data" to data))
                    Protocol.OLLAMA -> { require(image) { unsupported }; data }
                    else -> error(unsupported)
                }
            }
            when (protocol) {
                Protocol.GEMINI -> json("role" to if (user) "user" else "model", "parts" to listOf(json("text" to text)) + parts)
                Protocol.OLLAMA -> if (parts.isEmpty()) json("role" to role, "content" to text) else json("role" to role, "content" to text, "images" to parts)
                else -> if (parts.isEmpty()) json("role" to role, "content" to text)
                    else json("role" to role, "content" to listOf(json("type" to if (protocol == Protocol.RESPONSES) "input_text" else "text", "text" to text)) + parts)
            }
        }
        val body = when (protocol) {
            Protocol.CHAT, Protocol.OLLAMA -> json("model" to model,"stream" to false, "messages" to listOf(json("role" to "system","content" to instructions)) + history)
            Protocol.RESPONSES -> json("model" to model, "store" to false, "instructions" to instructions, "input" to history)
            Protocol.ANTHROPIC -> json("model" to model,"max_tokens" to 8192, "system" to instructions, "messages" to history)
            Protocol.GEMINI -> json("system_instruction" to json("parts" to listOf(json("text" to instructions))), "contents" to history)
            else -> error("CLI")
        }
        return encodeJson(body + effortParameters(profile, input.reasoning))
    }

    private fun JsonObject.array(name: String) = this[name] as? JsonArray
    private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull

    fun answer(protocol: Protocol, data: String): String {
        val obj = Json.parseToJsonElement(data).jsonObject
        fun JsonObject.parts(name: String) = array(name)?.mapNotNull { part ->
            val item = part as? JsonObject ?: return@mapNotNull null
            if (item.text("thought") == "true" || item.text("type") in listOf("thinking", "reasoning")) null else item.text("text")
        }?.joinToString("\n")
        val text = when (protocol) {
            Protocol.CHAT -> obj.array("choices")?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.let {
                it.text("content") ?: it.parts("content")
            }
            Protocol.RESPONSES -> obj.text("output_text") ?: obj.array("output")?.mapNotNull {
                it.jsonObject.parts("content")
            }?.joinToString("\n")
            Protocol.ANTHROPIC -> obj.parts("content")
            Protocol.GEMINI -> obj.array("candidates")?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.parts("parts")
            Protocol.OLLAMA -> obj["message"]?.jsonObject?.text("content")
            else -> null
        }
        return requireNotNull(text?.trim()?.takeIf { it.isNotEmpty() }) { "В ответе нет текста. Проверьте протокол и модель." }
    }
}
