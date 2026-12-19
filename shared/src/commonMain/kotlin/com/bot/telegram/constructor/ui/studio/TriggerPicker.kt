package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.TriggerType

@Composable
internal fun TriggerPicker(selected: TriggerType, isRu: Boolean, onSelect: (TriggerType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun TriggerType.title(): String = when (this) {
        TriggerType.COMMAND -> if (isRu) "Команда" else "Command"
        TriggerType.TEXT_EXACT -> if (isRu) "Точный текст" else "Exact text"
        TriggerType.TEXT_REGEX -> if (isRu) "Регулярное выражение" else "Regular expression"
        TriggerType.CALLBACK_QUERY -> if (isRu) "Нажатие кнопки" else "Button press"
    }
    Box {
        OutlinedButton({ expanded = true }) {
            Text(selected.title(), Modifier.weight(1f, fill = false))
            Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded, { expanded = false }) {
            TriggerType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.title()) }, onClick = { expanded = false; onSelect(type) },
                    trailingIcon = { if (selected == type) Icon(Icons.Default.Check, null) },
                )
            }
        }
    }
}
