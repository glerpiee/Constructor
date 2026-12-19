package com.bot.telegram.constructor.bridger

import com.bot.telegram.constructor.platform.*

import com.bot.telegram.constructor.model.*

data class BridgerGraphNode(
    val id: String,
    val node_type: String,
    val title: String = "",
    val is_start: Boolean = false,
    val position: List<Float> = listOf(0f, 0f),
    val config: Map<String, Any?> = emptyMap()
)

data class BridgerGraphConnection(
    val id: String,
    val source_node: String,
    val source_port: String = "out",
    val target_node: String,
    val target_port: String = "in"
)

data class BridgerGraphDefinition(
    val graph_id: String,
    val version: String = "1.0.0",
    val name: String = "",
    val settings: Map<String, Any?> = mapOf("allow_cycles" to false),
    val metadata: Map<String, Any?> = emptyMap(),
    val nodes: List<BridgerGraphNode> = emptyList(),
    val connections: List<BridgerGraphConnection> = emptyList()
)

data class BridgerGraphValidation(
    val valid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

/**
 * Двусторонний кодек BotProject <-> Bot Bridger GraphDefinition JSON.
 * Обеспечивает полную совместимость графов между Python-движком bot_bridger и Constructor.
 */
object BotBridgerGraphCodec {


    fun resolveNodeType(block: BotBlock): String {
        val explicit = block.customFields["bridger_node_type"]
        if (!explicit.isNullOrBlank()) return explicit
        return when (block.resolvedActionKind()) {
            BlockActionKind.BRIDGE_SEND -> "relay.relay_message"
            BlockActionKind.BRIDGE_SYNC_VAR -> "variables.set_variable"
            BlockActionKind.DB_OPERATION -> "database.create_ticket"
            BlockActionKind.MODERATION -> "moderation.ban_user"
            BlockActionKind.CHECK_SUBSCRIPTION -> "conditions.check_privacy"
            BlockActionKind.HTTP_API -> "http_api.request"
            BlockActionKind.CUSTOM_CODE -> "python.safe_expression"
            BlockActionKind.TIMER -> "flow.delay"
            else -> when {
                block.category == BlockCategory.TRIGGER && block.triggerType == TriggerType.CALLBACK_QUERY ->
                    "telegram_events.callback_trigger"
                block.category == BlockCategory.TRIGGER -> "commands.command_trigger"
                block.waitForUserInput -> "flow.wait_for_input"
                block.conditionVar.isNotBlank() -> "flow.if_else"
                block.hasInlineKeyboard -> "keyboards.client_menu"
                else -> "messages.send_client"
            }
        }
    }

    fun toGraphDefinition(project: BotProject): BridgerGraphDefinition {
        val nodes = project.blocks.mapIndexed { idx, b ->
            val nType = resolveNodeType(b)
            val cfg = linkedMapOf<String, Any?>()
            when (nType) {
                "commands.command_trigger" -> cfg["command"] = "/${b.command.trimStart('/')}"
                "telegram_events.callback_trigger" -> cfg["prefix"] = b.callbackDataTrigger.ifBlank { "client:" }
                "messages.send_client", "messages.send_admin" -> {
                    cfg["text"] = b.messageText
                    cfg["parse_mode"] = b.parseMode.name
                }
                "flow.wait_for_input" -> cfg["save_to"] = b.fsmStateName.ifBlank { "user_input" }
                "flow.if_else" -> {
                    cfg["left"] = b.conditionVar
                    cfg["operator"] = b.conditionOperator
                    cfg["right"] = b.conditionExpectedValue
                }
                "flow.delay" -> cfg["seconds"] = b.timerIntervalSec
                "variables.set_variable" -> {
                    cfg["name"] = b.conditionVar.ifBlank { b.customFields["var_name"] ?: "var" }
                    cfg["value"] = b.dbValue
                }
                "python.safe_expression" -> cfg["expression"] = b.customCodeSnippet.ifBlank { "value" }
                "relay.relay_message" -> cfg["direction"] = b.customFields["direction"] ?: "client_to_admin"
            }
            b.customFields.forEach { (k, v) -> if (k != "bridger_node_type") cfg.putIfAbsent(k, v) }

            val px = if (b.posX.isNaN()) (80f + (idx % 4) * 290f) else b.posX
            val py = if (b.posY.isNaN()) (80f + (idx / 4) * 200f) else b.posY

            BridgerGraphNode(
                id = b.id,
                node_type = nType,
                title = b.title.ifBlank { nType },
                is_start = idx == 0 || b.category == BlockCategory.TRIGGER,
                position = listOf(px, py),
                config = cfg
            )
        }

        val conns = mutableListOf<BridgerGraphConnection>()
        var cIdx = 1
        project.blocks.forEach { b ->
            val yesTarget = b.yesTargetId ?: b.nextBlockId
            if (!yesTarget.isNullOrBlank()) {
                conns += BridgerGraphConnection(
                    id = "c_${cIdx++}",
                    source_node = b.id,
                    source_port = if (b.conditionVar.isNotBlank()) "true" else "out",
                    target_node = yesTarget,
                    target_port = "in"
                )
            }
            val noTarget = b.noTargetId ?: b.alternateBlockId
            if (!noTarget.isNullOrBlank()) {
                conns += BridgerGraphConnection(
                    id = "c_${cIdx++}",
                    source_node = b.id,
                    source_port = "false",
                    target_node = noTarget,
                    target_port = "in"
                )
            }
            b.customConnections.forEach { (portId, dstId) ->
                conns += BridgerGraphConnection(
                    id = "c_${cIdx++}",
                    source_node = b.id,
                    source_port = portId,
                    target_node = dstId,
                    target_port = "in"
                )
            }
        }

        return BridgerGraphDefinition(
            graph_id = project.id,
            version = "1.0.0",
            name = project.name,
            metadata = mapOf("constructor_schema" to project.schemaVersion),
            nodes = nodes,
            connections = conns
        )
    }

    fun exportProjectToGraphJson(project: BotProject): String =
        encodeJson(toGraphDefinition(project))

    fun importGraphJsonToProject(json: String, baseProject: BotProject? = null): Result<BotProject> = runCatching {
        val def = decodeBridge(json)
            ?: error("Некорректный JSON графа")
        val nodeIds = def.nodes.map { it.id }.toSet()

        val outgoingBySrc = def.connections.groupBy { it.source_node }
        val blocks = def.nodes.mapIndexed { idx, gn ->
            val px = gn.position.getOrNull(0) ?: (80f + (idx % 4) * 290f)
            val py = gn.position.getOrNull(1) ?: (80f + (idx / 4) * 200f)
            val outs = outgoingBySrc[gn.id].orEmpty()
            val primaryOut = outs.firstOrNull {
                it.source_port in setOf("out", "matched", "sent", "created", "received", "true", "allowed", "parsed", "result")
            } ?: outs.firstOrNull()
            val falseOut = outs.firstOrNull {
                it.source_port in setOf("false", "mismatch", "not_accepted", "banned", "invalid", "error", "no")
            }

            val nType = gn.node_type
            val (cat, tab, actionKind) = when {
                nType.startsWith("commands.") || nType.startsWith("telegram_events.") ->
                    Triple(BlockCategory.TRIGGER, PuzzlePaletteTab.EVENTS, BlockActionKind.STANDARD)
                nType.startsWith("conditions.") || nType == "flow.if_else" || nType == "flow.switch" ->
                    Triple(BlockCategory.LOGIC, PuzzlePaletteTab.LOGIC_MEMORY, BlockActionKind.STANDARD)
                nType.startsWith("variables.") ->
                    Triple(BlockCategory.LOGIC, PuzzlePaletteTab.LOGIC_MEMORY, BlockActionKind.BRIDGE_SYNC_VAR)
                nType.startsWith("database.") ->
                    Triple(BlockCategory.LOGIC, PuzzlePaletteTab.INTEGRATIONS_CODE, BlockActionKind.DB_OPERATION)
                nType.startsWith("moderation.") ->
                    Triple(BlockCategory.MESSAGE, PuzzlePaletteTab.ACTIONS, BlockActionKind.MODERATION)
                nType.startsWith("relay.") ->
                    Triple(BlockCategory.MESSAGE, PuzzlePaletteTab.INTEGRATIONS_CODE, BlockActionKind.BRIDGE_SEND)
                nType == "flow.delay" ->
                    Triple(BlockCategory.LOGIC, PuzzlePaletteTab.LOGIC_MEMORY, BlockActionKind.TIMER)
                nType.startsWith("python.") ->
                    Triple(BlockCategory.LOGIC, PuzzlePaletteTab.INTEGRATIONS_CODE, BlockActionKind.CUSTOM_CODE)
                else ->
                    Triple(BlockCategory.MESSAGE, PuzzlePaletteTab.ACTIONS, BlockActionKind.STANDARD)
            }

            val pluginMap = linkedMapOf("bridger_node_type" to nType)
            gn.config.forEach { (k, v) -> if (v != null) pluginMap[k] = v.toString() }

            BotBlock(
                id = gn.id.ifBlank { newId() },
                title = gn.title.ifBlank { nType },
                category = cat,
                orderIndex = idx,
                triggerType = if (nType == "telegram_events.callback_trigger") TriggerType.CALLBACK_QUERY else TriggerType.COMMAND,
                command = (gn.config["command"]?.toString() ?: "start").trimStart('/'),
                callbackDataTrigger = gn.config["prefix"]?.toString() ?: "",
                messageText = gn.config["text"]?.toString() ?: "",
                waitForUserInput = nType == "flow.wait_for_input",
                fsmStateName = gn.config["save_to"]?.toString() ?: "",
                conditionVar = gn.config["left"]?.toString() ?: gn.config["name"]?.toString() ?: "",
                conditionOperator = gn.config["operator"]?.toString() ?: "==",
                conditionExpectedValue = gn.config["right"]?.toString() ?: "",
                dbValue = gn.config["value"]?.toString() ?: "",
                timerIntervalSec = (gn.config["seconds"] as? Number)?.toInt() ?: 60,
                customCodeSnippet = gn.config["expression"]?.toString() ?: "",
                paletteTab = tab,
                actionKind = actionKind,
                posX = px,
                posY = py,
                yesTargetId = primaryOut?.target_node?.takeIf { it in nodeIds },
                noTargetId = falseOut?.target_node?.takeIf { it in nodeIds && it != primaryOut?.target_node },
                nextBlockId = primaryOut?.target_node?.takeIf { it in nodeIds },
                customFields = pluginMap
            )
        }

        val base = baseProject ?: BotProject(name = def.name.ifBlank { def.graph_id })
        val updatedFiles = base.customFiles.toMutableMap().apply {
            put("graph_definition.json", json)
        }
        base.copy(
            id = if (baseProject == null) def.graph_id else base.id,
            name = def.name.ifBlank { base.name },
            blocks = blocks,
            customFiles = updatedFiles,
            updatedAt = currentMillis()
        )
    }

    fun validateGraphDefinition(project: BotProject): BridgerGraphValidation {
        val def = toGraphDefinition(project)
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        def.nodes.forEach { n ->
            if (!ids.add(n.id)) errors += "Дублирующийся ID узла: ${n.id}"
        }
        if (def.nodes.isNotEmpty() && def.nodes.none { it.is_start }) {
            errors += "Отсутствует стартовый узел (триггер)."
        }
        def.connections.forEach { c ->
            if (c.source_node !in ids) errors += "Соединение ${c.id}: несуществующий узел ${c.source_node}"
            if (c.target_node !in ids) errors += "Соединение ${c.id}: несуществующий узел ${c.target_node}"
        }
        if (def.nodes.isEmpty()) {
            warnings += "Граф пустой."
        }
        return BridgerGraphValidation(valid = errors.isEmpty(), errors = errors, warnings = warnings)
    }

    fun demoSupportIntakeJson(): String = """
        {
          "graph_id": "demo_support_intake",
          "version": "1.0.0",
          "name": "Приём заявки в поддержку (Bot Bridger)",
          "nodes": [
            {"id": "n_start", "node_type": "commands.command_trigger", "title": "Команда /support_flow", "is_start": true, "position": [80, 100], "config": {"command": "/support_flow"}},
            {"id": "n_ask", "node_type": "messages.send_client", "title": "Запрос проблемы", "position": [380, 100], "config": {"text": "Опишите вашу проблему одним сообщением:", "parse_mode": "HTML"}},
            {"id": "n_wait", "node_type": "flow.wait_for_input", "title": "Ожидание ответа", "position": [680, 100], "config": {"save_to": "problem"}},
            {"id": "n_ticket", "node_type": "database.create_ticket", "title": "Создать заявку", "position": [980, 100], "config": {}},
            {"id": "n_done", "node_type": "messages.send_client", "title": "Подтверждение", "position": [1280, 100], "config": {"text": "✅ Заявка #{{ticket_number}} создана!", "parse_mode": "HTML"}}
          ],
          "connections": [
            {"id": "c1", "source_node": "n_start", "source_port": "matched", "target_node": "n_ask", "target_port": "in"},
            {"id": "c2", "source_node": "n_ask", "source_port": "sent", "target_node": "n_wait", "target_port": "in"},
            {"id": "c3", "source_node": "n_wait", "source_port": "received", "target_node": "n_ticket", "target_port": "problem"},
            {"id": "c4", "source_node": "n_ticket", "source_port": "created", "target_node": "n_done", "target_port": "in"}
          ]
        }
    """.trimIndent()
}
