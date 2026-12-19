package com.bot.telegram.constructor.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.ui.components.controls.BotTooltip
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.ui.theme.DockModuleTab
import com.bot.telegram.constructor.ui.theme.LocalCompactWindow

private fun DockModuleTab.icon(active: Boolean): ImageVector = when (this) {
    DockModuleTab.BOTS -> if (active) Icons.Rounded.SmartToy else Icons.Outlined.SmartToy
    DockModuleTab.DASHBOARD -> if (active) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
    DockModuleTab.PLUGINS -> if (active) Icons.Rounded.Extension else Icons.Outlined.Extension
    DockModuleTab.SETTINGS -> if (active) Icons.Rounded.Settings else Icons.Outlined.Settings
}

fun materialPageTransition(reduced: Boolean): ContentTransform = if (reduced) {
    EnterTransition.None togetherWith ExitTransition.None
} else {
    fadeIn(tween(160)) + scaleIn(
        androidx.compose.animation.core.spring(dampingRatio = .86f, stiffness = 550f), initialScale = .97f,
    ) togetherWith fadeOut(tween(110))
}

@Composable
private fun NavigationEntries(
    selected: DockModuleTab,
    isRu: Boolean,
    choose: (DockModuleTab) -> Unit,
    rail: Boolean,
) {
    val entries = DockModuleTab.entries
    val focus = remember { List(entries.size) { FocusRequester() } }
    val colors = MaterialTheme.colorScheme
    entries.forEachIndexed { index, tab ->
        val active = selected == tab
        val label = tab.title(isRu)
        val target = Modifier
            .testTag("nav-${tab.key}")
            .pointerHoverIcon(PointerIcon.Hand)
            .focusRequester(focus[index])
            .focusProperties {
                up = focus.getOrNull(index - 1) ?: FocusRequester.Default
                down = focus.getOrNull(index + 1) ?: FocusRequester.Default
            }
        if (rail) {
            BotTooltip(label) {
                NavigationRailItem(
                    selected = active,
                    onClick = { choose(tab) },
                    icon = { Icon(tab.icon(active), label) },
                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    alwaysShowLabel = false,
                    modifier = target,
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = colors.secondaryContainer,
                        selectedIconColor = colors.onSecondaryContainer,
                        selectedTextColor = colors.onSecondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        } else {
            NavigationDrawerItem(
                label = { Text(label) },
                icon = { Icon(tab.icon(active), null) },
                selected = active,
                onClick = { choose(tab) },
                modifier = target.padding(horizontal = 12.dp, vertical = 2.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = colors.secondaryContainer,
                    selectedIconColor = colors.onSecondaryContainer,
                    selectedTextColor = colors.onSecondaryContainer,
                ),
            )
        }
    }
}

@Composable
internal fun CompactDestinations(
    selected: DockModuleTab,
    isRu: Boolean,
    onSelect: (DockModuleTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(modifier, windowInsets = WindowInsets(0), containerColor = colors.surfaceContainer) {
        DockModuleTab.entries.forEach { tab ->
            val active = selected == tab
            NavigationBarItem(
                selected = active,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon(active), null) },
                label = {
                    Text(
                        tab.title(isRu),
                        maxLines = 1,
                        letterSpacing = 0.sp,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = .25.sp),
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = colors.secondaryContainer,
                    selectedIconColor = colors.onSecondaryContainer,
                    selectedTextColor = colors.onSurface,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
                modifier = Modifier.testTag("bar-${tab.key}").pointerHoverIcon(PointerIcon.Hand),
            )
        }
    }
}

@Composable
fun WorkspaceNavigation(
    selected: DockModuleTab,
    isRu: Boolean,
    onSelect: (DockModuleTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (DockModuleTab) -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val holder = rememberSaveableStateHolder()
    val body: @Composable () -> Unit = {
        AnimatedContent(
            targetState = selected,
            transitionSpec = { materialPageTransition(reduce).using(null) },
            modifier = Modifier.fillMaxSize(),
            label = "Destination",
        ) { route -> holder.SaveableStateProvider(route.key) { content(route) } }
    }
    BoxWithConstraints(modifier.fillMaxSize().navigationBarsPadding()) {
        val compact = LocalCompactWindow.current || maxWidth < 600.dp
        var expanded by rememberSaveable { mutableStateOf(false) }
        val canExpand = maxWidth >= 840.dp
        val choose = onSelect
        val sheet: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().verticalScroll(rememberScrollState()).focusGroup()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val collapseLabel = if (isRu) "Свернуть меню" else "Collapse navigation"
                    BotTooltip(collapseLabel) {
                        IconButton(
                            onClick = { expanded = false },
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.MenuOpen, collapseLabel)
                        }
                    }
                    BotLogo(Modifier.padding(start = 6.dp).size(24.dp, 19.dp))
                    Text("Constructor", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                NavigationEntries(selected, isRu, choose, rail = false)
            }
        }
        when {
            compact -> Scaffold(
                contentWindowInsets = WindowInsets(0),
                containerColor = Color.Transparent,
                bottomBar = { CompactDestinations(selected, isRu, choose) },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { body() }
            }
            expanded && canExpand -> PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        Modifier.width(248.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        sheet()
                    }
                },
                content = body,
            )
            else -> Row(Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.statusBarsPadding().padding(top = 10.dp),
                        ) {
                            if (canExpand) {
                                val expandLabel = if (isRu) "Развернуть меню" else "Expand navigation"
                                BotTooltip(expandLabel) {
                                    IconButton(
                                        onClick = { expanded = true },
                                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                    ) {
                                        Icon(Icons.Outlined.Menu, expandLabel)
                                    }
                                }
                            } else {
                                BotLogo(Modifier.padding(vertical = 8.dp).size(28.dp, 22.dp))
                            }
                        }
                    },
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).focusGroup()) {
                        NavigationEntries(selected, isRu, choose, rail = true)
                    }
                }
                Box(Modifier.weight(1f)) { body() }
            }
        }
    }
}
