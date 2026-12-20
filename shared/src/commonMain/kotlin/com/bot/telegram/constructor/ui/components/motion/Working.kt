package com.bot.telegram.constructor.ui.components.motion

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Working(label: String, modifier: Modifier = Modifier) {
    Row(modifier.testTag("work-status").semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (LocalReduceMotion.current) Icon(Icons.Default.HourglassEmpty, null)
        else ContainedLoadingIndicator(Modifier.size(42.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun FileSkeleton() {
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    val shine = MaterialTheme.colorScheme.surfaceBright
    val reduced = LocalReduceMotion.current
    val phase = if (reduced) null else rememberInfiniteTransition(label = "File preview").animateFloat(
        -1f, 2f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Light")
    Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (fraction in listOf(.55f, .94f, .72f)) {
            Box(Modifier.fillMaxWidth(fraction).height(14.dp).drawBehind {
                val x = (phase?.value ?: -1f) * size.width
                if (size.width > 0) drawRoundRect(Brush.horizontalGradient(listOf(base,shine,base),
                    x-size.width*.45f,x+size.width*.45f),cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height/2))
            })
        }
    }
}
