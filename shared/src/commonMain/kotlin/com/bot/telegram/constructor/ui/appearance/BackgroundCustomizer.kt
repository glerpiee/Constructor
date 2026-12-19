package com.bot.telegram.constructor.ui.appearance

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.bot.telegram.constructor.ui.theme.AppAppearanceState
import com.bot.telegram.constructor.ui.theme.AppBackgroundMode
import com.bot.telegram.constructor.ui.theme.LocalAppAppearanceState

/**
 * Чистое, быстрое основание Material 3 с поддержкой редактора фона
 * (Стандартный, Градиент, Своё фото + затемнение) без тяжёлых шейдеров GPU.
 */
@Composable
fun BackgroundCustomizerLayer(
    modifier: Modifier = Modifier,
    appearance: AppAppearanceState = LocalAppAppearanceState.current,
    content: @Composable () -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val bitmap by produceState<ImageBitmap?>(null, appearance.customPhotoPath, appearance.backgroundMode) {
        value = null
        if (appearance.backgroundMode == AppBackgroundMode.CUSTOM_PHOTO) {
            value = withContext(Dispatchers.IO) { loadPlatformImageBitmap(appearance.customPhotoPath) }
        }
    }
    val photoBitmap = bitmap

    Box(modifier = modifier.fillMaxSize()) {
        when {
            appearance.backgroundMode == AppBackgroundMode.CUSTOM_PHOTO && photoBitmap != null -> {
                Image(
                    bitmap = photoBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = appearance.photoDimmer.coerceIn(0.10f, 0.85f)))
                )
            }
            appearance.backgroundMode == AppBackgroundMode.CUSTOM_COLOR_GRADIENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(appearance.customPrimaryColorArgb.toInt()),
                                    Color(appearance.customSecondaryColorArgb.toInt())
                                )
                            )
                        )
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(surfaceColor)
                )
            }
        }
        content()
    }
}
