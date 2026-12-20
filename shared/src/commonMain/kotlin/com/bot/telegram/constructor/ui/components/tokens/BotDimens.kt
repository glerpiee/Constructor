package com.bot.telegram.constructor.ui.components.tokens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object BotSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

object BotRadius {
    val chip = 12.dp
    val control = 16.dp
    val card = 20.dp
    val sheet = 28.dp
    val node = 16.dp
}

object BotSize {
    val iconSmall = 18.dp
    val icon = 24.dp
    val iconLarge = 32.dp
    val minTouchTarget = 48.dp
    val controlHeight = 48.dp
    val segmentHeight = 40.dp
    val segmentMinWidth = 64.dp
    val fieldHeight = 56.dp
    val dockHeight = 62.dp
    val railWidth = 88.dp
    val topBarHeight = 64.dp
    val cardMinHeight = 88.dp
    val contentMaxWidth = 1200.dp
    val sidePanelWidth = 320.dp
    val dialogMaxWidth = 560.dp
}

object BotElevation {
    val flat = 0.dp
    val card = 2.dp
    val raised = 6.dp
    val dragging = 12.dp
    val dialog = 16.dp
}

@Immutable
enum class BotWindowSizeClass {
    Compact,
    Medium,
    Expanded,
}

@Composable
fun rememberBotWindowSizeClass(maxWidth: Dp): BotWindowSizeClass = when {
    maxWidth < 600.dp -> BotWindowSizeClass.Compact
    maxWidth < 1040.dp -> BotWindowSizeClass.Medium
    else -> BotWindowSizeClass.Expanded
}

object StudioMotion {
    const val widthLead = .35f
    const val press = 110
    const val reveal = 160
    const val morph = 260
    const val expand = 410
    const val collapse = 330
}

object StudioGeometry {
    val tile = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    val feature = androidx.compose.foundation.shape.RoundedCornerShape(32.dp, 32.dp, 12.dp, 32.dp)
    val trigger = androidx.compose.foundation.shape.RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp)
    val branch = androidx.compose.foundation.shape.CutCornerShape(18.dp)
    val action = androidx.compose.foundation.shape.RoundedCornerShape(14.dp, 28.dp, 28.dp, 14.dp)
}
