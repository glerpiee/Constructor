package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.model.flowProblems
import com.bot.telegram.constructor.ui.components.tokens.StudioGeometry
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.saveable.rememberSaveable
import com.bot.telegram.constructor.ui.components.materialPageTransition
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.bot.telegram.constructor.bridger.BotBridgerNodeRegistry
import com.bot.telegram.constructor.model.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PuzzleMacroGroup(
    val id: String,
    val name: String,
    val blocks: List<BotBlock>
)

internal fun gridDelta(origin: Offset, movement: Offset, step: Float): Offset {
    val end = origin + movement
    return Offset((end.x / step).roundToInt() * step, (end.y / step).roundToInt() * step) - origin
}

fun topologicalSortPuzzles(blocks: List<BotBlock>): List<BotBlock> {
    if (blocks.size <= 1) return blocks
    val byId = blocks.associateBy { it.id }
    val visited = linkedSetOf<String>()
    val result = mutableListOf<BotBlock>()

    fun dfs(blk: BotBlock) {
        if (!visited.add(blk.id)) return
        result.add(blk)
        val targets = blk.graphTargets()
        targets.forEach { targetId ->
            byId[targetId]?.let { dfs(it) }
        }
    }

    blocks.filter { it.category == BlockCategory.TRIGGER || it.resolvedPaletteTab() == PuzzlePaletteTab.EVENTS }
        .forEach { dfs(it) }
    blocks.forEach { dfs(it) }
    return result
}

fun validatePuzzleGraph(blocks: List<BotBlock>, isRu: Boolean): Map<String, String> {
    val errors = mutableMapOf<String, String>()
    val incoming = mutableSetOf<String>()
    val ids = blocks.map { it.id }.toSet()

    blocks.forEach { b ->
        b.graphTargets().filterTo(incoming) { it in ids }
    }

    blocks.forEach { b ->
        if (b.statusOverride == PuzzleNodeStatus.DISABLED) return@forEach
        if (!b.rawUnknownType.isNullOrBlank()) {
            errors[b.id] = if (isRu) "Неизвестный тип (${b.rawUnknownType})" else "Unknown type"
            return@forEach
        }
        val syntaxIssues = if (b.customCodeSnippet.isNotBlank()) PuzzleCode.checkPythonSyntax(b.customCodeSnippet) else emptyList()
        if (syntaxIssues.isNotEmpty()) {
            errors[b.id] = syntaxIssues.first()
            return@forEach
        }
        val isEntry = b.category == BlockCategory.TRIGGER || b.resolvedPaletteTab() == PuzzlePaletteTab.EVENTS ||
            (b.triggerType == TriggerType.COMMAND && b.command.isNotBlank()) || b.callbackDataTrigger.isNotBlank()
        if (b.graphTargets().any { it !in ids } && !b.usesBridge()) {
            errors[b.id] = if (isRu) "Целевой пазл отсутствует в этом боте. Выберите новый переход или используйте Bridger." else "Target missing in this bot. Select a new target or use Bridger."
        } else if (b.triggerType == TriggerType.COMMAND && b.command.isBlank() && b.category == BlockCategory.TRIGGER && b.callbackDataTrigger.isBlank()) {
            errors[b.id] = if (isRu) "Пустая команда триггера" else "Empty command trigger"
        } else if (!isEntry && b.id !in incoming && blocks.size > 1) {
            errors[b.id] = if (isRu) "К пазлу нет входящего перехода. Соедините его с выходом команды или другого узла." else "No incoming link. Connect an output of a command or another node."
        }
    }
    errors.putAll(blocks.flowProblems(isRu))
    return errors
}

object TrackpadGestureBridge {
    val magnifyFlow = MutableSharedFlow<Float>(extraBufferCapacity = 64)
    fun emitMagnify(delta: Float) {
        if (!delta.isNaN() && delta != 0f) {
            magnifyFlow.tryEmit(delta)
        }
    }
}

/**
 * Автоматическая нумерация действий в пределах каждого сценария и ветвлений (1, 2, 3, 3.1, ...).
 */
fun computeScenarioStepNumbers(blocks: List<BotBlock>): Map<String, String> {
    if (blocks.isEmpty()) return emptyMap()
    val byId = blocks.associateBy { it.id }
    val numbers = mutableMapOf<String, String>()
    val visited = mutableSetOf<String>()

    fun walkChain(block: BotBlock, prefix: String, step: Int) {
        if (!visited.add(block.id)) return
        numbers[block.id] = if (prefix.isEmpty()) "$step" else "$prefix.$step"

        val yesId = block.yesTargetId ?: block.nextBlockId
        yesId?.let { byId[it] }?.let { nextBlk ->
            walkChain(nextBlk, prefix, step + 1)
        }
        block.noTargetId?.let { byId[it] }?.let { noBlk ->
            val branchPrefix = if (prefix.isEmpty()) "$step" else "$prefix.$step"
            walkChain(noBlk, branchPrefix, 1)
        }
        block.buttonTargets().forEachIndexed { index, target ->
            byId[target]?.let { walkChain(it, numbers.getValue(block.id), index + 1) }
        }
        block.customConnections.values.forEachIndexed { cIdx, cid ->
            byId[cid]?.let { cBlk ->
                val branchPrefix = if (prefix.isEmpty()) "$step" else "$prefix.$step"
                walkChain(cBlk, "$branchPrefix.${cIdx + 1}", 1)
            }
        }
    }

    blocks.filter { it.category == BlockCategory.TRIGGER || it.resolvedPaletteTab() == PuzzlePaletteTab.EVENTS }
        .forEach { entry ->
            if (entry.id !in visited) {
                walkChain(entry, "", 1)
            }
        }

    var orphanIdx = 1
    blocks.forEach { blk ->
        if (blk.id !in visited) {
            walkChain(blk, "", orphanIdx++)
        }
    }
    return numbers
}

fun resolveBlockStatus(block: BotBlock, validationErrors: Map<String, String>): PuzzleNodeStatus {
    if (block.statusOverride == PuzzleNodeStatus.DISABLED) return PuzzleNodeStatus.DISABLED
    if (!block.rawUnknownType.isNullOrBlank() || block.statusOverride == PuzzleNodeStatus.UNKNOWN_TYPE) {
        return PuzzleNodeStatus.UNKNOWN_TYPE
    }
    val err = validationErrors[block.id]
    if (err != null) {
        return if (err.contains("Строка") || err.contains("Пустая")) PuzzleNodeStatus.ERROR else PuzzleNodeStatus.WARNING
    }
    if (block.messageText.isBlank() && block.customCodeSnippet.isBlank() && block.attachments.isEmpty()) {
        return PuzzleNodeStatus.UNCONFIGURED
    }
    return PuzzleNodeStatus.WORKING
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PuzzleFlowCanvas(
    blocks: List<BotBlock>,
    botAccounts: List<ProjectBotAccount>,
    selectedBlockIds: Set<String>,
    activeSimBlockIds: Set<String>,
    validationErrors: Map<String, String>,
    cameraCtrl: CameraController,
    isMultiSelectMode: Boolean,
    isSpacePanHeld: Boolean = false,
    marqueeContainMode: Boolean = false,
    onToggleMarqueeMode: () -> Unit = {},
    isRu: Boolean,
    onSelectBlocks: (Set<String>) -> Unit,
    onUpdateBlocks: (List<BotBlock>, Boolean) -> Unit,
    onDraggingStateChange: (Boolean) -> Unit = {},
    onDuplicateBlock: (BotBlock) -> Unit,
    onDeleteBlock: (BotBlock) -> Unit,
    onCopySelected: () -> Unit = {},
    onCutSelected: () -> Unit = {},
    onPasteAtWorldPos: (Offset) -> Unit = {},
    hasClipboard: Boolean = false,
    onDuplicateSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onOpenInspectorTab: (String, Int) -> Unit = { _, _ -> },
    onPortMenu: (BotBlock, Boolean, Rect) -> Unit = { _, _, _ -> },
    onOpenCreateBlankPuzzle: () -> Unit = {},
    onOpenCanvasSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val openPort by rememberUpdatedState(onPortMenu)
    val positionedBlocks = remember(blocks, density.density) { layoutGraph(blocks, density.density) }
    val stepNumbers = remember(positionedBlocks) { computeScenarioStepNumbers(positionedBlocks) }
    val cardWidthPx = with(density) { 240.dp.toPx() }
    val cardHeightPx = with(density) { 156.dp.toPx() }
    val byId = remember(positionedBlocks) { positionedBlocks.associateBy { it.id } }
    val gridStep = with(density) { 26.dp.toPx() }
    val snapThresholdPx = with(density) { 54.dp.toPx() }

    val ctxCtrl = remember { ContextMenuController() }
    var wireDrag by remember { mutableStateOf<ActiveWireDrag?>(null) }
    var draggingBlockId by remember { mutableStateOf<String?>(null) }
    // Keep the drop visible between pointer-up and the parent publishing the new graph.
    val pendingDrop = remember(positionedBlocks) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    val currentDrop by rememberUpdatedState(pendingDrop)
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    val zoomPercent by remember(cameraCtrl) { derivedStateOf { (cameraCtrl.zoom * 100).roundToInt() } }
    var dragOriginPositions by remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    var snapCardCandidate by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Выделение прямоугольной рамкой (в экранных координатах холста)
    var marqueeStart by remember { mutableStateOf<Offset?>(null) }
    var marqueeEnd by remember { mutableStateOf<Offset?>(null) }

    var lastPointerPos by remember { mutableStateOf(Offset(320f, 240f)) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val compact = canvasSize.width < 480f * density.density
    fun fitGraph() {
        cameraCtrl.fitAll(positionedBlocks, canvasSize.width.toFloat(), canvasSize.height - 60f * density.density,
            cardWidthPx, cardHeightPx)
    }
    LaunchedEffect(cameraCtrl, canvasSize, positionedBlocks.isEmpty(), cameraCtrl.fitRequested) {
        if (canvasSize.width > 0 && canvasSize.height > 0 && positionedBlocks.isNotEmpty() && cameraCtrl.fitRequested) {
            fitGraph()
            cameraCtrl.fitRequested = false
        }
    }

    var isCtrlOrCmdHeld by remember { mutableStateOf(false) }
    var isShiftHeld by remember { mutableStateOf(false) }
    var isMiddleMouseHeld by remember { mutableStateOf(false) }

    val blocksState by rememberUpdatedState(positionedBlocks)
    val selectedState by rememberUpdatedState(selectedBlockIds)
    val openTab by rememberUpdatedState(onOpenInspectorTab)
    val onSelectBlocksState by rememberUpdatedState(onSelectBlocks)
    val onUpdateBlocksState by rememberUpdatedState(onUpdateBlocks)
    val onDraggingStateChangeState by rememberUpdatedState(onDraggingStateChange)

    // Нативный MacBook Pinch-to-Zoom вокруг текущей позиции курсора (без рекомпозиции карточек)
    LaunchedEffect(cameraCtrl) {
        TrackpadGestureBridge.magnifyFlow.collect { magDelta ->
            val factor = (1f + magDelta).coerceIn(0.88f, 1.12f)
            cameraCtrl.zoomAt(factor, lastPointerPos)
        }
    }

    fun blockPos(b: BotBlock): Offset {
        val baseX = if (b.posX.isNaN()) 80f else b.posX
        val baseY = if (b.posY.isNaN()) 80f else b.posY
        dragOriginPositions[b.id]?.let { return it + dragDelta }
        return pendingDrop.value[b.id] ?: Offset(baseX, baseY)
    }

    fun inPortPos(b: BotBlock): Offset {
        val p = blockPos(b)
        return Offset(p.x + cardWidthPx / 2f, p.y)
    }

    fun nearestInput(source: String, point: Offset): BotBlock? {
        val from = blocksState.firstOrNull { it.id == source } ?: return null
        return blocksState.asSequence().filter { target -> canWire(from, target) }
        .minByOrNull { (inPortPos(it) - point).getDistanceSquared() }
        ?.takeIf { (inPortPos(it) - point).getDistance() * cameraCtrl.zoom < snapThresholdPx }

    }

    fun yesOutPortPos(b: BotBlock): Offset {
        val p = blockPos(b)
        val hasNoPort = b.actionKind == BlockActionKind.CHECK_SUBSCRIPTION ||
            b.conditionVar.isNotBlank() ||
            b.resolvedPaletteTab() == PuzzlePaletteTab.LOGIC_MEMORY
        return Offset(p.x + if (hasNoPort) cardWidthPx * 0.34f else cardWidthPx * 0.5f, p.y + cardHeightPx)
    }

    fun noOutPortPos(b: BotBlock): Offset {
        val p = blockPos(b)
        return Offset(p.x + cardWidthPx * 0.72f, p.y + cardHeightPx)
    }

    fun customOutPortPos(b: BotBlock, idx: Int, totalCustom: Int): Offset {
        val p = blockPos(b)
        val frac = (idx + 1f) / (totalCustom + 1f)
        return Offset(p.x + cardWidthPx * frac, p.y + cardHeightPx)
    }

    val dotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val paletteColors = MaterialTheme.colorScheme
    val successColor = com.bot.telegram.constructor.ui.theme.botStatusSuccess()
    val yesWireColor = paletteColors.tertiary
    val noWireColor = paletteColors.error
    val customWireColor = paletteColors.secondary

    DisableSelection {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .onSizeChanged { canvasSize = it }
                // Отслеживаем модификаторы Ctrl/Cmd/Shift, среднюю кнопку мыши и позицию курсора
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            isCtrlOrCmdHeld = ev.keyboardModifiers.isCtrlPressed || ev.keyboardModifiers.isMetaPressed
                            isShiftHeld = ev.keyboardModifiers.isShiftPressed
                            isMiddleMouseHeld = ev.buttons.isTertiaryPressed
                            ev.changes.firstOrNull()?.position?.let { lastPointerPos = it }
                        }
                    }
                }
                // Сенсорные жесты 2 пальцев (масштаб + панорамирование на телефонах/планшетах)
                .pointerInput(cameraCtrl) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (zoom != 1f) {
                            cameraCtrl.zoomAt(zoom, centroid)
                        }
                        if (pan != Offset.Zero) {
                            cameraCtrl.panBy(pan.x, pan.y)
                        }
                    }
                }
                // Разделённые жесты трекпада и мыши:
                // - Обычная прокрутка 2 пальцами = ТОЛЬКО перемещение рабочей области (никогда не меняет масштаб).
                // - Ctrl/Cmd + Колёсико или нативный MacBook Pinch-to-Zoom = плавное масштабирование вокруг курсора.
                .pointerInput(cameraCtrl) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll) {
                                val change = event.changes.firstOrNull()
                                val delta = change?.scrollDelta ?: Offset.Zero
                                val pointerPos = change?.position ?: Offset.Zero
                                event.changes.forEach { it.consume() }

                                val wantsZoom = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                                if (wantsZoom && delta.y != 0f) {
                                    val factor = (1f - delta.y * 0.08f).coerceIn(0.84f, 1.18f)
                                    cameraCtrl.zoomAt(factor, pointerPos)
                                } else {
                                    val stepX = (delta.x * 14f).coerceIn(-56f, 56f)
                                    val stepY = (delta.y * 14f).coerceIn(-56f, 56f)
                                    cameraCtrl.panBy(-stepX, -stepY)
                                }
                            }
                        }
                    }
                }
                // Единый ContextMenuController на уровне холста (PointerEventPass.Initial)
                .pointerInput(cameraCtrl) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) {
                                val pos = ev.changes.firstOrNull()?.position ?: Offset.Zero
                                ev.changes.forEach { it.consume() }
                                val worldPt = cameraCtrl.screenToWorld(pos)
                                ctxCtrl.openAt(
                                    screenPos = pos,
                                    worldPos = worldPt,
                                    blocks = blocksState,
                                    selectedIds = selectedState,
                                    cardWidth = cardWidthPx,
                                    cardHeight = cardHeightPx,
                                    onSelectSingle = { id -> onSelectBlocksState(setOf(id)) }
                                )
                            }
                        }
                    }
                }
                // Нажатие на пустое место: сброс выделения и закрытие контекстных меню
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            ctxCtrl.dismiss()
                            onSelectBlocksState(emptySet())
                        }
                    )
                }
                // Протягивание на пустом месте: плавное перемещение камеры (мышкой / средней кнопкой / тачпадом), с Shift/Группа = рамка
                .pointerInput(cameraCtrl, isSpacePanHeld, isMultiSelectMode, marqueeContainMode) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            ctxCtrl.dismiss()
                            val boxMode = (isMultiSelectMode || isShiftHeld) && !isSpacePanHeld && !isMiddleMouseHeld
                            if (boxMode) {
                                marqueeStart = startOffset
                                marqueeEnd = startOffset
                            }
                        },
                        onDragEnd = {
                            val s = marqueeStart
                            val e = marqueeEnd
                            if (s != null && e != null) {
                                val minX = (min(s.x, e.x) - cameraCtrl.offsetX) / cameraCtrl.zoom
                                val maxX = (max(s.x, e.x) - cameraCtrl.offsetX) / cameraCtrl.zoom
                                val minY = (min(s.y, e.y) - cameraCtrl.offsetY) / cameraCtrl.zoom
                                val maxY = (max(s.y, e.y) - cameraCtrl.offsetY) / cameraCtrl.zoom
                                val hit = blocksState.filter { blk ->
                                    val bx = if (blk.posX.isNaN()) 80f else blk.posX
                                    val by = if (blk.posY.isNaN()) 80f else blk.posY
                                    val bw = cardWidthPx
                                    val bh = cardHeightPx
                                    if (marqueeContainMode) {
                                        bx >= minX && (bx + bw) <= maxX && by >= minY && (by + bh) <= maxY
                                    } else {
                                        bx <= maxX && (bx + bw) >= minX && by <= maxY && (by + bh) >= minY
                                    }
                                }.map { it.id }.toSet()
                                onSelectBlocksState(if (isShiftHeld) selectedState + hit else hit)
                            }
                            marqueeStart = null
                            marqueeEnd = null
                        },
                        onDragCancel = {
                            marqueeStart = null
                            marqueeEnd = null
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val boxMode = (isMultiSelectMode || isShiftHeld) && !isSpacePanHeld && marqueeStart != null
                        if (boxMode) {
                            marqueeEnd = (marqueeEnd ?: Offset.Zero) + dragAmount
                        } else {
                            cameraCtrl.panBy(dragAmount.x, dragAmount.y)
                        }
                    }
                }
        ) {
            // Сетка (одним GPU-вызовом drawPoints), провода, призраки группы и рамка выделения
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cz = cameraCtrl.zoom
                val cx = cameraCtrl.offsetX
                val cy = cameraCtrl.offsetY
                var stepPx = gridStep * cz
                while (stepPx > 0f && stepPx < 12f) stepPx *= 2f
                val radius = (1.2.dp.toPx() * cz).coerceIn(0.6f, 2.2f)
                val startX = ((cx % stepPx) + stepPx) % stepPx
                val startY = ((cy % stepPx) + stepPx) % stepPx
                val pts = ArrayList<Offset>(((size.width / stepPx).toInt() + 2) * ((size.height / stepPx).toInt() + 2))
                var y = startY
                while (y < size.height) {
                    var x = startX
                    while (x < size.width) {
                        pts.add(Offset(x, y))
                        x += stepPx
                    }
                    y += stepPx
                }
                if (pts.isNotEmpty()) {
                    drawPoints(
                        points = pts,
                        pointMode = PointMode.Points,
                        color = dotColor,
                        strokeWidth = radius * 2f,
                        cap = StrokeCap.Round
                    )
                }

                fun worldToScreen(pt: Offset): Offset =
                    Offset(pt.x * cz + cx, pt.y * cz + cy)

                fun drawWire(fromWorld: Offset, toWorld: Offset, color: Color, dashed: Boolean = false) {
                    val p1 = worldToScreen(fromWorld)
                    val p2 = worldToScreen(toWorld)
                    val dy = max(48f * cz, kotlin.math.abs(p2.y - p1.y) * 0.55f)
                    val path = Path().apply {
                        moveTo(p1.x, p1.y)
                        cubicTo(p1.x, p1.y + dy, p2.x, p2.y - dy, p2.x, p2.y)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = (2.6.dp.toPx() * cz).coerceIn(1.5f, 4.5f),
                            cap = StrokeCap.Round,
                            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) else null
                        )
                    )
                    val tip = (7.dp.toPx() * cz).coerceIn(4f, 11f)
                    drawPath(Path().apply {
                        moveTo(p2.x,p2.y)
                        lineTo(p2.x-tip,p2.y-2*tip)
                        lineTo(p2.x+tip,p2.y-2*tip)
                        close()
                    }, color)
                }


                positionedBlocks.forEach { src ->
                    val yesId = src.yesTargetId ?: src.nextBlockId
                    yesId?.let { byId[it] }?.let { dst ->
                        drawWire(yesOutPortPos(src), inPortPos(dst), yesWireColor)
                    }
                    src.noTargetId?.let { byId[it] }?.let { dst ->
                        drawWire(noOutPortPos(src), inPortPos(dst), noWireColor)
                    }
                    src.buttonTargets().filter { it != yesId && it != src.noTargetId }.forEach { target ->
                        byId[target]?.let { dst -> drawWire(yesOutPortPos(src), inPortPos(dst), primaryColor) }
                    }
                    if (src.customOutputs.isNotEmpty()) {
                        src.customOutputs.forEachIndexed { pIdx, port ->
                            src.customConnections[port.id]?.let { byId[it] }?.let { dst ->
                                drawWire(customOutPortPos(src, pIdx, src.customOutputs.size), inPortPos(dst), customWireColor)
                            }
                        }
                    }
                }

                // Прозрачные копии на исходных местах при перемещении
                if (draggingBlockId != null && dragOriginPositions.isNotEmpty()) {
                    dragOriginPositions.values.forEach { origPos ->
                        val topLeft = worldToScreen(origPos)
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.14f),
                            topLeft = topLeft,
                            size = Size(cardWidthPx * cz, cardHeightPx * cz),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx() * cz),
                            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
                        )
                    }
                }

                // Общая рамка вокруг выделенной группы (2+ пазлов)
                if (selectedBlockIds.size >= 2) {
                    val selBlocks = positionedBlocks.filter { it.id in selectedBlockIds }
                    if (selBlocks.size >= 2) {
                        val minX = selBlocks.minOf { blockPos(it).x } - 16f
                        val minY = selBlocks.minOf { blockPos(it).y } - 16f
                        val maxX = selBlocks.maxOf { blockPos(it).x + cardWidthPx } + 16f
                        val maxY = selBlocks.maxOf { blockPos(it).y + cardHeightPx } + 16f
                        val pTL = worldToScreen(Offset(minX, minY))
                        val pBR = worldToScreen(Offset(maxX, maxY))
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.08f),
                            topLeft = pTL,
                            size = Size(pBR.x - pTL.x, pBR.y - pTL.y),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx() * cz)
                        )
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.65f),
                            topLeft = pTL,
                            size = Size(pBR.x - pTL.x, pBR.y - pTL.y),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx() * cz),
                            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f))
                        )
                    }
                }

                // Живой провод
                wireDrag?.let { drag ->
                    val srcBlock = byId[drag.sourceBlockId] ?: return@let
                    val fromPos = when (drag.portKind) {
                        WirePortKind.YES_OUT -> yesOutPortPos(srcBlock)
                        WirePortKind.NO_OUT -> noOutPortPos(srcBlock)
                        WirePortKind.CUSTOM_OUT -> {
                            val pIdx = srcBlock.customOutputs.indexOfFirst { it.id == drag.customPortId }.coerceAtLeast(0)
                            customOutPortPos(srcBlock, pIdx, srcBlock.customOutputs.size.coerceAtLeast(1))
                        }
                    }
                    val snappedDst = drag.snappedTargetId?.let { byId[it] }
                    val toPos = snappedDst?.let { inPortPos(it) } ?: drag.currentWorldPos
                    drawWire(
                        fromWorld = fromPos,
                        toWorld = toPos,
                        color = when (drag.portKind) {
                            WirePortKind.YES_OUT -> yesWireColor
                            WirePortKind.NO_OUT -> noWireColor
                            WirePortKind.CUSTOM_OUT -> customWireColor
                        },
                        dashed = snappedDst == null
                    )
                    if (snappedDst != null) {
                        val sPos = worldToScreen(inPortPos(snappedDst))
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.28f),
                            radius = 18.dp.toPx() * cz,
                            center = sPos
                        )
                    }
                }

                // Магнитное прилипание карточки
                snapCardCandidate?.let { (srcId, dstId) ->
                    val src = byId[srcId]
                    val dst = byId[dstId]
                    if (src != null && dst != null) {
                        drawWire(yesOutPortPos(src), inPortPos(dst), primaryColor, dashed = true)
                    }
                }

                // Прямоугольник рамки выделения
                val ms = marqueeStart
                val me = marqueeEnd
                if (ms != null && me != null) {
                    val left = min(ms.x, me.x)
                    val top = min(ms.y, me.y)
                    val w = kotlin.math.abs(me.x - ms.x)
                    val h = kotlin.math.abs(me.y - ms.y)
                    drawRect(
                        color = primaryColor.copy(alpha = 0.14f),
                        topLeft = Offset(left, top),
                        size = Size(w, h)
                    )
                    drawRect(
                        color = primaryColor,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // Карточки-пазлы (каждая с постоянным key(block.id) и без рекомпозиции при панорамировании/перетаскивании)
            positionedBlocks.forEach { block ->
                key(block.id) {
                val isSelected = block.id in selectedBlockIds
                val isActiveSim = block.id in activeSimBlockIds
                val nodeStatus = resolveBlockStatus(block, validationErrors)
                val errMsg = validationErrors[block.id]
                val isDraggingThis = draggingBlockId == block.id
                var hasFocus by remember { mutableStateOf(false) }
                fun selectNode() {
                    ctxCtrl.dismiss()
                    val next = when {
                        isMultiSelectMode || isCtrlOrCmdHeld -> if (block.id in selectedState) selectedState - block.id else selectedState + block.id
                        isShiftHeld -> selectedState + block.id
                        else -> setOf(block.id)
                    }
                    onSelectBlocksState(next)
                    if (!isMultiSelectMode && !isCtrlOrCmdHeld && !isShiftHeld) openTab(block.id, 0)
                }

                val tabColor = block.accentColorHex?.let { Color(it) } ?: paletteColors.puzzleAccent(block.resolvedPaletteTab())
                val statusColor = when (nodeStatus) {
                    PuzzleNodeStatus.WORKING -> successColor
                    PuzzleNodeStatus.WARNING -> paletteColors.tertiary
                    PuzzleNodeStatus.ERROR, PuzzleNodeStatus.UNKNOWN_TYPE -> paletteColors.error
                    PuzzleNodeStatus.DISABLED, PuzzleNodeStatus.UNCONFIGURED -> paletteColors.onSurfaceVariant
                }
                val borderColor = when {
                    isActiveSim -> successColor
                    nodeStatus == PuzzleNodeStatus.ERROR || nodeStatus == PuzzleNodeStatus.UNKNOWN_TYPE -> MaterialTheme.colorScheme.error
                    isSelected || hasFocus -> primaryColor
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                var yesBounds by remember(block.id) { mutableStateOf(Rect.Zero) }
                var noBounds by remember(block.id) { mutableStateOf(Rect.Zero) }
                val hasNoPort = block.actionKind == BlockActionKind.CHECK_SUBSCRIPTION ||
                    block.conditionVar.isNotBlank() ||
                    block.resolvedPaletteTab() == PuzzlePaletteTab.LOGIC_MEMORY

                Box(
                    modifier = Modifier
                        .zIndex(if (isDraggingThis) 20f else if (isSelected) 10f else 1f)
                        .graphicsLayer {
                            val z = cameraCtrl.zoom
                            val p = blockPos(block)
                            translationX = p.x * z + cameraCtrl.offsetX
                            translationY = p.y * z + cameraCtrl.offsetY
                            scaleX = z
                            scaleY = z
                            alpha = if (nodeStatus == PuzzleNodeStatus.DISABLED) 0.6f else 1f
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        }
                        .width(240.dp)
                ) {
                    Surface(
                        shape = when {
                            hasNoPort -> StudioGeometry.branch
                            block.category == BlockCategory.TRIGGER -> StudioGeometry.trigger
                            block.category == BlockCategory.MESSAGE -> StudioGeometry.action
                            else -> StudioGeometry.tile
                        },
                        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(if (isSelected || isActiveSim || hasFocus) 2.dp else 1.dp, borderColor),
                        shadowElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .semantics {
                                contentDescription = block.title
                                selected = isSelected
                                onClick { selectNode(); true }
                            }
                            .onFocusChanged { hasFocus = it.isFocused }
                            .onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                when (event.key) {
                                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> { selectNode(); true }
                                    Key.Delete -> { onDeleteBlock(block); true }
                                    else -> false
                                }
                            }
                            .focusable()
                            .pointerInput(block.id, isMultiSelectMode) {
                                detectTapGestures(
                                    onTap = { selectNode() },
                                    onLongPress = { localPos ->
                                        if (draggingBlockId == null) {
                                            val p = blockPos(block)
                                            val screenPos = Offset(
                                                p.x * cameraCtrl.zoom + cameraCtrl.offsetX + localPos.x * cameraCtrl.zoom,
                                                p.y * cameraCtrl.zoom + cameraCtrl.offsetY + localPos.y * cameraCtrl.zoom
                                            )
                                            val worldPt = cameraCtrl.screenToWorld(screenPos)
                                            ctxCtrl.openAt(
                                                screenPos = screenPos,
                                                worldPos = worldPt,
                                                blocks = blocksState,
                                                selectedIds = selectedState,
                                                cardWidth = cardWidthPx,
                                                cardHeight = cardHeightPx,
                                                onSelectSingle = { id -> onSelectBlocksState(setOf(id)) }
                                            )
                                        }
                                    }
                                )
                            }
                            .pointerInput(block.id, density.density) {
                                var movement = Offset.Zero
                                detectDragGestures(
                                    onDragStart = {
                                        movement = Offset.Zero
                                        draggingBlockId = block.id
                                        onDraggingStateChangeState(true)
                                        val moveIds = if (block.id in selectedState && selectedState.size > 1) selectedState else setOf(block.id)
                                        dragOriginPositions = blocksState.filter { it.id in moveIds }.associate {
                                            it.id to (currentDrop.value[it.id] ?: Offset(it.posX, it.posY))
                                        }
                                        dragDelta = Offset.Zero
                                        if (block.id !in selectedState) {
                                            onSelectBlocksState(setOf(block.id))
                                        }
                                    },
                                    onDragEnd = {
                                        val offset = dragDelta
                                        val snap = snapCardCandidate
                                        val released = currentDrop.value + dragOriginPositions.mapValues { it.value + offset }
                                        currentDrop.value = released
                                        val updatedList = blocksState.map { item ->
                                            val moved = released[item.id]?.let { item.copy(posX = it.x, posY = it.y) } ?: item
                                            if (snap != null && moved.id == snap.first) {
                                                moved.copy(yesTargetId = snap.second)
                                            } else moved
                                        }
                                        dragDelta = Offset.Zero
                                        draggingBlockId = null
                                        dragOriginPositions = emptyMap()
                                        snapCardCandidate = null
                                        onDraggingStateChangeState(false)
                                        onUpdateBlocksState(updatedList, true)
                                    },
                                    onDragCancel = {
                                        dragDelta = Offset.Zero
                                        draggingBlockId = null
                                        dragOriginPositions = emptyMap()
                                        snapCardCandidate = null
                                        onDraggingStateChangeState(false)
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    // Compose already delivers deltas in the scaled card's local coordinates.
                                    movement += dragAmount
                                    val origin = dragOriginPositions[block.id] ?: return@detectDragGestures
                                    dragDelta = gridDelta(origin, movement, gridStep)
                                    val dragged = blocksState.firstOrNull { it.id == block.id }
                                    if (dragged != null && dragOriginPositions.size == 1) {
                                        val myIn = inPortPos(dragged)
                                        val cand = blocksState.asSequence()
                                            .filter { canWire(it, dragged) && it.yesTargetId == null && it.nextBlockId == null }
                                            .minByOrNull { (yesOutPortPos(it) - myIn).getDistanceSquared() }
                                            ?.takeIf { (yesOutPortPos(it) - myIn).getDistance() * cameraCtrl.zoom < snapThresholdPx }
                                        snapCardCandidate = cand?.let { it.id to dragged.id }
                                    }
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val stepLabel = stepNumbers[block.id]
                                if (!stepLabel.isNullOrBlank()) {
                                    Surface(shape = MaterialTheme.shapes.small, color = paletteColors.secondaryContainer) {
                                        Text(
                                            text = "$stepLabel.",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = paletteColors.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                } else {
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(tabColor))
                                }
                                Text(
                                    text = block.title.ifBlank { "Node" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(shape = MaterialTheme.shapes.small, color = paletteColors.surfaceContainerHigh) {
                                    Text(
                                        text = if (isRu) nodeStatus.titleRu else nodeStatus.titleEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                IconButton(onClick = { onDuplicateBlock(block) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.ContentCopy, if (isRu) "Дублировать пазл" else "Duplicate node", Modifier.size(16.dp))
                                }
                            }

                            val triggerBadge = when (block.triggerType) {
                                TriggerType.COMMAND -> "/${block.command.removePrefix("/")}"
                                TriggerType.CALLBACK_QUERY -> "cb:${block.callbackDataTrigger}"
                                else -> block.textPattern.ifBlank { "text" }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(6.dp), color = tabColor.copy(alpha = 0.14f)) {
                                    Text(
                                        triggerBadge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tabColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                                if (block.attachments.isNotEmpty()) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text(
                                            "${block.attachments.size} media",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (block.mediaType != MediaType.TEXT_ONLY) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                        Text(
                                            block.mediaType.name,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = errMsg ?: block.messageText.ifBlank { block.helpSummary.ifBlank { if (isRu) "Нажмите для настройки..." else "Tap to configure..." } },
                                fontSize = 11.sp,
                                color = if (errMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Верхний входной порт
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-8).dp)
                            .size(if (wireDrag?.snappedTargetId == block.id) 28.dp else 16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(tabColor)
                    )

                    // Стандартный выход ДА / OUT
                    val yesLabel = if (block.buttonTargets().isNotEmpty()) "↳ " + block.buttonTargets().size else if (hasNoPort) (if (isRu) "ДА" else "YES") else if (block.yesTargetId == null && block.nextBlockId == null) "+ OUT" else "OUT"
                    Surface(
                        color = if (block.yesTargetId != null) yesWireColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, yesWireColor),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = if (hasNoPort) 58.dp else 96.dp, y = 24.dp)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .onGloballyPositioned { yesBounds = it.boundsInRoot() }
                            .pointerInput(block.id, block.yesTargetId, block.nextBlockId) {
                                detectTapGestures(onTap = {
                                    blocksState.firstOrNull { it.id == block.id }?.let { openPort(it, false, yesBounds) }
                                })
                            }
                            .pointerInput(block.id) {
                                detectDragGestures(
                                    onDragStart = {
                                        wireDrag = ActiveWireDrag(block.id, WirePortKind.YES_OUT, null, yesOutPortPos(block))
                                        onDraggingStateChangeState(true)
                                    },
                                    onDragEnd = {
                                        wireDrag?.snappedTargetId?.let { tid ->
                                            onUpdateBlocksState(blocksState.map { if (it.id == block.id) it.copy(yesTargetId = tid, nextBlockId = null) else it }, true)
                                        }
                                        wireDrag = null
                                        onDraggingStateChangeState(false)
                                    },
                                    onDragCancel = { wireDrag = null; onDraggingStateChangeState(false) }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val prev = wireDrag ?: return@detectDragGestures
                                    val nextPos = prev.currentWorldPos + dragAmount
                                    val snap = nearestInput(block.id, nextPos)
                                    if (snap != null && prev.snappedTargetId != snap.id) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    wireDrag = prev.copy(currentWorldPos = nextPos, snappedTargetId = snap?.id)
                                }
                            }.padding(vertical = 11.dp)
                    ) {
                        Text(
                            text = yesLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (block.yesTargetId != null) paletteColors.onTertiary else yesWireColor,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }

                    if (hasNoPort) {
                        Surface(
                            color = if (block.noTargetId != null) noWireColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, noWireColor),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = (-43).dp, y = 24.dp)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .onGloballyPositioned { noBounds = it.boundsInRoot() }
                            .pointerInput(block.id, block.noTargetId) {
                                detectTapGestures(onTap = {
                                    blocksState.firstOrNull { it.id == block.id }?.let { openPort(it, true, noBounds) }
                                })
                            }
                            .pointerInput(block.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            wireDrag = ActiveWireDrag(block.id, WirePortKind.NO_OUT, null, noOutPortPos(block))
                                            onDraggingStateChangeState(true)
                                        },
                                        onDragEnd = {
                                            wireDrag?.snappedTargetId?.let { tid ->
                                                onUpdateBlocksState(blocksState.map { if (it.id == block.id) it.copy(noTargetId = tid) else it }, true)
                                            }
                                            wireDrag = null
                                            onDraggingStateChangeState(false)
                                        },
                                        onDragCancel = { wireDrag = null; onDraggingStateChangeState(false) }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        val prev = wireDrag ?: return@detectDragGestures
                                        val nextPos = prev.currentWorldPos + dragAmount
                                        val snap = nearestInput(block.id, nextPos)
                                    if (snap != null && prev.snappedTargetId != snap.id) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        wireDrag = prev.copy(currentWorldPos = nextPos, snappedTargetId = snap?.id)
                                    }
                                }.padding(vertical = 11.dp)
                        ) {
                            Text(
                                text = if (isRu) "НЕТ" else "NO",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (block.noTargetId != null) paletteColors.onError else noWireColor,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }

                    // Пользовательские дополнительные порты
                    block.customOutputs.forEachIndexed { pIdx, port ->
                        val linked = block.customConnections[port.id] != null
                        Surface(
                            color = if (linked) customWireColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.5.dp, customWireColor),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = (24 + pIdx * 54).dp, y = 26.dp)
                                .sizeIn(minWidth = 48.dp, minHeight = 44.dp)
                                .pointerInput(block.id, port.id, linked) {
                                    detectTapGestures(
                                        onTap = {
                                            if (linked) {
                                                onUpdateBlocksState(blocksState.map {
                                                    if (it.id == block.id) it.copy(customConnections = it.customConnections - port.id) else it
                                                }, true)
                                            }
                                        }
                                    )
                                }
                                .pointerInput(block.id, port.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            wireDrag = ActiveWireDrag(
                                                block.id,
                                                WirePortKind.CUSTOM_OUT,
                                                port.id,
                                                customOutPortPos(block, pIdx, block.customOutputs.size.coerceAtLeast(1))
                                            )
                                            onDraggingStateChangeState(true)
                                        },
                                        onDragEnd = {
                                            wireDrag?.snappedTargetId?.let { tid ->
                                                onUpdateBlocksState(blocksState.map {
                                                    if (it.id == block.id) it.copy(customConnections = it.customConnections + (port.id to tid)) else it
                                                }, true)
                                            }
                                            wireDrag = null
                                            onDraggingStateChangeState(false)
                                        },
                                        onDragCancel = { wireDrag = null; onDraggingStateChangeState(false) }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        val prev = wireDrag ?: return@detectDragGestures
                                        val nextPos = prev.currentWorldPos + dragAmount
                                        val snap = nearestInput(block.id, nextPos)
                                    if (snap != null && prev.snappedTargetId != snap.id) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        wireDrag = prev.copy(currentWorldPos = nextPos, snappedTargetId = snap?.id)
                                    }
                                }
                        ) {
                            Text(
                                text = port.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (linked) paletteColors.onSecondary else customWireColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                }
            }

            // Компактный HUD камеры, масштаба и режима рамки выделения
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .zIndex(3f)
                    .padding(12.dp)

            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { cameraCtrl.zoomAt(0.88f, Offset(canvasSize.width / 2f, canvasSize.height / 2f)) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = if (isRu) "Отдалить" else "Zoom out", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "$zoomPercent%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = { cameraCtrl.zoomAt(1.12f, Offset(canvasSize.width / 2f, canvasSize.height / 2f)) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = if (isRu) "Приблизить" else "Zoom in", modifier = Modifier.size(18.dp))
                    }
                    Box(Modifier.width(1.dp).height(16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    if (!compact) IconButton(
                        onClick = { cameraCtrl.reset() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = if (isRu) "Сброс масштаба" else "Reset Zoom", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { fitGraph() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.FitScreen, contentDescription = if (isRu) "Вписать все плитки" else "Fit All", modifier = Modifier.size(18.dp))
                    }
                    if (!compact) Text(
                        text = if (marqueeContainMode) (if (isRu) "Внутри" else "Contain") else (if (isRu) "Касание" else "Intersect"),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable(onClick = onToggleMarqueeMode)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Обзор большого графа
            if (!compact && positionedBlocks.size >= 5 && canvasSize.height > 300f * density.density) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(width = 148.dp, height = 92.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val minX = positionedBlocks.minOf { if (it.posX.isNaN()) 80f else it.posX } - 80f
                        val minY = positionedBlocks.minOf { if (it.posY.isNaN()) 80f else it.posY } - 80f
                        val maxX = positionedBlocks.maxOf { (if (it.posX.isNaN()) 80f else it.posX) + cardWidthPx } + 80f
                        val maxY = positionedBlocks.maxOf { (if (it.posY.isNaN()) 80f else it.posY) + cardHeightPx } + 80f
                        val worldW = (maxX - minX).coerceAtLeast(300f)
                        val worldH = (maxY - minY).coerceAtLeast(200f)
                        val s = minOf(size.width / worldW, size.height / worldH)

                        positionedBlocks.forEach { b ->
                            val bx = ((if (b.posX.isNaN()) 80f else b.posX) - minX) * s
                            val by = ((if (b.posY.isNaN()) 80f else b.posY) - minY) * s
                            val bw = (cardWidthPx * s).coerceAtLeast(6f)
                            val bh = (cardHeightPx * s).coerceAtLeast(4f)
                            val col = when {
                                b.id in activeSimBlockIds -> successColor
                                b.id in selectedBlockIds -> primaryColor
                                else -> paletteColors.outline
                            }
                            drawRoundRect(
                                color = col,
                                topLeft = Offset(bx, by),
                                size = Size(bw, bh),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f)
                            )
                        }
                        val vx = ((-cameraCtrl.offsetX / cameraCtrl.zoom) - minX) * s
                        val vy = ((-cameraCtrl.offsetY / cameraCtrl.zoom) - minY) * s
                        val vw = ((canvasSize.width / cameraCtrl.zoom) * s).coerceAtLeast(8f)
                        val vh = ((canvasSize.height / cameraCtrl.zoom) * s).coerceAtLeast(6f)
                        drawRect(
                            color = primaryColor,
                            topLeft = Offset(vx.coerceIn(0f, size.width - 4f), vy.coerceIn(0f, size.height - 4f)),
                            size = Size(vw.coerceAtMost(size.width), vh.coerceAtMost(size.height)),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
            }

            // Единое контекстное меню (TileMenu / GroupMenu / CanvasMenu) через ContextMenuController
            when (val menuTarget = ctxCtrl.target) {
                is ContextMenuTarget.TileMenu, is ContextMenuTarget.GroupMenu -> {
                    val isGroupCtx = menuTarget is ContextMenuTarget.GroupMenu
                    val menuPos = when (menuTarget) {
                        is ContextMenuTarget.TileMenu -> menuTarget.screenPos
                        is ContextMenuTarget.GroupMenu -> menuTarget.screenPos
                        else -> Offset.Zero
                    }
                    val ctxBlock = when (menuTarget) {
                        is ContextMenuTarget.TileMenu -> positionedBlocks.firstOrNull { it.id == menuTarget.blockId }
                        is ContextMenuTarget.GroupMenu -> positionedBlocks.firstOrNull { it.id in selectedBlockIds }
                        else -> null
                    }
                    if (ctxBlock != null) {
                        val isConnected = ctxBlock.yesTargetId != null || ctxBlock.noTargetId != null || ctxBlock.nextBlockId != null || ctxBlock.customConnections.isNotEmpty()
                        androidx.compose.ui.window.Popup(
                            offset = IntOffset(menuPos.x.roundToInt(), menuPos.y.roundToInt()),
                            onDismissRequest = { ctxCtrl.dismiss() }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 14.dp,
                                modifier = Modifier.width(224.dp)
                            ) {
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    @Composable
                                    fun ctxItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, danger: Boolean = false, onClick: () -> Unit) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    ctxCtrl.dismiss()
                                                    onClick()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = label,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    ctxItem(if (isRu) "Редактировать" else "Edit", Icons.Default.Edit) {
                                        onSelectBlocks(setOf(ctxBlock.id))
                                        onOpenInspectorTab(ctxBlock.id, 0)
                                    }
                                    ctxItem(if (isRu) "Копировать" else "Copy", Icons.Default.ContentCopy) {
                                        if (!isGroupCtx) onSelectBlocks(setOf(ctxBlock.id))
                                        onCopySelected()
                                    }
                                    ctxItem(if (isRu) "Вырезать" else "Cut", Icons.Default.ContentCut) {
                                        if (!isGroupCtx) onSelectBlocks(setOf(ctxBlock.id))
                                        onCutSelected()
                                    }
                                    ctxItem(
                                        if (isGroupCtx) (if (isRu) "Дублировать группу" else "Duplicate Group") else (if (isRu) "Дублировать" else "Duplicate"),
                                        Icons.Default.ControlPointDuplicate
                                    ) {
                                        if (isGroupCtx) onDuplicateSelected() else onDuplicateBlock(ctxBlock)
                                    }
                                    if (isConnected) {
                                        ctxItem(if (isRu) "Отсоединить" else "Disconnect", Icons.Default.LinkOff) {
                                            onUpdateBlocks(
                                                blocksState.map {
                                                    if (it.id == ctxBlock.id) it.copy(yesTargetId = null, noTargetId = null, nextBlockId = null, customConnections = emptyMap()) else it
                                                },
                                                true
                                            )
                                        }
                                    }
                                    ctxItem(if (isRu) "Редактировать код" else "Edit Code", Icons.Default.Code) {
                                        onSelectBlocks(setOf(ctxBlock.id))
                                        onOpenInspectorTab(ctxBlock.id, 1)
                                    }
                                    ctxItem(if (isRu) "Настройки" else "Settings", Icons.Default.Tune) {
                                        onSelectBlocks(setOf(ctxBlock.id))
                                        onOpenInspectorTab(ctxBlock.id, 2)
                                    }
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    ctxItem(
                                        if (isGroupCtx) (if (isRu) "Удалить группу" else "Delete Group") else (if (isRu) "Удалить" else "Delete"),
                                        Icons.Default.DeleteOutline,
                                        danger = true
                                    ) {
                                        if (!isGroupCtx) onSelectBlocks(setOf(ctxBlock.id))
                                        onDeleteSelected()
                                    }
                                }
                            }
                        }
                    }
                }
                is ContextMenuTarget.CanvasMenu -> {
                    val cPos = menuTarget.screenPos
                    androidx.compose.ui.window.Popup(
                        offset = IntOffset(cPos.x.roundToInt(), cPos.y.roundToInt()),
                        onDismissRequest = { ctxCtrl.dismiss() }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 14.dp,
                            modifier = Modifier.width(224.dp)
                        ) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                @Composable
                                fun canvasItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                ctxCtrl.dismiss()
                                                onClick()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                }

                                if (hasClipboard) {
                                    canvasItem(if (isRu) "Вставить" else "Paste", Icons.Default.ContentPaste) {
                                        onPasteAtWorldPos(cameraCtrl.screenToWorld(cPos))
                                    }
                                }
                                canvasItem(if (isRu) "Выделить всё" else "Select All", Icons.Default.SelectAll) {
                                    onSelectBlocks(blocksState.map { it.id }.toSet())
                                }
                                canvasItem(if (isRu) "Создать пустой пазл" else "Create Blank Puzzle", Icons.Default.AddBox) {
                                    onOpenCreateBlankPuzzle()
                                }
                                canvasItem(if (isRu) "Настройки рабочего поля" else "Canvas Settings", Icons.Default.Settings) {
                                    onOpenCanvasSettings()
                                }
                            }
                        }
                    }
                }
                ContextMenuTarget.None -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzleBlockInspector(
    projectId: String,
    block: BotBlock,
    botAccounts: List<ProjectBotAccount>,
    isRu: Boolean,
    onCommitUpdate: (BotBlock) -> Unit,
    onDisconnectAll: (BotBlock) -> Unit,
    onDeleteBlock: (BotBlock) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    requestedTab: Int? = null,
    onAdvanced: (() -> Unit)? = null,
    onToast: (String) -> Unit = {},
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.wrapContentHeight().then(if (LocalReduceMotion.current) Modifier else Modifier.animateContentSize()),
    ) {
        val reduceMotion = LocalReduceMotion.current
        var inspectorTab by rememberSaveable(block.id, requestedTab) { mutableIntStateOf(requestedTab ?: 0) }

        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    block.title.ifBlank { if (isRu) "Узел" else "Node" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onAdvanced != null) IconButton(onClick = onAdvanced) {
                    Icon(Icons.Default.Tune, if (isRu) "Дополнительные настройки" else "Advanced settings")
                }
                if (block.graphTargets().isNotEmpty()) {
                    IconButton(onClick = { onDisconnectAll(block) }) {
                        Icon(Icons.Default.LinkOff, if (isRu) "Отвязать" else "Unlink")
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, if (isRu) "Закрыть свойства" else "Close properties")
                }
            }
            val titles = if (isRu) listOf("Настройки", "Код", "Интерфейс", "Справка")
                else listOf("Settings", "Code", "Interface", "Help")
            PrimaryScrollableTabRow(
                selectedTabIndex = inspectorTab,
                edgePadding = 0.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                titles.forEachIndexed { index, title ->
                    Tab(
                        selected = inspectorTab == index,
                        onClick = { inspectorTab = index },
                        text = { Text(title, maxLines = 1, softWrap = false) },
                    )
                }
            }
            AnimatedContent(
                targetState = inspectorTab,
                transitionSpec = { materialPageTransition(reduceMotion).using(null) },
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                label = "Inspector tab",
            ) { tab ->
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (tab) {
                        0 -> {
                            // Статус пазла (можно отключить без удаления)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isRu) "Пазл активен" else "Node Enabled", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Switch(
                                    checked = block.statusOverride != PuzzleNodeStatus.DISABLED,
                                    onCheckedChange = { enabled ->
                                        onCommitUpdate(block.copy(statusOverride = if (enabled) null else PuzzleNodeStatus.DISABLED))
                                    }
                                )
                            }

                            TriggerPicker(block.triggerType, isRu) { onCommitUpdate(block.copy(triggerType = it)) }

                            when (block.triggerType) {
                                TriggerType.COMMAND -> OutlinedTextField(
                                    value = block.command,
                                    onValueChange = { onCommitUpdate(block.copy(command = it)) },
                                    label = { Text(if (isRu) "Команда (/start)" else "Command", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TriggerType.CALLBACK_QUERY -> OutlinedTextField(
                                    value = block.callbackDataTrigger,
                                    onValueChange = { onCommitUpdate(block.copy(callbackDataTrigger = it)) },
                                    label = { Text("callback_data", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                else -> OutlinedTextField(
                                    value = block.textPattern,
                                    onValueChange = { onCommitUpdate(block.copy(textPattern = it)) },
                                    label = { Text(if (isRu) "Текст / Regex" else "Text / Regex", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            OutlinedTextField(
                                value = block.messageText,
                                onValueChange = { onCommitUpdate(block.copy(messageText = it)) },
                                label = { Text(if (isRu) "Ответ бота" else "Bot Reply", fontSize = 11.sp) },
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Вложения медиа из устройства (относительные пути внутри проекта)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isRu) "Медиа-вложения (${block.attachments.size})" else "Media (${block.attachments.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                val pickMedia = rememberMediaPicker(projectId) { result ->
                                    result.onSuccess { item ->
                                        onCommitUpdate(block.copy(mediaType = item.mediaType, mediaSource = item.relativePath,
                                            attachments = block.attachments + item))
                                        onToast(if (isRu) "Файл добавлен — ${item.displayName}" else "Media attached")
                                    }.onFailure { onToast(it.message.orEmpty()) }
                                }
                                FilledTonalButton(
                                    onClick = pickMedia,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isRu) "Добавить медиа" else "Add Media", fontSize = 11.sp)
                                }
                            }

                            block.attachments.forEachIndexed { aIdx, att ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(
                                                when (att.mediaType) {
                                                    MediaType.PHOTO, MediaType.ANIMATION -> Icons.Default.Photo
                                                    MediaType.VIDEO, MediaType.VIDEO_NOTE -> Icons.Default.Videocam
                                                    MediaType.AUDIO, MediaType.VOICE -> Icons.Default.Mic
                                                    else -> Icons.Default.Description
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(att.displayName, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            IconButton(
                                                onClick = {
                                                    onCommitUpdate(block.copy(attachments = block.attachments.filterIndexed { i, _ -> i != aIdx }))
                                                },
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        OutlinedTextField(
                                            value = att.caption,
                                            onValueChange = { nextCap ->
                                                val updatedAtts = block.attachments.mapIndexed { i, item -> if (i == aIdx) item.copy(caption = nextCap) else item }
                                                onCommitUpdate(block.copy(attachments = updatedAtts))
                                            },
                                            label = { Text(if (isRu) "Подпись к файлу" else "Caption", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            if (botAccounts.size >= 2) {
                                Text(if (isRu) "Бот-исполнитель" else "Target Bot", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    botAccounts.forEach { acc ->
                                        FilterChip(
                                            selected = block.targetBotId == acc.id,
                                            onClick = { onCommitUpdate(block.copy(targetBotId = acc.id)) },
                                            label = { Text(acc.name.ifBlank { acc.roleLabel }, fontSize = 10.5.sp) },
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Вкладка КОД: поиск, нумерация строк, проверка синтаксиса, история версий
                            var codeSearch by remember { mutableStateOf("") }
                            var codeDraft by remember(block.id, block.customCodeSnippet) { mutableStateOf(block.customCodeSnippet) }
                            val syntaxIssues = remember(codeDraft) { PuzzleCode.checkPythonSyntax(codeDraft) }

                            OutlinedTextField(
                                value = codeSearch,
                                onValueChange = { codeSearch = it },
                                placeholder = { Text(if (isRu) "Поиск по коду..." else "Search code...", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            val lineCount = max(1, codeDraft.lines().size)
                            val lineNumbersText = (1..lineCount).joinToString("\n") { it.toString() }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = lineNumbersText,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 8.dp, top = 12.dp)
                                    )
                                    OutlinedTextField(
                                        value = codeDraft,
                                        onValueChange = { nextCode ->
                                            codeDraft = nextCode
                                            onCommitUpdate(
                                                block.copy(
                                                    actionKind = if (nextCode.isNotBlank()) BlockActionKind.CUSTOM_CODE else block.actionKind,
                                                    customCodeSnippet = nextCode
                                                )
                                            )
                                        },
                                        textStyle = LocalTextStyle.current.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        minLines = 6,
                                        maxLines = 12,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (syntaxIssues.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        syntaxIssues.forEach { issue ->
                                            Text(issue, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                    }
                                }
                            } else if (codeDraft.isNotBlank()) {
                                Text(
                                    if (isRu) "Синтаксис и изоляция песочницы в порядке" else "Syntax & sandbox checks passed",
                                    fontSize = 10.5.sp,
                                    color = com.bot.telegram.constructor.ui.theme.botStatusSuccess()
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                OutlinedButton(
                                    onClick = {
                                        val nextHist = (block.codeHistory + codeDraft).distinct().takeLast(10)
                                        onCommitUpdate(block.copy(codeHistory = nextHist, version = block.version + 1))
                                        onToast(if (isRu) "Версия кода сохранена" else "Code snapshot saved")
                                    },
                                ) {
                                    Text(if (isRu) "Сохранить версию" else "Snapshot", fontSize = 11.sp)
                                }
                                if (block.codeHistory.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            val prev = block.codeHistory.last()
                                            codeDraft = prev
                                            onCommitUpdate(block.copy(customCodeSnippet = prev, codeHistory = block.codeHistory.dropLast(1)))
                                        }
                                    ) {
                                        Text(if (isRu) "Откатить" else "Restore", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Вкладка ИНТЕРФЕЙС: заголовок, описание, цвет, собственные поля
                            OutlinedTextField(
                                value = block.title,
                                onValueChange = { onCommitUpdate(block.copy(title = it)) },
                                label = { Text(if (isRu) "Название пазла" else "Puzzle Title", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = block.helpSummary,
                                onValueChange = { onCommitUpdate(block.copy(helpSummary = it)) },
                                label = { Text(if (isRu) "Описание" else "Description", fontSize = 11.sp) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(if (isRu) "Цвет карточки" else "Card Color", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            PuzzleSwatches(isRu, block.accentColorHex) { hex -> onCommitUpdate(block.copy(accentColorHex = hex)) }

                            var newKey by remember { mutableStateOf("") }
                            var newVal by remember { mutableStateOf("") }
                            Text(if (isRu) "Собственные поля" else "Custom Fields", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = newKey, onValueChange = { newKey = it }, label = { Text("Key", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = newVal, onValueChange = { newVal = it }, label = { Text("Val", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        if (newKey.isNotBlank()) {
                                            onCommitUpdate(block.copy(customFields = block.customFields + (newKey.trim() to newVal)))
                                            newKey = ""
                                            newVal = ""
                                        }
                                    }
                                ) { Icon(Icons.Default.Add, contentDescription = if (isRu) "Приблизить" else "Zoom in") }
                            }
                            block.customFields.forEach { (k, v) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("$k: $v", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    IconButton(onClick = { onCommitUpdate(block.copy(customFields = block.customFields - k)) }, modifier = Modifier.size(22.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }

                        3 -> {
                            val docCard = remember(block.id, block.title, block.actionKind, block.triggerType, block.messageText, block.conditionVar, block.waitForUserInput, isRu) {
                                BotBridgerNodeRegistry.describeBlock(block, isRu)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("NODE: ${docCard.title}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    Text("${docCard.nodeType} • ${if (isRu) docCard.categoryRu else docCard.categoryEn}", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                    Text(if (isRu) "НАЗНАЧЕНИЕ:" else "PURPOSE:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text(docCard.purpose, fontSize = 11.sp)
                                    Text(if (isRu) "ВХОДЫ:" else "INPUTS:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    docCard.inputs.forEach { Text("• $it", fontSize = 10.5.sp) }
                                    Text(if (isRu) "ВЫХОДЫ:" else "OUTPUTS:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    docCard.outputs.forEach { Text("• $it", fontSize = 10.5.sp) }
                                    Text(if (isRu) "НАСТРОЙКИ:" else "SETTINGS:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    docCard.settings.forEach { Text("• $it", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace) }
                                    Text(if (isRu) "ПРИМЕР:" else "EXAMPLE:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text(docCard.example, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (isRu) "ВОЗМОЖНЫЕ ОШИБКИ:" else "POSSIBLE ERRORS:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    docCard.possibleErrors.forEach { Text("• $it", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
