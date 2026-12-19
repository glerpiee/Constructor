package com.bot.telegram.constructor.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Keep the actions outside the scrollable tabs, including at large font scales. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalTabs(
    titles: List<String>,
    selected: Int,
    isRu: Boolean,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onClose: () -> Unit,
    closeEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selected,
            modifier = Modifier.weight(1f).testTag("terminal-tabs"),
            edgePadding = 0.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            titles.forEachIndexed { index, title ->
                Tab(
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    text = { Text(title, Modifier.widthIn(max = 232.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Default.Add, if (isRu) "Новая вкладка" else "New tab")
        }
        IconButton(onClick = onClose, enabled = titles.size > 1 && closeEnabled) {
            Icon(Icons.Default.Close, if (isRu) "Закрыть вкладку" else "Close tab")
        }
    }
}
