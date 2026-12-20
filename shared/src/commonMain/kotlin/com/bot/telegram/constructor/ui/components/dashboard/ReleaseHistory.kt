package com.bot.telegram.constructor.ui.components.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.ui.components.BotLogo
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.motion.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal expect suspend fun fetchReleases(): String

internal data class Release(val tag: String, val date: String, val notes: String)

internal fun versionParts(tag: String): List<Int>? {
    val parts = tag.removePrefix("release-").removePrefix("v").split('.')
    if (parts.size !in 2..3) return null
    return (parts.map {
        if (it.isEmpty() || it.any { digit -> digit !in '0'..'9' }) return null
        it.toIntOrNull() ?: return null
    } + 0).take(3)
}

internal fun compareRelease(tag: String, installed: String): Int? {
    val candidate = versionParts(tag) ?: return null
    val current = versionParts(installed) ?: return null
    for (i in candidate.indices) {
        val delta = candidate[i].compareTo(current[i])
        if (delta != 0) return delta
    }
    return 0
}

internal fun stableHistory(raw: String): List<Release> =
    Json.parseToJsonElement(raw).jsonArray.mapNotNull {
        val row = it.jsonObject
        if (row["draft"]?.jsonPrimitive?.booleanOrNull != false ||
            row["prerelease"]?.jsonPrimitive?.booleanOrNull != false) return@mapNotNull null
        val tag = row["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        if (versionParts(tag) == null) return@mapNotNull null
        Release(tag, row["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10),
            row["body"]?.jsonPrimitive?.contentOrNull.orEmpty())
    }.sortedWith(compareByDescending<Release> { versionParts(it.tag)!![0] }
        .thenByDescending { versionParts(it.tag)!![1] }.thenByDescending { versionParts(it.tag)!![2] })

@Composable
internal fun ReleaseHistory(ru: Boolean, version: String, dismiss: () -> Unit) {
    fun l(r: String, e: String) = if (ru) r else e
    val links = LocalUriHandler.current
    var history by remember { mutableStateOf<List<Release>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var expanded by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        busy = true
        history = null
        try {
            history = Operations.track(l("Проверка обновлений", "Check updates"), true) {
                withContext(Dispatchers.IO) { stableHistory(fetchReleases()) }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { history = null }
        finally { busy = false }
    }
    var showNotes by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 480.dp).heightIn(max = 600.dp).fillMaxSize(),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(l("Обновление ПО", "Software update"), style = MaterialTheme.typography.headlineSmall)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BotLogo(Modifier.size(64.dp))
                            Text("Constructor · " + version, style = MaterialTheme.typography.titleMedium)
                            val latest = history?.firstOrNull()
                            val delta = latest?.let { compareRelease(it.tag, version) }
                            when {
                                busy -> Working(l("Проверка GitHub", "Checking GitHub"))
                                history == null -> Text(l("Проверка не удалась. Проверьте соединение.", "Check failed. Check your connection."))
                                latest == null -> Text(l("Стабильных выпусков нет", "No stable releases"))
                                delta == 0 -> Text(l("Установлена новейшая версия", "Up to date"))
                                delta == 1 -> Text(l("Доступна версия ", "Available version ") + latest.tag)
                                delta == -1 -> Text(l("Установленная версия новее выпуска ", "Installed version is newer than ") + latest.tag)
                                else -> Text(l("Последний стабильный выпуск ", "Latest stable release ") + latest.tag)
                            }
                            if (!busy && latest != null) {
                                if (delta == 1) OutlinedButton({ links.openUri("https://github.com/glerpiee/Constructor/releases/tag/" + latest.tag) }) {
                                    Text(l("Файлы выпуска на GitHub", "Release files on GitHub"))
                                }
                                TextButton({ showNotes = !showNotes }) {
                                    Text(if (showNotes) l("Скрыть историю", "Hide history") else l("История изменений", "Release history"))
                                }
                            }
                        }
                    }
                    if (showNotes) items(history.orEmpty(), key = { it.tag }) { release ->
                        Card({ expanded = if (expanded == release.tag) null else release.tag }, Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(release.tag + " · " + release.date, style = MaterialTheme.typography.titleSmall)
                                if (expanded == release.tag) {
                                    Text(release.notes)
                                    TextButton({ links.openUri("https://github.com/glerpiee/Constructor/releases/tag/" + release.tag) }) {
                                        Text(l("Открыть выпуск", "View release"))
                                    }
                                }
                            }
                        }
                    }
                }
                Button({ busy = true; attempt++ }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(l("Проверить обновления", "Check for updates"))
                }
                TextButton(dismiss, Modifier.align(Alignment.CenterHorizontally)) { Text(l("Закрыть", "Close")) }
            }
        }
    }
}
