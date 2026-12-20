package com.bot.telegram.constructor.ui.components.motion

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.bot.telegram.constructor.ui.components.tokens.*
import kotlin.math.roundToInt

class TransformOriginState {
    var bounds by mutableStateOf(Rect.Zero)
    var color by mutableStateOf(Color.Unspecified)
    var active by mutableStateOf<String?>(null)
    fun clear() { active = null; bounds = Rect.Zero }
}

val LocalTransformOrigin = staticCompositionLocalOf { TransformOriginState() }

@Composable
fun TransformSource(key: String, color: Color, modifier: Modifier = Modifier,
                    action: () -> Unit, content: @Composable (Modifier, () -> Unit) -> Unit) {
    val origin = LocalTransformOrigin.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val shape = modifier.onGloballyPositioned {
        bounds = it.boundsInRoot()
        if (origin.active == key) origin.bounds = bounds
    }.graphicsLayer { alpha = if (origin.active == key) 0f else 1f }
    content(shape) {
        if (origin.active == null) {
            origin.bounds = bounds
            origin.color = color
            origin.active = key
            action()
        }
    }
}

fun transformBounds(start: Rect, end: Rect, fraction: Float): Rect {
    val p = fraction.coerceIn(0f, 1f)
    val horizontal = p + StudioMotion.widthLead * p * (1f - p)
    val x = androidx.compose.ui.geometry.lerp(start, end, horizontal)
    val y = androidx.compose.ui.geometry.lerp(start, end, p)
    return Rect(x.left, y.top, x.right, y.bottom)
}

/** One window-space surface. Only its clip and position change; the form keeps its final constraints. */
@Composable
fun ContainerTransform(
    dismiss: () -> Unit,
    allowDismiss: Boolean = true,
    modifier: Modifier = Modifier,
    back: @Composable (() -> Unit) -> Unit = {},
    content: @Composable (close: () -> Unit) -> Unit
) {
    val origin = LocalTransformOrigin.current
    val reduced = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = { if (allowDismiss) closing = true }
    val latest by rememberUpdatedState(dismiss)
    val colors = MaterialTheme.colorScheme
    DisposableEffect(origin) { onDispose { origin.clear() } }
    LaunchedEffect(closing, reduced) {
        val target = if (closing) 0f else 1f
        if (reduced) progress.snapTo(target)
        else progress.animateTo(target, tween(if (closing) StudioMotion.collapse else StudioMotion.expand,
            easing = FastOutSlowInEasing))
        if (closing) latest()
    }
    back(close)
    var host by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { host = it.positionInRoot() }.testTag("transform-host")
        .onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { close(); true } else false
        }.semantics { isTraversalGroup = true }) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val compact = maxWidth < 600.dp
        val targetWidth = with(density) { minOf(w, BotSize.dialogMaxWidth.toPx()) }
        val targetHeight = with(density) { if (compact) h else minOf(h, 620.dp.toPx()) }
        val end = Rect((w-targetWidth)/2, (h-targetHeight)/2, (w+targetWidth)/2, (h+targetHeight)/2)
        val start = origin.bounds.takeUnless { it.isEmpty }?.translate(-host) ?: Rect(w/2-24, h/2-24, w/2+24, h/2+24)
        val p = progress.value
        val frame = transformBounds(start,end,p)
        val radius = with(density) { (minOf(start.width,start.height)/2).toDp().coerceAtMost(32.dp) }
        val corner = radius * (1f-p) + (if (compact) 0.dp else 32.dp) * p
        Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = .38f*p))
            .clickable(remember { MutableInteractionSource() }, null) { close() })
        Surface(Modifier.absoluteOffset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
            .requiredSize(with(density){frame.width.toDp()},with(density){frame.height.toDp()})
            .testTag("transform-surface"),
            shape = RoundedCornerShape(corner),
            color = lerp(if (origin.color == Color.Unspecified) colors.primary else origin.color, colors.surfaceContainerHigh, p)) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)
                .requiredSize(with(density){targetWidth.toDp()}, with(density){targetHeight.toDp()})
                .graphicsLayer { alpha = ((progress.value-.48f)/.52f).coerceIn(0f,1f) }
                .safeDrawingPadding().imePadding()) {
                content(close)
            }
        }
    }
}
