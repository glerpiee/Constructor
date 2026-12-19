package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.plugins.BotPuzzleCatalog
import com.bot.telegram.constructor.ui.components.controls.BotSegmentedControl
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.studio.assistant.StudioSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorPathDialog(
    isRu: Boolean,
    onSelectTemplateProject: (BotProject) -> Unit,
    onDismiss: () -> Unit,
) {
    var language by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val stages = BotPuzzleCatalog.creatorStages
    val cs = MaterialTheme.colorScheme
    StudioSheet(if (isRu) "Путь создателя" else "Creator's path", isRu, onDismiss) {
        BotSegmentedControl(listOf("Python", "C++"), language, { language = it }, Modifier.fillMaxWidth())
        PrimaryTabRow(selectedTabIndex = selected, containerColor = cs.surfaceContainerHigh) {
            stages.forEachIndexed { index, stage ->
                Tab(selected == index, onClick = { selected = index }, text = {
                    Text(if (isRu) "Шаг ${stage.stepNumber}" else "Step ${stage.stepNumber}")
                })
            }
        }
        MaterialTabContent(selected, Modifier.weight(1f, fill = false).fillMaxWidth()) { index ->
            val stage = stages[index]
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isRu) stage.badgeRu else stage.badgeEn, color = cs.primary, style = MaterialTheme.typography.labelLarge)
                Text(if (isRu) stage.titleRu else stage.titleEn, style = MaterialTheme.typography.titleLarge)
                Text(if (isRu) stage.subtitleRu else stage.subtitleEn, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                val steps = if (isRu) stage.flowStepsRu else stage.flowStepsEn
                Card(colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)) {
                    steps.forEachIndexed { number, text ->
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text((number + 1).toString(), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        Button({
            val target = if (language == 0) BotLanguage.PYTHON else BotLanguage.CPP
            onSelectTemplateProject(stages[selected].createProject(target))
        }, Modifier.align(Alignment.End)) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(if (isRu) "Открыть в симуляторе" else "Open in simulator")
        }
    }
}
