package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.MarkdownText
import com.bot.telegram.constructor.ui.components.dashboard.StudioHeader
import com.bot.telegram.constructor.ui.components.controls.*
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable
internal fun ProposalReview(change: Review, ru: Boolean, busy: Boolean, close: () -> Unit, apply: () -> Unit) {
    val proposal = change.proposal
    val project = proposal.project
    StudioSheet(if(ru) "Проверка изменений" else "Review changes",ru,close) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(11.dp)) {
            MarkdownText(proposal.summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(proposal.name, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
            if (project != null) {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    ReviewStat(if(ru) "Узлы" else "Nodes",project.blocks.size.toString())
                    ReviewStat(if(ru) "Файлы" else "Files",proposal.paths.size.toString())
                    ReviewStat(if(ru) "Язык" else "Language",project.language.title)
                }
                if (change.base != null && project.hasCustomCode && proposal.paths.isEmpty()) Text(
                    if (ru) "Изменится только граф. При запуске останется ваш исходный код." else "Graph changes only. The custom source will still run.",color=MaterialTheme.colorScheme.error)
            }
            if(proposal.graphChanged) {
                val original = change.base?.blocks.orEmpty().associateBy { it.id }
                val dropped = original.keys - proposal.blocks.map { it.id }.toSet()
                if (dropped.isNotEmpty()) Text((if(ru) "Будут удалены узлы — " else "Removed nodes — ")+dropped.joinToString { original[it]?.title.orEmpty() },color=MaterialTheme.colorScheme.error)
                proposal.blocks.forEach { block ->
                    val old = original[block.id]
                    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            Text((if(old==null) "+ " else "") + block.title, fontWeight=FontWeight.SemiBold)
                            if (old != null && old.messageText!=block.messageText) Text("− " + old.messageText,color=MaterialTheme.colorScheme.error)
                            SelectionContainer { MarkdownText(block.messageText, style = MaterialTheme.typography.bodyMedium) }
                            block.inlineButtons.flatten().forEach { Text(it.text + " → " + (it.targetBlockId ?: it.value),color=MaterialTheme.colorScheme.primary) }
                            block.nextBlockId?.let { Text("→ " + it,color=MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
            proposal.paths.forEach { path ->
                var expanded by remember(path) { mutableStateOf(false) }
                val old = change.base?.customFiles?.get(path)
                SheetRow((if(old==null) "+ " else "~ ")+path,icon=Icons.Default.Description) { expanded=!expanded }
                if(expanded) {
                    if (old!=null) { Text(if(ru) "До" else "Before",color=MaterialTheme.colorScheme.error);SelectionContainer {Text(ChatFiles.redact(old),fontFamily=androidx.compose.ui.text.font.FontFamily.Monospace,fontSize=12.sp)} }
                    Text(if(ru) "После" else "After",color=MaterialTheme.colorScheme.primary)
                    SelectionContainer { Text(project?.customFiles?.get(path).orEmpty(),fontFamily=androidx.compose.ui.text.font.FontFamily.Monospace,fontSize=12.sp) }
                }
            }
            if (change.base!=null && project!=null) Text(if (ru) "Предыдущая версия будет доступна в меню чата этого бота." else "Restore the previous version in this project's chat menu.",style=MaterialTheme.typography.bodySmall)
            if (proposal.paths.isNotEmpty()) Text(if(ru) "Проверьте код перед запуском. Сохранение не запускает бота." else "Inspect the code before running. Saving does not start a bot.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
        }
        BotButton(apply,Modifier.fillMaxWidth(),enabled=!busy,variant=BotButtonVariant.Filled) {Text(if(ru) "Применить изменения" else "Apply changes")}
    }
}

@Composable private fun RowScope.ReviewStat(label:String,value:String) {
    Surface(Modifier.weight(1f),shape=RoundedCornerShape(17.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh) {Column(Modifier.padding(12.dp)) {Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}}
}
