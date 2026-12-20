package com.bot.telegram.constructor.desktop

import com.bot.telegram.constructor.ui.components.motion.Operations
import com.bot.telegram.constructor.ui.studio.assistant.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.importer.BotImporter
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.PluginDefinition
import com.bot.telegram.constructor.plugins.BotPluginPackager
import com.bot.telegram.constructor.ui.appearance.BackgroundCustomizerLayer
import com.bot.telegram.constructor.ui.appearance.CustomizationScreen
import com.bot.telegram.constructor.ui.studio.ProjectDialog
import com.bot.telegram.constructor.ui.components.dashboard.*
import com.bot.telegram.constructor.ui.components.controls.BotButton
import com.bot.telegram.constructor.ui.components.controls.BotButtonVariant
import com.bot.telegram.constructor.ui.studio.CreatorPathDialog
import com.bot.telegram.constructor.ui.components.CreatorGreeting
import com.bot.telegram.constructor.ui.studio.PluginsStudioScreen
import com.bot.telegram.constructor.ui.studio.SmartBuilderWorkspace
import com.bot.telegram.constructor.ui.studio.SourceEditor
import com.bot.telegram.constructor.ui.theme.AppAppearanceState
import com.bot.telegram.constructor.ui.components.materialPageTransition
import com.bot.telegram.constructor.ui.components.WorkspaceNavigation
import com.bot.telegram.constructor.ui.theme.BotConstructorTheme
import com.bot.telegram.constructor.ui.theme.DockModuleTab
import com.bot.telegram.constructor.ui.theme.LocalAppAppearanceState
import kotlinx.coroutines.launch
import java.io.FileOutputStream

private enum class DesktopScreenState(val depth: Int) {
    DASHBOARD(0),
    CUSTOMIZATION(1),
    PUZZLE_BUILDER(1),
    CODE_EDITOR(2),
    TERMINAL(1)
}

fun main(args: Array<String>) {
    // AWT uses the alpha channel as a macOS menu bar template, adapting to light and dark.
    if (DesktopPlatform.isMac) System.setProperty("apple.awt.enableTemplateImages", "true")
    val preloadRepo = DesktopRepository()
    if (DesktopPlatform.isMac) {
        System.setProperty("apple.awt.application.appearance", "system")
        System.setProperty("sun.java2d.metal", "true")
        System.setProperty("skiko.vsync.enabled", "false")
        if (args.contains("--software")) {
            System.setProperty("skiko.renderApi", "SOFTWARE")
        } else {
            System.setProperty("skiko.renderApi", "METAL")
        }
    } else if (args.contains("--software") || preloadRepo.isLiteGraphicsMode()) {
        System.setProperty("skiko.renderApi", "SOFTWARE")
    } else if (DesktopPlatform.isWindows) {
        // Безопасная отрисовка OpenGL/Direct3D на Windows (без жёсткого падения на старых драйверах)
        System.setProperty("skiko.vsync.enabled", "true")
    }
    application {
    val repository = remember { preloadRepo }
    val projects by repository.projectsFlow.collectAsState()
    val runningBots by DesktopBotManager.runningBots.collectAsState()
    var isRuState by remember { mutableStateOf(repository.getAppLanguage() == "ru") }
    var isWindowVisible by remember { mutableStateOf(true) }

    val savedPlacement = remember {
        runCatching { WindowPlacement.valueOf(repository.getWindowPlacement()) }
            .getOrDefault(WindowPlacement.Floating)
    }
    val savedWidth = remember { repository.getWindowWidth().coerceIn(380f, 3840f).dp }
    val savedHeight = remember { repository.getWindowHeight().coerceIn(520f, 2160f).dp }
    val windowState = rememberWindowState(
        placement = savedPlacement,
        width = savedWidth,
        height = savedHeight
    )

    LaunchedEffect(windowState) {
        snapshotFlow { Triple(windowState.placement, windowState.size.width.value, windowState.size.height.value) }
            .collect { (placement, w, h) ->
                repository.saveWindowPlacement(placement.name)
                if (placement == WindowPlacement.Floating && w >= 320f && h >= 420f) {
                    repository.saveWindowSize(w, h)
                }
            }
    }

    val activeRunningCount = runningBots.values.count {
        it.status == BotRunStatus.RUNNING || it.status == BotRunStatus.STARTING || it.status == BotRunStatus.PAUSED
    }
    val hasActiveBots = activeRunningCount > 0
    val traySupported = remember { runCatching { java.awt.SystemTray.isSupported() }.getOrDefault(false) }
    var keepAliveInTray by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        runCatching {
            val desktop = java.awt.Desktop.getDesktop()
            if (desktop.isSupported(java.awt.Desktop.Action.APP_EVENT_FOREGROUND)) {
                desktop.addAppEventListener(object : java.awt.desktop.AppForegroundListener {
                    override fun appRaisedToForeground(e: java.awt.desktop.AppForegroundEvent?) {
                        isWindowVisible = true
                    }
                    override fun appMovedToBackground(e: java.awt.desktop.AppForegroundEvent?) {}
                })
            }
        }
        onDispose {}
    }

    Window(
        onCloseRequest = {
            if (keepAliveInTray && traySupported) {
                isWindowVisible = false
            } else {
                runningBots.keys.toList().forEach { DesktopBotManager.stopBot(it) }
                exitApplication()
            }
        },
        visible = isWindowVisible,
        title = if (hasActiveBots) "Constructor • $activeRunningCount" else "Constructor",
        icon = painterResource("app_icon.png"),
        state = windowState
    ) {
        DisposableEffect(window) {
            window.minimumSize = java.awt.Dimension(380,520)
            runCatching {
                val gestureUtils = Class.forName("com.apple.eawt.event.GestureUtilities")
                val gestureListenerCls = Class.forName("com.apple.eawt.event.GestureListener")
                val magListenerCls = Class.forName("com.apple.eawt.event.MagnificationListener")
                val addMethod = gestureUtils.getMethod(
                    "addGestureListenerTo",
                    javax.swing.JComponent::class.java,
                    gestureListenerCls
                )
                val proxy = java.lang.reflect.Proxy.newProxyInstance(
                    magListenerCls.classLoader,
                    arrayOf(magListenerCls)
                ) { _, method, args ->
                    if (method.name == "magnify" && args != null && args.isNotEmpty()) {
                        val evt = args[0]
                        val mag = (evt.javaClass.getMethod("getMagnification").invoke(evt) as? Double)?.toFloat() ?: 0f
                        com.bot.telegram.constructor.ui.studio.TrackpadGestureBridge.emitMagnify(mag)
                    }
                    null
                }
                fun attachRecursive(comp: java.awt.Component) {
                    if (comp is javax.swing.JComponent) {
                        runCatching { addMethod.invoke(null, comp, proxy) }
                    }
                    if (comp is java.awt.Container) {
                        comp.components.forEach { attachRecursive(it) }
                    }
                }
                attachRecursive(window.rootPane)
                javax.swing.SwingUtilities.invokeLater {
                    attachRecursive(window.rootPane)
                }
            }
            onDispose {}
        }
        ConstructorDesktopRoot(
            appWindow = window,
            repository = repository,
            onLanguageChanged = { isRuState = it == "ru" }
        )
    }

    if (traySupported && (keepAliveInTray || hasActiveBots || !isWindowVisible)) {
        Tray(
            icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(
                com.bot.telegram.constructor.ui.components.ConstructorMark
            ),
            tooltip = if (isRuState) "Constructor • Активно ботов: $activeRunningCount" else "Constructor • Active bots: $activeRunningCount",
            onAction = { isWindowVisible = true },
            menu = {
                Item(
                    text = if (isRuState) "Открыть Constructor" else "Open Constructor",
                    onClick = { isWindowVisible = true }
                )
                Item(
                    text = if (isRuState) "Ботов в фоне: $activeRunningCount" else "Bots running in background: $activeRunningCount",
                    enabled = false,
                    onClick = {}
                )
                Separator()
                Item(
                    text = if (isRuState) "Остановить всех ботов и выйти" else "Stop all bots & Quit",
                    onClick = {
                        runningBots.keys.toList().forEach { DesktopBotManager.stopBot(it) }
                        exitApplication()
                    }
                )
            }
        )
    }

    }
}

@Composable
private fun ConstructorDesktopRoot(
    appWindow: java.awt.Window,
    repository: DesktopRepository,
    onLanguageChanged: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val projects by repository.projectsFlow.collectAsState()
    val runningBots by DesktopBotManager.runningBots.collectAsState()

    var plugins by remember { mutableStateOf(repository.loadPlugins()) }
    val savedAppearanceState = remember { repository.loadAppearanceState() }
    var appearanceState by remember { mutableStateOf(savedAppearanceState) }
    var currentAppIcon by remember { mutableStateOf(repository.getAppIconKey()) }
    var themeMode by remember { mutableStateOf(repository.getThemeMode()) }
    val savedColorPreset = remember { repository.getColorPreset() }
    var colorPreset by remember { mutableStateOf(savedColorPreset) }
    var isRuntimeEnabled by remember { mutableStateOf(repository.isRuntimeSetupEnabled()) }
    var liteGraphicsMode by remember { mutableStateOf(repository.isLiteGraphicsMode()) }
    var appLanguage by remember { mutableStateOf(repository.getAppLanguage()) }

    val isRu = appLanguage == "ru"
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    var currentScreen by remember { mutableStateOf(DesktopScreenState.DASHBOARD) }
    var currentDockTab by remember { mutableStateOf(DockModuleTab.BOTS) }

    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    val selectedProject = remember(projects, selectedProjectId) {
        projects.find { it.id == selectedProjectId }
            ?: projects.firstOrNull()
            ?: BotProject.createDefault("Smart Bot", "")
    }

    var createImportDialogStep by remember { mutableIntStateOf(0) } // 0=hidden, 1=Create, 2=Import
    var showWelcomeGuide by remember { mutableStateOf(!repository.hasSeenGuide()) }
    var showCreatorPathDialog by remember { mutableStateOf(false) }
    var openSimulatorOnEntry by remember { mutableStateOf(false) }
    var botForLogs by remember { mutableStateOf<BotProject?>(null) }
    var projectToDelete by remember { mutableStateOf<BotProject?>(null) }
    var builderHasOverlay by remember { mutableStateOf(false) }

    val snackbars = remember { SnackbarHostState() }
    fun showMessage(message: String, error: Boolean = false) {
        if (message.isBlank()) return
        scope.launch {
            if (snackbars.currentSnackbarData?.visuals?.message == message) return@launch
            snackbars.showSnackbar(
                message = message,
                withDismissAction = true,
                duration = if (error) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    var dropImport by remember { mutableStateOf<com.bot.telegram.constructor.importer.ProjectEntry?>(null) }
    fun importFileDirectly() { createImportDialogStep = 2 }

    fun updateAppearance(next: AppAppearanceState) {
        appearanceState = next
        repository.saveAppearanceState(next)
    }

    fun importBotPluginFile() {
        DesktopUtils.pickFile(if (isRu) "Выберите файл .botplugin (.json или .zip)" else "Select .botplugin file")?.let { file ->
            runCatching {
                val res = BotPluginPackager.importPluginFromBytes(file.readBytes())
                val imported = res.getOrThrow()
                val existingIdx = plugins.indexOfFirst { it.id == imported.id || it.name == imported.name }
                plugins = if (existingIdx >= 0) {
                    plugins.mapIndexed { i, p -> if (i == existingIdx) imported else p }
                } else {
                    listOf(imported) + plugins
                }
                repository.savePlugins(plugins)
                showMessage(if (isRu) "Плагин «${imported.name}» установлен!" else "Plugin '${imported.name}' installed!")
            }.onFailure {
                showMessage("${if (isRu) "Ошибка импорта .botplugin" else "Import error"}: ${it.localizedMessage}")
            }
        }
    }

    fun exportBotPluginFile(plugin: PluginDefinition) {
        val safeName = plugin.name.replace(Regex("[^a-zA-Z0-9а-яА-Я_-]+"), "_")
        DesktopUtils.saveFile(
            if (isRu) "Сохранить пакет .botplugin" else "Export .botplugin",
            "$safeName.botplugin"
        )?.let { dest ->
            runCatching {
                dest.writeBytes(BotPluginPackager.exportPluginToBytes(plugin, asZipArchive = false))
                showMessage(if (isRu) "Сохранено: ${dest.name}" else "Saved: ${dest.name}")
            }.onFailure {
                showMessage("Error: ${it.localizedMessage}")
            }
        }
    }

    fun backupWorkspace() {
        DesktopUtils.saveFile(
            if (isRu) "Полный бэкап Constructor" else "Full Constructor Backup",
            "constructor-backup.botplugin-backup.json"
        )?.let { dest ->
            scope.launch {
                try {
                    Operations.track(if (isRu) "Резервная копия" else "Backup") {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val json = BotPluginPackager.exportWorkspaceBackupJson(projects, plugins, appearanceState)
                            dest.writeText(json, Charsets.UTF_8)
                        }
                    }
                    showMessage(if (isRu) "Бэкап сохранён" else "Backup saved")
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { showMessage(e.localizedMessage ?: "Backup failed") }
            }
        }
    }

    fun restoreWorkspace() {
        DesktopUtils.pickFile(if (isRu) "Выберите файл бэкапа (.json)" else "Choose backup file")?.let { file ->
            scope.launch {
                runCatching {
                    val pkg = BotPluginPackager.parseWorkspaceBackupJson(file.readText(Charsets.UTF_8)).getOrThrow()
                    repository.mergeProjects(pkg.projects)
                    if (pkg.plugins.isNotEmpty()) {
                        plugins = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(pkg.plugins)
                        repository.savePlugins(plugins)
                    }
                    pkg.appearance?.let { updateAppearance(it) }
                    showMessage(
                        if (isRu) "Восстановлено: ${pkg.projects.size} ботов и ${pkg.plugins.size} плагинов"
                        else "Restored ${pkg.projects.size} bots & ${pkg.plugins.size} plugins"
                    )
                }.onFailure {
                    showMessage("${if (isRu) "Ошибка восстановления" else "Restore error"}: ${it.localizedMessage}")
                }
            }
        }
    }


    val assistant = rememberAssistant(java.io.File(com.bot.telegram.constructor.runtime.BotProjectPaths.getAppDataRoot(), "assistant"), true)
    suspend fun installProposal(plugin: PluginDefinition) {
        require(plugins.none { it.name.equals(plugin.name, true) }) { "Плагин с таким именем уже есть" }
        val updated = plugins + plugin
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.savePlugins(updated) }
        plugins = updated
    }
    LaunchedEffect(currentScreen, selectedProjectId) { assistant.closeEditor() }
    fun assistantChat(task: AssistantTask, project: BotProject? = null, prompt: String = "") {
        if (!assistant.disabled) assistant.newChat(task, project, prompt)
        currentDockTab = DockModuleTab.DASHBOARD
        currentScreen = DesktopScreenState.DASHBOARD
    }
    fun pickAssistantFile() {
        DesktopUtils.pickFile(if (isRu) "Выберите файл или ZIP" else "Choose file or ZIP")?.let { assistant.attachFiles(listOf(it)) }
    }
    val receivingDrop by rememberUpdatedState((assistant.editorPanel || currentScreen == DesktopScreenState.DASHBOARD && currentDockTab == DockModuleTab.DASHBOARD) && !assistant.disabled)
    val importDrop by rememberUpdatedState(currentScreen == DesktopScreenState.DASHBOARD && currentDockTab == DockModuleTab.BOTS && createImportDialogStep == 0)
    DisposableEffect(appWindow) {
        val previous = appWindow.dropTarget
        val drop = java.awt.dnd.DropTarget(appWindow, object : java.awt.dnd.DropTargetAdapter() {
            override fun drop(event: java.awt.dnd.DropTargetDropEvent) {
                val flavor = java.awt.datatransfer.DataFlavor.javaFileListFlavor
                if ((!receivingDrop && !importDrop) || !event.isDataFlavorSupported(flavor)) { event.rejectDrop(); return }
                event.acceptDrop(java.awt.dnd.DnDConstants.ACTION_COPY)
                val files = runCatching { (event.transferable.getTransferData(flavor) as List<*>).filterIsInstance<java.io.File>() }.getOrDefault(emptyList())
                event.dropComplete(files.isNotEmpty() && (!importDrop || files.size == 1))
                if (importDrop) {
                    if (files.size == 1) {
                        dropImport = com.bot.telegram.constructor.importer.DesktopDirectory(files.first())
                        createImportDialogStep = 2
                    } else showMessage(if (isRu) "Перетащите один проект" else "Drop one project at a time")
                } else if (files.isNotEmpty()) assistant.attachFiles(files)
            }
        })
        onDispose { drop.isActive = false; appWindow.dropTarget = previous }
    }

    val hasAnyOverlay = createImportDialogStep != 0 ||
        showWelcomeGuide ||
        showCreatorPathDialog ||
        botForLogs != null ||
        projectToDelete != null ||
        builderHasOverlay

    BotConstructorTheme(
        darkTheme = isDark,
        colorPreset = colorPreset,
        liteGraphicsMode = liteGraphicsMode,
        reduceMotion = appearanceState.reduceMotion,
        amoled = appearanceState.amoled,
        textScale = appearanceState.textScale,
        appearanceState = appearanceState,
    ) {
        CompositionLocalProvider(
            LocalAppAppearanceState provides appearanceState,
            LocalOpenAssistant provides { project, task ->
            if (project != null && currentScreen in listOf(DesktopScreenState.PUZZLE_BUILDER, DesktopScreenState.CODE_EDITOR)) {
                assistant.openEditor(project, task)
            } else assistantChat(task, project)
        },
        ) {
        var editorBack by remember { mutableStateOf<(() -> Unit)?>(null) }
        BoxWithConstraints(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            val modifier = event.isCtrlPressed || event.isMetaPressed
            when {
                event.type != KeyEventType.KeyDown -> false
                event.key == Key.Escape && assistant.settings -> {
                    assistant.settings = false
                    true
                }
                event.key == Key.Escape && assistant.editorPanel && assistant.review == null -> {
                    if (assistant.history) assistant.history = false else assistant.closeEditor()
                    true
                }
                event.key == Key.Escape && editorBack != null && !assistant.editorPanel -> {
                    editorBack?.invoke()
                    true
                }
                hasAnyOverlay || assistant.settings || assistant.history || assistant.review != null -> false
                event.key == Key.Escape && currentScreen in listOf(DesktopScreenState.CUSTOMIZATION, DesktopScreenState.TERMINAL) -> {
                    currentScreen = DesktopScreenState.DASHBOARD; true
                }
                currentScreen != DesktopScreenState.DASHBOARD || !modifier -> false
                event.key == Key.N && !assistant.disabled -> {
                    if (currentDockTab == DockModuleTab.BOTS) createImportDialogStep = 1 else assistantChat(AssistantTask.ASK)
                    true
                }
                event.key == Key.H && event.isShiftPressed -> {
                    currentDockTab = DockModuleTab.DASHBOARD; assistant.history = true; true
                }
                event.key == Key.Comma -> { currentDockTab=DockModuleTab.SETTINGS; true }
                event.key == Key.O -> { importFileDirectly(); true }
                else -> {
                    val index = listOf(Key.One,Key.Two,Key.Three,Key.Four,Key.Five).indexOf(event.key)
                    val tab = DockModuleTab.entries.getOrNull(index)
                    if (tab != null) { currentDockTab=tab; true } else false
                }
            }
        }) {
            Box(Modifier.fillMaxSize()) {
                BackgroundCustomizerLayer(
                    appearance = appearanceState,
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            AnimatedContent(
                                targetState = currentScreen,
                                transitionSpec = { materialPageTransition(appearanceState.reduceMotion || liteGraphicsMode) },
                                modifier = Modifier.fillMaxSize()
                            ) { screen ->
                                when (screen) {
                                    DesktopScreenState.DASHBOARD -> {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            WorkspaceNavigation(currentDockTab, isRu, {
                                                assistant.settings = false
                                                assistant.history = false
                                                currentDockTab = it
                                            }) { tabState ->
                                                when (tabState) {
                                                    DockModuleTab.DASHBOARD -> {
                                                        ChatScreen(assistant, projects, isRu, ::pickAssistantFile,
                                                            open = { project ->
                                                                openSimulatorOnEntry = false
                                                                selectedProjectId = project.id
                                                                currentScreen = DesktopScreenState.PUZZLE_BUILDER
                                                            },
                                                            save = { project -> repository.saveProject(project) },
                                                            install = ::installProposal,
                                                            installed = { currentDockTab = DockModuleTab.PLUGINS })
                                                    }
                                                    DockModuleTab.BOTS -> DesktopBotsDashboard(
                                                        projects = projects,
                                                        runningBots = runningBots,
                                                        isRu = isRu,
                                                        onSelectProject = { p ->
                                                            openSimulatorOnEntry = false
                                                            selectedProjectId = p.id
                                                            currentScreen = DesktopScreenState.PUZZLE_BUILDER
                                                        },
                                                        onToggleRun = { p ->
                                                            val st = runningBots[p.id]?.status
                                                            if (st == BotRunStatus.RUNNING || st == BotRunStatus.STARTING || st == BotRunStatus.PAUSED) {
                                                                DesktopBotManager.stopBot(p.id)
                                                            } else {
                                                                DesktopBotManager.startBot(p, repository)
                                                            }
                                                        },
                                                        onPauseBot = { p -> DesktopBotManager.pauseBot(p.id) },
                                                        onResumeBot = { p -> DesktopBotManager.resumeBot(p.id) },
                                                        onOpenLogs = { p -> botForLogs = p },
                                                        onDownloadZip = { p ->
                                                            DesktopUtils.saveFile(
                                                                if (isRu) "Сохранить ZIP-архив бота" else "Save Bot ZIP",
                                                                "${p.name.replace(" ", "_")}.zip"
                                                            )?.let { dest ->
                                                                scope.launch {
                                                                    runCatching {
                                                                        FileOutputStream(dest).use { out ->
                                                                            repository.exportProjectToZip(p, out)
                                                                        }
                                                                    }.onSuccess {
                                                                        showMessage(if (isRu) "ZIP сохранён: ${dest.name}" else "ZIP saved: ${dest.name}")
                                                                    }.onFailure {
                                                                        showMessage("Error: ${it.localizedMessage}")
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        onDeleteRequest = { p -> projectToDelete = p },
                                                        onCreateClick = { createImportDialogStep = 1 },
                                                        onImportClick = ::importFileDirectly,
                                                        onOpenTerminal = { currentScreen = DesktopScreenState.TERMINAL },
                                                        onShowGuide = { showCreatorPathDialog = true },
                                                        repository = repository,
                                                        onToast = { showMessage(it) }
                                                    )
                                                    DockModuleTab.SETTINGS -> StudioSettings(
                                                        models = {
                                                            currentDockTab = DockModuleTab.DASHBOARD
                                                            assistant.settings = true
                                                        },
                                                        ru = isRu,
                                                        language = { appLanguage = it; repository.saveAppLanguage(it); onLanguageChanged(it) },
                                                        customize = { currentScreen = DesktopScreenState.CUSTOMIZATION },
                                                        plugins = { currentDockTab = DockModuleTab.PLUGINS },
                                                        terminal = { currentScreen = DesktopScreenState.TERMINAL },
                                                        backup = ::backupWorkspace, restore = ::restoreWorkspace,
                                                        community = { DesktopUtils.openUrl("https://t.me/creatorconstructor") },
                                                        runtimeEnabled = isRuntimeEnabled,
                                                        changeRuntime = { isRuntimeEnabled = it; repository.saveRuntimeSetupEnabled(it) }
                                                    )
                                                    DockModuleTab.PLUGINS -> PluginsStudioScreen(
                                                        plugins = plugins,
                                                        isRu = isRu,
                                                        onUpdatePluginSettings = { id, s ->
                                                            plugins = plugins.map { if (it.id == id) it.copy(settings = s) else it }
                                                            repository.savePlugins(plugins)
                                                        },
                                                        onDeletePlugin = { id ->
                                                            plugins = plugins.filterNot { it.id == id }
                                                            repository.savePlugins(plugins)
                                                        },
                                                        onImportBotPluginFile = ::importBotPluginFile,
                                                        onExportBotPluginFile = ::exportBotPluginFile,
                                                        onBackupWorkspace = ::backupWorkspace,
                                                        onRestoreWorkspace = ::restoreWorkspace
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    DesktopScreenState.CUSTOMIZATION -> CustomizationScreen(
                                        themeMode = themeMode,
                                        onChangeThemeMode = { themeMode = it; repository.saveThemeMode(it) },
                                        colorPreset = colorPreset,
                                        onChangeColorPreset = { colorPreset = it; repository.saveColorPreset(it) },
                                        appearance = appearanceState,
                                        onUpdateAppearance = ::updateAppearance,
                                        onPickBackgroundPhoto = {
                                            DesktopUtils.pickFile(if (isRu) "Выберите фон (PNG / JPG)" else "Pick wallpaper")?.let { f ->
                                                colorPreset = "dynamic"
                                                    repository.saveColorPreset("dynamic")
                                                    updateAppearance(
                                                    appearanceState.copy(
                                                        backgroundMode = com.bot.telegram.constructor.ui.theme.AppBackgroundMode.CUSTOM_PHOTO,
                                                        dynamicFromBackground = true,
                                                        customPhotoPath = f.absolutePath
                                                    )
                                                )
                                            }
                                        },
                                        liteGraphicsMode = liteGraphicsMode,
                                        onToggleLiteGraphicsMode = { liteGraphicsMode = it; repository.saveLiteGraphicsMode(it) },
                                        isRu = isRu,
                                        onBack = { currentScreen = DesktopScreenState.DASHBOARD }
                                    )
                                    DesktopScreenState.PUZZLE_BUILDER -> SmartBuilderWorkspace(
                                        assistantVisible = assistant.editorPanel,
                                        onAssistant = { build -> assistant.openEditor(selectedProject, if (build) AssistantTask.BUILD else AssistantTask.EDIT) },
                                        starting = runningBots[selectedProject.id]?.status == BotRunStatus.STARTING,
                                        running = runningBots[selectedProject.id]?.status in setOf(BotRunStatus.RUNNING, BotRunStatus.STARTING, BotRunStatus.PAUSED),
                                        terminal = { close -> DesktopTerminalScreen(isRu = isRu, onBack = close, projects = projects) },
                                        systemBack = { action ->
                                            val latest by rememberUpdatedState(action)
                                            DisposableEffect(Unit) {
                                                editorBack = { latest() }
                                                onDispose { editorBack = null }
                                            }
                                        },
                                        onCameraChanged = { id, x, y, z, density -> scope.launch { repository.saveViewport(id, x, y, z, density) } },
                                        inputProject = selectedProject,
                                        plugins = plugins,
                                        isRu = isRu,
                                        onUpdateProject = { updated ->
                                    scope.launch {
                                        try { repository.saveProject(updated) }
                                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                                        catch (_: Exception) {
                                            showMessage(if (isRu) "Не удалось сохранить проект. Проверьте свободное место." else "Could not save project. Check available storage.")
                                        }
                                    }
                                },
                                onOpenCodeEditor = { currentScreen = DesktopScreenState.CODE_EDITOR },
                                        onRunBot = { p ->
                                            if (runningBots[p.id]?.status in setOf(BotRunStatus.RUNNING, BotRunStatus.STARTING, BotRunStatus.PAUSED)) {
                                                DesktopBotManager.stopBot(p.id)
                                            } else {
                                                DesktopBotManager.startBot(p, repository)
                                                botForLogs = p
                                            }
                                        },
                                        onExportBlockAsPlugin = { blk ->
                                            val pkg = BotPluginPackager.exportProjectBlocksAsPlugin(
                                                name = "${selectedProject.name}: ${blk.title}",
                                                author = "Creator",
                                                description = blk.helpSummary.ifBlank { blk.messageText },
                                                blocks = listOf(blk)
                                            )
                                            exportBotPluginFile(pkg)
                                        },
                                        onBack = {
                                            openSimulatorOnEntry = false
                                            currentScreen = DesktopScreenState.DASHBOARD
                                        },
                                        onToast = { showMessage(it) },
                                        onOverlayChanged = { builderHasOverlay = it },
                                        openSimulatorInitially = openSimulatorOnEntry
                                    )
                                    DesktopScreenState.CODE_EDITOR -> SourceEditor(selectedProject,isRu,
                                        onSave = { project ->
                                            repository.saveProject(project)
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.writeProjectFilesToDisk(project) }
                                        },
                                        onBack = { currentScreen = DesktopScreenState.PUZZLE_BUILDER }
                                    ) { receive, failure ->
                                        val open: () -> Unit = {
                                            DesktopUtils.pickFile(if(isRu) "Добавить файл" else "Add file")?.let { file ->
                                                scope.launch {
                                                    try {
                                                        val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                            file.inputStream().use { it.bounded(ChatFiles.LIMIT) }
                                                        }
                                                        receive(file.name, bytes)
                                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                                    catch (_: Exception) { failure(if (isRu) "Не удалось прочитать файл до 32 МБ" else "Cannot read file up to 32 MB") }
                                                }
                                            }
                                        }
                                        open
                                    }
                                    DesktopScreenState.TERMINAL -> DesktopTerminalScreen(
                                        isRu = isRu,
                                        onBack = { currentScreen = DesktopScreenState.DASHBOARD },
                                        projects = projects,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (currentScreen in listOf(DesktopScreenState.PUZZLE_BUILDER, DesktopScreenState.CODE_EDITOR)) {
            
            EditorAssistantPanel(assistant, selectedProject, isRu, ::pickAssistantFile,
                save = { repository.saveProject(it) }, install = ::installProposal, dismiss = assistant::closeEditor)
        }
            if (createImportDialogStep != 0) {
                fun cancelDialog() { createImportDialogStep = 0; dropImport = null }
                ProjectDialog(isRu, createImportDialogStep == 2, ::cancelDialog,
                    save = { project ->
                        repository.saveProject(project)
                        selectedProjectId = project.id
                        openSimulatorOnEntry = false
                        currentScreen = DesktopScreenState.PUZZLE_BUILDER
                        cancelDialog()
                    },
                    onAssistant = { lang, name ->
                        cancelDialog()
                        assistantChat(if (lang == BotLanguage.CPP) AssistantTask.CPP else AssistantTask.PYTHON, prompt = name)
                    }, dropped = dropImport)
            }

            if (showCreatorPathDialog) {
                CreatorPathDialog(
                    isRu = isRu,
                    onSelectTemplateProject = { generated ->
                        scope.launch {
                            repository.saveProject(generated)
                            repository.writeProjectFilesToDisk(generated)
                            selectedProjectId = generated.id
                            openSimulatorOnEntry = true
                            showCreatorPathDialog = false
                            currentScreen = DesktopScreenState.PUZZLE_BUILDER
                            showMessage(if (isRu) "Шаблон загружен и готов в симуляторе!" else "Template loaded & ready in Simulator!")
                        }
                    },
                    onDismiss = { showCreatorPathDialog = false }
                )
            }

            if (showWelcomeGuide) {
                CreatorGreeting(isRu) {
                    showWelcomeGuide = false
                    repository.setSeenGuide(true)
                }
            }

            botForLogs?.let { p ->
                DesktopBotLogsDialog(
                    project = p,
                    runtimeState = runningBots[p.id],
                    isRu = isRu,
                    onDismiss = { botForLogs = null }
                )
            }

            projectToDelete?.let { p ->
                AlertDialog(
                    onDismissRequest = { projectToDelete = null },
                    title = { Text(if (isRu) "Удалить бота?" else "Delete Bot?") },
                    text = { Text(if (isRu) "Проект «${p.name}» будет удалён с диска." else "Project «${p.name}» will be deleted.") },
                    confirmButton = {
                        Button(
                            onClick = {
                                DesktopBotManager.stopBot(p.id)
                                scope.launch { repository.deleteProject(p.id) }
                                projectToDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(if (isRu) "Удалить" else "Delete")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { projectToDelete = null }) { Text(if (isRu) "Отмена" else "Cancel") }
                    }
                )
            }


            SnackbarHost(
            hostState = snackbars,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
                .padding(bottom = if (maxWidth < 600.dp && currentScreen == DesktopScreenState.DASHBOARD) 80.dp else 0.dp),
        )
        }
        }
    }
}

@Composable
private fun DesktopBotsDashboard(
    projects: List<BotProject>,
    runningBots: Map<String, DesktopBotRuntimeState>,
    isRu: Boolean,
    onSelectProject: (BotProject) -> Unit,
    onToggleRun: (BotProject) -> Unit,
    onPauseBot: (BotProject) -> Unit,
    onResumeBot: (BotProject) -> Unit,
    onOpenLogs: (BotProject) -> Unit,
    onDownloadZip: (BotProject) -> Unit,
    onDeleteRequest: (BotProject) -> Unit,
    onCreateClick: () -> Unit,
    onImportClick: () -> Unit,
    onOpenTerminal: () -> Unit,
    onShowGuide: () -> Unit,
    repository: DesktopRepository,
    onToast: (String) -> Unit
) {
    StudioDashboard(
        startingIds = runningBots.filterValues { StudioStatus.from(it.status) == StudioStatus.STARTING }.keys,
        activeIds = runningBots.filterValues { StudioStatus.from(it.status).active }.keys,
        saveProject = { repository.saveProject(it) },
        ru = isRu, projects = projects,
        open = onSelectProject, toggle = onToggleRun, logs = onOpenLogs,
        create = onCreateClick, importFile = onImportClick,
        terminal = onOpenTerminal, guide = onShowGuide,
        avatar = { project -> desktopAvatar(project, repository) }
    ) { project ->
        DesktopBotProjectCard(project, runningBots[project.id], isRu, { onSelectProject(project) },
            { onToggleRun(project) }, { onPauseBot(project) }, { onResumeBot(project) },
            { onOpenLogs(project) }, { onDownloadZip(project) }, { onDeleteRequest(project) }, repository, onToast)
    }
}

@Composable
private fun desktopAvatar(project: BotProject, repository: DesktopRepository, revision: Int = 0) =
    remember(project.id, revision) {
        val file = repository.getBotAvatarFile(project.id)
        if (file.exists()) runCatching { org.jetbrains.skia.Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap() }.getOrNull() else null
    }

@Composable
private fun DesktopBotProjectCard(
    project: BotProject,
    botState: DesktopBotRuntimeState?,
    isRu: Boolean,
    onSelect: () -> Unit,
    onToggleRun: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onOpenLogs: () -> Unit,
    onDownloadZip: () -> Unit,
    onDelete: () -> Unit,
    repository: DesktopRepository,
    onToast: (String) -> Unit
) {
    var avatarTick by remember { mutableIntStateOf(0) }

    val avatarBitmap = desktopAvatar(project, repository, avatarTick)

    fun pickAvatar() {
        DesktopUtils.pickFile(if (isRu) "Выберите картинку для аватарки бота" else "Choose bot avatar image")?.let { f ->
            runCatching {
                val bmp = org.jetbrains.skia.Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap()
                if (bmp.width > 0) {
                    repository.saveBotAvatar(project.id, f)
                    avatarTick++
                    onToast(if (isRu) "Аватарка бота обновлена!" else "Bot avatar updated!")
                }
            }.onFailure {
                onToast(if (isRu) "Неподдерживаемый формат изображения" else "Unsupported image format")
            }
        }
    }

    StudioProjectRow(project, StudioStatus.from(botState?.status), isRu, avatarBitmap,
        ::pickAvatar, { repository.clearBotAvatar(project.id); avatarTick++ }, onSelect, onToggleRun,
        onOpenLogs, onDownloadZip, onDelete, pause = onPause, resume = onResume)
}
