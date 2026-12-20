package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.ui.studio.assistant.AssistantTask
import com.bot.telegram.constructor.ui.studio.assistant.LocalOpenAssistant
import com.bot.telegram.constructor.ui.components.dashboard.StudioHeader
import com.bot.telegram.constructor.ui.components.controls.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.bot.telegram.constructor.ui.components.motion.ExpandableSection
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.model.PluginDefinition
import com.bot.telegram.constructor.plugins.BotPluginEngine
import com.bot.telegram.constructor.plugins.PluginSettingType

@Composable
fun PluginsStudioScreen(
    plugins: List<PluginDefinition>,
    isRu: Boolean,
    onUpdatePluginSettings: (String, Map<String, String>) -> Unit,
    onDeletePlugin: (String) -> Unit,
    onImportBotPluginFile: () -> Unit,
    onExportBotPluginFile: (PluginDefinition) -> Unit,
    onBackupWorkspace: () -> Unit,
    onRestoreWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assistant = LocalOpenAssistant.current
    var expandedPluginId by remember { mutableStateOf<String?>(null) }

    var query by remember { mutableStateOf("") }
    val installed = remember(plugins) { BotPluginEngine.distinctCatalog(plugins) }
    BoxWithConstraints(modifier = modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        val columns = if (maxWidth >= 840.dp) 2 else 1
        val maxContainerWidth = if (columns > 1) 1100.dp else 720.dp
        LazyColumn(
            modifier = Modifier
                .widthIn(max = maxContainerWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StudioHeader(if (isRu) "Плагины" else "Plugins") {
                    StudioIconButton({ assistant(null, AssistantTask.PLUGIN) }, Icons.Default.ChatBubbleOutline, size = 42.dp,
                        contentDescription = if (isRu) "Создать плагин с ИИ" else "Create plugin with AI")
                    BotActionMenu(if (isRu) "Действия" else "Actions") { close ->
                        BotActionMenuItem(if (isRu) "Импорт .botplugin" else "Import .botplugin", Icons.Default.UploadFile) { close(); onImportBotPluginFile() }
                        BotActionMenuItem(if (isRu) "Создать резервную копию" else "Back up workspace", Icons.Default.Backup) { close(); onBackupWorkspace() }
                        BotActionMenuItem(if (isRu) "Восстановить из копии" else "Restore workspace", Icons.Default.Restore) { close(); onRestoreWorkspace() }
                    }
                }
            }
            if (installed.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                if (isRu) "Установленных плагинов пока нет" else "No Installed Plugins",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (isRu) "Импортируйте файл .botplugin из меню или создайте плагин с помощью ИИ."
                                else "Import a .botplugin file from the menu or create a plugin with AI.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text(if (isRu) "Поиск плагинов" else "Find plugins") })
                }
                val rows = installed.filter { it.name.contains(query.trim(), true) ||
                    it.pluginKey.orEmpty().contains(query.trim(), true) }.chunked(columns)
                if (rows.isEmpty()) item { Text(if (isRu) "Ничего не найдено" else "No matches") }
                itemsIndexed(rows, key = { _, row -> row.first().id }, contentType = { _, _ -> "plugin-row" }) { _, row ->
                    Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { plugin ->
                            key(plugin.id) {
                                Box(Modifier.weight(1f)) {
                    val engineSpec = remember(plugin.id, plugin.pluginKey, plugin.name) {
                        BotPluginEngine.findBuiltIn(plugin)
                    }
                    val isExpanded = expandedPluginId == plugin.id

                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (engineSpec?.id == "bot_bridger") Icons.Default.Hub else Icons.Default.Extension,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(plugin.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "v${plugin.version} • ${plugin.author}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                BotActionMenu(plugin.name) { close ->
                                    BotActionMenuItem(if (isRu) "Настройки" else "Settings", Icons.Default.Tune) {
                                        close()
                                        expandedPluginId = if (isExpanded) null else plugin.id
                                    }
                                    BotActionMenuItem(if (isRu) "Экспорт" else "Export", Icons.Default.Download) { close(); onExportBotPluginFile(plugin) }
                                }
                            }

                            ExpandableSection(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                    Text(
                                        text = plugin.description.ifBlank {
                                            if (isRu) "Модуль расширения палитры пазлов" else "Puzzle palette module"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    val currentSettings = plugin.resolvedSettings().toMutableMap()
                                    engineSpec?.settingsSchema?.forEach { field ->
                                        val curVal = currentSettings[field.key] ?: field.defaultValue
                                        when (field.type) {
                                            PluginSettingType.TOGGLE -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(if (isRu) field.labelRu else field.labelEn, fontSize = 12.5.sp)
                                                    Switch(
                                                        checked = curVal.equals("true", ignoreCase = true),
                                                        onCheckedChange = { checked ->
                                                            currentSettings[field.key] = checked.toString()
                                                            onUpdatePluginSettings(plugin.id, currentSettings)
                                                        }
                                                    )
                                                }
                                            }
                                            else -> {
                                                var draft by remember(plugin.id, field.key, curVal) { mutableStateOf(curVal) }
                                                OutlinedTextField(
                                                    value = draft,
                                                    onValueChange = {
                                                        draft = it
                                                        currentSettings[field.key] = it
                                                        onUpdatePluginSettings(plugin.id, currentSettings)
                                                    },
                                                    label = { Text(if (isRu) field.labelRu else field.labelEn, fontSize = 11.sp) },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { onDeletePlugin(plugin.id) },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isRu) "Удалить" else "Remove", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

}
