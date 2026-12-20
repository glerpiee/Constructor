package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.ui.components.motion.ExpandableSection
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import androidx.compose.animation.AnimatedContent
import com.bot.telegram.constructor.ui.components.materialPageTransition
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import androidx.compose.ui.layout.onPlaced
import com.bot.telegram.constructor.ui.components.motion.ContainerTransform
import com.bot.telegram.constructor.ui.components.motion.LocalTransformOrigin
import com.bot.telegram.constructor.ui.components.motion.TransformSource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.bot.telegram.constructor.bridger.BotBridgerDebugger
import com.bot.telegram.constructor.bridger.BotBridgerGraphCodec
import com.bot.telegram.constructor.bridger.BridgerExecutionTrace
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.plugins.BotPluginEngine
import com.bot.telegram.constructor.plugins.BotPuzzleCatalog
import com.bot.telegram.constructor.ui.theme.*
import com.bot.telegram.constructor.platform.newId
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.components.tokens.BotSize
import com.bot.telegram.constructor.ui.components.tokens.BotSpace
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartBuilderWorkspace(
    inputProject: BotProject,
    plugins: List<PluginDefinition>,
    isRu: Boolean,
    onUpdateProject: (BotProject) -> Unit,
    onOpenCodeEditor: () -> Unit,
    onAssistant: (Boolean) -> Unit,
    assistantVisible: Boolean,
    running: Boolean,
    terminal: @Composable (dismiss: () -> Unit) -> Unit,
    onCameraChanged: (String, Float, Float, Float, Float) -> Unit,
    systemBack: @Composable (action: () -> Unit) -> Unit,
    onRunBot: (BotProject) -> Unit,
    onExportBlockAsPlugin: (BotBlock) -> Unit,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    onOverlayChanged: (Boolean) -> Unit = {},
    openSimulatorInitially: Boolean = false,
    starting: Boolean = false,
) {
    val canvasDensity = androidx.compose.ui.platform.LocalDensity.current.density
    val project = remember(inputProject, canvasDensity) { inputProject.onCanvas(canvasDensity) }
    val reduced = LocalReduceMotion.current
    var showBlockList by rememberSaveable(project.id) { mutableStateOf(false) }
    val botAccounts = remember(project.botAccounts, project.botToken, project.customFiles, project.blocks) {
        project.resolvedBotAccounts()
    }
    val accountIds = remember(botAccounts) { botAccounts.map { it.id } }
    var selectedBotId by rememberSaveable(project.id, accountIds) {
        mutableStateOf(accountIds.firstOrNull()?.takeIf { accountIds.size > 1 })
    }
    val visibleBlocks = remember(project.blocks, selectedBotId, accountIds) {
        project.blocksForAccount(selectedBotId, accountIds.firstOrNull())
    }
    val origin = LocalTransformOrigin.current
    var port by remember(project.id, selectedBotId) { mutableStateOf<Pair<BotBlock,Boolean>?>(null) }
    var paletteVisible by rememberSaveable(project.id) { mutableStateOf(true) }
    var showTerminal by rememberSaveable(project.id) { mutableStateOf(false) }
    var issueId by rememberSaveable(project.id, selectedBotId) { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable(project.id) { mutableStateOf<String?>(null) }
    val editingBlock = project.blocks.firstOrNull { it.id == editingId }
    var showTokenConnectDialog by remember { mutableStateOf(false) }
    var showSandboxSimulator by remember(project.id) { mutableStateOf(openSimulatorInitially) }
    var showCreatorPath by remember { mutableStateOf(false) }

    var selectedBlockIds by remember(project.id) { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardBlocks by remember { mutableStateOf<List<BotBlock>>(emptyList()) }
    var isMultiSelectMode by remember { mutableStateOf(false) }
    var isSpacePanHeld by remember { mutableStateOf(false) }
    var marqueeContainMode by remember { mutableStateOf(false) }
    var activeSimBlockIds by remember(project.id) { mutableStateOf<Set<String>>(emptySet()) }
    var customMacroGroups by remember { mutableStateOf<List<PuzzleMacroGroup>>(emptyList()) }
    var isDraggingOnCanvas by remember { mutableStateOf(false) }
    var showMobileCatalogDrawer by rememberSaveable(project.id) { mutableStateOf(false) }
    var inspectingId by rememberSaveable(project.id, selectedBotId) { mutableStateOf<String?>(null) }

    var showCustomPuzzleDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showHotkeyDialog by remember { mutableStateOf(false) }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showBridgerDebugger by remember { mutableStateOf(false) }
    var showUniversalImport by remember { mutableStateOf(false) }
    var requestedInspectorTab by remember { mutableStateOf<Int?>(null) }

    var catalogDragTitle by remember { mutableStateOf<String?>(null) }
    var catalogDragFactory by remember { mutableStateOf<(() -> BotBlock)?>(null) }
    var catalogDragScreenPos by remember { mutableStateOf(Offset.Zero) }
    var canvasBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    var undoStack by remember(project.id) { mutableStateOf<List<List<BotBlock>>>(emptyList()) }
    var redoStack by remember(project.id) { mutableStateOf<List<List<BotBlock>>>(emptyList()) }

    val cameraCtrl = remember(project.id, canvasDensity) {
        CameraController(project.cameraOffsetX, project.cameraOffsetY, project.cameraZoom)
    }

    val saveCamera by rememberUpdatedState(onCameraChanged)
    LaunchedEffect(cameraCtrl) {
        snapshotFlow { Triple(cameraCtrl.offsetX, cameraCtrl.offsetY, cameraCtrl.zoom) }
            .collectLatest { (x, y, zoom) ->
                kotlinx.coroutines.delay(400L)
                saveCamera(project.id, x, y, zoom, canvasDensity)
            }
    }

    val validationErrors by produceState(emptyMap<String, String>(), visibleBlocks, isRu) {
        value = withContext(Dispatchers.Default) { validatePuzzleGraph(visibleBlocks, isRu) }
    }
    fun showIssue(id: String) {
        val node = visibleBlocks.find { it.id == id } ?: return
        inspectingId = id
        issueId = id
        selectedBlockIds = setOf(id)
        val bounds = canvasBoundsInRoot ?: return
        val z = cameraCtrl.zoom.coerceIn(0.65f, 1.3f)
        cameraCtrl.setCamera(
            bounds.width / 2 - (node.posX + 120f * canvasDensity) * z,
            bounds.height / 2 - (node.posY + 78f * canvasDensity) * z,
            z,
        )
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }

    LaunchedEffect(showTerminal, editingBlock, showTokenConnectDialog, showSandboxSimulator, showCreatorPath, showCustomPuzzleDialog, showCategoriesDialog, showHotkeyDialog, showProjectDialog, showBridgerDebugger, showUniversalImport) {
        onOverlayChanged(showTerminal || editingBlock != null || showTokenConnectDialog || showSandboxSimulator || showCreatorPath || showCustomPuzzleDialog || showCategoriesDialog || showHotkeyDialog || showProjectDialog || showBridgerDebugger || showUniversalImport)
    }

    if (showSandboxSimulator) systemBack {
        showSandboxSimulator = false
        activeSimBlockIds = emptySet()
    }

    fun commitBlocks(next: List<BotBlock>, saveUndo: Boolean = true) {
        if (next == project.blocks) return
        if (saveUndo) {
            undoStack = (undoStack + listOf(project.blocks)).takeLast(30)
            redoStack = emptyList()
        }
        val indexed = next.mapIndexed { idx, b -> b.copy(orderIndex = idx) }
        onUpdateProject(project.copy(blocks = indexed, commands = project.commandsFor(indexed)))
    }

    fun addBlockFromTemplate(tpl: () -> BotBlock, targetBotId: String? = null, worldPos: Offset? = null) {
        val zoom = cameraCtrl.zoom
        val spawnX = worldPos?.x ?: (((-cameraCtrl.offsetX + 240f) / zoom) + (project.blocks.size % 3) * 32f)
        val spawnY = worldPos?.y ?: (((-cameraCtrl.offsetY + 140f) / zoom) + (project.blocks.size % 3) * 32f)
        val snapped = gridDelta(Offset.Zero, Offset(spawnX, spawnY), 26f * canvasDensity)
        val created = tpl().copy(
            id = newId(),
            orderIndex = project.blocks.size,
            targetBotId = targetBotId,
            posX = snapped.x,
            posY = snapped.y
        )
        commitBlocks(project.blocks + created)
        selectedBlockIds = setOf(created.id)
        onToast(if (isRu) "Добавлен пазл: ${created.title}" else "Added puzzle: ${created.title}")
    }

    fun deleteBlocksConfirmed(delIds: Set<String>) {
        if (delIds.isEmpty()) return
        commitBlocks(
            project.blocks.filterNot { it.id in delIds }.map {
                it.copy(
                    yesTargetId = if (it.yesTargetId in delIds) null else it.yesTargetId,
                    noTargetId = if (it.noTargetId in delIds) null else it.noTargetId,
                    nextBlockId = if (it.nextBlockId in delIds) null else it.nextBlockId,
                    alternateBlockId = it.alternateBlockId?.takeUnless { it in delIds },
                    inlineButtons = it.inlineButtons.map { row -> row.filterNot { button -> button.targetBlockId in delIds } }.filter { row -> row.isNotEmpty() },
                    customConnections = it.customConnections.filterValues { tid -> tid !in delIds }
                )
            }
        )
        selectedBlockIds = selectedBlockIds - delIds
    }

    fun cloneSelection(source: List<BotBlock>, offsetX: Float, offsetY: Float, appendCopySuffix: Boolean): List<BotBlock> {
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
                alternateBlockId = b.alternateBlockId?.let { idMap[it] ?: it.takeUnless { value -> project.blocks.any { node -> node.id == value } } },
                inlineButtons = b.inlineButtons.map { row -> row.map { button ->
                    button.copy(targetBlockId = idMap[button.targetBlockId] ?: button.targetBlockId)
                } },
                customConnections = b.customConnections.mapNotNull { (k, v) -> idMap[v]?.let { k to it } }.toMap()
            )
        }
    }

    fun duplicateSelectedBlocks() {
        val chosen = project.blocks.filter { it.id in selectedBlockIds }
        if (chosen.isEmpty()) return
        val clones = cloneSelection(chosen, 48f, 48f, appendCopySuffix = true)
        commitBlocks(project.blocks + clones)
        selectedBlockIds = clones.map { it.id }.toSet()
    }

    fun pasteBlocksAt(worldPos: Offset?) {
        if (clipboardBlocks.isEmpty()) return
        val minX = clipboardBlocks.minOf { if (it.posX.isNaN()) 80f else it.posX }
        val minY = clipboardBlocks.minOf { if (it.posY.isNaN()) 80f else it.posY }
        val targetX = worldPos?.x ?: ((-cameraCtrl.offsetX + 260f) / cameraCtrl.zoom)
        val targetY = worldPos?.y ?: ((-cameraCtrl.offsetY + 160f) / cameraCtrl.zoom)
        val snapped = gridDelta(Offset.Zero, Offset(targetX, targetY), 26f * canvasDensity)
        val pasted = cloneSelection(clipboardBlocks, snapped.x - minX, snapped.y - minY, appendCopySuffix = false)
        commitBlocks(project.blocks + pasted)
        selectedBlockIds = pasted.map { it.id }.toSet()
    }

    val pluginGroups = remember(plugins) {
        BotPluginEngine.distinctCatalog(plugins).filter { it.isEnabled }.mapNotNull { plugin ->
            val items = if (plugin.blockTemplates.isNotEmpty()) plugin.blockTemplates else BotPluginEngine.getActivePluginBlocks(listOf(plugin))
            if (items.isEmpty()) null else PuzzleMacroGroup("plugin-" + plugin.id, plugin.name, items)
        }
    }
    fun addGroup(group: PuzzleMacroGroup, botId: String?) {
        val graph = try { project.insertGroup(group.blocks, botId, canvasDensity) }
        catch (error: IllegalArgumentException) { onToast(error.message.orEmpty()); return }
        commitBlocks(graph)
        selectedBlockIds = emptySet()
        cameraCtrl.fitRequested = true
        showMobileCatalogDrawer = false
        val cmd = graph.drop(project.blocks.size).firstOrNull { it.triggerType == TriggerType.COMMAND }?.command
        onToast(group.name + (cmd?.let { "  ·  /" + it } ?: ""))
    }

    DisableSelection {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { keyEvent ->
                    if (assistantVisible || showTerminal || showSandboxSimulator) return@onKeyEvent false
                    if (keyEvent.key == Key.Spacebar) {
                        isSpacePanHeld = keyEvent.type == KeyEventType.KeyDown
                        return@onKeyEvent false
                    }
                    if (keyEvent.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val mod = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                    val shift = keyEvent.isShiftPressed
                    when {
                        mod && shift && keyEvent.key == Key.Z -> {
                            if (redoStack.isNotEmpty()) {
                                val nxt = redoStack.last()
                                redoStack = redoStack.dropLast(1)
                                undoStack = undoStack + listOf(project.blocks)
                                onUpdateProject(project.copy(blocks = nxt, commands = project.commandsFor(nxt)))
                            }
                            true
                        }
                        mod && (keyEvent.key == Key.Z) -> {
                            if (undoStack.isNotEmpty()) {
                                val prev = undoStack.last()
                                undoStack = undoStack.dropLast(1)
                                redoStack = redoStack + listOf(project.blocks)
                                onUpdateProject(project.copy(blocks = prev, commands = project.commandsFor(prev)))
                            }
                            true
                        }
                        mod && keyEvent.key == Key.Y -> {
                            if (redoStack.isNotEmpty()) {
                                val nxt = redoStack.last()
                                redoStack = redoStack.dropLast(1)
                                undoStack = undoStack + listOf(project.blocks)
                                onUpdateProject(project.copy(blocks = nxt, commands = project.commandsFor(nxt)))
                            }
                            true
                        }
                        mod && keyEvent.key == Key.C -> {
                            clipboardBlocks = project.blocks.filter { it.id in selectedBlockIds }
                            if (clipboardBlocks.isNotEmpty()) onToast(if (isRu) "Скопировано: ${clipboardBlocks.size}" else "Copied")
                            true
                        }
                        mod && keyEvent.key == Key.X -> {
                            clipboardBlocks = project.blocks.filter { it.id in selectedBlockIds }
                            deleteBlocksConfirmed(selectedBlockIds)
                            true
                        }
                        mod && keyEvent.key == Key.V -> {
                            pasteBlocksAt(null)
                            true
                        }
                        mod && shift && keyEvent.key == Key.A -> {
                            selectedBlockIds = emptySet()
                            true
                        }
                        mod && keyEvent.key == Key.A -> {
                            selectedBlockIds = visibleBlocks.map { it.id }.toSet()
                            true
                        }
                        mod && keyEvent.key == Key.D -> {
                            duplicateSelectedBlocks()
                            true
                        }
                        mod && shift && keyEvent.key == Key.G -> {
                            commitBlocks(project.blocks.map { if (it.id in selectedBlockIds) it.copy(groupId = null) else it })
                            true
                        }
                        mod && keyEvent.key == Key.G -> {
                            if (selectedBlockIds.size >= 2) {
                                val gid = "grp_${newId().take(6)}"
                                commitBlocks(project.blocks.map { if (it.id in selectedBlockIds) it.copy(groupId = gid) else it })
                                onToast(if (isRu) "Группа создана" else "Grouped")
                            }
                            true
                        }
                        mod && keyEvent.key == Key.S -> {
                            onUpdateProject(project)
                            onToast(if (isRu) "Проект сохранён" else "Project saved")
                            true
                        }
                        keyEvent.key == Key.Escape -> {
                            selectedBlockIds = emptySet()
                            catalogDragFactory = null
                            catalogDragTitle = null
                            true
                        }
                        keyEvent.key == Key.DirectionLeft -> {
                            cameraCtrl.panBy(60f, 0f)
                            true
                        }
                        keyEvent.key == Key.DirectionRight -> {
                            cameraCtrl.panBy(-60f, 0f)
                            true
                        }
                        keyEvent.key == Key.DirectionUp -> {
                            cameraCtrl.panBy(0f, 60f)
                            true
                        }
                        keyEvent.key == Key.DirectionDown -> {
                            cameraCtrl.panBy(0f, -60f)
                            true
                        }
                        keyEvent.key == Key.Equals || keyEvent.key == Key.NumPadAdd -> {
                            cameraCtrl.zoomAt(1.1f, Offset(400f, 300f))
                            true
                        }
                        keyEvent.key == Key.Minus || keyEvent.key == Key.NumPadSubtract -> {
                            cameraCtrl.zoomAt(0.9f, Offset(400f, 300f))
                            true
                        }
                        else -> false
                    }
                }
        ) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                val compactHeader = com.bot.telegram.constructor.ui.theme.LocalCompactWindow.current
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        val backLabel = if (isRu) "Назад" else "Back"
                        BotTooltip(backLabel) {
                            IconButton(onClick = onBack, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, backLabel)
                            }
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compactHeader) 6.dp else 10.dp)) {
                            com.bot.telegram.constructor.ui.components.BotLogo(Modifier.size(24.dp, 19.dp))
                            Column(Modifier.weight(1f)) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!compactHeader) Text(project.language.title + "  ·  " + getPuzzleCountText(visibleBlocks.size, isRu),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    },
                    actions = {
                        val runDesc = when {
                            starting -> if (isRu) "Запуск" else "Starting"
                            running -> if (isRu) "Остановить" else "Stop"
                            else -> if (isRu) "Запустить" else "Run"
                        }
                        BotTooltip(runDesc) {
                            com.bot.telegram.constructor.ui.components.controls.BotRunButton(
                                running, { onRunBot(project) }, runDesc,
                                modifier = Modifier.padding(horizontal = 6.dp),
                                starting = starting, enabled = !starting, size = 54.dp
                            )
                        }
                        Button(
                            onClick = onOpenCodeEditor,
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                            contentPadding = if (compactHeader) PaddingValues(horizontal = 14.dp) else ButtonDefaults.ContentPadding,
                        ) {
                            if (!compactHeader) {
                                Icon(Icons.Default.Code, null, Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            }
                            Text(if (isRu) "Код" else "Code")
                        }
                        BotActionMenu(if (isRu) "Инструменты" else "Tools", Modifier.padding(end = if (compactHeader) 0.dp else 10.dp)) { close ->
                            BotActionMenuItem(if (isRu) "Токены и VPS" else "Tokens and VPS", Icons.Default.Dns) { close(); showTokenConnectDialog = true }
                            BotActionMenuItem(if (isRu) "Проверить сборку с ИИ" else "Review build with AI", Icons.Default.Build) { close(); showSandboxSimulator = false; activeSimBlockIds = emptySet(); onAssistant(true) }
                            BotActionMenuItem(if (isRu) "Файлы проекта" else "Project files", Icons.Default.Folder) { close(); showProjectDialog = true }
                            BotActionMenuItem(if (isRu) "Клавиши и холст" else "Shortcuts and canvas", Icons.Default.Keyboard) { close(); showHotkeyDialog = true }
                            BotActionMenuItem(if (isRu) "Отладчик" else "Debugger", Icons.Default.BugReport) { close(); showBridgerDebugger = true }
                            BotActionMenuItem(if (isRu) "Импорт UPM" else "Import UPM", Icons.Default.UploadFile) { close(); showUniversalImport = true }
                            BotActionMenuItem(if (isRu) "Руководство" else "Guide", Icons.Default.Route) { close(); showCreatorPath = true }
                        }
                    }
                )
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    val wide = maxWidth >= 816.dp
                    val tools: @Composable () -> Unit = {
                        BotSegmentedControl(
                            items = if (isRu) listOf("Нейросеть", "Симулятор") else listOf("AI assistant", "Simulator"),
                            selectedIndex = when {
                                assistantVisible -> 0
                                showSandboxSimulator -> 1
                                else -> -1
                            },
                            onSelect = { index ->
                                if (index == 1) {
                                    showSandboxSimulator = !showSandboxSimulator
                                    if (!showSandboxSimulator) activeSimBlockIds = emptySet()
                                } else {
                                    showSandboxSimulator = false
                                    activeSimBlockIds = emptySet()
                                    onAssistant(false)
                                }
                            },
                            itemHorizontalPadding = 2.dp,
                            modifier = Modifier.widthIn(max = 414.dp).fillMaxWidth(),
                        )
                    }
                    val actions: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val termLabel = if (isRu) "Терминал" else "Terminal"
                            BotTooltip(termLabel) {
                                IconButton(onClick = { showTerminal = true }, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                                    Icon(Icons.Default.Terminal, termLabel)
                                }
                            }
                            if (wide) {
                                val catLabel = if (isRu) "Каталог узлов" else "Node catalog"
                                BotTooltip(catLabel) {
                                    IconToggleButton(
                                        checked = paletteVisible,
                                        enabled = !showBlockList,
                                        onCheckedChange = { paletteVisible = it },
                                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ViewSidebar, catLabel)
                                    }
                                }
                            }
                            FilterChip(
                                selected = !showBlockList, onClick = { showBlockList = false },
                                label = { Text(if (isRu) "Граф" else "Graph") },
                            )
                            FilterChip(
                                selected = showBlockList, onClick = { showBlockList = true },
                                label = { Text(if (isRu) "Список" else "List") },
                            )
                            BotTooltip(if (isRu) "Отменить (Ctrl+Z)" else "Undo (Ctrl+Z)") {
                                IconButton(
                                    onClick = {
                                        if (undoStack.isNotEmpty()) {
                                            val prev = undoStack.last()
                                            undoStack = undoStack.dropLast(1)
                                            redoStack = redoStack + listOf(project.blocks)
                                            onUpdateProject(project.copy(blocks = prev, commands = project.commandsFor(prev)))
                                        }
                                    },
                                    enabled = undoStack.isNotEmpty(),
                                    modifier = Modifier.size(40.dp).pointerHoverIcon(if (undoStack.isNotEmpty()) PointerIcon.Hand else PointerIcon.Default)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
                                }
                            }
                            BotTooltip(if (isRu) "Повторить (Ctrl+Shift+Z)" else "Redo (Ctrl+Shift+Z)") {
                                IconButton(
                                    onClick = {
                                        if (redoStack.isNotEmpty()) {
                                            val nxt = redoStack.last()
                                            redoStack = redoStack.dropLast(1)
                                            undoStack = undoStack + listOf(project.blocks)
                                            onUpdateProject(project.copy(blocks = nxt, commands = project.commandsFor(nxt)))
                                        }
                                    },
                                    enabled = redoStack.isNotEmpty(),
                                    modifier = Modifier.size(40.dp).pointerHoverIcon(if (redoStack.isNotEmpty()) PointerIcon.Hand else PointerIcon.Default)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
                                }
                            }
                    FilterChip(
                        selected = isMultiSelectMode,
                        onClick = { isMultiSelectMode = !isMultiSelectMode },
                        leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text(if (isRu) "Группа" else "Multi", fontSize = 13.sp) },
                        modifier = Modifier.heightIn(min = 40.dp)
                    )

                    if (visibleBlocks.size > 1) {
                        StudioIconButton({
                            val arranged = layoutGraph(visibleBlocks, canvasDensity, rearrange = true).associateBy { it.id }
                            commitBlocks(project.blocks.map { arranged[it.id] ?: it })
                            cameraCtrl.fitRequested = true
                        }, Icons.Default.AccountTree, enabled = !showBlockList, size = 40.dp, contentDescription = if (isRu) "Упорядочить граф" else "Arrange graph")
                    }
                    if (selectedBlockIds.size >= 2) {
                        FilledTonalButton(
                            onClick = {
                                val chosen = project.blocks.filter { it.id in selectedBlockIds }
                                if (chosen.size >= 2) {
                                    val macro = PuzzleMacroGroup(
                                        id = "macro_${newId().take(6)}",
                                        name = if (isRu) "Макрос (${chosen.size})" else "Macro (${chosen.size})",
                                        blocks = chosen
                                    )
                                    customMacroGroups = customMacroGroups + macro
                                    onToast(if (isRu) "Создан свой пазл-макрос из ${chosen.size} блоков!" else "Created custom macro!")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Icon(Icons.Default.LibraryAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRu) "В макрос" else "Save Macro", fontSize = 11.sp)
                        }
                    }

                    if (validationErrors.isNotEmpty()) {
                        AssistChip(
                            onClick = { validationErrors.keys.firstOrNull()?.let(::showIssue) },
                            leadingIcon = { Icon(Icons.Default.WarningAmber, null, Modifier.size(18.dp)) },
                            label = { Text((if (isRu) "Ошибки" else "Issues") + " · " + validationErrors.size) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                labelColor = MaterialTheme.colorScheme.onErrorContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        )
                    }
                    pluginGroups.filter { group -> plugins.any { it.isCustomImported && "plugin-" + it.id == group.id } }.forEach { group ->
                        AssistChip(
                            onClick = { addGroup(group, selectedBotId) },
                            leadingIcon = { Icon(Icons.Default.Extension, null, Modifier.size(18.dp)) },
                            label = { Text(group.name, maxLines = 1) },
                        )
                    }
                        }
                    }
                    if (wide) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(382.dp)) { tools() }
                            Spacer(Modifier.width(16.dp))
                            Box(Modifier.weight(1f)) { actions() }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            tools()
                            actions()
                        }
                    }
                }
                val issue = issueId?.let { validationErrors[it] }
                if (issue != null) {
                    val ids = validationErrors.keys.toList()
                    val current = ids.indexOf(issueId)
                    val title = visibleBlocks.firstOrNull { it.id == issueId }?.title.orEmpty()
                    GraphIssueCard(title, issue, current, ids.size, isRu,
                        onNext = { showIssue(ids[(current + 1) % ids.size]) }, onDismiss = { issueId = null },
                    )
                }
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val isWide = maxWidth >= 840.dp
            val compact = com.bot.telegram.constructor.ui.theme.LocalCompactWindow.current
            val narrowPanels = maxWidth < 1060.dp
            val fitsEmptyPrompt = maxHeight > 258.dp


            val selectedBlock = remember(visibleBlocks, selectedBlockIds) {
                selectedBlockIds.singleOrNull()?.let { id -> visibleBlocks.find { it.id == id } }
            }

            val closeInspector: () -> Unit = {
                inspectingId = null
                requestedInspectorTab = null
                selectedBlockIds = emptySet()
            }
            val inspector: @Composable (BotBlock) -> Unit = { node ->
                PuzzleBlockInspector(
                    projectId = project.id, block = node, botAccounts = botAccounts,
                    isRu = isRu, requestedTab = requestedInspectorTab, onDismiss = closeInspector,
                    onCommitUpdate = { updated ->
                        commitBlocks(project.blocks.map { if (it.id == updated.id) updated else it })
                    },
                    onDisconnectAll = { block ->
                        commitBlocks(project.blocks.map {
                            if (it.id == block.id) it.copy(yesTargetId = null, noTargetId = null,
                                nextBlockId = null, customConnections = emptyMap()) else it
                        })
                    },
                    onDeleteBlock = { deleteBlocksConfirmed(setOf(it.id)) },
                    onToast = onToast,
                    onAdvanced = { inspectingId = null; editingId = node.id },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(modifier = Modifier.fillMaxSize()) {
                // Переключатель ботов в редакторе, если в проекте 2 и более ботов
                if (botAccounts.size >= 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isRu) "Бот:" else "Bot:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                            botAccounts.forEachIndexed { bIdx, acc ->
                            val cnt = project.blocks.count { it.targetBotId == acc.id || (it.targetBotId == null && bIdx == 0) }
                            FilterChip(
                                selected = selectedBotId == acc.id,
                                onClick = {
                                        if (selectedBotId != acc.id) {
                                            selectedBotId = acc.id
                                            selectedBlockIds = emptySet()
                                            activeSimBlockIds = emptySet()
                                            clipboardBlocks = emptyList()
                                            editingId = null
                                            requestedInspectorTab = null
                                            cameraCtrl.fitRequested = true
                                        }
                                    },
                                label = { Text("${acc.name.ifBlank { acc.roleLabel }} ($cnt)", fontSize = 11.5.sp) }
                            )
                        }
                    }
                }

                val palette: @Composable (Modifier) -> Unit = { panelModifier ->
                        PuzzlePalettePanel(
                            pluginGroups = pluginGroups,
                            favoriteIds = project.favoritePuzzleIds,
                            customMacros = customMacroGroups,
                            customTemplates = project.customPuzzleTemplates,
                            customCategories = project.customCategories,
                            isRu = isRu,
                            onToggleFavorite = { favId ->
                                val nextFavs = if (favId in project.favoritePuzzleIds) {
                                    project.favoritePuzzleIds - favId
                                } else {
                                    project.favoritePuzzleIds + favId
                                }
                                onUpdateProject(project.copy(favoritePuzzleIds = nextFavs))
                            },
                            onOpenCreateCustomPuzzle = { showMobileCatalogDrawer = false; showCustomPuzzleDialog = true },
                            onOpenCategoriesManager = { showMobileCatalogDrawer = false; showCategoriesDialog = true },
                            onStartDragFromCatalog = { title, factory, pos ->
                                catalogDragTitle = title
                                catalogDragFactory = factory
                                catalogDragScreenPos = pos
                            },
                            onMoveDragFromCatalog = { delta ->
                                catalogDragScreenPos += delta
                            },
                            onEndDragFromCatalog = {
                                val factory = catalogDragFactory
                                val bounds = canvasBoundsInRoot
                                if (factory != null && bounds != null && bounds.contains(catalogDragScreenPos)) {
                                    val zoom = cameraCtrl.zoom
                                    val wx = (catalogDragScreenPos.x - bounds.left - cameraCtrl.offsetX) / zoom - 120f
                                    val wy = (catalogDragScreenPos.y - bounds.top - cameraCtrl.offsetY) / zoom - 60f
                                    addBlockFromTemplate(factory, selectedBotId, Offset(wx, wy))
                                }
                                catalogDragTitle = null
                                catalogDragFactory = null
                            },
                            onAddMacro = { addGroup(it, selectedBotId) },
                            onAddPuzzle = { factory ->
                                addBlockFromTemplate(factory, selectedBotId)
                                showMobileCatalogDrawer = false
                            },
                            modifier = panelModifier,
                            allowDrag = !compact,
                        )
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    val catalogOpen = !showBlockList && if (isWide) paletteVisible else showMobileCatalogDrawer
                    val paletteWidth = if (narrowPanels) 248.dp else 276.dp
                    val inspectorWidth = if (narrowPanels) 308.dp else 356.dp
                    AnimatedContent(
                        targetState = showBlockList,
                        transitionSpec = { materialPageTransition(reduced).using(null) },
                        modifier = Modifier.fillMaxSize(),
                        label = "Editor view",
                    ) { listMode ->
                        if (listMode) {
                            val ordered by produceState(visibleBlocks, visibleBlocks) {
                                value = withContext(Dispatchers.Default) { topologicalSortPuzzles(visibleBlocks) }
                            }
                            Row(
                                modifier = Modifier.fillMaxSize().padding(end = if (!compact && selectedBlock != null) inspectorWidth else 0.dp).padding(BotSpace.m),
                                horizontalArrangement = Arrangement.spacedBy(BotSpace.m),
                            ) {
                                if (ordered.isEmpty()) {
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        Text(if (isRu) "В этом проекте пока нет блоков" else "No blocks in this project yet")
                                    }
                                } else {
                                    LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                                        itemsIndexed(ordered, key = { _, block -> block.id }, contentType = { _, _ -> "node" }) { index, block ->
                                            val selected = block.id in selectedBlockIds
                                            ListItem(
                                                headlineContent = { Text(block.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                leadingContent = { Text("${index + 1}", style = MaterialTheme.typography.labelLarge) },
                                                supportingContent = validationErrors[block.id]?.let { error ->
                                                    { Text(error, color = MaterialTheme.colorScheme.error) }
                                                },
                                                colors = ListItemDefaults.colors(containerColor = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else MaterialTheme.colorScheme.surface),
                                                modifier = Modifier.clickable {
                                                    selectedBlockIds = setOf(block.id)
                                                    inspectingId = block.id
                                                    requestedInspectorTab = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxSize().padding(start = if (isWide && paletteVisible) paletteWidth + 8.dp else 0.dp)) {
                                PuzzleFlowCanvas(
                                    blocks = visibleBlocks,
                                    botAccounts = botAccounts,
                                    selectedBlockIds = selectedBlockIds,
                                    activeSimBlockIds = activeSimBlockIds,
                                    validationErrors = validationErrors,
                                    cameraCtrl = cameraCtrl,
                                    isMultiSelectMode = isMultiSelectMode,
                                    isSpacePanHeld = isSpacePanHeld,
                                    marqueeContainMode = marqueeContainMode,
                                    onToggleMarqueeMode = { marqueeContainMode = !marqueeContainMode },
                                    isRu = isRu,
                                    onSelectBlocks = { ids ->
                                        requestedInspectorTab = null
                                        selectedBlockIds = ids
                                        if (inspectingId != ids.singleOrNull()) inspectingId = null
                                        issueId = ids.singleOrNull()?.takeIf { it in validationErrors }
                                    },
                                    onPortMenu = { node, negative, rect ->
                                        if (node.statusOverride == PuzzleNodeStatus.DISABLED) {
                                            onToast(if (isRu) "Сначала включите блок" else "Enable this block first")
                                        } else {
                                            origin.bounds = rect
                                            origin.active = "port"
                                            origin.color = androidx.compose.ui.graphics.Color.Unspecified
                                            port = node to negative
                                        }
                                    },
                                    onUpdateBlocks = { updatedVisible, commitUndo ->
                                        val updatedMap = updatedVisible.associateBy { it.id }
                                        val merged = project.blocks.map { updatedMap[it.id] ?: it }
                                        commitBlocks(merged, saveUndo = commitUndo)
                                    },
                                    onDraggingStateChange = { isDraggingOnCanvas = it },
                                    onDuplicateBlock = { blk ->
                                        val clones = cloneSelection(listOf(blk), 48f, 48f, appendCopySuffix = true)
                                        commitBlocks(project.blocks + clones)
                                        selectedBlockIds = clones.map { it.id }.toSet()
                                    },
                                    onDeleteBlock = { blk ->
                                        deleteBlocksConfirmed(setOf(blk.id))
                                    },
                                    onCopySelected = {
                                        clipboardBlocks = project.blocks.filter { it.id in selectedBlockIds }
                                        if (clipboardBlocks.isNotEmpty()) onToast(if (isRu) "Скопировано: ${clipboardBlocks.size}" else "Copied")
                                    },
                                    onCutSelected = {
                                        clipboardBlocks = project.blocks.filter { it.id in selectedBlockIds }
                                        deleteBlocksConfirmed(selectedBlockIds)
                                    },
                                    onPasteAtWorldPos = { worldPt -> pasteBlocksAt(worldPt) },
                                    hasClipboard = clipboardBlocks.isNotEmpty(),
                                    onDuplicateSelected = { duplicateSelectedBlocks() },
                                    onDeleteSelected = { deleteBlocksConfirmed(selectedBlockIds) },
                                    onOpenInspectorTab = { bid, tab ->
                                        selectedBlockIds = setOf(bid)
                                        inspectingId = bid
                                        requestedInspectorTab = tab
                                    },
                                    onOpenCreateBlankPuzzle = { showCustomPuzzleDialog = true },
                                    onOpenCanvasSettings = { showHotkeyDialog = true },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onPlaced { canvasBoundsInRoot = it.boundsInRoot() }
                                )

                                if (!isWide && visibleBlocks.isEmpty() && !isDraggingOnCanvas && !showMobileCatalogDrawer && fitsEmptyPrompt) {
                                    Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(if (isRu) "Начните с события" else "Start with an event",
                                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        OutlinedButton(onClick = {
                                            showMobileCatalogDrawer = true
                                        }) {
                                            Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (isRu) "Добавить блок" else "Add block")
                                        }
                                    }
                                }

                                // Мобильная панель действий выделения
                                if (!isWide && selectedBlockIds.isNotEmpty() && !isDraggingOnCanvas && !showMobileCatalogDrawer) {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(onClick = { selectedBlockIds = visibleBlocks.map { it.id }.toSet() }) {
                                                Text(if (isRu) "Всё" else "All", fontSize = 11.sp)
                                            }
                                            TextButton(onClick = {
                                                clipboardBlocks = project.blocks.filter { it.id in selectedBlockIds }
                                                if (clipboardBlocks.isNotEmpty()) onToast(if (isRu) "Скопировано: ${clipboardBlocks.size}" else "Copied")
                                            }) {
                                                Text(if (isRu) "Копировать" else "Copy", fontSize = 11.sp)
                                            }
                                            if (clipboardBlocks.isNotEmpty()) {
                                                TextButton(onClick = { pasteBlocksAt(null) }) {
                                                    Text(if (isRu) "Вставить" else "Paste", fontSize = 11.sp)
                                                }
                                            }
                                            TextButton(onClick = { duplicateSelectedBlocks() }) {
                                                Text(if (isRu) "Дубл." else "Dup", fontSize = 11.sp)
                                            }
                                            TextButton(onClick = { deleteBlocksConfirmed(selectedBlockIds) }) {
                                                Text(if (isRu) "Удалить" else "Delete", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                            }
                                            if (selectedBlockIds.size >= 2) {
                                                TextButton(onClick = {
                                                    val gid = "grp_${newId().take(6)}"
                                                    commitBlocks(project.blocks.map { if (it.id in selectedBlockIds) it.copy(groupId = gid) else it })
                                                }) {
                                                    Text(if (isRu) "Группа" else "Group", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (!isWide) TransformSource("library", MaterialTheme.colorScheme.primaryContainer,
                                    Modifier.align(Alignment.BottomEnd).padding(12.dp), { showMobileCatalogDrawer = true }) { m, click ->
                                    FloatingActionButton(onClick = click, modifier = m) {
                                        Icon(Icons.Default.Extension, if (isRu) "Узлы и пазлы" else "Nodes and puzzles")
                                    }
                                }
                            }
                        }
                    }
                    if (compact) {
                        if (catalogOpen) ContainerTransform({ showMobileCatalogDrawer = false }, back = systemBack) { close ->
                            Column {
                                TextButton(close) { Text(if (isRu) "Закрыть" else "Close") }
                                palette(Modifier.fillMaxWidth().weight(1f))
                            }
                        } else if (selectedBlock != null && selectedBlock.id == inspectingId) {
                            EditorPanelSheet(onDismiss = closeInspector) { inspector(selectedBlock) }
                        }
                    } else {
                        ExpandableSection(catalogOpen, Modifier.align(Alignment.TopStart)) {
                            palette(Modifier.width(paletteWidth).fillMaxHeight())
                        }
                        if (selectedBlock != null && (isWide || !catalogOpen)) {
                            Box(Modifier.align(Alignment.TopEnd).width(inspectorWidth).imePadding()) { inspector(selectedBlock) }
                        }
                    }
                }
            }
        }
    }

    port?.let { (from, negative) ->
        val linked = if (negative) from.noTargetId else from.yesTargetId ?: from.nextBlockId
        ContainerTransform({ port = null }, back = systemBack) { close ->
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(from.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    TextButton(close) { Text(if (isRu) "Закрыть" else "Close") }
                }
                if (linked != null) TextButton({
                    commitBlocks(splice(project.blocks, from.id, negative, null))
                    port = null
                }) { Text(if (isRu) "Удалить соединение" else "Disconnect") }
                Text(if (linked == null) (if (isRu) "Следующий блок" else "Next block")
                     else (if (isRu) "Вставить перед следующим блоком" else "Insert before next block"),
                     style = MaterialTheme.typography.titleMedium)
                val options = remember(project.language) {
                    BotPuzzleCatalog.allPuzzles.filter { item ->
                        item.tab != PuzzlePaletteTab.EVENTS &&
                            (project.language != BotLanguage.CPP || item.createBlock().resolvedActionKind() == BlockActionKind.STANDARD)
                    }
                }
                LazyColumn {
                    itemsIndexed(options, key = { _, item -> item.id }) { _, item ->
                        ListItem(headlineContent = { Text(if (isRu) item.titleRu else item.titleEn) },
                            supportingContent = { Text(if (isRu) item.helpSummaryRu else item.helpSummaryEn) },
                            modifier = Modifier.clickable {
                                val source = project.blocks.firstOrNull { it.id == from.id } ?: return@clickable
                                val x = from.posX + (if (negative) 312f else 0f) * canvasDensity
                                var y = from.posY + 208f * canvasDensity
                                while (visibleBlocks.any { kotlin.math.abs(it.posX - x) < 280 * canvasDensity &&
                                    kotlin.math.abs(it.posY - y) < 180 * canvasDensity }) y += 208f * canvasDensity
                                val node = item.createBlock().copy(id = newId(), targetBotId = source.targetBotId,
                                    posX = x, posY = y, command = "", triggerType = TriggerType.TEXT_EXACT, textPattern = "")
                                commitBlocks(splice(project.blocks, source.id, negative, node))
                                selectedBlockIds = setOf(node.id)
                                inspectingId = node.id
                                port = null
                            })
                    }
                }
            }
        }
    }

    editingBlock?.let { blk ->
        EditPuzzleBlockDialog(
            block = blk,
            siblings = project.blocks,
            botAccounts = botAccounts,
            isRu = isRu,
            onSave = { updated ->
                commitBlocks(project.blocks.map { if (it.id == updated.id) updated else it })
                editingId = null
            },
            onDismiss = { editingId = null }
        )
    }

    if (showTokenConnectDialog) {
        ConnectBotsDialog(
            project = project,
            isRu = isRu,
            onSaveAccounts = { updatedAccounts, vpsFiles ->
                val primaryToken = updatedAccounts.firstOrNull()?.botToken ?: ""
                val envLines = buildString {
                    appendLine("BOT_TOKEN=${primaryToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}")
                    updatedAccounts.forEachIndexed { idx, acc ->
                        appendLine("BOT${idx + 1}_TOKEN=${acc.botToken.ifBlank { "YOUR_BOT${idx + 1}_TOKEN_HERE" }}")
                    }
                }
                val nextFiles = project.customFiles.toMutableMap()
                nextFiles[".env"] = envLines
                nextFiles.putAll(vpsFiles)
                onUpdateProject(
                    project.copy(
                        botToken = primaryToken,
                        botAccounts = updatedAccounts,
                        customFiles = nextFiles
                    )
                )
                showTokenConnectDialog = false
                onToast(if (isRu) "Настройки токенов и VPS сохранены" else "Bot tokens & VPS config saved")
            },
            onDismiss = { showTokenConnectDialog = false }
        )
    }

    if (showSandboxSimulator) {
        InteractiveSandboxDialog(
            project = project,
            activeAccount = selectedBotId,
            isRu = isRu,
            onConnectTokenClick = { showTokenConnectDialog = true },
            onActiveBlocksChanged = { activeSimBlockIds = it },
            onDismiss = {
                showSandboxSimulator = false
                activeSimBlockIds = emptySet()
            }
        )
    }

    if (showTerminal) {
        EditorTerminalSheet(onDismiss = { showTerminal = false }, content = terminal)
    }

    if (showCreatorPath) {
        CreatorPathDialog(
            isRu = isRu,
            onSelectTemplateProject = { generated ->
                onUpdateProject(
                    generated.copy(
                        id = project.id,
                        botAccounts = generated.botAccounts ?: project.botAccounts
                    )
                )
                showCreatorPath = false
                showSandboxSimulator = true
                onToast(if (isRu) "Шаблон загружен и открыт в симуляторе!" else "Template loaded in Simulator!")
            },
            onDismiss = { showCreatorPath = false }
        )
    }

    if (showCustomPuzzleDialog) {
        CustomPuzzleCreatorDialog(
            categories = project.customCategories,
            isRu = isRu,
            onCreateTemplate = { tpl, placeNow ->
                val nextTemplates = project.customPuzzleTemplates + tpl
                if (placeNow) {
                    val created = BotBlock(
                        title = tpl.name,
                        helpSummary = tpl.description,
                        accentColorHex = tpl.colorHex,
                        customInputs = tpl.inputs,
                        customOutputs = tpl.outputs,
                        customFields = tpl.customFields,
                        customCodeSnippet = tpl.defaultCode,
                        actionKind = if (tpl.defaultCode.isNotBlank()) BlockActionKind.CUSTOM_CODE else BlockActionKind.STANDARD,
                        posX = 180f,
                        posY = 140f
                    )
                    onUpdateProject(
                        project.copy(
                            customPuzzleTemplates = nextTemplates,
                            blocks = project.blocks + created
                        )
                    )
                    selectedBlockIds = setOf(created.id)
                } else {
                    onUpdateProject(project.copy(customPuzzleTemplates = nextTemplates))
                }
                showCustomPuzzleDialog = false
            },
            onDismiss = { showCustomPuzzleDialog = false }
        )
    }

    if (showCategoriesDialog) {
        CustomCategoriesDialog(
            categories = project.customCategories,
            isRu = isRu,
            onUpdateCategories = { nextCats ->
                onUpdateProject(project.copy(customCategories = nextCats))
            },
            onDismiss = { showCategoriesDialog = false }
        )
    }

    if (showHotkeyDialog) {
        HotkeySettingsDialog(
            bindings = project.hotkeyBindings,
            isRu = isRu,
            onSaveBindings = { nextBinds ->
                onUpdateProject(project.copy(hotkeyBindings = nextBinds))
                onToast(if (isRu) "Горячие клавиши обновлены" else "Shortcuts updated")
            },
            onDismiss = { showHotkeyDialog = false }
        )
    }

    if (showProjectDialog) {
        ProjectManagementDialog(
            project = project,
            isRu = isRu,
            onUpdateProject = onUpdateProject,
            onToast = onToast,
            onDismiss = { showProjectDialog = false }
        )
    }

    if (showUniversalImport) {
        UniversalImportDialog(
            isRu = isRu,
            onImported = { bundle ->
                onUpdateProject(bundle)
                showUniversalImport = false
                onToast(
                    if (isRu) "Импортирован проект '${bundle.name}' (${bundle.customFiles.size} файлов)"
                    else "Imported '${bundle.name}'"
                )
            },
            onDismiss = { showUniversalImport = false }
        )
    }

    if (showBridgerDebugger) {
        var testInput by remember { mutableStateOf("/start") }
        var trace by remember { mutableStateOf<BridgerExecutionTrace?>(null) }
        var graphJsonText by remember(project.id, project.blocks.size) {
            mutableStateOf(BotBridgerGraphCodec.exportProjectToGraphJson(project))
        }
        val validation = remember(project.blocks) { BotBridgerGraphCodec.validateGraphDefinition(project) }

        AlertDialog(
            onDismissRequest = { showBridgerDebugger = false },
            title = { Text(if (isRu) "Bot Bridger: Debugger и GraphDefinition" else "Bot Bridger: Debugger & GraphDefinition") },
            text = {
                Column(
                    modifier = Modifier.widthIn(min = 520.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (validation.valid) (if (isRu) "✅ Граф корректен (${project.blocks.size} узлов)" else "✅ Graph valid")
                        else "❌ " + validation.errors.joinToString("; "),
                        fontSize = 12.sp,
                        color = if (validation.valid) com.bot.telegram.constructor.ui.theme.botStatusSuccess() else MaterialTheme.colorScheme.error
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = testInput,
                            onValueChange = { testInput = it },
                            label = { Text(if (isRu) "Входное сообщение (/start...)" else "Input message") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val res = BotBridgerDebugger.runTrace(project, testInput)
                            trace = res
                            activeSimBlockIds = setOfNotNull(res.activeNodeId)
                        }) {
                            Text(if (isRu) "Запустить" else "Run")
                        }
                    }
                    trace?.let { tr ->
                        Text(
                            "${if (isRu) "Статус" else "Status"}: ${tr.status} | ${if (isRu) "Шагов" else "Steps"}: ${tr.steps.size}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        tr.steps.forEach { s ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("[${s.stepIndex + 1}] ${s.nodeTitle} (${s.nodeType}) -> ${s.nextPort}", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                    Text("out=${s.outputs} | ${kotlin.math.round(s.durationMs * 100.0) / 100.0} ms", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                    if (!s.error.isNullOrBlank()) {
                                        Text("ERROR: ${s.error}", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("GraphDefinition JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    OutlinedTextField(
                        value = graphJsonText,
                        onValueChange = { graphJsonText = it },
                        modifier = Modifier.fillMaxWidth().height(150.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            graphJsonText = BotBridgerGraphCodec.demoSupportIntakeJson()
                        }) {
                            Text(if (isRu) "Демо-граф" else "Demo Graph", fontSize = 11.sp)
                        }
                        Button(onClick = {
                            BotBridgerGraphCodec.importGraphJsonToProject(graphJsonText, project)
                                .onSuccess { imported ->
                                    commitBlocks(imported.blocks)
                                    onUpdateProject(imported)
                                    onToast(if (isRu) "Граф импортирован (${imported.blocks.size} узлов)" else "Graph imported")
                                }
                                .onFailure { err ->
                                    onToast((if (isRu) "Ошибка импорта: " else "Import error: ") + (err.message ?: ""))
                                }
                        }) {
                            Text(if (isRu) "Импортировать в проект" else "Import to Project", fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBridgerDebugger = false }) {
                    Text(if (isRu) "Закрыть" else "Close")
                }
            }
        )
    }

            // Плавающий призрак пазла при перетягивании из каталога на холст
            if (catalogDragFactory != null && catalogDragTitle != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .zIndex(50f)
                        .graphicsLayer {
                            translationX = catalogDragScreenPos.x - 90.dp.toPx()
                            translationY = catalogDragScreenPos.y - 24.dp.toPx()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(catalogDragTitle.orEmpty(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PuzzlePalettePanel(
    pluginGroups: List<PuzzleMacroGroup>,
    allowDrag: Boolean,
    favoriteIds: List<String> = emptyList(),
    customMacros: List<PuzzleMacroGroup> = emptyList(),
    customTemplates: List<CustomPuzzleTemplate> = emptyList(),
    customCategories: List<CustomPuzzleCategory> = emptyList(),
    isRu: Boolean,
    onToggleFavorite: (String) -> Unit = {},
    onOpenCreateCustomPuzzle: () -> Unit = {},
    onOpenCategoriesManager: () -> Unit = {},
    onStartDragFromCatalog: (String, () -> BotBlock, Offset) -> Unit = { _, _, _ -> },
    onMoveDragFromCatalog: (Offset) -> Unit = {},
    onEndDragFromCatalog: () -> Unit = {},
    onAddMacro: (PuzzleMacroGroup) -> Unit = {},
    onAddPuzzle: (() -> BotBlock) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var expandedPlugins by rememberSaveable { mutableStateOf(false) }
    val groups = remember(pluginGroups, customMacros, searchQuery, favoritesOnly, favoriteIds) {
        (pluginGroups + customMacros).distinctBy { it.id }.filter { group ->
            (searchQuery.isBlank() || group.name.contains(searchQuery, ignoreCase = true)) &&
                (!favoritesOnly || group.id in favoriteIds)
        }
    }
    val paletteColors = MaterialTheme.colorScheme
    val allGrouped = remember(searchQuery, favoritesOnly, favoriteIds) {
        val q = searchQuery.trim().lowercase()
        PuzzlePaletteTab.entries.map { tab ->
            val items = BotPuzzleCatalog.forTab(tab)
                .filter { item ->
                    val matchesQuery = q.isEmpty() ||
                        item.titleRu.lowercase().contains(q) ||
                        item.titleEn.lowercase().contains(q) ||
                        item.badge.lowercase().contains(q)
                    val matchesFav = !favoritesOnly || item.id in favoriteIds
                    matchesQuery && matchesFav
                }
            tab to items
        }.filter { it.second.isNotEmpty() }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isRu) "Узлы и Пазлы" else "Nodes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    leadingIcon = {
                        Icon(
                            if (favoritesOnly) Icons.Default.Star else Icons.Default.StarOutline,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text(if (isRu) "Избранное" else "Favorites", style = MaterialTheme.typography.labelMedium) }
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(if (isRu) "Поиск узлов..." else "Search nodes...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = onOpenCreateCustomPuzzle, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(if (isRu) "Создать пазл" else "New puzzle", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedIconButton(onClick = onOpenCategoriesManager) {
                    Icon(Icons.Default.FolderOpen, if (isRu) "Категории" else "Categories")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (customTemplates.isNotEmpty()) {
                    item(key = "hdr_custom_tpls", contentType = "header") {
                        Text(
                            text = if (isRu) "Мои пазлы" else "Custom Puzzles",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                    }
                    itemsIndexed(customTemplates, key = { _, t -> "custom-${t.id}" }, contentType = { _, _ -> "template" }) { _, tpl ->
                        val tplFactory: () -> BotBlock = {
                            BotBlock(
                                title = tpl.name,
                                helpSummary = tpl.description,
                                accentColorHex = tpl.colorHex,
                                customInputs = tpl.inputs,
                                customOutputs = tpl.outputs,
                                customFields = tpl.customFields,
                                customCodeSnippet = tpl.defaultCode,
                                actionKind = if (tpl.defaultCode.isNotBlank()) BlockActionKind.CUSTOM_CODE else BlockActionKind.STANDARD
                            )
                        }
                        var tilePos by remember { mutableStateOf(Offset.Zero) }
                        Surface(
                            onClick = { onAddPuzzle(tplFactory) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(tpl.colorHex).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color(tpl.colorHex).copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPlaced { tilePos = it.positionInRoot() }
                                .pointerInput(tpl, allowDrag) {
                                    if (!allowDrag) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { off -> onStartDragFromCatalog(tpl.name, tplFactory, tilePos + off) },
                                        onDragEnd = { onEndDragFromCatalog() },
                                        onDragCancel = { onEndDragFromCatalog() }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        onMoveDragFromCatalog(dragAmount)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(tpl.colorHex)))
                                Text(tpl.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.DragIndicator, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                
                if (groups.isNotEmpty()) {
                    item(key = "hdr_macros", contentType = "header") {
                        TextButton(onClick = { expandedPlugins = !expandedPlugins }, modifier = Modifier.fillMaxWidth()) {
                            Text((if (isRu) "Плагины и макросы" else "Plugins and macros") + " · " + groups.size,
                                Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Icon(if (expandedPlugins) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                    }
                    if (expandedPlugins || searchQuery.isNotBlank() || favoritesOnly)
                    itemsIndexed(groups, key = { _, m -> "macro-${m.id}" }, contentType = { _, _ -> "macro" }) { _, macro ->
                        Surface(
                            onClick = { onAddMacro(macro) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().animateItem()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.LibraryAdd, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(macro.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }

                allGrouped.forEach { (tab, items) ->
                    val accent = paletteColors.puzzleAccent(tab)
                    val sectionLabel = when (tab) {
                        PuzzlePaletteTab.EVENTS -> if (isRu) "Команды и Ввод" else "User Inputs & Triggers"
                        PuzzlePaletteTab.ACTIONS -> if (isRu) "Сообщения и Медиа" else "Message & Media"
                        PuzzlePaletteTab.LOGIC_MEMORY -> if (isRu) "Логика и Память" else "Logic & Control"
                        PuzzlePaletteTab.INTEGRATIONS_CODE -> if (isRu) "Скрипты и API" else "Scripts & API"
                    }
                    item(key = "hdr_${tab.name}", contentType = "header") {
                        Text(
                            text = sectionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                    }
                    itemsIndexed(items, key = { _, entry -> "${tab.name}-${entry.id}" }, contentType = { _, _ -> "tile" }) { _, item ->
                        val shape = RoundedCornerShape(12.dp)
                        val nodeIcon = when {
                            item.id.contains("photo") -> Icons.Default.Photo
                            item.id.contains("audio") -> Icons.Default.Mic
                            item.id.contains("video") -> Icons.Default.Videocam
                            item.id.contains("document") -> Icons.Default.Description
                            item.id.contains("shell") || item.id.contains("code") -> Icons.Default.Terminal
                            item.id.contains("input") -> Icons.Default.EditNote
                            tab == PuzzlePaletteTab.EVENTS -> Icons.Default.Bolt
                            tab == PuzzlePaletteTab.LOGIC_MEMORY -> Icons.AutoMirrored.Filled.AltRoute
                            tab == PuzzlePaletteTab.INTEGRATIONS_CODE -> Icons.Default.Code
                            else -> Icons.Default.ChatBubbleOutline
                        }
                        var tileRootPos by remember { mutableStateOf(Offset.Zero) }
                        val tileTitle = if (isRu) item.titleRu else item.titleEn
                        Surface(
                            onClick = {
                                onAddPuzzle(item.createBlock)
                            },
                            shape = shape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPlaced { tileRootPos = it.positionInRoot() }
                                .pointerInput(item.id, allowDrag) {
                                    if (!allowDrag) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { offset ->
                                            onStartDragFromCatalog(tileTitle, item.createBlock, tileRootPos + offset)
                                        },
                                        onDragEnd = { onEndDragFromCatalog() },
                                        onDragCancel = { onEndDragFromCatalog() }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        onMoveDragFromCatalog(dragAmount)
                                    }
                                }

                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = accent.copy(alpha = 0.16f),
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(nodeIcon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(
                                    text = if (isRu) item.titleRu else item.titleEn,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val isFav = item.id in favoriteIds
                                Icon(
                                    imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarOutline,
                                    contentDescription = null,
                                    tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onToggleFavorite(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectBotsDialog(
    project: BotProject,
    isRu: Boolean,
    onSaveAccounts: (List<ProjectBotAccount>, Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    var accounts by remember(project.id) { mutableStateOf(project.resolvedBotAccounts()) }
    var dialogTab by remember { mutableIntStateOf(0) } // 0 = Песочница/Токен, 1 = VPS Сервер
    val existingVps = project.customFiles["vps_config.env"].orEmpty()
    fun extractEnv(key: String, def: String): String =
        existingVps.lineSequence().firstOrNull { it.startsWith("$key=") }?.substringAfter("=")?.trim() ?: def

    var vpsHost by remember(project.id) { mutableStateOf(extractEnv("VPS_HOST", "")) }
    var vpsUser by remember(project.id) { mutableStateOf(extractEnv("VPS_USER", "root")) }
    var vpsPort by remember(project.id) { mutableStateOf(extractEnv("VPS_PORT", "22")) }
    var vpsPath by remember(project.id) { mutableStateOf(extractEnv("VPS_PATH", "/opt/telegram-bot")) }
    var vpsAutoSystemd by remember(project.id) { mutableStateOf(extractEnv("VPS_SYSTEMD", "true") == "true") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .wrapContentHeight().statusBarsPadding().navigationBarsPadding().imePadding(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isRu) "Запуск бота" else "Run bot",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isRu) "Выберите режим запуска или настройте сервер"
                            else "Choose how to run the bot or set up a server",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = null) }
                }

                PrimaryTabRow(selectedTabIndex = dialogTab, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    listOf(if (isRu) "Боты" else "Bots", "VPS").forEachIndexed { index, title ->
                        Tab(selected = dialogTab == index, onClick = { dialogTab = index }, text = { Text(title) })
                    }
                }
                MaterialTabContent(dialogTab, Modifier.fillMaxWidth().weight(1f, fill = false)) { page ->
                    if (page == 0) {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            itemsIndexed(accounts, key = { _, account -> account.id }, contentType = { _, _ -> "account" }) { idx, acc ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${if (isRu) "Бот" else "Bot"} #${idx + 1} (${acc.roleLabel})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (idx > 0) {
                                                IconButton(
                                                    onClick = { accounts = accounts.filterIndexed { i, _ -> i != idx } },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = acc.name,
                                                onValueChange = { v ->
                                                    accounts = accounts.mapIndexed { i, item -> if (i == idx) item.copy(name = v) else item }
                                                },
                                                label = { Text(if (isRu) "Имя бота" else "Bot Name", fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = acc.roleLabel,
                                                onValueChange = { v ->
                                                    accounts = accounts.mapIndexed { i, item -> if (i == idx) item.copy(roleLabel = v) else item }
                                                },
                                                label = { Text(if (isRu) "Роль" else "Role", fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        OutlinedTextField(
                                            value = acc.botToken,
                                            onValueChange = { v ->
                                                accounts = accounts.mapIndexed { i, item ->
                                                    if (i == idx) item.copy(
                                                        botToken = v,
                                                        runMode = if (v.isBlank()) BotRunMode.SANDBOX else if (item.runMode == BotRunMode.SANDBOX) BotRunMode.POLLING else item.runMode
                                                    ) else item
                                                }
                                            },
                                            label = { Text(if (isRu) "API Токен (@BotFather)" else "API Token (@BotFather)", fontSize = 11.sp) },
                                            placeholder = { Text("123456:ABC-DEF...", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        BotSegmentedControl(
                                            items = if (isRu) listOf("Тест", "Локально", "VPS") else listOf("Test", "Local", "VPS"),
                                            selectedIndex = BotRunMode.entries.indexOf(acc.runMode),
                                            onSelect = { index ->
                                                accounts = accounts.mapIndexed { i, item ->
                                                    if (i == idx) item.copy(runMode = BotRunMode.entries[index]) else item
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(), itemHorizontalPadding = 2.dp,
                                        )
                                        Text(
                                            if (isRu) acc.runMode.titleRu else acc.runMode.titleEn,
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        if (isRu) "Полный пакет деплоя на VPS (SSH + systemd)" else "Full VPS Deployment Package (SSH + systemd)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    OutlinedTextField(
                                        value = vpsHost,
                                        onValueChange = { vpsHost = it },
                                        label = { Text(if (isRu) "IP или домен VPS" else "VPS IP or Host", fontSize = 11.sp) },
                                        placeholder = { Text("185.12.34.56") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = vpsUser,
                                            onValueChange = { vpsUser = it },
                                            label = { Text(if (isRu) "SSH Пользователь" else "SSH User", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = vpsPort,
                                            onValueChange = { vpsPort = it.filter(Char::isDigit).take(5) },
                                            label = { Text(if (isRu) "Порт" else "Port", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.width(100.dp)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = vpsPath,
                                        onValueChange = { vpsPath = it },
                                        label = { Text(if (isRu) "Папка на сервере" else "Remote Directory", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            if (isRu) "Автозапуск через systemd (24/7)" else "systemd autostart service (24/7)",
                                            fontSize = 12.5.sp
                                        )
                                        Switch(checked = vpsAutoSystemd, onCheckedChange = { vpsAutoSystemd = it })
                                    }
                                }
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (dialogTab == 0) {
                        OutlinedButton(
                            onClick = {
                                val nextNum = accounts.size + 1
                                accounts = accounts + ProjectBotAccount(
                                    id = "bot_${newId().take(6)}",
                                    name = if (nextNum == 2) "Админ-бот" else "Бот #$nextNum",
                                    roleLabel = if (nextNum == 2) "Админ / Менеджер" else "Дополнительный",
                                    botToken = "",
                                    runMode = BotRunMode.SANDBOX
                                )
                            },
                            modifier = Modifier
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRu) "Добавить бота" else "Add Bot", fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = {
                            val vpsFiles = if (vpsHost.isNotBlank()) {
                                val safeHost = vpsHost.trim()
                                val safeUser = vpsUser.trim().ifBlank { "root" }
                                val safePort = vpsPort.trim().ifBlank { "22" }
                                val safePath = vpsPath.trim().ifBlank { "/opt/telegram-bot" }
                                mapOf(
                                    "vps_config.env" to "VPS_HOST=$safeHost\nVPS_USER=$safeUser\nVPS_PORT=$safePort\nVPS_PATH=$safePath\nVPS_SYSTEMD=$vpsAutoSystemd\n",
                                    "deploy_vps.sh" to "#!/usr/bin/env bash\nset -e\nscp -P $safePort -r . $safeUser@$safeHost:$safePath\nssh -p $safePort $safeUser@$safeHost \"cd $safePath && python3 -m pip install -r requirements.txt && ${if (vpsAutoSystemd) "systemctl restart telegram-bot || python3 main.py &" else "nohup python3 main.py > bot.log 2>&1 &"}\"\n"
                                )
                            } else emptyMap()
                            onSaveAccounts(accounts, vpsFiles)
                        },
                        modifier = Modifier
                    ) {
                        Text(if (isRu) "Сохранить" else "Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPuzzleBlockDialog(
    block: BotBlock,
    siblings: List<BotBlock>,
    botAccounts: List<ProjectBotAccount>,
    isRu: Boolean,
    onSave: (BotBlock) -> Unit,
    onDismiss: () -> Unit
) {
    var title by rememberSaveable(block.id) { mutableStateOf(block.title) }
    var triggerType by rememberSaveable(block.id) { mutableStateOf(block.triggerType) }
    var command by rememberSaveable(block.id) { mutableStateOf(block.command) }
    var textPattern by rememberSaveable(block.id) { mutableStateOf(block.textPattern) }
    var callbackTrigger by rememberSaveable(block.id) { mutableStateOf(block.callbackDataTrigger) }
    var messageText by rememberSaveable(block.id) { mutableStateOf(block.messageText) }
    var conditionVar by rememberSaveable(block.id) { mutableStateOf(block.conditionVar) }
    var conditionOp by rememberSaveable(block.id) { mutableStateOf(block.conditionOperator) }
    var conditionVal by rememberSaveable(block.id) { mutableStateOf(block.conditionExpectedValue) }
    var dbScope by rememberSaveable(block.id) { mutableStateOf(block.dbScope) }
    var dbOp by rememberSaveable(block.id) { mutableStateOf(block.dbOperation) }
    var dbVal by rememberSaveable(block.id) { mutableStateOf(block.dbValue) }
    var subChannel by rememberSaveable(block.id) { mutableStateOf(block.subscriptionChannel) }
    var starsAmt by rememberSaveable(block.id) { mutableStateOf(block.paymentStarsAmount.toString()) }
    var httpUrl by rememberSaveable(block.id) { mutableStateOf(block.httpUrl) }
    var httpSaveVar by rememberSaveable(block.id) { mutableStateOf(block.httpSaveToVar) }
    var bridgeBotId by rememberSaveable(block.id) { mutableStateOf(block.bridgeTargetBotId) }
    var bridgeBotName by rememberSaveable(block.id) { mutableStateOf(block.bridgeTargetBotName) }

    val kind = block.resolvedActionKind()

    val cleanCommand = command.trim().trimStart('/')
    val invalidTitle = title.isBlank()
    val commandError = when {
        triggerType != TriggerType.COMMAND -> null
        !com.bot.telegram.constructor.validator.ProjectValidator.validCommand(cleanCommand) ->
            if (isRu) "От 1 до 32 символов A–Z, a–z, 0–9 или _" else "Use 1–32 letters A–Z, digits or _"
        siblings.any { it.id != block.id && it.targetBotId == block.targetBotId && it.triggerType == TriggerType.COMMAND &&
            it.command.trim().trimStart('/').equals(cleanCommand, true) } ->
            if (isRu) "Эта команда уже занята" else "Command already in use"
        else -> null
    }
    val invalidStars = kind == BlockActionKind.PAYMENT_STARS && (starsAmt.toIntOrNull() ?: 0) <= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isRu) "Параметры пазла" else "Configure Block") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    isError = invalidTitle,
                    supportingText = if (invalidTitle) {{ Text(if (isRu) "Введите название" else "Enter a title") }} else null,
                    onValueChange = { title = it },
                    label = { Text(if (isRu) "Название" else "Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(if (isRu) "Условие запуска" else "Trigger", style = MaterialTheme.typography.titleSmall)
                TriggerPicker(triggerType, isRu) { triggerType = it }

                when (triggerType) {
                    TriggerType.COMMAND -> OutlinedTextField(
                        value = command,
                        isError = commandError != null,
                        supportingText = commandError?.let { { Text(it) } },
                        onValueChange = { command = it },
                        label = { Text(if (isRu) "Команда (без /)" else "Command") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TriggerType.CALLBACK_QUERY -> OutlinedTextField(
                        value = callbackTrigger,
                        onValueChange = { callbackTrigger = it },
                        label = { Text("callback_data") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    else -> OutlinedTextField(
                        value = textPattern,
                        onValueChange = { textPattern = it },
                        label = { Text(if (isRu) "Текст / Regex" else "Text / Regex") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    label = { Text(if (isRu) "Ответ ({переменные})" else "Reply") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (messageText.isNotBlank()) {
                    Text(if (isRu) "Предпросмотр ответа" else "Reply preview", style = MaterialTheme.typography.titleSmall)
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(messageText, Modifier.fillMaxWidth().padding(12.dp))
                    }
                }
                if (kind == BlockActionKind.DB_OPERATION || kind == BlockActionKind.BRIDGE_SYNC_VAR) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = conditionVar, onValueChange = { conditionVar = it }, label = { Text(if (isRu) "Переменная" else "Var") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dbVal, onValueChange = { dbVal = it }, label = { Text(if (isRu) "Значение" else "Val") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("user", "bot", "shared").forEach { sc ->
                            FilterChip(selected = dbScope == sc, onClick = { dbScope = sc }, label = { Text(sc, fontSize = 11.sp) })
                        }
                        listOf("inc", "set", "append").forEach { op ->
                            FilterChip(selected = dbOp == op, onClick = { dbOp = op }, label = { Text(op, fontSize = 11.sp) })
                        }
                    }
                } else if (kind == BlockActionKind.CHECK_SUBSCRIPTION) {
                    OutlinedTextField(value = subChannel, onValueChange = { subChannel = it }, label = { Text(if (isRu) "Канал (@username)" else "Channel") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else if (kind == BlockActionKind.PAYMENT_STARS) {
                    OutlinedTextField(value = starsAmt, isError = invalidStars, supportingText = if (invalidStars) {{ Text(if (isRu) "Введите целое число больше нуля" else "Enter a positive integer") }} else null, onValueChange = { starsAmt = it.filter(Char::isDigit) }, label = { Text(if (isRu) "Сумма в Stars (★)" else "Stars") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else if (kind == BlockActionKind.HTTP_API) {
                    OutlinedTextField(value = httpUrl, onValueChange = { httpUrl = it }, label = { Text("URL API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = httpSaveVar, onValueChange = { httpSaveVar = it }, label = { Text(if (isRu) "Сохранить в переменную" else "Save Var") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else if (kind == BlockActionKind.BRIDGE_SEND) {
                    Text(if (isRu) "Отправить от имени [Выбор бота]:" else "Send as [Target Bot]:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        botAccounts.forEach { acc ->
                            FilterChip(
                                selected = bridgeBotId == acc.id || bridgeBotName == acc.name,
                                onClick = {
                                    bridgeBotId = acc.id
                                    bridgeBotName = acc.name
                                },
                                label = { Text(acc.name, fontSize = 11.5.sp) }
                            )
                        }
                    }
                } else if (block.conditionVar.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = conditionVar, onValueChange = { conditionVar = it }, label = { Text("Var") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = conditionOp, onValueChange = { conditionOp = it }, label = { Text("Op") }, singleLine = true, modifier = Modifier.width(80.dp))
                        OutlinedTextField(value = conditionVal, onValueChange = { conditionVal = it }, label = { Text("Exp") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !invalidTitle && commandError == null && !invalidStars, onClick = {
                onSave(
                    block.copy(
                        title = title.trim(),
                        triggerType = triggerType,
                        command = if (triggerType == TriggerType.COMMAND) cleanCommand else command,
                        textPattern = textPattern,
                        callbackDataTrigger = callbackTrigger,
                        messageText = messageText,
                        conditionVar = conditionVar,
                        conditionOperator = conditionOp,
                        conditionExpectedValue = conditionVal,
                        dbScope = dbScope,
                        dbOperation = dbOp,
                        dbValue = dbVal,
                        subscriptionChannel = subChannel,
                        paymentStarsAmount = starsAmt.toIntOrNull() ?: block.paymentStarsAmount,
                        httpUrl = httpUrl,
                        httpSaveToVar = httpSaveVar,
                        bridgeTargetBotId = bridgeBotId,
                        bridgeTargetBotName = bridgeBotName
                    )
                )
            }) {
                Text(if (isRu) "Применить" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isRu) "Отмена" else "Cancel") }
        }
    )
}

@Composable
expect fun UniversalImportDialog(isRu: Boolean, onImported: (BotProject) -> Unit, onDismiss: () -> Unit)
