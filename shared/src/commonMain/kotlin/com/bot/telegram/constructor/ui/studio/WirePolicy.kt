package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.model.*

internal fun canWire(from: BotBlock, to: BotBlock): Boolean =
    from.id != to.id && from.statusOverride != PuzzleNodeStatus.DISABLED &&
        to.statusOverride != PuzzleNodeStatus.DISABLED &&
        (from.targetBotId == null || to.targetBotId == null || from.targetBotId == to.targetBotId)

internal fun splice(blocks: List<BotBlock>, id: String, negative: Boolean, node: BotBlock?): List<BotBlock> {
    val source = blocks.firstOrNull { it.id == id } ?: return blocks
    val previous = if (negative) source.noTargetId else source.yesTargetId ?: source.nextBlockId
    if (node != null && (!canWire(source, node) || blocks.any { it.id == node.id })) return blocks
    val newSource = if (negative) source.copy(noTargetId = node?.id)
        else source.copy(yesTargetId = node?.id, nextBlockId = null)
    val updated = blocks.map { if (it.id == id) newSource else it }
    return if (node == null) updated else updated + node.copy(yesTargetId = previous, nextBlockId = null)
}
