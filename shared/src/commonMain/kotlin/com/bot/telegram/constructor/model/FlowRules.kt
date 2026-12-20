package com.bot.telegram.constructor.model

fun BotBlock.matchesCondition(actual: String): Boolean {
    val expected = conditionExpectedValue
    return when (conditionOperator) {
        "!=" -> actual != expected
        "contains" -> actual.contains(expected, ignoreCase = true)
        ">=" -> (actual.toDoubleOrNull() ?: 0.0) >= (expected.toDoubleOrNull() ?: 0.0)
        ">" -> (actual.toDoubleOrNull() ?: 0.0) > (expected.toDoubleOrNull() ?: 0.0)
        else -> actual == expected
    }
}

fun InlineButtonItem.callbackKey(): String = value.ifBlank { targetBlockId?.takeIf { it.isNotBlank() } ?: id }

fun List<BotBlock>.flowProblems(ru: Boolean): Map<String, String> {
    val problems = linkedMapOf<String, String>()
    val active = filter { it.statusOverride != PuzzleNodeStatus.DISABLED }
    val ids = active.mapTo(mutableSetOf()) { it.id }
    val routes = mutableMapOf<String, Pair<String, String>>()
    for (node in active) {
        fun report(message: String) { if (node.id !in problems) problems[node.id] = message }
        if (node.triggerType == TriggerType.TEXT_REGEX &&
            (node.textPattern.isBlank() || runCatching { Regex(node.textPattern) }.isFailure))
            report(if (ru) "Проверьте регулярное выражение триггера." else "Check the trigger regular expression.")
        if (!node.usesBridge() && listOfNotNull(node.yesTargetId, node.nextBlockId, node.noTargetId)
                .any { it.isNotBlank() && it !in ids })
            report(if (ru) "Переход ведёт к удалённому или отключённому блоку." else "Transition points to a missing or disabled block.")
        if (!node.hasInlineKeyboard) continue
        for (button in node.inlineButtons.flatten()) {
            if (button.type != ButtonActionType.CALLBACK_DATA) continue
            val target = button.targetBlockId?.takeIf { it.isNotBlank() } ?: continue
            if (target !in ids) {
                report(if (ru) "Проверьте цель кнопки «${button.text}»." else "Check the target of button ‘${button.text}’.")
                continue
            }
            val key = button.callbackKey()
            val old = routes[key]
            if (old != null && old.first != target) {
                val message = if (ru) "Кнопки с кодом «$key» ведут к разным блокам. Измените код одной из кнопок."
                    else "Buttons with callback ‘$key’ have different targets. Change one callback."
                report(message)
                problems[old.second] = message
            } else routes[key] = target to node.id
        }
    }
    return problems
}
