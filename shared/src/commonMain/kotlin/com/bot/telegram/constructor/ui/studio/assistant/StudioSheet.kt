package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.ui.theme.LocalCompactWindow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioSheet(title: String, ru: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val reduced = LocalReduceMotion.current
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onDismiss) { Icon(Icons.Default.Close, if (ru) "Закрыть" else "Close") }
            }
            content()
        }
    }
    if (LocalCompactWindow.current) {
        // Partial expansion enabled so the M3 sheet expands and collapses smoothly between anchors.
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            modifier = Modifier.statusBarsPadding(),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = reduced),
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            body()
        }
    } else {
        BasicAlertDialog(onDismiss) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                AnimatedVisibility(
                    visibleState = remember { MutableTransitionState(false).apply { targetState = true } },
                    enter = if (reduced) androidx.compose.animation.EnterTransition.None
                    else fadeIn(tween(180)) + scaleIn(
                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                        initialScale = 0.9f,
                    ),
                    exit = fadeOut(tween(120)),
                ) { body() }
            }
        }
    }
}

@Composable
internal fun SheetRow(title: String, detail: String? = null, icon: ImageVector? = null, selected: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.clickable(onClick = onClick).semantics { this.selected = selected },
        supportingContent = detail?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        leadingContent = icon?.let { { Icon(it, null) } },
        trailingContent = { Icon(if (selected) Icons.Default.Check else Icons.Default.ChevronRight, null) },
        colors = ListItemDefaults.colors(containerColor = if (selected) cs.secondaryContainer else Color.Transparent,
            headlineColor = if (selected) cs.onSecondaryContainer else cs.onSurface),
    )
}
