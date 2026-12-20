package com.bot.telegram.constructor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.ui.components.tokens.BotSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun BotEditorFiles(
    project: BotProject,
    isRu: Boolean,
    onBack: () -> Unit,
    content: @Composable (Map<String, String>) -> Unit,
) {
    var attempt by remember(project.id) { mutableIntStateOf(0) }
    val result by produceState<Result<Map<String, String>>?>(null, project.id, attempt) {
        value = null
        value = try {
            Result.success(withContext(Dispatchers.Default) { CodeGenerator.getSourceFiles(project) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val files = result?.getOrNull()
    if (files != null) {
        content(files)
    } else {
        Box(Modifier.fillMaxSize().padding(BotSpace.m), contentAlignment = Alignment.Center) {
            Column(
                verticalArrangement = Arrangement.spacedBy(BotSpace.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (result == null) {
                    com.bot.telegram.constructor.ui.components.motion.FileSkeleton()
                    com.bot.telegram.constructor.ui.components.motion.Working(if (isRu) "Подготовка файлов" else "Preparing files")
                } else {
                    Text(
                        if (isRu) "Не удалось открыть файлы проекта" else "Couldn't open project files",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Button(onClick = { attempt++ }) { Text(if (isRu) "Повторить" else "Retry") }
                }
                Button(onClick = onBack) { Text(if (isRu) "Назад" else "Back") }
            }
        }
    }
}
