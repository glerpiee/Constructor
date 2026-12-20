package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.MarkdownText
import com.bot.telegram.constructor.ui.components.controls.WavyBlobShape
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion

@Composable
internal fun ChatProgressCard(
    ru: Boolean,
    onDiscuss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun l(russian: String, english: String) = if (ru) russian else english
    val cs = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val phase = if (reduced) null else rememberInfiniteTransition(label = "Thinking")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1380, easing = LinearEasing)), label = "Typing wave")
    Surface(
        modifier = modifier.widthIn(max = 360.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.surfaceContainer,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { index ->
                    Box(Modifier.size(7.dp).graphicsLayer {
                        val t = phase?.value
                        val lift = if (t == null) 0f else kotlin.math.sin((t - index * .13f) * 2f * kotlin.math.PI.toFloat())
                            .coerceAtLeast(0f)
                        translationY = -4.dp.toPx() * lift
                        alpha = .5f + .5f * lift
                    }.background(cs.primary, CircleShape))
                }
            }
            Text(l("Обдумываю ответ", "Thinking"), Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
            IconButton(onClick = onDiscuss) {
                Icon(Icons.Default.Forum, l("Обсудить", "Discuss"), tint = cs.primary)
            }
        }
    }
}

/** Expressive pop-in for freshly sent user messages (scale + slide + fade from the sending edge). */
@Composable
internal fun SendPopIn(
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val enabled = animate && !reduced
    val appear = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(enabled) {
        if (enabled) {
            appear.snapTo(0f)
            appear.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
            )
        } else {
            appear.snapTo(1f)
        }
    }
    Box(
        modifier.graphicsLayer {
            val value = appear.value
            alpha = value.coerceIn(0f, 1f)
            val scale = 0.86f + 0.14f * value
            scaleX = scale
            scaleY = scale
            translationY = (1f - value) * 18.dp.toPx()
            transformOrigin = TransformOrigin(1f, 1f)
        },
    ) { content() }
}

/** Soft fade/slide used for assistant bubbles arriving in the active conversation. */
@Composable
internal fun ReplyReveal(
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val enabled = animate && !reduced
    val appear = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(enabled) {
        if (enabled) {
            appear.snapTo(0f)
            appear.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
        } else {
            appear.snapTo(1f)
        }
    }
    Box(
        modifier.graphicsLayer {
            val value = appear.value
            alpha = value.coerceIn(0f, 1f)
            translationY = (1f - value) * 10.dp.toPx()
        },
    ) { content() }
}
