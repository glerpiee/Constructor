package com.bot.telegram.constructor.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun WelcomeGuide(isRu: Boolean, dismiss: () -> Unit, openGuide: () -> Unit) {
    fun label(ru: String, en: String) = if (isRu) ru else en
    AlertDialog(
        onDismissRequest = dismiss,
        icon = { BotLogo(Modifier.size(48.dp, 38.dp)) },
        title = { Text(label("Первый бот", "Your first bot")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                GuideItem(Icons.Outlined.AddCircle, label(
                    "В разделе «Боты» нажмите «+» или выберите «Импорт проекта» в меню. Подойдёт папка или ZIP-архив.",
                    "In Bots, use + to create a project or choose Import project from the menu. Pick a folder or a ZIP file.",
                ))
                GuideItem(Icons.Outlined.AccountTree, label(
                    "Соедините пазлы на холсте или откройте «Код». В симуляторе можно проверить диалог без токена.",
                    "Connect blocks on the canvas or open Code. Test the conversation in the simulator without a token.",
                ))
                GuideItem(Icons.Outlined.ChatBubbleOutline, label(
                    "Чтобы подключить ИИ, откройте «Чат» и выберите модель под полем сообщения.",
                    "To connect AI, open Chat and choose a model below the message field.",
                ))
            }
        },
        confirmButton = { Button(onClick = dismiss) { Text(label("Начать работу", "Get started")) } },
        dismissButton = { TextButton(onClick = { dismiss(); openGuide() }) { Text(label("Руководство", "Guide")) } },
    )
}

@Composable
private fun GuideItem(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
