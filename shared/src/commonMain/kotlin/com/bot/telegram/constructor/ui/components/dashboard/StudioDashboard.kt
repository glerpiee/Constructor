package com.bot.telegram.constructor.ui.components.dashboard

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
    projectCard: @Composable (BotProject) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sorted = remember(projects) { projects.sortedByDescending { it.updatedAt } }
    val visible = remember(sorted, query) { sorted.filter { it.name.contains(query.trim(), ignoreCase = true) } }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val columns = when {
            maxWidth >= 1080.dp -> 3
            maxWidth >= 660.dp -> 2
            else -> 1
        }
        val pad = if (maxWidth >= 840.dp) 24.dp else 16.dp
        val narrow = maxHeight < 610.dp

        Column(Modifier.fillMaxSize().padding(horizontal = pad), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (narrow) 4.dp else 12.dp))
            Box(Modifier.widthIn(max = 1200.dp).fillMaxWidth()) {
                DashboardHeader(ru, create, importFile, terminal, guide)
            }
            LazyColumn(
                Modifier.weight(1f).widthIn(max = 1200.dp).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = if (narrow) 6.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (projects.isEmpty()) {
                    item { EmptyBots(ru, create, importFile) }
                } else {
                    item { ProjectSearchFilterRow(ru, query, { query = it }) }
                    if (visible.isEmpty()) item {
                        Text(
                            if (ru) "Проекты не найдены" else "No projects found",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    items(visible.chunked(columns), key = { it.first().id }) { row ->
                        Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { project -> key(project.id) { Box(Modifier.weight(1f)) { projectCard(project) } } }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
