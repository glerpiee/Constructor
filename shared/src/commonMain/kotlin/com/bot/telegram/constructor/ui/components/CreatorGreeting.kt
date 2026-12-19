package com.bot.telegram.constructor.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.components.controls.BotButton
import com.bot.telegram.constructor.ui.components.controls.BotButtonVariant
import com.bot.telegram.constructor.ui.components.controls.WavyBlobShape
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion

/**
 * One-time full-screen "Creator's Path" greeting shown on the very first launch.
 * A large animated shape fills the center and the greeting itself sits in a card at the bottom.
 */
@Composable
fun CreatorGreeting(
    isRu: Boolean,
    onStart: () -> Unit,
) {
    fun l(russian: String, english: String) = if (isRu) russian else english
    val reduced = LocalReduceMotion.current
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current

    val transition = rememberInfiniteTransition(label = "Creator greeting")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (reduced) 1 else 18000, easing = LinearEasing)),
        label = "Shape rotation",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            tween(if (reduced) 1 else 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "Shape breathe",
    )
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduced) appear.snapTo(1f)
        else appear.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessVeryLow))
    }
    val progress = appear.value.coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        cs.primaryContainer.copy(alpha = 0.65f),
                        cs.surface,
                        cs.secondaryContainer.copy(alpha = 0.5f),
                    ),
                ),
            )
            .testTag("creator-greeting"),
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.5f))
            Box(
                Modifier
                    .size(190.dp)
                    .graphicsLayer {
                        alpha = progress
                        scaleX = 0.7f + 0.3f * progress
                        scaleY = 0.7f + 0.3f * progress
                    },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = WavyBlobShape(phase, waves = 8, amplitude = 0.065f),
                    color = cs.primary,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (!reduced) {
                            scaleX = breathe
                            scaleY = breathe
                        }
                    },
                ) {}
                Surface(
                    shape = WavyBlobShape(-phase * 1.35f, waves = 6, amplitude = 0.05f),
                    color = cs.tertiaryContainer,
                    modifier = Modifier.size(140.dp),
                ) {}
                Surface(
                    shape = CircleShape,
                    color = cs.surface,
                    modifier = Modifier.size(96.dp),
                    shadowElevation = 6.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        BotLogo(Modifier.size(64.dp, 50.dp))
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                l("Путь создателя", "Creator's Path"),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = progress },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                l(
                    "Конструктор Telegram-ботов — от идеи до запуска",
                    "Telegram bot builder — from idea to launch",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = progress },
            )
            Spacer(Modifier.weight(1f))
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = cs.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .graphicsLayer {
                        alpha = progress
                        translationY = (1f - progress) * with(density) { 40.dp.toPx() }
                    },
            ) {
                Column(
                    Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        l("Привет, создатель!", "Hello, creator!"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        l(
                            "Собирайте ботов из пазлов или кода, общайтесь с ИИ-конструктором, проверяйте диалоги в симуляторе и запускайте проект в один касание.",
                            "Build bots from blocks or code, chat with the AI constructor, test dialogs in the simulator and launch your project in one tap.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    val uriHandler = LocalUriHandler.current
                    BotButton(
                        onClick = { uriHandler.openUri("https://t.me/creatorconstructor") },
                        modifier = Modifier.fillMaxWidth(),
                        variant = BotButtonVariant.Tonal,
                    ) {
                        Text(l("Наш Telegram-канал @creatorconstructor", "Our Telegram channel @creatorconstructor"))
                    }
                    BotButton(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth(),
                        variant = BotButtonVariant.Filled,
                    ) {
                        Text(l("Начать путь", "Start the path"))
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
