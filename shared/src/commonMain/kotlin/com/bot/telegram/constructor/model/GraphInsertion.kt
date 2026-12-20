package com.bot.telegram.constructor.model

import com.bot.telegram.constructor.platform.*


/** Instantiate a group atomically, including callback routing and internal edges. */
fun BotProject.insertGroup(templates: List<BotBlock>, botId: String?, density: Float): List<BotBlock> {
    require(templates.isNotEmpty() && templates.distinctBy { it.id }.size == templates.size) { "Проверьте ID блоков в плагине" }
    val ids = templates.associate { it.id to newId() }
    val group = newId()
    val occupied = blocks.filter { it.targetBotId == botId || it.targetBotId == null || botId == null }
    val commands = occupied.filter { it.triggerType == TriggerType.COMMAND }.map { it.command.trimStart('/') }.toMutableSet()
    val callbacks = occupied.filter { it.triggerType == TriggerType.CALLBACK_QUERY }.map { it.callbackDataTrigger }.toMutableSet()
    fun allocate(base: String, used: MutableSet<String>, maxLength: Int): String {
        var candidate = base
        var n = 2
        while (candidate.toByteArray().size > maxLength || !used.add(candidate)) {
            val suffix = "_" + n++
            var stem = base.take(maxLength-suffix.length)
            while (stem.toByteArray().size + suffix.length > maxLength) stem = stem.dropLast(1)
            candidate = stem + suffix
        }
        return candidate
    }
    val callbackById = templates.filter { it.triggerType == TriggerType.CALLBACK_QUERY }.associate { b ->
        b.id to allocate(b.callbackDataTrigger.ifEmpty { "button" }, callbacks, 64)
    }
    val named = templates.filter { it.triggerType == TriggerType.CALLBACK_QUERY && it.callbackDataTrigger.isNotBlank() }
        .associate { it.callbackDataTrigger to it.id }
    val appended = templates.mapIndexed { i,b ->
        val cmd = if (b.triggerType == TriggerType.COMMAND && b.category == BlockCategory.TRIGGER)
            allocate(b.command.trimStart('/').ifBlank { "start" }, commands, 32) else b.command
        b.copy(
            id = ids.getValue(b.id), orderIndex = blocks.size+i, targetBotId = botId,
            posX = Float.NaN, posY = Float.NaN, groupId = group, command = cmd,
            callbackDataTrigger = callbackById[b.id] ?: b.callbackDataTrigger,
            nextBlockId = ids[b.nextBlockId], alternateBlockId = ids[b.alternateBlockId] ?: b.alternateBlockId,
            yesTargetId = ids[b.yesTargetId], noTargetId = ids[b.noTargetId],
            customConnections = b.customConnections.mapNotNull { (key, target) -> ids[target]?.let { key to it } }.toMap(),
            inlineButtons = b.inlineButtons.map { row -> row.map { btn ->
                val target = btn.targetBlockId ?: named[btn.value]?.takeIf { btn.type == ButtonActionType.CALLBACK_DATA }
                btn.copy(id=newId(), targetBlockId=ids[target],
                    value=callbackById[target] ?: btn.value)
            } },
            replyButtons = b.replyButtons.map { row -> row.map { it.copy(id=newId()) } }
        )
    }
    val positioned = layoutGraph(appended,density)
    val startY = blocks.filter { it.posY.isFinite() }.maxOfOrNull { it.posY }?.plus(220f * density) ?: 0f
    return blocks + positioned.map { it.copy(posY = it.posY + startY) }
}

fun BotProject.commandsFor(graph: List<BotBlock>): List<BotCommandItem> {
    val byId = graph.associateBy { it.id }
    val result = commands.mapNotNull { command ->
        val target = command.targetBlockId ?: return@mapNotNull command
        val block = byId[target]?.takeIf { it.triggerType == TriggerType.COMMAND } ?: return@mapNotNull null
        command.copy(command=block.command.trimStart('/'))
    }.toMutableList()
    val seen = result.mapTo(hashSetOf()) { it.command }
    graph.filter { it.category == BlockCategory.TRIGGER && it.triggerType == TriggerType.COMMAND && it.command.isNotBlank() }
        .forEach { block ->
            val command = block.command.trimStart('/')
            if (seen.add(command)) result.add(BotCommandItem(command = command,description = block.title.ifBlank { command }.take(100),targetBlockId = block.id))
        }
    return result
}
