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
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material.icons.filled.HourglassEmpty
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotRunButton(
    running: Boolean,
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 56.dp,
    starting: Boolean = false,
) {
    val reduced = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val radius by animateFloatAsState(
        targetValue = if (starting) .34f else if (running) .27f else .5f,
        animationSpec = tween(if (reduced) 0 else 240), label = "Run corners"
    )
    val container by animateColorAsState(
        targetValue = if (starting || running) colors.primary else colors.primaryContainer,
        animationSpec = tween(if (reduced) 0 else 220),
        label = "Power color",
    )
    val content by animateColorAsState(
        targetValue = if (starting || running) colors.onPrimary else colors.onPrimaryContainer,
        animationSpec = tween(if (reduced) 0 else 220),
        label = "Power glyph",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f),
        label = "Press scale",
    )
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(size * radius)
    val scale = if (reduced) 1f else pressScale
    Surface(
        onClick = onClick,
        enabled = enabled && !starting,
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
            if (starting && !reduced) {
                androidx.compose.material3.LoadingIndicator(modifier = Modifier.size(size * .64f), color = content)
            } else Icon(
                if (starting) Icons.Default.HourglassEmpty else if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(size * 0.52f),
                tint = content,
            )
        }
    }
}
