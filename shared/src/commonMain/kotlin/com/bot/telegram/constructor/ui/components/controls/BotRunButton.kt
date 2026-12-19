package com.bot.telegram.constructor.ui.components.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Material 3 expressive morphing shape. With zero amplitude this is a squircle
 * (superellipse); increasing amplitude turns it into a soft scalloped blob.
 */
class WavyBlobShape(
    private val phaseDeg: Float = 0f,
    private val waves: Int = 6,
    private val amplitude: Float = 0.075f,
) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = minOf(cx, cy) * (1f - amplitude * 0.6f)
        val path = Path()
        val steps = 96
        val phase = phaseDeg * PI.toFloat() / 180f
        for (i in 0..steps) {
            val angle = (i.toFloat() / steps) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val squircle = 1f / (cos(angle).pow(4f) + sin(angle).pow(4f)).pow(0.25f)
            val wave = 1f + amplitude * sin(waves * angle + phase)
            val r = base * squircle * wave
            val x = cx + r * cos(angle)
            val y = cy + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Material 3 Expressive bot power control.
 * Idle: calm tonal squircle with a play glyph. Running: primary-filled, slowly
 * morphing blob that pulses while the bot is active. Pressing the button gives a
 * spring scale response.
 */
@Composable
fun BotRunButton(
    running: Boolean,
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 48.dp,
) {
    val reduced = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "Bot power shape")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (running) 3200 else 9000, easing = LinearEasing),
        ),
        label = "Shape rotation",
    )
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (running) 720 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "Shape pulse",
    )
    val morph by animateFloatAsState(
        targetValue = if (running) 0.07f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 380f),
        label = "Shape morph",
    )
    val container by animateColorAsState(
        targetValue = if (running) colors.primary else colors.primaryContainer,
        animationSpec = tween(260),
        label = "Power color",
    )
    val content by animateColorAsState(
        targetValue = if (running) colors.onPrimary else colors.onPrimaryContainer,
        animationSpec = tween(260),
        label = "Power glyph",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f),
        label = "Press scale",
    )
    val shape = if (running) androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    else androidx.compose.foundation.shape.CircleShape
    val scale = (if (reduced) 1f else if (running) pulse else 1f) * pressScale
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = interaction,
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(
                if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(size * 0.46f),
                tint = content,
            )
        }
    }
}
