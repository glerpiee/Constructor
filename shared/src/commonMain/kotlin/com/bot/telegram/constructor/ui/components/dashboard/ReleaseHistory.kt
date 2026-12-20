package com.bot.telegram.constructor.ui.components.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.motion.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal expect suspend fun fetchReleases(): String

internal data class Release(val tag: String, val date: String, val notes: String)

internal fun versionParts(tag: String): List<Int>? {
    val parts = tag.removePrefix("v").split('.')
    if (parts.size !in 2..3) return null
    return (parts.map {
        if (it.isEmpty() || it.any { digit -> digit !in '0'..'9' }) return null
        it.toIntOrNull() ?: return null
    } + 0).take(3)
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
    AlertDialog(onDismissRequest = dismiss, title = { Text(l("Обновления", "Updates")) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("Constructor · " + version)
                    val latest = history?.firstOrNull()
                    when {
                        busy -> Working(l("Проверка GitHub", "Checking GitHub"))
                        history == null -> Text(l("Не удалось проверить обновления", "Update check failed"))
                        latest == null -> Text(l("Стабильных выпусков нет", "No stable releases"))
                        versionParts(latest.tag) == versionParts(version) -> Text(l("Установлена новейшая версия", "Up to date"))
                        else -> Text(l("Последний стабильный выпуск ", "Latest stable release ") + latest.tag)
                    }
                }
                items(history.orEmpty(), key = { it.tag }) { release ->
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
        },
        confirmButton = { TextButton({ attempt++ }, enabled = !busy) { Text(l("Проверить", "Check")) } },
        dismissButton = { TextButton(dismiss) { Text(l("Закрыть", "Close")) } })
}
