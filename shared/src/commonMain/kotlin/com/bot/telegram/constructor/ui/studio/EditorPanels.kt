package com.bot.telegram.constructor.ui.studio

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun GraphIssueCard(
    title: String,
    message: String,
    index: Int,
    count: Int,
    isRu: Boolean,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
            .widthIn(max = 744.dp).fillMaxWidth().wrapContentHeight().animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text("${index + 1}/$count  ·  $title", style = MaterialTheme.typography.labelLarge)
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
            if (count > 1) IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Filled.NavigateNext, if (isRu) "Следующая ошибка" else "Next issue")
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, if (isRu) "Скрыть ошибку" else "Hide issue")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorTerminalSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var height by rememberSaveable { mutableFloatStateOf(0.64f) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = state,
        sheetMaxWidth = 1160.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = null,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().imePadding()) {
            val available = constraints.maxHeight.coerceAtLeast(1)
            Column(Modifier.fillMaxWidth().fillMaxHeight(height)) {
                Row(Modifier.fillMaxWidth().height(36.dp).draggable(
                    state = rememberDraggableState { pixels -> height = (height - pixels / available).coerceIn(0.40f, 0.95f) },
                    orientation = Orientation.Vertical,
                ), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BottomSheetDefaults.DragHandle()
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { content(onDismiss) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorPanelSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 8.dp).padding(bottom = 8.dp)) { content() }
    }
}
