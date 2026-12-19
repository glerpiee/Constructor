package com.bot.telegram.constructor.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bot.telegram.constructor.ui.theme.botStatusSuccess
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.BotLogFormatter
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.LogSeverity
import com.bot.telegram.constructor.runtime.BotProcessManager
import com.bot.telegram.constructor.runtime.BotStatus
import kotlinx.coroutines.launch

@Composable
fun BotLogsDialog(
    project: BotProject,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val runningBots by BotProcessManager.runningBots.collectAsState()
    val botState = runningBots[project.id]

    val logs = botState?.logs ?: emptyList()
    val listState = rememberLazyListState()

    val copyLogsToClipboard = {
        val fullLogsText = if (logs.isNotEmpty()) {
            logs.joinToString("\n")
        } else {
            "Логи отсутствуют."
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Логи бота ${project.name}", fullLogsText)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Логи скопированы в буфер обмена", Toast.LENGTH_SHORT).show()
    }

    val shareLogs = {
        val fullLogsText = if (logs.isNotEmpty()) {
            logs.joinToString("\n")
        } else {
            "Логи отсутствуют."
        }
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, fullLogsText)
            putExtra(Intent.EXTRA_SUBJECT, "Логи бота ${project.name}")
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, "Поделиться логами бота")
        try {
            context.startActivity(shareIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Не удалось открыть меню отправки: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.size - 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f)
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Заголовок
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Логи: ${project.name}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        val statusText = when (botState?.status) {
                            BotStatus.RUNNING -> "В сети • PID ${botState.pid}"
                            BotStatus.STARTING -> "Запуск..."
                            BotStatus.ERROR -> "Ошибка"
                            else -> "Остановлен"
                        }
                        val statusColor = when (botState?.status) {
                            BotStatus.RUNNING -> botStatusSuccess()
                            BotStatus.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor
                        )
                    }

                    // Кнопки управления ботом
                    if (botState?.status == BotStatus.RUNNING) {
                        IconButton(onClick = {
                            coroutineScope.launch {
                                BotProcessManager.restartBot(context, project)
                            }
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Перезапустить")
                        }
                        IconButton(onClick = {
                            BotProcessManager.stopBot(context, project.id)
                        }) {
                            Icon(Icons.Default.Stop, contentDescription = "Остановить", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(onClick = {
                            coroutineScope.launch {
                                BotProcessManager.startBot(context, project)
                            }
                        }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Запустить", tint = botStatusSuccess())
                        }
                    }

                    IconButton(
                        onClick = shareLogs,
                        enabled = logs.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Поделиться логами")
                    }
                    IconButton(onClick = { BotProcessManager.clearLogs(project.id) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Очистить логи")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Область логов
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (logs.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                "Логи отсутствуют. Запустите бота.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        ) {
                            items(logs) { line ->
                                val sev = BotLogFormatter.classify(line)
                                val color = when (sev) {
                                    LogSeverity.ERROR -> MaterialTheme.colorScheme.error
                                    LogSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
                                    LogSeverity.TIP -> MaterialTheme.colorScheme.primary
                                    LogSeverity.SUCCESS -> botStatusSuccess()
                                    LogSeverity.SYSTEM -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                if (sev == LogSeverity.TIP || sev == LogSeverity.ERROR || sev == LogSeverity.SUCCESS) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = color.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = line,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp,
                                            color = color,
                                            lineHeight = 15.5.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = line,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        color = color,
                                        lineHeight = 15.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = copyLogsToClipboard,
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Копировать",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Закрыть",
                            maxLines = 1,
                            softWrap = false,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
