package com.bot.telegram.constructor.ui.components.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.ui.theme.BotConstructorTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

enum class BotButtonVariant { Filled, Tonal, Outlined, Text, Destructive, DestructiveText }

enum class BotButtonSize(val height: Dp, val horizontalPadding: Dp) {
    Small(40.dp, 12.dp), Medium(48.dp, 20.dp), Large(56.dp, 24.dp),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotTooltip(
    text: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (text.isNullOrBlank()) {
        content()
        return
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun Modifier.pressFeedback(source: MutableInteractionSource, enabled: Boolean): Modifier {
    if (!enabled || LocalReduceMotion.current) return this
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (down) .96f else 1f,
        spring(dampingRatio = if (down) 1f else .78f, stiffness = 850f),
        label = "Button press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun BotButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: BotButtonVariant = BotButtonVariant.Filled,
    size: BotButtonSize = BotButtonSize.Medium,
    contentPadding: PaddingValues? = null,
    shape: Shape = ButtonDefaults.shape,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val body: @Composable RowScope.() -> Unit = {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        content()
        if (trailingIcon != null) {
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            trailingIcon()
        }
    }
    val padding = contentPadding ?: PaddingValues(horizontal = size.horizontalPadding, vertical = 8.dp)
    val interaction = remember { MutableInteractionSource() }
    val button = modifier.pressFeedback(interaction, enabled).heightIn(min = size.height).pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
    val scheme = MaterialTheme.colorScheme
    when (variant) {
        BotButtonVariant.Filled -> Button(onClick, button, enabled, shape, contentPadding = padding, interactionSource = interaction, content = body)
        BotButtonVariant.Tonal -> FilledTonalButton(onClick, button, enabled, shape, contentPadding = padding, interactionSource = interaction, content = body)
        BotButtonVariant.Outlined -> OutlinedButton(onClick, button, enabled, shape, contentPadding = padding, interactionSource = interaction, content = body)
        BotButtonVariant.Text -> TextButton(onClick, button, enabled, shape, contentPadding = padding, interactionSource = interaction, content = body)
        BotButtonVariant.Destructive -> Button(
            onClick, button, enabled, shape,
            colors = ButtonDefaults.buttonColors(scheme.error, scheme.onError), contentPadding = padding, interactionSource = interaction, content = body,
        )
        BotButtonVariant.DestructiveText -> TextButton(
            onClick, button, enabled, shape,
            colors = ButtonDefaults.textButtonColors(contentColor = scheme.error), contentPadding = padding, interactionSource = interaction, content = body,
        )
    }
}

@Composable
fun StudioIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: BotButtonVariant = BotButtonVariant.Tonal,
    size: Dp = 48.dp,
    contentDescription: String? = null,
    tooltip: String? = contentDescription,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val target = modifier.pressFeedback(interaction, enabled)
        .sizeIn(minWidth = size, minHeight = size)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
        .then(
            if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier,
        )
    val scheme = MaterialTheme.colorScheme
    BotTooltip(tooltip) {
        when (variant) {
            BotButtonVariant.Filled -> FilledIconButton(onClick, target, enabled, interactionSource = interaction, content = content)
            BotButtonVariant.Tonal -> FilledTonalIconButton(onClick, target, enabled, interactionSource = interaction, content = content)
            BotButtonVariant.Outlined -> OutlinedIconButton(onClick, target, enabled, interactionSource = interaction, content = content)
            BotButtonVariant.Text -> IconButton(onClick, target, enabled, interactionSource = interaction, content = content)
            BotButtonVariant.Destructive -> FilledIconButton(
                onClick, target, enabled,
                colors = IconButtonDefaults.filledIconButtonColors(scheme.error, scheme.onError), interactionSource = interaction, content = content,
            )
            BotButtonVariant.DestructiveText -> IconButton(
                onClick, target, enabled,
                colors = IconButtonDefaults.iconButtonColors(contentColor = scheme.error), interactionSource = interaction, content = content,
            )
        }
    }
}

@Composable
fun StudioIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: BotButtonVariant = BotButtonVariant.Tonal,
    size: Dp = 48.dp,
    contentDescription: String? = null,
    tooltip: String? = contentDescription,
) {
    StudioIconButton(onClick, modifier, enabled, variant, size, contentDescription, tooltip) {
        Icon(icon, null, Modifier.size(if (size < 40.dp) 18.dp else 22.dp))
    }
}

@Composable
fun BotSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 40.dp,
    itemHorizontalPadding: Dp = 6.dp,
    itemContent: (@Composable (index: Int, selected: Boolean) -> Unit)? = null,
) {
    val focus = remember(items.size) { List(items.size) { FocusRequester() } }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    fun target(index: Int) = Modifier
        .heightIn(min = height)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
        .focusRequester(focus[index])
        .focusProperties {
            previous = focus.getOrNull(index - 1) ?: FocusRequester.Default
            next = focus.getOrNull(index + 1) ?: FocusRequester.Default
            left = focus.getOrNull(index - direction) ?: FocusRequester.Default
            right = focus.getOrNull(index + direction) ?: FocusRequester.Default
        }
        .onPreviewKeyEvent { event ->
            if (!enabled || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val step = when (event.key) {
                Key.DirectionLeft -> -direction
                Key.DirectionRight -> direction
                else -> return@onPreviewKeyEvent false
            }
            focus.getOrNull(index + step)?.requestFocus() == true
        }
    @Composable fun Label(index: Int) {
        if (itemContent != null) itemContent(index, index == selectedIndex)
        else Text(
            items[index], textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, letterSpacing = 0.sp,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = .25.sp),
        )
    }
    val padding = PaddingValues(horizontal = itemHorizontalPadding, vertical = 6.dp)
    if (items.size == 2) {
        val duration = if (LocalReduceMotion.current) 0 else 170
        val colors = MaterialTheme.colorScheme
        Row(modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            items.indices.forEach { index ->
                val active = index == selectedIndex
                val background by animateColorAsState(
                    if (active) colors.secondaryContainer else Color.Transparent, tween(duration), label = "Choice fill",
                )
                val foreground by animateColorAsState(
                    if (active) colors.onSecondaryContainer else colors.onSurface, tween(duration), label = "Choice text",
                )
                val corner by animateDpAsState(if (active) 16.dp else 12.dp, tween(duration), label = "Choice corners")
                OutlinedButton(
                    onClick = { onSelect(index) }, enabled = enabled,
                    modifier = target(index).weight(1f).semantics { selected = active },
                    shape = RoundedCornerShape(corner), contentPadding = padding,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = background, contentColor = foreground),
                    border = if (active) null else ButtonDefaults.outlinedButtonBorder(enabled),
                ) { Label(index) }
            }
        }
    } else {
        SingleChoiceSegmentedButtonRow(modifier) {
            items.indices.forEach { index ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, items.size),
                    modifier = target(index),
                    contentPadding = padding,
                    icon = {},
                    label = { Label(index) },
                )
            }
        }
    }
}

@Composable
private fun ChoiceSample(dark: Boolean) {
    BotConstructorTheme(dark) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BotSegmentedControl(listOf("Чат", "Нейросеть", "Терминал"), 1, {})
                BotSegmentedControl(listOf("Граф", "Список"), 0, {})
                BotButton({}) { Text("Код") }
            }
        }
    }
}

@Preview
@Composable
private fun LightControls() = ChoiceSample(false)

@Preview
@Composable
private fun DarkControls() = ChoiceSample(true)
