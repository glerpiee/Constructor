package com.bot.telegram.constructor

import com.bot.telegram.constructor.ui.components.motion.Operations
import com.bot.telegram.constructor.ui.studio.assistant.*
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.importer.BotImporter
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.plugins.BotPluginPackager
import com.bot.telegram.constructor.ui.appearance.BackgroundCustomizerLayer
import com.bot.telegram.constructor.ui.appearance.CustomizationScreen
import com.bot.telegram.constructor.ui.studio.ProjectDialog
import com.bot.telegram.constructor.ui.components.dashboard.*
import com.bot.telegram.constructor.ui.dashboard.AndroidDashboardScreen
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.ui.studio.SourceEditor
import com.bot.telegram.constructor.ui.components.controls.BotButton
import com.bot.telegram.constructor.ui.components.controls.BotButtonVariant
import com.bot.telegram.constructor.ui.studio.CreatorPathDialog
import com.bot.telegram.constructor.ui.components.CreatorGreeting
import com.bot.telegram.constructor.ui.studio.PluginsStudioScreen
import com.bot.telegram.constructor.ui.studio.SmartBuilderWorkspace
import com.bot.telegram.constructor.util.AppIconManager
import com.bot.telegram.constructor.ui.theme.AppAppearanceState
import com.bot.telegram.constructor.ui.theme.AppBackgroundMode
import com.bot.telegram.constructor.ui.components.materialPageTransition
import com.bot.telegram.constructor.ui.components.WorkspaceNavigation
import com.bot.telegram.constructor.ui.theme.BotConstructorTheme
import com.bot.telegram.constructor.ui.theme.DockModuleTab
import com.bot.telegram.constructor.ui.theme.LocalAppAppearanceState
import com.bot.telegram.constructor.validator.DiagnosticSeverity
import com.bot.telegram.constructor.validator.ProjectValidator
import com.bot.telegram.constructor.validator.ValidationReport
import com.bot.telegram.constructor.runtime.ConstructorRuntime
import com.bot.telegram.constructor.runtime.BotProcessManager
import com.bot.telegram.constructor.runtime.BotStatus
import com.bot.telegram.constructor.ui.terminal.TerminalScreen
import com.bot.telegram.constructor.ui.components.UniversalRuntimeInstallerDialog
import com.bot.telegram.constructor.ui.terminal.BotLogsDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ScreenState(val depth: Int) {
    DASHBOARD(0),
    PERSONALIZATION(1),
    PUZZLE_BUILDER(2),
    CODE_EDITOR(3),
    TERMINAL(4)
}

data class ExportSuccessInfo(
    val fileName: String,
    val filePath: String,
    val file: File
)


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    val app = applicationContext
                    if (ConstructorRuntime.isInstalled(app)) {
                        try { ConstructorRuntime.ensureRunScript(app) }
                        catch (e: Exception) { android.util.Log.e("BotConstructor", "Runtime preparation", e) }
                    }
                }
            }
            val prefs = remember { getSharedPreferences("bot_constructor_prefs", Context.MODE_PRIVATE) }
            val repo = remember { ProjectRepository(this) }
            val defaultLang = remember { prefs.getString("pref_lang", null) ?: "ru" }
            val systemDark = isSystemInDarkTheme()
            var themeMode by remember { mutableStateOf(repo.getThemeMode()) }
            val isDarkTheme = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            SideEffect {
                val bars = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !isDarkTheme
                bars.isAppearanceLightNavigationBars = !isDarkTheme
            }
            var colorPreset by remember { mutableStateOf(prefs.getString("pref_color_preset", "dynamic") ?: "dynamic") }
            var currentAppIcon by remember { mutableStateOf(prefs.getString("pref_app_icon", "default") ?: "default") }
            var liteGraphicsMode by remember { mutableStateOf(prefs.getBoolean("pref_lite_graphics", false)) }
            var appLanguage by remember { mutableStateOf(defaultLang) }
            val savedAppearance = remember { repo.loadAppearanceState() }
            var appearanceState by remember { mutableStateOf(savedAppearance) }


            BotConstructorTheme(
                darkTheme = isDarkTheme,
                colorPreset = colorPreset,
                liteGraphicsMode = liteGraphicsMode,
                reduceMotion = appearanceState.reduceMotion,
                amoled = appearanceState.amoled,
                textScale = appearanceState.textScale,
                appearanceState = appearanceState,
            ) {
                BotAppRoot(
                    appLanguage = appLanguage,
                    onChangeLanguage = {
                        appLanguage = it
                        prefs.edit().putString("pref_lang", it).apply()
                    },
                    themeMode = themeMode,
                    onChangeThemeMode = { m ->
                        themeMode = m
                        repo.saveThemeMode(m)
                    },
                    colorPreset = colorPreset,
                    onChangeColorPreset = {
                        colorPreset = it
                        prefs.edit().putString("pref_color_preset", it).apply()
                    },
                    currentAppIcon = currentAppIcon,
                    onChangeAppIcon = { newIcon ->
                        currentAppIcon = newIcon
                        prefs.edit().putString("pref_app_icon", newIcon).apply()
                        AppIconManager.applyIcon(this@MainActivity, newIcon)
                    },
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { dark ->
                        val next = if (dark) "dark" else "light"
                        themeMode = next
                        repo.saveThemeMode(next)
                    },
                    liteGraphicsMode = liteGraphicsMode,
                    onToggleLiteGraphicsMode = { lite ->
                        liteGraphicsMode = lite
                        prefs.edit().putBoolean("pref_lite_graphics", lite).apply()
                    },

                    appearanceState = appearanceState,
                    onAppearanceChanged = { appearanceState = it }
                )
            }
        }
    }
}

@Composable
fun BotAppRoot(
    appLanguage: String,
    onChangeLanguage: (String) -> Unit,
    themeMode: String = "system",
    onChangeThemeMode: (String) -> Unit = {},
    colorPreset: String,
    onChangeColorPreset: (String) -> Unit,
    currentAppIcon: String = "default",
    onChangeAppIcon: (String) -> Unit = {},
    isDarkTheme: Boolean = false,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    liteGraphicsMode: Boolean = false,
    onToggleLiteGraphicsMode: (Boolean) -> Unit = {},
    appearanceState: AppAppearanceState,
    onAppearanceChanged: (AppAppearanceState) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isRu = appLanguage == "ru"

    val prefs = remember { context.getSharedPreferences("bot_constructor_prefs", Context.MODE_PRIVATE) }
    var currentScreen by rememberSaveable { mutableStateOf(ScreenState.DASHBOARD) }
    var currentDockTab by rememberSaveable { mutableStateOf(DockModuleTab.BOTS) }

    val repository = remember { ProjectRepository(context) }
    var plugins by remember { mutableStateOf(repository.loadPlugins()) }
    val projects by repository.projectsFlow.collectAsState()
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedProject = remember(projects, selectedProjectId) {
        projects.find { it.id == selectedProjectId }
            ?: projects.firstOrNull()
            ?: BotProject.createDefault(
                "Smart Bot 2026",
                ""
            )
    }

    var projectForContentView by remember { mutableStateOf<BotProject?>(null) }
    var projectToDelete by remember { mutableStateOf<BotProject?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportBotDialog by remember { mutableStateOf(false) }
    var plusMenuInitialStep by remember { mutableIntStateOf(0) }
    var showCreatorPathDialog by remember { mutableStateOf(false) }
    var openSimulatorOnEntry by remember { mutableStateOf(false) }
    var builderHasOverlay by remember { mutableStateOf(false) }
    var showRuntimeInstallDialog by remember { mutableStateOf(false) }
    var botForLogs by remember { mutableStateOf<BotProject?>(null) }

    val hasSeenGuide = remember { prefs.getBoolean("has_seen_welcome_guide_v1", false) }
    var showWelcomeGuide by remember { mutableStateOf(!hasSeenGuide) }
    var showBatteryPromptForProject by remember { mutableStateOf<BotProject?>(null) }

    val runningBots by BotProcessManager.runningBots.collectAsState()

    LaunchedEffect(projects, runningBots) {
        com.bot.telegram.constructor.glance.updateAllBotGlanceWidgets(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(showWelcomeGuide) {
        if (!showWelcomeGuide && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !prefs.getBoolean("notification_permission_requested", false) &&
            !com.bot.telegram.constructor.util.PermissionManager.hasNotificationPermission(context)
        ) {
            prefs.edit().putBoolean("notification_permission_requested", true).apply()
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Состояния валидации и экспорта (Requirements 6 & 7)
    var exportSuccessInfo by remember { mutableStateOf<ExportSuccessInfo?>(null) }
    var exportValidationError by remember { mutableStateOf<ValidationReport?>(null) }
    var exportErrorText by remember { mutableStateOf<String?>(null) }

    val snackbars = remember { SnackbarHostState() }
    fun showMessage(message: String, error: Boolean = false) {
        if (message.isBlank()) return
        coroutineScope.launch {
            if (snackbars.currentSnackbarData?.visuals?.message == message) return@launch
            snackbars.showSnackbar(
                message = message,
                withDismissAction = true,
                duration = if (error) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    fun startBotExecution(project: BotProject) {
        coroutineScope.launch {
            showMessage(if (isRu) "Запуск «${project.name}» во встроенной среде..." else "Starting '${project.name}'...")
            val result = BotProcessManager.startBot(context, project)
            if (result.isSuccess) {
                botForLogs = project
                showMessage(if (isRu) "Бот запущен (PID: ${result.getOrNull()})" else "Bot started (PID: ${result.getOrNull()})")
            } else {
                showMessage("${if (isRu) "Ошибка запуска" else "Launch error"}: ${result.exceptionOrNull()?.message}", error = true)
            }
        }
    }

    fun handleToggleRunBot(project: BotProject) {
        if (!ConstructorRuntime.isInstalled(context)) {
            showRuntimeInstallDialog = true
            return
        }
        val state = BotProcessManager.getBotState(project.id)
        val isActive = state?.status == BotStatus.RUNNING || state?.status == BotStatus.PAUSED
        if (isActive) {
            BotProcessManager.stopBot(context, project.id)
            showMessage(if (isRu) "Бот '${project.name}' остановлен" else "Bot '${project.name}' stopped")
        } else {
            val hasIgnoredBattery = prefs.getBoolean("has_prompted_battery_opt", false)
            if (!hasIgnoredBattery && !com.bot.telegram.constructor.util.PermissionManager.isIgnoringBatteryOptimizations(context)) {
                showBatteryPromptForProject = project
            } else {
                startBotExecution(project)
            }
        }
    }

    fun handlePauseBot(project: BotProject) {
        val success = BotProcessManager.pauseBot(context, project.id)
        if (success) {
            showMessage(if (isRu) "Бот '${project.name}' приостановлен" else "Bot '${project.name}' paused")
        }
    }

    fun handleResumeBot(project: BotProject) {
        val success = BotProcessManager.resumeBot(context, project.id)
        if (success) {
            showMessage(if (isRu) "Бот '${project.name}' возобновлён" else "Bot '${project.name}' resumed")
        }
    }

    fun launchInTermux(project: BotProject) {
        handleToggleRunBot(project)
    }

    // Надежный экспорт с предварительной валидацией кода (Requirements 6 & 7)
    fun executeExport(project: BotProject) {
        val validation = ProjectValidator.validate(project, isRu)
        if (!validation.isExportReady) {
            exportValidationError = validation
            return
        }

        try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val exportDir = File(downloadsDir, "BotConstructor")
            if (!exportDir.exists()) exportDir.mkdirs()

            val safeName = project.name.replace(" ", "_")
            val zipFile = File(exportDir, "$safeName.zip")
            val files = CodeGenerator.getAllProjectFiles(project)

            ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                for ((path, content) in files) {
                    zip.putNextEntry(ZipEntry(path))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }

            exportSuccessInfo = ExportSuccessInfo(
                fileName = zipFile.name,
                filePath = zipFile.absolutePath,
                file = zipFile
            )
        } catch (e: Exception) {
            exportErrorText = e.localizedMessage ?: if (isRu) "Не удалось записать архив" else "Failed to write archive"
        }
    }

    fun updateAppearance(next: AppAppearanceState) {
        onAppearanceChanged(next)
        repository.saveAppearanceState(next)
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) coroutineScope.launch {
            val savedPath = withContext(Dispatchers.IO) { repository.saveBackgroundPhotoFromUri(uri) }
            if (savedPath != null) {
                onChangeColorPreset("dynamic")
                updateAppearance(appearanceState.copy(
                    backgroundMode = AppBackgroundMode.CUSTOM_PHOTO,
                    dynamicFromBackground = true,
                    customPhotoPath = savedPath
                ))
                showMessage(if (isRu) "Фотография фона обновлена!" else "Background updated!")
            } else showMessage(if (isRu) "Не удалось открыть фото" else "Could not open image", error = true)
        }
    }

    val botPluginImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            runCatching {
                val bytes = context.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } ?: ByteArray(0)
                val imported = BotPluginPackager.importPluginFromBytes(bytes).getOrThrow()
                val existingIdx = plugins.indexOfFirst { p -> p.id == imported.id || p.name == imported.name }
                plugins = if (existingIdx >= 0) {
                    plugins.mapIndexed { i, p -> if (i == existingIdx) imported else p }
                } else {
                    listOf(imported) + plugins
                }
                repository.savePlugins(plugins)
                showMessage(if (isRu) "Плагин «${imported.name}» установлен!" else "Plugin '${imported.name}' installed!")
            }.onFailure { err ->
                showMessage("${if (isRu) "Ошибка .botplugin" else ".botplugin error"}: ${err.localizedMessage}", error = true)
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            coroutineScope.launch {
                runCatching {
                    val json = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } ?: ""
                    val pkg = BotPluginPackager.parseWorkspaceBackupJson(json).getOrThrow()
                    repository.mergeProjects(pkg.projects)
                    if (pkg.plugins.isNotEmpty()) {
                        plugins = com.bot.telegram.constructor.plugins.BotPluginEngine.ensureSystemPlugins(pkg.plugins)
                        repository.savePlugins(plugins)
                    }
                    pkg.appearance?.let { app -> updateAppearance(app) }
                    showMessage(
                        if (isRu) "Восстановлено: ${pkg.projects.size} ботов и ${pkg.plugins.size} плагинов"
                        else "Restored ${pkg.projects.size} bots & ${pkg.plugins.size} plugins"
                    )
                }.onFailure { err ->
                    showMessage("${if (isRu) "Ошибка бэкапа" else "Backup error"}: ${err.localizedMessage}", error = true)
                }
            }
        }
    }

    fun exportBotPluginToDownloads(plugin: PluginDefinition) {
        runCatching {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dir = File(downloadsDir, "BotConstructor").apply { mkdirs() }
            val safeName = plugin.name.replace(Regex("[^a-zA-Z0-9а-яА-Я_-]+"), "_")
            val file = File(dir, "$safeName.botplugin")
            file.writeBytes(BotPluginPackager.exportPluginToBytes(plugin, asZipArchive = false))
            exportSuccessInfo = ExportSuccessInfo(file.name, file.absolutePath, file)
        }.onFailure {
            exportErrorText = it.localizedMessage
        }
    }

    fun exportWorkspaceBackup() {
        coroutineScope.launch {
            try {
                val file = Operations.track(if (isRu) "Резервная копия" else "Backup") {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val dir = File(downloads, "BotConstructor").apply { mkdirs() }
                        File(dir, "constructor-backup.botplugin-backup.json").also {
                            it.writeText(BotPluginPackager.exportWorkspaceBackupJson(projects, plugins, appearanceState), Charsets.UTF_8)
                        }
                    }
                }
                exportSuccessInfo = ExportSuccessInfo(file.name, file.absolutePath, file)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { exportErrorText = e.localizedMessage ?: "Backup failed" }
        }
    }

    // Поддержка системного Back: возврат с настроек на главную вкладку док-бара
    BackHandler(
        enabled = currentScreen == ScreenState.DASHBOARD && currentDockTab != DockModuleTab.entries.firstOrNull()
    ) {
        currentDockTab = DockModuleTab.BOTS
    }

    BackHandler(enabled = currentScreen == ScreenState.PERSONALIZATION ||
        currentScreen == ScreenState.TERMINAL || currentScreen == ScreenState.PUZZLE_BUILDER) {
        if (currentScreen == ScreenState.PUZZLE_BUILDER) {
            openSimulatorOnEntry = false
            builderHasOverlay = false
        }
        currentScreen = ScreenState.DASHBOARD
    }

    val assistant = viewModel<AssistantViewModel>().controller
    suspend fun installProposal(plugin: PluginDefinition) {
        require(plugins.none { it.name.equals(plugin.name, true) }) { "Плагин с таким именем уже есть" }
        val updated = plugins + plugin
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.savePlugins(updated) }
        plugins = updated
    }
    LaunchedEffect(currentScreen, selectedProjectId) {
        if (assistant.editorPanel && (currentScreen !in listOf(ScreenState.PUZZLE_BUILDER, ScreenState.CODE_EDITOR) ||
                assistant.chat.projectId != selectedProjectId)) assistant.closeEditor()
    }
    fun assistantChat(task: AssistantTask, project: BotProject? = null, prompt: String = "") {
        if (!assistant.disabled) assistant.newChat(task, project, prompt)
        currentDockTab = DockModuleTab.DASHBOARD
        currentScreen = ScreenState.DASHBOARD
    }
    val resolver = context.applicationContext.contentResolver
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) assistant.attach {
            require(uris.size <= ChatFiles.MAX_FILES) { ChatFiles.limitMessage }
            var size = 0
            uris.map { uri ->
                val name = resolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment.orEmpty()
                val part = requireNotNull(resolver.openInputStream(uri)).use { input -> ChatFiles.read(name, input) }
                size += part.bytes.size
                require(size <= ChatFiles.TOTAL_LIMIT) { ChatFiles.limitMessage }
                part
            }
        }
    }
    fun pickAssistantFile() { attachmentPicker.launch(arrayOf("*/*")) }
    CompositionLocalProvider(
        LocalAppAppearanceState provides appearanceState,
        LocalOpenAssistant provides { project, task ->
            if (project != null && currentScreen in listOf(ScreenState.PUZZLE_BUILDER, ScreenState.CODE_EDITOR)) {
                assistant.openEditor(project, task)
            } else assistantChat(task, project)
        },
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            BackgroundCustomizerLayer(
                appearance = appearanceState,
                modifier = Modifier
                    .fillMaxSize()
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = { materialPageTransition(appearanceState.reduceMotion || liteGraphicsMode) },
                    contentAlignment = Alignment.TopStart,
                    modifier = Modifier.fillMaxSize(),
                    label = "GlobalScreenTransition"
                ) { screen ->
                    when (screen) {
                        ScreenState.DASHBOARD -> {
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
                                                currentScreen = ScreenState.PUZZLE_BUILDER
                                            },
                                            save = { project -> repository.saveProject(project) },
                                            install = ::installProposal,
                                            installed = { currentDockTab = DockModuleTab.PLUGINS })
                                    }
                                    DockModuleTab.BOTS -> {
                                        AndroidDashboardScreen(
                                            projects = projects,
                                            runningBots = runningBots,
                                            isRu = isRu,
                                            onSelectProject = { p ->
                                                openSimulatorOnEntry = false
                                                selectedProjectId = p.id
                                                currentScreen = ScreenState.PUZZLE_BUILDER
                                            },
                                            onToggleRun = ::handleToggleRunBot,
                                            onPause = ::handlePauseBot,
                                            onResume = ::handleResumeBot,
                                            onOpenLogs = { p -> botForLogs = p },
                                            onDownloadZip = { p -> executeExport(p) },
                                            onViewContent = { p -> projectForContentView = p },
                                            onDeleteRequest = { p -> projectToDelete = p },
                                            onCreateClick = { showCreateDialog = true },
                                            onImportClick = { showImportBotDialog = true },
                                            onOpenTerminal = { currentScreen = ScreenState.TERMINAL },
                                            onShowGuide = { showCreatorPathDialog = true },
                                            repository = repository,
                                            onToast = { msg -> showMessage(msg) }
                                        )
                                    }
                                    DockModuleTab.SETTINGS -> {
                                        StudioSettings(
                                            models = {
                                                currentDockTab = DockModuleTab.DASHBOARD
                                                assistant.settings = true
                                            },
                                            ru = isRu,
                                            language = onChangeLanguage, customize = { currentScreen = ScreenState.PERSONALIZATION },
                                            plugins = { currentDockTab = DockModuleTab.PLUGINS },
                                            terminal = { currentScreen = ScreenState.TERMINAL },
                                            backup = ::exportWorkspaceBackup, restore = { restoreBackupLauncher.launch("*/*") },
                                            community = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/creatorconstructor"))) }
                                                    .onFailure { showMessage(if (isRu) "Не удалось открыть Telegram" else "Unable to open Telegram") }
                                            },
                                            runtime = { showRuntimeInstallDialog = true }
                                        )
                                    }
                                    DockModuleTab.PLUGINS -> {
                                        PluginsStudioScreen(
                                            plugins = plugins,
                                            isRu = isRu,
                                            onUpdatePluginSettings = { id, s ->
                                                plugins = plugins.map { if (it.id == id) it.copy(settings = s) else it }
                                                repository.savePlugins(plugins)
                                            },
                                            onDeletePlugin = { delId ->
                                                plugins = plugins.filter { it.id != delId }
                                                repository.savePlugins(plugins)
                                            },
                                            onImportBotPluginFile = { botPluginImportLauncher.launch("*/*") },
                                            onExportBotPluginFile = ::exportBotPluginToDownloads,
                                            onBackupWorkspace = ::exportWorkspaceBackup,
                                            onRestoreWorkspace = { restoreBackupLauncher.launch("*/*") },
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }
                            }
                        }
                        ScreenState.PERSONALIZATION -> {
                            CustomizationScreen(
                                themeMode = themeMode,
                                onChangeThemeMode = onChangeThemeMode,
                                colorPreset = colorPreset,
                                onChangeColorPreset = onChangeColorPreset,
                                appearance = appearanceState,
                                onUpdateAppearance = ::updateAppearance,
                                onPickBackgroundPhoto = { wallpaperPickerLauncher.launch("image/*") },
                                liteGraphicsMode = liteGraphicsMode,
                                onToggleLiteGraphicsMode = onToggleLiteGraphicsMode,
                                isRu = isRu,
                                onBack = { currentScreen = ScreenState.DASHBOARD }
                            )
                        }
                        ScreenState.PUZZLE_BUILDER -> {
                            SmartBuilderWorkspace(
                                assistantVisible = assistant.editorPanel,
                                onAssistant = { build -> assistant.openEditor(selectedProject, if (build) AssistantTask.BUILD else AssistantTask.EDIT) },
                                starting = runningBots[selectedProject.id]?.status == BotStatus.STARTING,
                                running = runningBots[selectedProject.id]?.status in setOf(BotStatus.RUNNING, BotStatus.PAUSED),
                                terminal = { close -> TerminalScreen(isRu = isRu, onBack = close, onInstallRequest = { showRuntimeInstallDialog = true }) },
                                systemBack = { action -> BackHandler(onBack = action) },
                                onCameraChanged = { id, x, y, z, density -> coroutineScope.launch { repository.saveViewport(id, x, y, z, density) } },
                                inputProject = selectedProject,
                                plugins = plugins,
                                isRu = isRu,
                                onUpdateProject = { updated ->
                                    coroutineScope.launch {
                                        try { repository.saveProject(updated) }
                                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                                        catch (_: Exception) {
                                            showMessage(if (isRu) "Не удалось сохранить проект. Проверьте свободное место." else "Could not save project. Check available storage.")
                                        }
                                    }
                                },
                                onOpenCodeEditor = { currentScreen = ScreenState.CODE_EDITOR },
                                onRunBot = { p -> handleToggleRunBot(p) },
                                onExportBlockAsPlugin = { blk ->
                                    val pkg = BotPluginPackager.exportProjectBlocksAsPlugin(
                                        name = "${selectedProject.name}: ${blk.title}",
                                        author = "Creator",
                                        description = blk.helpSummary.ifBlank { blk.messageText },
                                        blocks = listOf(blk)
                                    )
                                    exportBotPluginToDownloads(pkg)
                                },
                                onBack = {
                                    openSimulatorOnEntry = false
                                    currentScreen = ScreenState.DASHBOARD
                                },
                                onToast = { msg -> showMessage(msg) },
                                onOverlayChanged = { builderHasOverlay = it },
                                openSimulatorInitially = openSimulatorOnEntry
                            )
                        }
                        ScreenState.CODE_EDITOR -> {
                            SourceEditor(selectedProject, isRu,
                                onSave = { project -> repository.saveProject(project) },
                                onBack = { currentScreen = ScreenState.PUZZLE_BUILDER },
                                systemBack = { action -> BackHandler(onBack = action) }
                            ) { receive, failure ->
                                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                    if (uri != null) coroutineScope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                val resolver = context.contentResolver
                                                val name = resolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                                                    if (it.moveToFirst()) it.getString(0) else null
                                                } ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
                                                name to requireNotNull(resolver.openInputStream(uri)).use { it.bounded(ChatFiles.LIMIT) }
                                            }
                                            receive(file.first, file.second)
                                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                        catch (_: Exception) { failure(if (isRu) "Не удалось прочитать файл до 32 МБ" else "Cannot read file up to 32 MB") }
                                    }
                                }
                                val launch: () -> Unit = { picker.launch(arrayOf("*/*")) }
                                launch
                            }
                        }
                        ScreenState.TERMINAL -> {
                            TerminalScreen(
                                isRu = isRu,
                                onBack = { currentScreen = ScreenState.DASHBOARD },
                                onInstallRequest = { showRuntimeInstallDialog = true },
                                projects = projects,
                            )
                        }
                    }
                }
            }
        }

        if (currentScreen in listOf(ScreenState.PUZZLE_BUILDER, ScreenState.CODE_EDITOR)) {
            BackHandler(enabled = assistant.editorPanel) { assistant.closeEditor() }
            EditorAssistantPanel(assistant, selectedProject, isRu, ::pickAssistantFile,
                save = { repository.saveProject(it) }, install = ::installProposal, dismiss = assistant::closeEditor)
        }
        BackHandler(enabled = assistant.settings || assistant.history) {
            if (assistant.settings) assistant.settings = false else assistant.history = false
        }
        SnackbarHost(
            hostState = snackbars,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
                .padding(bottom = if (maxWidth < 600.dp && currentScreen == ScreenState.DASHBOARD) 80.dp else 0.dp),
        )
    }

    if (showCreatorPathDialog) {
        CreatorPathDialog(
            isRu = isRu,
            onSelectTemplateProject = { generated ->
                coroutineScope.launch {
                    repository.saveProject(generated)
                    selectedProjectId = generated.id
                    openSimulatorOnEntry = true
                    showCreatorPathDialog = false
                    currentScreen = ScreenState.PUZZLE_BUILDER
                    showMessage(if (isRu) "Шаблон загружен и готов в симуляторе!" else "Template ready in Simulator!")
                }
            },
            onDismiss = { showCreatorPathDialog = false }
        )
    }
    } // end CompositionLocalProvider

    // Диалог: Результат успешного экспорта (Requirement 7)
    exportSuccessInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { exportSuccessInfo = null },
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(if (isRu) "Экспорт успешно завершен!" else "Export Succeeded!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isRu) "Файл проекта сохранен на устройство:" else "Project archive saved:")
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(info.fileName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            Text(info.filePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    Text(
                        if (isRu) "Вы можете передать архив или открыть его в файловом менеджере." else "You can share or open the ZIP archive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", info.file)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, if (isRu) "Поделиться проектом" else "Share project"))
                    } catch (e: Exception) {
                        showMessage("${if (isRu) "Не удалось открыть меню отправки" else "Share error"}: ${e.localizedMessage}")
                    }
                }) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRu) "Поделиться" else "Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportSuccessInfo = null }) {
                    Text("OK")
                }
            }
        )
    }

    // Диалог: Ошибки перед экспортом (Requirement 6)
    exportValidationError?.let { report ->
        AlertDialog(
            onDismissRequest = { exportValidationError = null },
            icon = { Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (isRu) "Экспорт остановлен: ошибки в проекте" else "Export Blocked: Issues Found") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (isRu) "Перед экспортом бот был проверен встроенным верификатором кода. Исправьте ошибки:"
                        else "Validator detected issues before building export:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    report.issues.filter { it.severity == DiagnosticSeverity.ERROR }.forEach { issue ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(issue.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
                                Text(issue.description, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    exportValidationError = null
                    currentScreen = ScreenState.PUZZLE_BUILDER
                }) {
                    Text(if (isRu) "Исправить в редакторе" else "Fix in Builder")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportValidationError = null }) {
                    Text(if (isRu) "Закрыть" else "Close")
                }
            }
        )
    }

    // Диалог установки встроенной среды Constructor Runtime
    if (showRuntimeInstallDialog) {
        UniversalRuntimeInstallerDialog(
            onDismiss = { showRuntimeInstallDialog = false },
            onInstalled = {
                showRuntimeInstallDialog = false
                showMessage(if (isRu) "Встроенная среда успешно установлена!" else "Embedded runtime installed successfully!")
            }
        )
    }

    // Диалог просмотра логов бота
    botForLogs?.let { project ->
        BotLogsDialog(
            project = project,
            onDismiss = { botForLogs = null }
        )
    }

    // Диалог: Ошибка экспорта
    exportErrorText?.let { error ->
        AlertDialog(
            onDismissRequest = { exportErrorText = null },
            icon = { Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (isRu) "Ошибка экспорта" else "Export Error") },
            text = { Text(error) },
            confirmButton = {
                Button(onClick = { exportErrorText = null }) {
                    Text("OK")
                }
            }
        )
    }

    if (showWelcomeGuide) {
        CreatorGreeting(isRu) {
            showWelcomeGuide = false
            prefs.edit().putBoolean("has_seen_welcome_guide_v1", true).apply()
        }
    }

    // Диалог: Запрос отключения оптимизации батареи для фоновой работы
    showBatteryPromptForProject?.let { project ->
        AlertDialog(
            onDismissRequest = {
                showBatteryPromptForProject = null
                prefs.edit().putBoolean("has_prompted_battery_opt", true).apply()
                startBotExecution(project)
            },
            icon = { Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(if (isRu) "Разрешить фоновую работу" else "Allow Background Execution") },
            text = {
                Text(
                    if (isRu) "Чтобы бот '${project.name}' работал стабильно в фоновом режиме и при выключенном экране, рекомендуется отключить оптимизацию расхода батареи для Constructor."
                    else "To ensure '${project.name}' runs stably in the background and when the screen is off, disable battery optimization for Constructor.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatteryPromptForProject = null
                        prefs.edit().putBoolean("has_prompted_battery_opt", true).apply()
                        com.bot.telegram.constructor.util.PermissionManager.requestIgnoreBatteryOptimizations(context)
                        startBotExecution(project)
                    }
                ) {
                    Text(if (isRu) "Настроить" else "Settings")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBatteryPromptForProject = null
                        prefs.edit().putBoolean("has_prompted_battery_opt", true).apply()
                        startBotExecution(project)
                    }
                ) {
                    Text(if (isRu) "Позже" else "Later")
                }
            }
        )
    }

    projectToDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (isRu) "Удалить бота?" else "Delete Bot?") },
            text = { Text("${if (isRu) "Вы уверены, что хотите удалить проект" else "Are you sure you want to delete project"} '${p.name}'?") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteProject(p.id)
                            try {
                                val projectDir = com.bot.telegram.constructor.runtime.BotProjectPaths.getProjectDir(context, p)
                                if (projectDir.exists()) projectDir.deleteRecursively()
                            } catch (_: Exception) {}
                        }
                        projectToDelete = null
                        showMessage(if (isRu) "Бот удален" else "Bot deleted")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isRu) "Удалить" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) {
                    Text(if (isRu) "Отмена" else "Cancel")
                }
            }
        )
    }

    if (showCreateDialog || showImportBotDialog) {
        fun dismissCreate() {
            showCreateDialog = false
            showImportBotDialog = false
        }
        ProjectDialog(isRu, showImportBotDialog, ::dismissCreate,
            back = { action -> BackHandler(onBack = action) },
            save = { project ->
                repository.saveProject(project)
                selectedProjectId = project.id
                openSimulatorOnEntry = false
                currentScreen = ScreenState.PUZZLE_BUILDER
                dismissCreate()
            },
            onAssistant = { language, prompt ->
                dismissCreate()
                assistantChat(if (language == BotLanguage.CPP) AssistantTask.CPP else AssistantTask.PYTHON, prompt = prompt)
            })
    }
}
