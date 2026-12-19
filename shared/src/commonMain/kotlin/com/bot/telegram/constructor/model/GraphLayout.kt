package com.bot.telegram.constructor.model

import kotlin.math.abs

/** Connections used by the layout, validator, scenario list and canvas. */
fun BotBlock.buttonTargets(): List<String> = inlineButtons.flatten().mapNotNull { it.targetBlockId }.distinct()

fun BotBlock.graphTargets(): List<String> =
    (listOfNotNull(yesTargetId, nextBlockId, noTargetId) + buttonTargets() + customConnections.values).distinct()

/** Keep authored coordinates, including on a different display. Unplaced nodes follow the graph. */
fun BotProject.onCanvas(density: Float): BotProject {
    val scale = if (canvasDensity.isFinite() && canvasDensity > 0f) density / canvasDensity else 1f
    val legacyGrid = canvasDensity == 0f && blocks.size > 1 && blocks.withIndex().all { (i, b) ->
        (b.posX == 80f + 355f * (i % 2) && b.posY == 80f + 258f * (i / 2)) ||
            (b.posX == 80f + 340f * (i % 2) && b.posY == 80f + 230f * (i / 2))
    }
    val scaled = if (scale == 1f) blocks else blocks.map { it.copy(posX = it.posX * scale, posY = it.posY * scale) }
    return copy(blocks = layoutGraph(scaled, density, legacyGrid), canvasDensity = density,
        cameraOffsetX = cameraOffsetX * scale, cameraOffsetY = cameraOffsetY * scale)
}

/** Breadth-first traversal also handles cycles and disconnected command groups. */
fun layoutGraph(blocks: List<BotBlock>, density: Float, rearrange: Boolean = false): List<BotBlock> {
    fun BotBlock.pinned() = !rearrange && posX.isFinite() && posY.isFinite()
    if (blocks.all { it.pinned() }) return blocks
    val scale = density.takeIf { it.isFinite() && it > 0f } ?: 1f
    val byId = blocks.associateBy { it.id }
    val next = blocks.associate { it.id to it.graphTargets().filter { target -> target in byId } }
    val incoming = next.values.flatten().toHashSet()
    val levels = linkedMapOf<Int, MutableList<String>>()
    val queue = ArrayDeque<Pair<String,Int>>()
    val seen = hashSetOf<String>()
    fun add(id: String, depth: Int) { if (seen.add(id)) queue.addLast(id to depth) }
    blocks.filter { it.id !in incoming }.forEach { add(it.id, 0) }
    fun traverse() {
        while (queue.isNotEmpty()) {
            val (id,depth) = queue.removeFirst()
            levels.getOrPut(depth) { mutableListOf() }.add(id)
            next[id].orEmpty().forEach { add(it, depth + 1) }
        }
    }
    traverse()
    blocks.sortedBy { it.triggerType != TriggerType.COMMAND }.forEach { block ->
        if (block.id !in seen) { add(block.id, 0); traverse() }
    }
    val maxColumns = 4
    val rows = levels.values.flatMap { it.chunked(maxColumns) }
    val width = rows.maxOfOrNull { it.size } ?: return blocks
    val placed = blocks.filter { it.pinned() }.associateByTo(mutableMapOf()) { it.id }
    rows.forEachIndexed { row, ids ->
        ids.forEachIndexed { col, id ->
            val block = byId.getValue(id)
            if (!block.pinned()) {
                var x = (32f + ((width - ids.size) * 0.5f + col) * 296f) * scale
                val y = (32f + row * 218f) * scale
                while (placed.values.any { abs(it.posX - x) < 280f * scale && abs(it.posY - y) < 186f * scale }) {
                    x += 296f * scale
                }
                placed[id] = block.copy(posX=x, posY=y)
            }
        }
    }
    return blocks.map { placed.getValue(it.id) }
}

/** Unassigned blocks in older projects always belong to the primary bot. */
fun BotProject.blocksForAccount(accountId: String?, primaryId: String? = resolvedBotAccounts().firstOrNull()?.id): List<BotBlock> =
    if (accountId == null) blocks else blocks.filter { (it.targetBotId?.takeIf(String::isNotBlank) ?: primaryId) == accountId }

fun BotProject.withViewport(x: Float, y: Float, zoom: Float, density: Float): BotProject {
    if (!x.isFinite() || !y.isFinite() || !zoom.isFinite() || !density.isFinite() || density <= 0f) return this
    val ratio = if (canvasDensity > 0f) canvasDensity / density else 1f
    return copy(cameraOffsetX = x * ratio, cameraOffsetY = y * ratio, cameraZoom = zoom.coerceIn(0.10f, 2f))
}
