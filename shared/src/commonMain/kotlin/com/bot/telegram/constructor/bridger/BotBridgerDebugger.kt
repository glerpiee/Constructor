package com.bot.telegram.constructor.bridger

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.model.BlockCategory
import com.bot.telegram.constructor.model.BotBlock
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.TriggerType

data class BridgerTraceStep(
    val stepIndex: Int,
    val nodeId: String,
    val nodeTitle: String,
    val nodeType: String,
    val inputs: Map<String, String>,
    val outputs: Map<String, String>,
    val nextPort: String,
    val durationMs: Double,
    val error: String? = null,
    val nextNodeId: String? = null
)

data class BridgerExecutionTrace(
    val executionId: String = newId().take(12),
    val graphId: String,
    val status: String, // completed | waiting | error
    val steps: List<BridgerTraceStep> = emptyList(),
    val activeNodeId: String? = null,
    val variables: Map<String, String> = emptyMap()
)

/**
 * Локальный Runtime Debugger для BotConstructor с трассировкой каждого шага,
 * проверкой переменных и подсветкой активного узла на PuzzleFlowCanvas.
 */
object BotBridgerDebugger {
    fun runTrace(
        project: BotProject,
        inputText: String,
        initialVars: Map<String, String> = emptyMap(),
        maxSteps: Int = 64
    ): BridgerExecutionTrace {
        val byId = project.blocks.associateBy { it.id }
        val vars = linkedMapOf<String, String>().apply {
            project.sharedVariables?.let { putAll(it) }
            putAll(initialVars)
            put("text", inputText)
            put("user_input", inputText)
        }

        val cleanInput = inputText.trim()
        val startBlock: BotBlock? = project.blocks.firstOrNull { b ->
            b.category == BlockCategory.TRIGGER && when (b.triggerType) {
                TriggerType.COMMAND -> cleanInput.equals("/${b.command.trimStart('/')}", ignoreCase = true)
                TriggerType.TEXT_EXACT -> cleanInput.equals(b.textPattern, ignoreCase = true)
                TriggerType.TEXT_REGEX -> runCatching { Regex(b.textPattern).containsMatchIn(cleanInput) }.getOrDefault(false)
                TriggerType.CALLBACK_QUERY -> cleanInput == b.callbackDataTrigger
            }
        } ?: project.blocks.firstOrNull()

        if (startBlock == null) {
            return BridgerExecutionTrace(graphId = project.id, status = "error", steps = emptyList(), variables = vars)
        }

        val steps = mutableListOf<BridgerTraceStep>()
        var current: BotBlock? = startBlock
        var status = "completed"
        var lastNodeId: String? = null

        while (current != null) {
            if (steps.size >= maxSteps) {
                steps += BridgerTraceStep(
                    stepIndex = steps.size,
                    nodeId = current.id,
                    nodeTitle = current.title,
                    nodeType = BotBridgerGraphCodec.resolveNodeType(current),
                    inputs = mapOf("text" to (vars["text"] ?: "")),
                    outputs = emptyMap(),
                    nextPort = "error",
                    durationMs = 0.0,
                    error = "Превышен лимит переходов maxSteps=$maxSteps (защита от цикла)",
                    nextNodeId = null
                )
                status = "error"
                lastNodeId = current.id
                break
            }

            val t0 = monotonicNanos()
            val nType = BotBridgerGraphCodec.resolveNodeType(current)
            val nodeInputs = mapOf("text" to (vars["text"] ?: ""))
            val nodeOutputs = linkedMapOf<String, String>()
            var nextPort = "out"
            var nextId: String? = current.yesTargetId ?: current.nextBlockId
            var stepErr: String? = null

            when {
                current.waitForUserInput -> {
                    val saveKey = current.fsmStateName.ifBlank { "user_input" }
                    vars[saveKey] = cleanInput
                    nodeOutputs[saveKey] = cleanInput
                    nextPort = "received"
                    status = "waiting"
                }
                current.conditionVar.isNotBlank() -> {
                    val actual = vars[current.conditionVar] ?: ""
                    val expected = current.conditionExpectedValue
                    val ok = when (current.conditionOperator) {
                        "!=" -> actual != expected
                        "contains" -> actual.contains(expected)
                        ">" -> (actual.toDoubleOrNull() ?: 0.0) > (expected.toDoubleOrNull() ?: 0.0)
                        else -> actual == expected
                    }
                    nextPort = if (ok) "true" else "false"
                    nextId = if (ok) (current.yesTargetId ?: current.nextBlockId) else (current.noTargetId ?: current.alternateBlockId)
                    nodeOutputs["matched"] = ok.toString()
                }
                current.messageText.isNotBlank() -> {
                    var rendered = current.messageText
                    vars.forEach { (k, v) ->
                        rendered = rendered.replace("{{$k}}", v).replace("{$k}", v)
                    }
                    nodeOutputs["sent_text"] = rendered
                    nextPort = "sent"
                }
                nType == "database.create_ticket" -> {
                    val tNum = "T-${1000 + steps.size}"
                    vars["ticket_number"] = tNum
                    nodeOutputs["ticket_number"] = tNum
                    nextPort = "created"
                }
            }

            val durMs = (monotonicNanos() - t0) / 1_000_000.0
            lastNodeId = current.id
            steps += BridgerTraceStep(
                stepIndex = steps.size,
                nodeId = current.id,
                nodeTitle = current.title.ifBlank { nType },
                nodeType = nType,
                inputs = nodeInputs,
                outputs = nodeOutputs,
                nextPort = nextPort,
                durationMs = durMs,
                error = stepErr,
                nextNodeId = if (status == "waiting") null else nextId
            )

            if (status == "waiting") break
            current = nextId?.let { byId[it] }
        }

        return BridgerExecutionTrace(
            graphId = project.id,
            status = status,
            steps = steps,
            activeNodeId = lastNodeId,
            variables = vars
        )
    }
}
