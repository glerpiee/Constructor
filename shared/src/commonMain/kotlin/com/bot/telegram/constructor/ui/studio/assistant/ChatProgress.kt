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

/**
 * Material 3 expressive in-progress card shown while the model is generating a reply.
 * Features a rotating shape badge, animated three-dot indicator and a "Discuss" action chip.
 */
@Composable
internal fun ChatProgressCard(
    ru: Boolean,
    onDiscuss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun l(russian: String, english: String) = if (ru) russian else english
    val cs = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    if (reduced) {
        Text(l("Модель готовит ответ…", "Waiting for a reply…"), modifier.padding(16.dp))
        return
    }
    val transition = rememberInfiniteTransition(label = "Model progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "Shape phase",
    )
    val dots by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "Dots phase",
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = cs.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = WavyBlobShape(if (reduced) 0f else phase, waves = 7, amplitude = 0.085f),
                    color = cs.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, null, Modifier.size(22.dp), tint = cs.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Constructor AI",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            repeat(3) { index ->
                                Box(
                                    Modifier
                                        .size(5.dp)
                                        .graphicsLayer {
                                            val p = ((dots + index) % 3f)
                                            val active = (1f - (p / 1.25f)).coerceIn(0f, 1f)
                                            val a = 0.3f + 0.7f * active
                                            alpha = a
                                            scaleX = 0.8f + 0.4f * active
                                            scaleY = 0.8f + 0.4f * active
                                        }
                                        .background(cs.primary, CircleShape),
                                )
                            }
                        }
                    }
                    Text(
                        l("Модель пишет ответ...", "Model is writing a reply..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            AssistChip(
                onClick = onDiscuss,
                label = { Text(l("Обсудить", "Discuss")) },
                leadingIcon = { Icon(Icons.Default.Forum, null, Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = cs.secondaryContainer,
                    labelColor = cs.onSecondaryContainer,
                    leadingIconContentColor = cs.onSecondaryContainer,
                ),
            )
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
