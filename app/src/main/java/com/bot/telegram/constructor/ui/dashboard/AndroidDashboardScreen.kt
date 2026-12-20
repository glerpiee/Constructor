package com.bot.telegram.constructor.ui.dashboard

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.bot.telegram.constructor.ui.components.dashboard.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asImageBitmap
import com.bot.telegram.constructor.ProjectRepository
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.runtime.BotRuntimeState

@Composable
fun AndroidDashboardScreen(
    projects: List<BotProject>,
    runningBots: Map<String, BotRuntimeState>,
    isRu: Boolean,
    onSelectProject: (BotProject) -> Unit,
    onToggleRun: (BotProject) -> Unit,
    onPause: (BotProject) -> Unit,
    onResume: (BotProject) -> Unit,
    onOpenLogs: (BotProject) -> Unit,
    onDownloadZip: (BotProject) -> Unit,
    onViewContent: (BotProject) -> Unit,
    onDeleteRequest: (BotProject) -> Unit,
    onCreateClick: () -> Unit,
    onImportClick: () -> Unit,
    onOpenTerminal: () -> Unit,
    onShowGuide: () -> Unit,
    repository: ProjectRepository,
    onToast: (String) -> Unit
) {
    StudioDashboard(
        back = { close -> androidx.activity.compose.BackHandler(onBack = close) },
        startingIds = runningBots.filterValues { StudioStatus.from(it.status) == StudioStatus.STARTING }.keys,
        activeIds = runningBots.filterValues { StudioStatus.from(it.status).active }.keys,
        saveProject = { repository.saveProject(it) },
        ru = isRu,
        projects = projects,
        open = onSelectProject,
        toggle = onToggleRun,
        logs = onOpenLogs,
        create = onCreateClick,
        importFile = onImportClick,
        terminal = onOpenTerminal,
        guide = onShowGuide,
        avatar = { project -> androidAvatar(project, repository) },
    ) { project ->
        AndroidBotProjectCard(project, runningBots[project.id], isRu, { onSelectProject(project) },
            { onToggleRun(project) }, { onOpenLogs(project) }, { onDownloadZip(project) }, { onViewContent(project) },
            { onDeleteRequest(project) }, repository, onToast, { onPause(project) }, { onResume(project) })
    }
}

@Composable
private fun androidAvatar(project: BotProject, repository: ProjectRepository, revision: Int = 0) =
    remember(project.id, revision) {
        val file = repository.getBotAvatarFile(project.id)
        if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull() else null
    }

@Composable
private fun AndroidBotProjectCard(
    project: BotProject,
    botState: BotRuntimeState?,
    isRu: Boolean,
    onSelect: () -> Unit,
    onToggleRun: () -> Unit,
    onOpenLogs: () -> Unit,
    onDownloadZip: () -> Unit,
    onViewFiles: () -> Unit,
    onDelete: () -> Unit,
    repository: ProjectRepository,
    onToast: (String) -> Unit, onPause: () -> Unit, onResume: () -> Unit
) {
    var avatarTick by remember { mutableIntStateOf(0) }

    val avatarBitmap = androidAvatar(project, repository, avatarTick)

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            if (repository.saveBotAvatarFromUri(project.id, uri)) {
                avatarTick++
                onToast(if (isRu) "Аватарка бота обновлена!" else "Bot avatar updated!")
            } else {
                onToast(if (isRu) "Не удалось загрузить изображение" else "Failed to load image")
            }
        }
    }

    StudioProjectRow(project, StudioStatus.from(botState?.status), isRu, avatarBitmap,
        { avatarPicker.launch("image/*") }, { repository.clearBotAvatar(project.id); avatarTick++ },
        onSelect, onToggleRun, onOpenLogs, onDownloadZip, onDelete, files = onViewFiles, pause = onPause, resume = onResume)
}
