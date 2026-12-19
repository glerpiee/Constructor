package com.bot.telegram.constructor.glance

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.bot.telegram.constructor.MainActivity
import com.bot.telegram.constructor.ProjectRepository
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.runtime.BotProcessManager
import com.bot.telegram.constructor.runtime.BotRuntimeState
import com.bot.telegram.constructor.runtime.BotStatus
import kotlinx.coroutines.flow.first

private val KeyBotId = ActionParameters.Key<String>("bot_id")

class ToggleBotActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val botId = parameters[KeyBotId] ?: return
        val repo = ProjectRepository(context)
        val project = repo.projectsFlow.first().firstOrNull { it.id == botId } ?: return
        val currentStatus = BotProcessManager.getBotState(botId)?.status
        if (currentStatus == BotStatus.RUNNING || currentStatus == BotStatus.STARTING || currentStatus == BotStatus.PAUSED) {
            BotProcessManager.stopBot(context, botId)
        } else {
            BotProcessManager.startBot(context, project)
        }
        updateAllBotGlanceWidgets(context)
    }
}

suspend fun updateAllBotGlanceWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    runCatching {
        manager.getGlanceIds(BotSmallGlanceWidget::class.java).forEach {
            BotSmallGlanceWidget().update(context, it)
        }
    }
    runCatching {
        manager.getGlanceIds(BotLargeGlanceWidget::class.java).forEach {
            BotLargeGlanceWidget().update(context, it)
        }
    }
    runCatching {
        manager.getGlanceIds(BotExtraLargeGlanceWidget::class.java).forEach {
            BotExtraLargeGlanceWidget().update(context, it)
        }
    }
}

private fun launchAppAction(context: Context) = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
)

/**
 * 1) Small Widget (1x1) — компактный счётчик активных ботов и общий статус.
 */
class BotSmallGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val projects = ProjectRepository(context).projectsFlow.first()
        val running = BotProcessManager.runningBots.value
        val activeCount = running.values.count { it.status == BotStatus.RUNNING }

        provideContent {
            GlanceTheme {
                SmallWidgetContent(
                    context = context,
                    activeCount = activeCount,
                    totalCount = projects.size
                )
            }
        }
    }
}

@Composable
private fun SmallWidgetContent(
    context: Context,
    activeCount: Int,
    totalCount: Int
) {
    val isOnline = activeCount > 0
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .clickable(launchAppAction(context))
            .padding(14.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Bot",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .size(10.dp)
                    .cornerRadius(5.dp)
                    .background(if (isOnline) GlanceTheme.colors.primary else GlanceTheme.colors.outline)
            ) {}
        }

        Spacer(GlanceModifier.defaultWeight())

        Column {
            Text(
                text = "$activeCount/$totalCount",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = if (isOnline) "Активны" else "Остановлены",
                style = TextStyle(
                    color = if (isOnline) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp
                )
            )
        }
    }
}

/**
 * 2) Large Widget (2x1) — статус главного бота с быстрой кнопкой Пуск / Стоп.
 */
class BotLargeGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val projects = ProjectRepository(context).projectsFlow.first()
        val running = BotProcessManager.runningBots.value
        val activeBot = projects.firstOrNull { running[it.id]?.status == BotStatus.RUNNING }
            ?: projects.firstOrNull()
        val runtime = activeBot?.let { running[it.id] }

        provideContent {
            GlanceTheme {
                LargeWidgetContent(
                    context = context,
                    projectsCount = projects.size,
                    bot = activeBot,
                    runtime = runtime
                )
            }
        }
    }
}

@Composable
private fun LargeWidgetContent(
    context: Context,
    projectsCount: Int,
    bot: BotProject?,
    runtime: BotRuntimeState?
) {
    val isRunning = runtime?.status == BotStatus.RUNNING
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .clickable(launchAppAction(context))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = bot?.name ?: "Нет ботов",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(3.dp))
            Text(
                text = when {
                    bot == null -> "Создайте бота в Constructor"
                    isRunning -> "Работает • Логов: ${runtime?.logs?.size ?: 0}"
                    else -> "Ожидание • Всего ботов: $projectsCount"
                },
                style = TextStyle(
                    color = if (isRunning) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp
                ),
                maxLines = 1
            )
        }

        if (bot != null) {
            Spacer(GlanceModifier.width(10.dp))
            Box(
                modifier = GlanceModifier
                    .cornerRadius(14.dp)
                    .background(if (isRunning) GlanceTheme.colors.errorContainer else GlanceTheme.colors.primary)
                    .clickable(
                        actionRunCallback<ToggleBotActionCallback>(
                            actionParametersOf(KeyBotId to bot.id)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isRunning) "Стоп" else "Пуск",
                    style = TextStyle(
                        color = if (isRunning) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

/**
 * 3) ExtraLarge Widget (2x2) — расширенная сводка ботов, логов и быстрые переключатели.
 */
class BotExtraLargeGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val projects = ProjectRepository(context).projectsFlow.first()
        val running = BotProcessManager.runningBots.value
        val activeCount = running.values.count { it.status == BotStatus.RUNNING }
        val totalLogs = running.values.sumOf { it.logs.size }

        provideContent {
            GlanceTheme {
                ExtraLargeWidgetContent(
                    context = context,
                    projects = projects,
                    running = running,
                    activeCount = activeCount,
                    totalLogs = totalLogs
                )
            }
        }
    }
}

@Composable
private fun ExtraLargeWidgetContent(
    context: Context,
    projects: List<BotProject>,
    running: Map<String, BotRuntimeState>,
    activeCount: Int,
    totalLogs: Int
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .clickable(launchAppAction(context))
            .padding(16.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "BotConstructor",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Активно: $activeCount/${projects.size} • Логов: $totalLogs",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                )
            }
            Box(
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .clickable(launchAppAction(context))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Открыть",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(GlanceModifier.height(10.dp))

        if (projects.isEmpty()) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Создайте первого бота",
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp)
                )
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                val visibleProjects = projects.take(3)
                visibleProjects.forEachIndexed { idx, bot ->
                    val isRunning = running[bot.id]?.status == BotStatus.RUNNING
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(14.dp)
                            .background(GlanceTheme.colors.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = bot.name,
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = if (isRunning) "Запущен" else "Остановлен",
                                style = TextStyle(
                                    color = if (isRunning) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(if (isRunning) GlanceTheme.colors.errorContainer else GlanceTheme.colors.primary)
                                .clickable(
                                    actionRunCallback<ToggleBotActionCallback>(
                                        actionParametersOf(KeyBotId to bot.id)
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isRunning) "Стоп" else "Пуск",
                                style = TextStyle(
                                    color = if (isRunning) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    if (idx < visibleProjects.lastIndex) {
                        Spacer(GlanceModifier.height(8.dp))
                    }
                }
            }
        }
    }
}

class BotSmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BotSmallGlanceWidget()
}

class BotLargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BotLargeGlanceWidget()
}

class BotExtraLargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BotExtraLargeGlanceWidget()
}
