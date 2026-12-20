package com.bot.telegram.constructor.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.ui.appearance.loadPlatformImageBitmap
import com.bot.telegram.constructor.ui.components.motion.LocalReduceMotion
import com.bot.telegram.constructor.ui.components.tokens.BotWindowSizeClass
import com.bot.telegram.constructor.ui.components.tokens.rememberBotWindowSizeClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

internal expect val isAndroidTarget: Boolean
internal val LocalCompactWindow = staticCompositionLocalOf { false }
val LocalWindowSizeClass = staticCompositionLocalOf { BotWindowSizeClass.Compact }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

val BotShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val BaseBotTypography = Typography(
    displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)

/** Material typography with Google Sans applied to every text role. */
@Composable
fun botTypography(): Typography {
    val family = botFontFamily()
    val b = BaseBotTypography
    return b.copy(
        displayLarge = b.displayLarge.copy(fontFamily = family),
        displayMedium = b.displayMedium.copy(fontFamily = family),
        displaySmall = b.displaySmall.copy(fontFamily = family),
        headlineLarge = b.headlineLarge.copy(fontFamily = family),
        headlineMedium = b.headlineMedium.copy(fontFamily = family),
        headlineSmall = b.headlineSmall.copy(fontFamily = family),
        titleLarge = b.titleLarge.copy(fontFamily = family),
        titleMedium = b.titleMedium.copy(fontFamily = family),
        titleSmall = b.titleSmall.copy(fontFamily = family),
        bodyLarge = b.bodyLarge.copy(fontFamily = family),
        bodyMedium = b.bodyMedium.copy(fontFamily = family),
        bodySmall = b.bodySmall.copy(fontFamily = family),
        labelLarge = b.labelLarge.copy(fontFamily = family),
        labelMedium = b.labelMedium.copy(fontFamily = family),
        labelSmall = b.labelSmall.copy(fontFamily = family),
    )
}

@Composable
private fun animatedColor(target: Color, spec: AnimationSpec<Color>, label: String): Color =
    animateColorAsState(target, spec, label = label).value

/** Smooth Material 3 color transition when switching between light and dark themes. */
@Composable
private fun rememberAnimatedColorScheme(target: ColorScheme, reduced: Boolean): ColorScheme {
    val spec = tween<Color>(if (reduced) 0 else 380)
    return target.copy(
        primary = animatedColor(target.primary, spec, "primary"),
        onPrimary = animatedColor(target.onPrimary, spec, "onPrimary"),
        primaryContainer = animatedColor(target.primaryContainer, spec, "primaryContainer"),
        onPrimaryContainer = animatedColor(target.onPrimaryContainer, spec, "onPrimaryContainer"),
        inversePrimary = animatedColor(target.inversePrimary, spec, "inversePrimary"),
        secondary = animatedColor(target.secondary, spec, "secondary"),
        onSecondary = animatedColor(target.onSecondary, spec, "onSecondary"),
        secondaryContainer = animatedColor(target.secondaryContainer, spec, "secondaryContainer"),
        onSecondaryContainer = animatedColor(target.onSecondaryContainer, spec, "onSecondaryContainer"),
        tertiary = animatedColor(target.tertiary, spec, "tertiary"),
        onTertiary = animatedColor(target.onTertiary, spec, "onTertiary"),
        tertiaryContainer = animatedColor(target.tertiaryContainer, spec, "tertiaryContainer"),
        onTertiaryContainer = animatedColor(target.onTertiaryContainer, spec, "onTertiaryContainer"),
        background = animatedColor(target.background, spec, "background"),
        onBackground = animatedColor(target.onBackground, spec, "onBackground"),
        surface = animatedColor(target.surface, spec, "surface"),
        onSurface = animatedColor(target.onSurface, spec, "onSurface"),
        surfaceVariant = animatedColor(target.surfaceVariant, spec, "surfaceVariant"),
        onSurfaceVariant = animatedColor(target.onSurfaceVariant, spec, "onSurfaceVariant"),
        surfaceTint = animatedColor(target.surfaceTint, spec, "surfaceTint"),
        inverseSurface = animatedColor(target.inverseSurface, spec, "inverseSurface"),
        inverseOnSurface = animatedColor(target.inverseOnSurface, spec, "inverseOnSurface"),
        error = animatedColor(target.error, spec, "error"),
        onError = animatedColor(target.onError, spec, "onError"),
        errorContainer = animatedColor(target.errorContainer, spec, "errorContainer"),
        onErrorContainer = animatedColor(target.onErrorContainer, spec, "onErrorContainer"),
        outline = animatedColor(target.outline, spec, "outline"),
        outlineVariant = animatedColor(target.outlineVariant, spec, "outlineVariant"),
        scrim = animatedColor(target.scrim, spec, "scrim"),
        surfaceBright = animatedColor(target.surfaceBright, spec, "surfaceBright"),
        surfaceDim = animatedColor(target.surfaceDim, spec, "surfaceDim"),
        surfaceContainer = animatedColor(target.surfaceContainer, spec, "surfaceContainer"),
        surfaceContainerHigh = animatedColor(target.surfaceContainerHigh, spec, "surfaceContainerHigh"),
        surfaceContainerHighest = animatedColor(target.surfaceContainerHighest, spec, "surfaceContainerHighest"),
        surfaceContainerLow = animatedColor(target.surfaceContainerLow, spec, "surfaceContainerLow"),
        surfaceContainerLowest = animatedColor(target.surfaceContainerLowest, spec, "surfaceContainerLowest"),
    )
}

@Composable
internal expect fun deviceColors(dark: Boolean): ColorScheme?

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotConstructorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorPreset: String = "dynamic",
    liteGraphicsMode: Boolean = false,
    reduceMotion: Boolean = false,
    amoled: Boolean = false,
    textScale: Float = 1f,
    appearanceState: AppAppearanceState = AppAppearanceState(),
    content: @Composable () -> Unit,
) {
    val system = if (colorPreset == "dynamic") deviceColors(darkTheme) else null
    val photoSeed by produceState<Color?>(
        initialValue = null,
        colorPreset,
        appearanceState.dynamicFromBackground,
        appearanceState.backgroundMode,
        appearanceState.customPhotoPath,
    ) {
        value = if (colorPreset == "dynamic" &&
            appearanceState.dynamicFromBackground &&
            appearanceState.backgroundMode == AppBackgroundMode.CUSTOM_PHOTO &&
            !appearanceState.customPhotoPath.isNullOrBlank()
        ) {
            withContext(Dispatchers.IO) {
                loadPlatformImageBitmap(appearanceState.customPhotoPath)?.let {
                    MaterialYouColorEngine.extractSeedFromBitmap(it)
                }
            }
        } else {
            null
        }
    }
    val backgroundSeed = remember(
        colorPreset,
        appearanceState.dynamicFromBackground,
        appearanceState.backgroundMode,
        appearanceState.customPrimaryColorArgb,
        appearanceState.customSecondaryColorArgb,
        photoSeed,
    ) {
        if (colorPreset != "dynamic" || !appearanceState.dynamicFromBackground) null
        else when (appearanceState.backgroundMode) {
            AppBackgroundMode.CUSTOM_PHOTO -> photoSeed
            AppBackgroundMode.CUSTOM_COLOR_GRADIENT -> MaterialYouColorEngine.seedFromGradient(
                appearanceState.customPrimaryColorArgb,
                appearanceState.customSecondaryColorArgb,
            )
            AppBackgroundMode.STANDARD -> null
        }
    }
    val customSeed = remember(colorPreset, appearanceState.customSeedArgb) {
        if (colorPreset == "custom") appearanceState.customSeedArgb?.let { Color(it.toInt()) } else null
    }
    val colors = remember(darkTheme, colorPreset, system, amoled, backgroundSeed, customSeed) {
        botColorScheme(
            dark = darkTheme,
            preset = colorPreset,
            system = system,
            amoled = amoled,
            backgroundSeed = backgroundSeed,
            customSeed = customSeed,
        )
    }
    val animatedColors = rememberAnimatedColorScheme(colors, reduceMotion || liteGraphicsMode)
    val density = LocalDensity.current
    val scaled = remember(density, textScale) {
        Density(density.density, density.fontScale * textScale.coerceIn(.85f, 1.30f))
    }
    val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val sizeClass = rememberBotWindowSizeClass(windowWidthDp)
    val compact = sizeClass == BotWindowSizeClass.Compact
    val motion = if (reduceMotion || liteGraphicsMode) MotionScheme.standard() else MotionScheme.expressive()
    val baseType = botTypography()
    val typography = if (compact) baseType else baseType.copy(
        headlineMedium = baseType.headlineMedium.copy(fontSize = 32.sp, lineHeight = 40.sp),
        headlineSmall = baseType.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp)
    )
    CompositionLocalProvider(
        com.bot.telegram.constructor.ui.components.motion.LocalTransformOrigin provides remember {
            com.bot.telegram.constructor.ui.components.motion.TransformOriginState()
        },
        LocalCompactWindow provides compact,
        LocalWindowSizeClass provides sizeClass,
        LocalDensity provides scaled,
        LocalIsDarkTheme provides darkTheme,
        LocalReduceMotion provides (reduceMotion || liteGraphicsMode),
    ) {
        MaterialTheme(
            colorScheme = animatedColors,
            typography = typography,
            shapes = BotShapes,
            motionScheme = motion,
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
        }
    }
}
