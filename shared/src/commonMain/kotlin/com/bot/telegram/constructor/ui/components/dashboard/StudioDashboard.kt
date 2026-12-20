package com.bot.telegram.constructor.ui.components.dashboard

import com.bot.telegram.constructor.ui.components.ConstructorMark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.ui.components.ProjectSearchFilterRow

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.bot.telegram.constructor.ui.components.motion.*
import com.bot.telegram.constructor.ui.components.tokens.*
import com.bot.telegram.constructor.ui.studio.assistant.*
import kotlinx.coroutines.launch

internal val LocalProjectEdit = staticCompositionLocalOf<((BotProject) -> Unit)?> { null }

@Composable
private fun Tile(title: String, glyph: ImageVector, tint: Color, ink: Color, modifier: Modifier,
                 click: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val radius by animateDpAsState(if (pressed && !LocalReduceMotion.current) 14.dp else 28.dp,
        spring(dampingRatio = .78f, stiffness = 650f), label = "Tile corners")
    Surface(click, modifier.heightIn(min = 92.dp), interactionSource = interaction, shape = RoundedCornerShape(radius), color = tint, contentColor = ink) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(glyph, null)
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun StudioDashboard(
    ru: Boolean,
    projects: List<BotProject>,
    open: (BotProject) -> Unit,
    toggle: (BotProject) -> Unit,
    logs: (BotProject) -> Unit,
    create: () -> Unit,
    importFile: () -> Unit,
    terminal: () -> Unit,
    guide: () -> Unit,
    avatar: @Composable (BotProject) -> ImageBitmap?,
    activeIds: Set<String> = emptySet(),
    startingIds: Set<String> = emptySet(),
    saveProject: (suspend (BotProject) -> Unit)? = null,
    back: @Composable (() -> Unit) -> Unit = {},
    projectCard: @Composable (BotProject) -> Unit,
) {
    fun l(ruText: String, en: String) = if (ru) ruText else en
    val cs = MaterialTheme.colorScheme
    val ai = LocalOpenAssistant.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var compact by rememberSaveable { mutableStateOf(false) }
    var byName by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tasks by remember { mutableStateOf(false) }
    val recent = Operations.recent
    val visible = remember(projects, mode, query, byName, activeIds) {
        val filtered = projects.filter { p ->
            p.name.contains(query.trim(), true) && when (mode) {
                1 -> p.id in activeIds
                2 -> p.starred && !p.archived
                3 -> p.archived
                else -> !p.archived
            }
        }
        if (byName) filtered.sortedBy { it.name.lowercase() } else filtered.sortedByDescending { it.updatedAt }
    }
    val edit: ((BotProject) -> Unit)? = saveProject?.let { save -> { p ->
        scope.launch {
            try { save(p) } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: l("Ошибка записи","Save failed") }
        }
        Unit
    } }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        val columns = when { compact -> 1; maxWidth >= 1120.dp -> 3; maxWidth >= 760.dp -> 2; else -> 1 }
        val wide = maxWidth >= 760.dp
        LazyColumn(Modifier.widthIn(max = BotSize.contentMaxWidth).fillMaxSize().testTag("studio-dashboard"),
            contentPadding = PaddingValues(if (wide) 28.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Constructor", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    TransformSource("operations", cs.secondaryContainer, Modifier.size(48.dp), { tasks = true }) { m, click ->
                        IconButton(click, m.testTag("operations")) {
                            BadgedBox(badge = {
                                val active = recent.count { it.state == Operation.State.ACTIVE } + activeIds.size
                                if (active > 0) Badge { Text(active.toString()) }
                            }) { Icon(Icons.Default.History, l("Операции","Operations")) }
                        }
                    }

                }
            }
            item {
                val actions: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TransformSource("create", cs.primaryContainer, Modifier.fillMaxWidth(), create) { mod, action ->
                            Surface(action, mod.testTag("create-tile"), color = cs.primaryContainer, shape = StudioGeometry.feature) {
                                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Surface(color = cs.primary, shape = StudioGeometry.action) {
                                        Icon(ConstructorMark, null, Modifier.padding(14.dp).size(28.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(l("Новый бот","New bot"), style = MaterialTheme.typography.titleLarge)
                                        Text("Telegram  ·  Python / C++", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Icon(Icons.Default.ArrowForward, null)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TransformSource("import", cs.secondaryContainer, Modifier.weight(1f), importFile) { mod, action ->
                                Tile(l("Импорт","Import"), Icons.Default.UploadFile, cs.secondaryContainer,
                                    cs.onSecondaryContainer, mod.testTag("import-tile"), action)
                            }
                            Tile(l("Шаблоны","Templates"), Icons.Default.Dashboard, cs.surfaceContainerHigh,
                                cs.onSurface, Modifier.weight(1f), guide)
                        }
                    }
                }
                val tools: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tile(l("Создать с ИИ","Build with AI"), Icons.Default.AutoAwesome, cs.tertiaryContainer,
                            cs.onTertiaryContainer,Modifier.fillMaxWidth()) { ai(null, AssistantTask.PYTHON) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Tile(l("Терминал","Terminal"), Icons.Default.Terminal, cs.surfaceContainerHigh, cs.onSurface,
                                Modifier.weight(1f), terminal)
                            Tile(l("Адаптация","Adapt with AI"), Icons.Default.AccountTree, cs.surfaceContainerHigh,
                                cs.onSurface, Modifier.weight(1f)) { ai(null, AssistantTask.IMPORT) }
                        }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions(Modifier.weight(1.15f)); tools(Modifier.weight(1f))
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions(Modifier.fillMaxWidth())
                    tools(Modifier.fillMaxWidth())
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(l("Мои проекты","Projects"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton({ byName = !byName }) {
                        Icon(if (byName) Icons.Default.Schedule else Icons.Default.SortByAlpha,
                            if (byName) l("Сначала новые","Newest first") else l("По имени","By name"))
                    }
                    IconButton({ compact = !compact }) {
                        Icon(if (compact) Icons.Default.GridView else Icons.Default.ViewList, l("Изменить вид","Change layout"))
                    }
                }
                error?.let { Text(it, color = cs.error) }
                if (projects.isNotEmpty()) {
                    ProjectSearchFilterRow(ru, query, { query = it })
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(l("Все","All"),l("Активны","Active")+" · "+activeIds.size,l("Избранное","Starred"),l("Архив","Archive")).forEachIndexed { index, label ->
                            FilterChip(mode == index, { mode = index }, { Text(label) })
                        }
                    }
                }
            }
            if (visible.isEmpty()) item {
                Text(if (projects.isEmpty()) l("Создайте бота или импортируйте проект.","Create or import a bot to get started.")
                    else l("Нет подходящих проектов","No matching projects"), color = cs.onSurfaceVariant)
            }
            items(visible.chunked(columns), key = { it.first().id }) { row ->
                Row(Modifier.fillMaxWidth().then(if (LocalReduceMotion.current) Modifier else Modifier.animateItem()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { bot -> key(bot.id) {
                        Box(Modifier.weight(1f)) {
                            CompositionLocalProvider(LocalProjectEdit provides edit) {
                                if (compact) ListItem(
                                    headlineContent = { Text(bot.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(bot.language.title + " · " + bot.blocks.size + l(" блоков"," blocks")) },
                                    trailingContent = {
                                        val active = bot.id in activeIds
                                        val starting = bot.id in startingIds
                                        com.bot.telegram.constructor.ui.components.controls.BotRunButton(
                                            active, { toggle(bot) }, when {
                                                starting -> l("Запуск", "Starting")
                                                active -> l("Остановить", "Stop")
                                                else -> l("Запустить", "Start")
                                            }, starting = starting, size = 52.dp)
                                    }, modifier = Modifier.clickable { open(bot) })
                                else projectCard(bot)
                            }
                        }
                    } }
                    repeat(columns-row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (tasks) ContainerTransform({ tasks = false }, back = back) { close ->
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l("Операции","Operations"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(close) { Icon(Icons.Default.Close, l("Закрыть","Close")) }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeIds.isEmpty() && recent.isEmpty()) item {
                    Text(l("В этой сессии ещё нет операций","No operations this session"))
                }
                items(projects.filter { it.id in activeIds }) { bot ->
                    ListItem(headlineContent = { Text(bot.name) },
                        supportingContent = { Text(l("Бот запущен","Running")) },
                        trailingContent = { TextButton({ logs(bot) }) { Text(l("Журнал","Logs")) } })
                }
                items(recent) { task ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                when (task.state) {
                                    Operation.State.ACTIVE -> Working(l("Выполняется","Running"))
                                    Operation.State.DONE -> Text(l("Готово","Done"))
                                    Operation.State.FAILED -> Text(l("Ошибка","Failed"), color = cs.error)
                                    Operation.State.CANCELLED -> Text(l("Отменено","Cancelled"))
                                }
                            }
                            task.cancel?.let { job -> TextButton({ job.cancel() }) { Text(l("Отмена","Cancel")) } }
                        }
                    }
                }
            }
        }
    }
}
