package com.bot.telegram.constructor.ui.studio.assistant

private val openAiReasoning = Regex("^(gpt-[5-9]|o[1-9])([.-].*)?$")
private val anthropicEffort = Regex("^claude-(opus-4-[56]|sonnet-4-6|[a-z]+-[5-9])(-.*)?$")

/** A compatible API can be backed by a model without reasoning options. Avoid sending unknown fields. */
internal fun effortParameters(profile: ModelProfile, value: Reasoning): Map<String, Any> {
    val model = profile.model.substringAfterLast('/').lowercase()
    val level = value.parameter
    val thinking = model.matches(openAiReasoning) && "chat" !in model && "pro" !in model
    return when (profile.protocol) {
        Protocol.CHAT -> if (thinking) mapOf("reasoning_effort" to level) else emptyMap()
        Protocol.RESPONSES -> if (thinking) mapOf("reasoning" to mapOf("effort" to level)) else emptyMap()
        Protocol.ANTHROPIC -> if (anthropicEffort.matches(model)) mapOf("output_config" to mapOf("effort" to level)) else emptyMap()
        Protocol.GEMINI -> {
            val settings: Map<String, Any> = when {
                "image" in model -> return emptyMap()
                model.startsWith("gemini-2.5-") -> mapOf("thinkingBudget" to when (value) {
                    Reasoning.LOW -> 1024
                    Reasoning.MEDIUM -> 4096
                    Reasoning.HIGH -> 8192
                })
                model.startsWith("gemini-3-pro") && value == Reasoning.MEDIUM -> return emptyMap()
                model.startsWith("gemini-3") || model.startsWith("gemini-4") -> mapOf("thinkingLevel" to level.uppercase())
                else -> return emptyMap()
            }
            mapOf("generationConfig" to mapOf("thinkingConfig" to settings))
        }
        Protocol.OLLAMA -> when {
            model.startsWith("gpt-oss") -> mapOf("think" to level)
            model.startsWith("qwen3") || model.startsWith("deepseek-r1") -> mapOf("think" to (value != Reasoning.LOW))
            else -> emptyMap()
        }
        Protocol.CODEX, Protocol.CLAUDE -> emptyMap()
    }
}

internal fun effortInstruction(profile: ModelProfile, value: Reasoning): String {
    if (profile.protocol.cli || effortParameters(profile, value).isNotEmpty()) return ""
    return when (value) {
        Reasoning.LOW -> "\nProvide a concise direct answer. Keep any requested code complete."
        Reasoning.MEDIUM -> "\nCheck the result for correctness and mention material assumptions."
        Reasoning.HIGH -> "\nCheck dependencies, edge cases and consistency carefully. Include a concise verification plan."
    }
}
