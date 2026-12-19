package com.bot.telegram.constructor.ui.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.bot.telegram.constructor.model.BotBlock
import com.bot.telegram.constructor.platform.newId

/**
 * 1. CameraController — независимое управление камерой (панорамирование и масштабирование).
 */
@androidx.compose.runtime.Stable
class CameraController(
    initialX: Float = 0f,
    initialY: Float = 0f,
    initialZoom: Float = 1f
) {
    var fitRequested by mutableStateOf(initialX == 0f && initialY == 0f && initialZoom == 1f)
    var offsetX by mutableFloatStateOf(if (initialX.isNaN()) 0f else initialX.coerceIn(-1000000f, 1000000f))
        private set
    var offsetY by mutableFloatStateOf(if (initialY.isNaN()) 0f else initialY.coerceIn(-1000000f, 1000000f))
        private set
    var zoom by mutableFloatStateOf(if (initialZoom.isNaN() || initialZoom <= 0f) 1f else initialZoom.coerceIn(0.10f, 2f))
        private set

    fun panBy(dx: Float, dy: Float) {
        offsetX = (offsetX + dx).coerceIn(-1000000f, 1000000f)
        offsetY = (offsetY + dy).coerceIn(-1000000f, 1000000f)
    }

    fun zoomAt(factor: Float, anchorScreenPos: Offset) {
        val nextZoom = (zoom * factor).coerceIn(0.10f, 2f)
        val ratio = nextZoom / zoom
        offsetX = (anchorScreenPos.x - (anchorScreenPos.x - offsetX) * ratio).coerceIn(-1000000f, 1000000f)
        offsetY = (anchorScreenPos.y - (anchorScreenPos.y - offsetY) * ratio).coerceIn(-1000000f, 1000000f)
        zoom = nextZoom
    }

    fun setCamera(x: Float, y: Float, z: Float) {
        offsetX = x.coerceIn(-1000000f, 1000000f)
        offsetY = y.coerceIn(-1000000f, 1000000f)
        zoom = z.coerceIn(0.10f, 2f)
    }

    fun reset() {
        offsetX = 0f
        offsetY = 0f
        zoom = 1f
    }

    fun fitAll(blocks: List<BotBlock>, viewportWidth: Float, viewportHeight: Float, cardWidth: Float, cardHeight: Float) {
        if (blocks.isEmpty() || viewportWidth <= 0f || viewportHeight <= 0f) {
            reset()
            return
        }
        val minX = blocks.minOf { if (it.posX.isNaN()) 80f else it.posX }
        val minY = blocks.minOf { if (it.posY.isNaN()) 80f else it.posY }
        val maxX = blocks.maxOf { (if (it.posX.isNaN()) 80f else it.posX) + cardWidth }
        val maxY = blocks.maxOf { (if (it.posY.isNaN()) 80f else it.posY) + cardHeight }

        val contentW = (maxX - minX).coerceAtLeast(100f)
        val contentH = (maxY - minY).coerceAtLeast(100f)
        val pad = (cardWidth * 0.055f).coerceAtMost(minOf(viewportWidth, viewportHeight) * 0.1f)
        val fitZ = minOf((viewportWidth - pad * 2f) / contentW, (viewportHeight - pad * 2f) / contentH)
            .coerceIn(0.10f, 1f)
        zoom = fitZ
        offsetX = ((viewportWidth - contentW * fitZ) / 2f - minX * fitZ).coerceIn(-1000000f, 1000000f)
        offsetY = ((viewportHeight - contentH * fitZ) / 2f - minY * fitZ).coerceIn(-1000000f, 1000000f)
    }

    fun screenToWorld(screenPos: Offset): Offset =
        Offset((screenPos.x - offsetX) / zoom, (screenPos.y - offsetY) / zoom)
}

/**
 * 2. SelectionController — независимое управление выделением плиток.
 */
class SelectionController {
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun selectSingle(id: String) {
        selectedIds = setOf(id)
    }

    fun toggle(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun add(id: String) {
        selectedIds = selectedIds + id
    }

    fun setSelection(ids: Set<String>) {
        selectedIds = ids
    }

    fun selectAll(blocks: List<BotBlock>) {
        selectedIds = blocks.map { it.id }.toSet()
    }

    fun clear() {
        selectedIds = emptySet()
    }
}

/**
 * 3. DragController — независимое перетаскивание плиток без пересоздания списка и без потери остальных плиток.
 */
class DragController {
    var draggingBlockId by mutableStateOf<String?>(null)
        private set
    var activeOffsets by mutableStateOf<Map<String, Offset>>(emptyMap())
        private set
    var originPositions by mutableStateOf<Map<String, Offset>>(emptyMap())
        private set

    fun start(blockId: String, moveIds: Set<String>, blocks: List<BotBlock>) {
        draggingBlockId = blockId
        activeOffsets = emptyMap()
        originPositions = blocks.filter { it.id in moveIds }.associate { b ->
            b.id to Offset(
                if (b.posX.isNaN()) 80f else b.posX,
                if (b.posY.isNaN()) 80f else b.posY
            )
        }
    }

    fun moveBy(moveIds: Set<String>, worldDx: Float, worldDy: Float) {
        val next = activeOffsets.toMutableMap()
        moveIds.forEach { id ->
            val cur = next[id] ?: Offset.Zero
            next[id] = Offset(cur.x + worldDx, cur.y + worldDy)
        }
        activeOffsets = next
    }

    fun finish(): Map<String, Offset> {
        val result = activeOffsets
        draggingBlockId = null
        activeOffsets = emptyMap()
        originPositions = emptyMap()
        return result
    }

    fun cancel() {
        draggingBlockId = null
        activeOffsets = emptyMap()
        originPositions = emptyMap()
    }
}

/**
 * 4. ClipboardController — внутренний буфер редактора (Copy ничего не вставляет, Paste вставляет у курсора).
 */
class ClipboardController {
    var buffer by mutableStateOf<List<BotBlock>>(emptyList())
        private set

    fun copy(blocks: List<BotBlock>, selectedIds: Set<String>): Int {
        val chosen = blocks.filter { it.id in selectedIds }
        if (chosen.isNotEmpty()) {
            buffer = chosen
        }
        return chosen.size
    }

    fun cloneBlocks(
        source: List<BotBlock>,
        offsetX: Float,
        offsetY: Float,
        appendCopySuffix: Boolean
    ): List<BotBlock> {
        if (source.isEmpty()) return emptyList()
        val idMap = source.associate { it.id to newId() }
        return source.map { b ->
            val bx = if (b.posX.isNaN()) 80f else b.posX
            val by = if (b.posY.isNaN()) 80f else b.posY
            b.copy(
                id = idMap[b.id] ?: newId(),
                title = if (appendCopySuffix) "${b.title} (Копия)" else b.title,
                posX = bx + offsetX,
                posY = by + offsetY,
                yesTargetId = b.yesTargetId?.let { idMap[it] },
                noTargetId = b.noTargetId?.let { idMap[it] },
                nextBlockId = b.nextBlockId?.let { idMap[it] },
                customConnections = b.customConnections.mapNotNull { (k, v) -> idMap[v]?.let { k to it } }.toMap()
            )
        }
    }

    fun buildPasteBatch(worldPos: Offset): List<BotBlock> {
        if (buffer.isEmpty()) return emptyList()
        val minX = buffer.minOf { if (it.posX.isNaN()) 80f else it.posX }
        val minY = buffer.minOf { if (it.posY.isNaN()) 80f else it.posY }
        return cloneBlocks(buffer, worldPos.x - minX, worldPos.y - minY, appendCopySuffix = false)
    }
}

/**
 * 5. ContextMenuController — точное разделение меню плитки, группы и пустого рабочего поля.
 */
sealed class ContextMenuTarget {
    data object None : ContextMenuTarget()
    data class TileMenu(val blockId: String, val screenPos: Offset) : ContextMenuTarget()
    data class GroupMenu(val screenPos: Offset) : ContextMenuTarget()
    data class CanvasMenu(val screenPos: Offset) : ContextMenuTarget()
}

class ContextMenuController {
    var target by mutableStateOf<ContextMenuTarget>(ContextMenuTarget.None)
        private set

    fun openAt(
        screenPos: Offset,
        worldPos: Offset,
        blocks: List<BotBlock>,
        selectedIds: Set<String>,
        cardWidth: Float,
        cardHeight: Float,
        onSelectSingle: (String) -> Unit
    ) {
        val hit = blocks.lastOrNull { b ->
            val bx = if (b.posX.isNaN()) 80f else b.posX
            val by = if (b.posY.isNaN()) 80f else b.posY
            worldPos.x in bx..(bx + cardWidth) && worldPos.y in by..(by + cardHeight)
        }
        target = when {
            hit != null && hit.id in selectedIds && selectedIds.size >= 2 -> {
                ContextMenuTarget.GroupMenu(screenPos)
            }
            hit != null -> {
                if (hit.id !in selectedIds) {
                    onSelectSingle(hit.id)
                }
                ContextMenuTarget.TileMenu(hit.id, screenPos)
            }
            else -> {
                ContextMenuTarget.CanvasMenu(screenPos)
            }
        }
    }

    fun dismiss() {
        target = ContextMenuTarget.None
    }
}

/**
 * 6. ConnectionController — состояние соединений и магнитного прилипания портов.
 */
enum class WirePortKind { YES_OUT, NO_OUT, CUSTOM_OUT }

data class ActiveWireDrag(
    val sourceBlockId: String,
    val portKind: WirePortKind,
    val customPortId: String? = null,
    val currentWorldPos: Offset,
    val snappedTargetId: String? = null
)

class ConnectionController {
    var wireDrag by mutableStateOf<ActiveWireDrag?>(null)
    var snapCardCandidate by mutableStateOf<Pair<String, String>?>(null)

    fun clear() {
        wireDrag = null
        snapCardCandidate = null
    }
}
