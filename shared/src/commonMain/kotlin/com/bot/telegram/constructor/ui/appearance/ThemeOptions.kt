package com.bot.telegram.constructor.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.BotLogo
import com.bot.telegram.constructor.ui.components.motion.MaterialTabContent
import com.bot.telegram.constructor.ui.theme.*

@Composable
internal fun AppearanceSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            Modifier.padding(start = 6.dp, top = 6.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
internal fun AppearanceSwitch(label: String, value: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(value, onCheckedChange = null)
    }
}

@Composable
internal fun ThemePreview(ru: Boolean, tab: DockModuleTab, select: (DockModuleTab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
    ) {
        MaterialTabContent(tab, Modifier.fillMaxWidth()) { route ->
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BotLogo(Modifier.size(24.dp, 19.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(route.title(ru), style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (ru) "Живая палитра Material You" else "Live Material You palette",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = {}, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(cs.tertiaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.SmartToy, null, Modifier.size(18.dp), tint = cs.onTertiaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Smart Bot", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                if (ru) "Активен · Python 3" else "Running · Python 3",
                                style = MaterialTheme.typography.bodySmall,
                                color = botStatusSuccess(),
                            )
                        }
                        Surface(shape = MaterialTheme.shapes.small, color = cs.secondaryContainer) {
                            Text(
                                "v1.2.1",
                                Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSecondaryContainer,
                            )
                        }
                    }
                }
                // Material You tonal role tokens strip
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        cs.primary to cs.onPrimary,
                        cs.secondary to cs.onSecondary,
                        cs.tertiary to cs.onTertiary,
                        cs.primaryContainer to cs.onPrimaryContainer,
                        cs.surfaceContainerHighest to cs.onSurface,
                    ).forEach { (bg, fg) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(fg.copy(alpha = 0.7f)))
                        }
                    }
                }
            }
        }
    }
}
