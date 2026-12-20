package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.ui.components.ConstructorMark
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.controls.BotActionMenuItem

private fun Reasoning.title(ru: Boolean): String = when (this) {
    Reasoning.LOW -> if (ru) "Низкое" else "Low"
    Reasoning.MEDIUM -> if (ru) "Среднее" else "Medium"
    Reasoning.HIGH -> if (ru) "Высокое" else "High"
}

@Composable
internal fun ChatComposer(
    ai: AssistantController,
    ru: Boolean,
    short: Boolean,
    requestFocus: Boolean,
    pick: () -> Unit,
    submit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun l(r: String, e: String) = if (ru) r else e
    val cs = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val focusInput = requestFocus && ai.desktop && !ai.disabled && !ai.settings && !ai.history
    LaunchedEffect(ai.chat.id, focusInput) {
        if (focusInput) {
            withFrameNanos { }
            focus.requestFocus()
        }
    }
    Card(
        modifier = modifier.fillMaxWidth().testTag("composer"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
    ) {
        if (ai.files.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ai.files.forEachIndexed { i, file ->
                    InputChip(
                        selected = true, onClick = { ai.removeFile(i) }, enabled = !ai.disabled,
                        label = { Text(file.name, Modifier.widthIn(max = 176.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Icon(Icons.Default.Close, l("Убрать файл", "Remove file"), Modifier.size(18.dp)) },
                    )
                }
            }
        }
        TextField(
            value = ai.draft, onValueChange = { ai.draft = it.take(32000) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("chat-input").onPreviewKeyEvent {
                val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                val send = enter && !it.isShiftPressed && (ai.desktop || it.isCtrlPressed || it.isMetaPressed)
                if (send && it.type == KeyEventType.KeyDown && ai.draft.isNotBlank() && !ai.disabled) {
                    submit()
                    true
                } else false
            },
            enabled = !ai.disabled,
            maxLines = if (short || ai.settings) 1 else 4,
            shape = MaterialTheme.shapes.extraLarge,
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(l("Сообщение", "Message"), style = MaterialTheme.typography.bodyLarge) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = cs.surfaceContainerHighest.copy(alpha = 0.55f),
                unfocusedContainerColor = cs.surfaceContainerHighest.copy(alpha = 0.35f),
                disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            ),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp)) {
            val space = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f)
            Row(Modifier.fillMaxWidth().focusGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = pick,
                    enabled = !ai.disabled,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Default.Add, l("Прикрепить файл", "Attach file"), Modifier.size(20.dp))
                }
                ModelMenu(ai, ru, space < 405.dp, Modifier.weight(1f))
                ReasoningMenu(ai, ru, compact = space < 282.dp)
                val reduced = com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion.current
                val canSend = ai.sending || (!ai.disabled && ai.draft.isNotBlank())
                FilledIconButton(
                    onClick = submit,
                    modifier = Modifier.testTag("chat-send").size(48.dp),
                    shape = CircleShape,
                    enabled = canSend,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (ai.sending) cs.errorContainer else cs.primary,
                        contentColor = if (ai.sending) cs.onErrorContainer else cs.onPrimary,
                        disabledContainerColor = cs.surfaceContainerHighest,
                        disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.38f),
                    ),
                ) {
                    AnimatedContent(
                        targetState = ai.sending,
                        transitionSpec = { if (reduced) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None else (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f)) },
                        label = "send-stop-morph",
                    ) { sending ->
                        if (sending) Icon(Icons.Default.Stop, l("Остановить", "Stop"), Modifier.size(20.dp))
                        else Icon(Icons.Default.ArrowUpward, l("Отправить", "Send"), Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelMenu(ai: AssistantController, ru: Boolean, compact: Boolean, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val add = if (ru) "Добавить модель" else "Add model"
    val label = ai.profile?.title ?: if (compact) (if (ru) "Модель" else "Model") else add
    Box(modifier) {
        Surface(
            onClick = {
                when {
                    ai.settings -> ai.settings = false
                    ai.library.profiles.isEmpty() -> ai.addModel()
                    else -> expanded = true
                }
            },
            enabled = !ai.disabled,
            shape = MaterialTheme.shapes.extraLarge,
            color = if (ai.profile == null) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (ai.profile == null) MaterialTheme.colorScheme.onTertiaryContainer
            else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag("choose-model").semantics {
                selected = expanded || ai.settings
                if (ai.profile == null) contentDescription = add
            },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (ai.locked) Icon(Icons.Default.Lock, if (ru) "Нужен пароль" else "Password required", Modifier.size(16.dp))
                else Icon(ConstructorMark, null, Modifier.size(16.dp))
                Text(
                    label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                )
                Icon(if (ai.settings || expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(18.dp))
            }
        }
        DropdownMenu(
            expanded, { expanded = false },
            Modifier.widthIn(min = 216.dp, max = 300.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large),
        ) {
            ai.library.profiles.forEach { profile ->
                DropdownMenuItem(
                    text = { Text(profile.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = { expanded = false; ai.switchProfile(profile.id); ai.settings = ai.locked },
                    trailingIcon = { if (profile.id == ai.profile?.id) Icon(Icons.Default.Check, null) },
                )
            }
            HorizontalDivider()
            BotActionMenuItem(add, Icons.Default.Add) { expanded = false; ai.addModel() }
            BotActionMenuItem(if (ru) "Модели и агенты" else "Models and agents", Icons.Default.Tune) {
                expanded = false
                ai.settings = true
            }
        }
    }
}

@Composable
private fun ReasoningMenu(ai: AssistantController, ru: Boolean, compact: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val title = if (ru) "Уровень размышления" else "Reasoning effort"
    val active = ai.chat.reasoning
    val control = Modifier.testTag("reasoning").semantics {
        contentDescription = title
        stateDescription = active.title(ru)
        selected = expanded
    }
    Box {
        if (compact) {
            IconButton({ expanded = true }, control, enabled = !ai.disabled) { Icon(Icons.Default.Psychology, null) }
        } else {
            TextButton({ expanded = true }, control, enabled = !ai.disabled, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(active.title(ru), maxLines = 1)
                Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded, { expanded = false }) {
            Reasoning.entries.forEach { level ->
                DropdownMenuItem(
                    text = { Text(level.title(ru)) },
                    onClick = { expanded = false; ai.selectReasoning(level) },
                    trailingIcon = { if (active == level) Icon(Icons.Default.Check, null) },
                    modifier = Modifier.semantics { selected = active == level },
                )
            }
        }
    }
}
