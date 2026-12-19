package com.bot.telegram.constructor.ui.components.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.ui.components.BotLogo
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.studio.assistant.*
import com.bot.telegram.constructor.ui.components.controls.BotRunButton
import com.bot.telegram.constructor.ui.theme.botStatusSuccess

@Composable
fun StudioHeader(title: String, showLogo: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            Modifier.weight(1f).padding(start = 2.dp),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun DashboardHeader(
    ru: Boolean,
    create: () -> Unit,
    importFile: () -> Unit,
    terminal: () -> Unit,
    guide: () -> Unit,
) {
    val ai = LocalOpenAssistant.current
    StudioHeader(if (ru) "Боты" else "Bots", showLogo = false) {
        StudioIconButton(
            create,
            Icons.Default.AddCircleOutline,
            size = 42.dp,
            variant = BotButtonVariant.Filled,
            contentDescription = if (ru) "Создать бота" else "New bot",
        )
        BotActionMenu(if (ru) "Действия" else "Actions") { dismiss ->
            BotActionMenuItem(if (ru) "Создать с ИИ" else "Build with AI", Icons.Default.ChatBubbleOutline) { dismiss(); ai(null, AssistantTask.PYTHON) }
            BotActionMenuItem(if (ru) "Адаптировать с ИИ" else "Adapt with AI", Icons.Default.AccountTree) { dismiss(); ai(null, AssistantTask.IMPORT) }
            BotActionMenuItem(if (ru) "Импорт проекта" else "Import project", Icons.Default.UploadFile) { dismiss(); importFile() }
            BotActionMenuItem(if (ru) "Терминал" else "Terminal", Icons.Default.Terminal) { dismiss(); terminal() }
            BotActionMenuItem(if (ru) "Руководство" else "Guide", Icons.AutoMirrored.Filled.MenuBook) { dismiss(); guide() }
        }
    }
}

enum class StudioStatus(val ru: String, val en: String) {
    STOPPED("Остановлен", "Stopped"),
    STARTING("Запускается", "Starting"),
    RUNNING("Запущен", "Running"),
    PAUSED("На паузе", "Paused"),
    ERROR("Ошибка", "Error");

    val active get() = this == RUNNING || this == PAUSED || this == STARTING
    fun title(isRu: Boolean) = if (isRu) ru else en

    companion object {
        fun from(state: Enum<*>?) = entries.firstOrNull { it.name == state?.name } ?: STOPPED
    }
}

@Composable
private fun StudioStatus.ink() = when (this) {
    StudioStatus.ERROR -> MaterialTheme.colorScheme.error
    StudioStatus.RUNNING -> botStatusSuccess()
    StudioStatus.PAUSED, StudioStatus.STARTING -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun DashboardAction(
    project: BotProject?,
    state: StudioStatus,
    ru: Boolean,
    create: () -> Unit,
    toggle: (BotProject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isStop = project != null && state.active
    BotButton(
        onClick = { if (project == null) create() else toggle(project) },
        enabled = state != StudioStatus.STARTING,
        variant = if (isStop) BotButtonVariant.Tonal else BotButtonVariant.Filled,
        size = BotButtonSize.Large,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
        leadingIcon = {
            Icon(
                when {
                    project == null -> Icons.Default.Add
                    state.active -> Icons.Default.Stop
                    else -> Icons.Default.PlayArrow
                },
                null,
            )
        },
    ) {
        Text(
            when {
                project == null -> if (ru) "Создать бота" else "Create bot"
                state == StudioStatus.STARTING -> state.title(ru)
                state.active -> if (ru) "Остановить бота" else "Stop bot"
                else -> if (ru) "Запустить бота" else "Start bot"
            },
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = if (isStop) colors.onSecondaryContainer else colors.onPrimary,
        )
    }
}

@Composable
fun EmptyBots(ru: Boolean, create: () -> Unit, importFile: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(84.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.SmartToy, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Text(if (ru) "Пока нет ботов" else "No bots yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        DashboardAction(null, StudioStatus.STOPPED, ru, create, {}, Modifier.widthIn(max = 320.dp))
        TextButton(importFile, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
            Text(if (ru) "Импортировать проект" else "Import project")
        }
    }
}

@Composable
fun StudioProjectRow(
    project: BotProject,
    state: StudioStatus,
    ru: Boolean,
    avatar: ImageBitmap?,
    pickAvatar: () -> Unit,
    clearAvatar: () -> Unit,
    open: () -> Unit,
    toggle: () -> Unit,
    logs: () -> Unit,
    zip: () -> Unit,
    delete: () -> Unit,
    files: (() -> Unit)? = null,
    pause: (() -> Unit)? = null,
    resume: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        open,
        Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
    ) {
        Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (state.active) colors.primaryContainer else colors.surfaceContainerHighest)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClickLabel = if (ru) "Сменить аватар" else "Change avatar", onClick = pickAvatar),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar == null) Icon(
                    Icons.Outlined.SmartToy,
                    null,
                    tint = if (state.active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
                else Image(avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(state.ink(), CircleShape))
                    Text(
                        project.language.title + " · " + state.title(ru),
                        style = MaterialTheme.typography.bodySmall,
                        color = state.ink(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (project.description.isNotBlank()) Text(
                    project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val runDesc = if (state.active) { if (ru) "Остановить" else "Pause" } else if (ru) "Запустить" else "Start"
            BotRunButton(
                running = state.active,
                onClick = toggle,
                enabled = state != StudioStatus.STARTING,
                contentDescription = runDesc,
                size = 48.dp,
            )
            BotActionMenu(if (ru) "Меню бота" else "Bot menu") { dismiss ->
                BotActionMenuItem(if (ru) "Редактор" else "Editor", Icons.Default.Edit) { dismiss(); open() }
                if (state == StudioStatus.RUNNING && pause != null) BotActionMenuItem(if (ru) "Пауза" else "Pause", Icons.Default.Pause) { dismiss(); pause() }
                if (state == StudioStatus.PAUSED && resume != null) BotActionMenuItem(if (ru) "Продолжить" else "Resume", Icons.Default.PlayArrow) { dismiss(); resume() }
                BotActionMenuItem(if (ru) "Журнал" else "Logs", Icons.Default.Terminal) { dismiss(); logs() }
                if (files != null) BotActionMenuItem(if (ru) "Файлы" else "Files", Icons.Default.Folder) { dismiss(); files() }
                BotActionMenuItem(if (ru) "Сменить аватар" else "Change avatar", Icons.Default.Image) { dismiss(); pickAvatar() }
                if (avatar != null) BotActionMenuItem(if (ru) "Убрать аватар" else "Remove avatar", Icons.Default.HideImage) { dismiss(); clearAvatar() }
                BotActionMenuItem(if (ru) "Сохранить ZIP" else "Export ZIP", Icons.Default.Download) { dismiss(); zip() }
                BotActionMenuItem(if (ru) "Удалить бота" else "Delete bot", Icons.Default.DeleteOutline, colors.error) { dismiss(); delete() }
            }
        }
    }
}
