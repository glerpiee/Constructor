package com.bot.telegram.constructor.ui.components.motion

import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bot.telegram.constructor.ui.components.materialPageTransition

@Composable
fun ExpandableSection(
    visible: Boolean,
    modifier: Modifier = Modifier,
    from: Alignment.Vertical = Alignment.Top,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else
            expandVertically(spring(dampingRatio = .9f, stiffness = 510f), expandFrom = from) + fadeIn(tween(170)),
        exit = if (reduced) ExitTransition.None else
            shrinkVertically(spring(dampingRatio = 1f, stiffness = 700f), shrinkTowards = from) + fadeOut(tween(130)),
        label = "Panel visibility",
    ) { content() }
}

@Composable
fun <T> MaterialTabContent(
    selected: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    if (LocalReduceMotion.current) {
        Box(modifier) { content(selected) }
    } else {
        AnimatedContent(
            targetState = selected,
            modifier = modifier,
            transitionSpec = { materialPageTransition(false).using(null) },
            label = "Selected tab",
        ) { content(it) }
    }
}
