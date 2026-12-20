package com.bot.telegram.constructor.ui.components.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.platform.botAppArchitecture
import com.bot.telegram.constructor.platform.botAppOs
import com.bot.telegram.constructor.platform.botAppVersion
import com.bot.telegram.constructor.ui.components.BotLogo
import com.bot.telegram.constructor.ui.components.controls.BotSegmentedControl

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSettings(
    ru: Boolean,
    language: (String) -> Unit,
    customize: () -> Unit,
    plugins: () -> Unit,
    terminal: () -> Unit,
    backup: () -> Unit,
    restore: () -> Unit,
    community: () -> Unit,
    models: () -> Unit,
    runtime: (() -> Unit)? = null,
    runtimeEnabled: Boolean = false,
    changeRuntime: ((Boolean) -> Unit)? = null,
    appVersion: String = botAppVersion(),
    appArchitecture: String = botAppArchitecture(),
    appOs: String = botAppOs(),
    keepAliveInTray: Boolean? = null,
    onKeepAliveInTrayChange: ((Boolean) -> Unit)? = null,
) {
    var updates by remember { mutableStateOf(false) }
    if (updates) ReleaseHistory(ru, appVersion) { updates = false }
    fun label(russian: String, english: String) = if (ru) russian else english
    @Composable
    fun Footer(modifier: Modifier = Modifier) {
        val links = androidx.compose.ui.platform.LocalUriHandler.current
        Column(
            modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton({ updates = true }, Modifier.fillMaxWidth()) {
                Text(label("Обновления и история изменений", "Updates and release notes"))
            }
            FilledTonalButton({ links.openUri("https://github.com/glerpiee/Constructor") }, Modifier.fillMaxWidth()) {
                Text(label("Constructor на GitHub", "Constructor on GitHub"))
            }
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BotLogo(Modifier.size(38.dp, 30.dp))
                }
            }
            Text(
                "Constructor",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                listOf(label("Версия", "Version") + " " + appVersion, appArchitecture, appOs).joinToString(" · "),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    @Composable
    fun GeneralContent() {
        SettingsGroup(label("Внешний вид", "Appearance")) {
            Preference(Icons.Default.Palette, label("Оформление Material You", "Material You Appearance"), customize)
            ListItem(
                leadingContent = { IconBadge(Icons.Default.Language) },
                headlineContent = { Text(label("Язык", "Language")) },
                trailingContent = {
                    BotSegmentedControl(
                        listOf("RU", "EN"),
                        if (ru) 0 else 1,
                        { language(if (it == 0) "ru" else "en") },
                        Modifier.width(132.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }

    @Composable
    fun IntegrationsContent() {
        SettingsGroup(label("Инструменты и среда", "Tools & Runtime")) {
            Preference(Icons.Default.SmartToy, label("Модели и агенты", "Models and agents"), models)
            Preference(Icons.Default.Extension, label("Плагины", "Plugins"), plugins)
            Preference(Icons.Default.Terminal, label("Терминал", "Terminal"), terminal)
            if (keepAliveInTray != null && onKeepAliveInTrayChange != null) {
                Preference(
                    Icons.Default.NotificationsActive,
                    label("Сворачивать в трей при закрытии", "Minimize to tray on close"),
                    { onKeepAliveInTrayChange(!keepAliveInTray) },
                    keepAliveInTray,
                )
            }
            if (runtime != null) Preference(Icons.Default.SystemUpdateAlt, label("Установка среды запуска", "Runtime setup"), runtime)
            if (changeRuntime != null) Preference(
                Icons.Default.Memory,
                label("Среда запуска", "Runtime"),
                { changeRuntime(!runtimeEnabled) },
                runtimeEnabled,
            )
        }
    }

    @Composable
    fun DataContent() {
        SettingsGroup(label("Резервное копирование", "Backup")) {
            Preference(Icons.Default.Backup, label("Создать резервную копию", "Back up workspace"), backup)
            Preference(Icons.Default.Restore, label("Восстановить из копии", "Restore workspace"), restore)
        }
        SettingsGroup(label("Сообщество", "Community")) {
            Preference(Icons.Default.Forum, label("Канал в Telegram", "Telegram channel"), community)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        val wideDesktop = maxWidth >= 920.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val containerWidth = if (wideDesktop) 1080.dp else 720.dp
        Column(Modifier.widthIn(max = containerWidth).fillMaxSize()) {
            Box(Modifier.padding(horizontal = if (wideDesktop) 24.dp else 16.dp, vertical = 8.dp)) {
                StudioHeader(label("Настройки", "Settings"))
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = if (wideDesktop) 24.dp else 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (wideDesktop) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            GeneralContent()
                            DataContent()
                        }
                        Column(Modifier.weight(1f)) { IntegrationsContent() }
                    }
                } else {
                    GeneralContent()
                    IntegrationsContent()
                    DataContent()
                }
                Footer()
            }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                title,
                Modifier.padding(start = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Card(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            content = content,
        )
    }
}

@Composable
private fun Preference(icon: ImageVector, title: String, action: () -> Unit, checked: Boolean? = null) {
    ListItem(
        modifier = (if (checked == null) Modifier.clickable(onClick = action)
        else Modifier.toggleable(checked, role = Role.Switch) { action() }).pointerHoverIcon(PointerIcon.Hand),
        leadingContent = { IconBadge(icon) },
        headlineContent = { Text(title) },
        trailingContent = {
            if (checked != null) Switch(checked, onCheckedChange = null)
            else Icon(Icons.Default.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
