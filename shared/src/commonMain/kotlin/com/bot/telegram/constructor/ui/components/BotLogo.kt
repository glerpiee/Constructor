package com.bot.telegram.constructor.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.ui.theme.LocalIsDarkTheme

/** Vector coordinates match the 356 × 281 transparent launcher artwork. */
val ConstructorMark = constructorVector(true)
private val botMark = constructorVector(false)

private fun constructorVector(square: Boolean) = ImageVector.Builder(
    name = "Constructor",
    defaultWidth = 24.dp,
    defaultHeight = if (square) 24.dp else 18.94.dp,
    viewportWidth = 356f,
    viewportHeight = if (square) 356f else 281f,
).apply {
    group(translationY = if (square) 37.5f else 0f) {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            moveTo(78f, 105f)
            curveTo(78f, 47f, 122.5f, 0f, 177.5f, 0f)
            curveTo(232.5f, 0f, 277f, 47f, 277f, 105f)
            verticalLineTo(219f)
            curveTo(277f, 253f, 250f, 281f, 216f, 281f)
            horizontalLineTo(139f)
            curveTo(105f, 281f, 78f, 253f, 78f, 219f)
            close()
            moveTo(100f, 105f)
            curveTo(100f, 56f, 135f, 16f, 178.5f, 16f)
            curveTo(222f, 16f, 257f, 56f, 257f, 105f)
            verticalLineTo(125f)
            curveTo(257f, 136f, 248f, 145f, 237f, 145f)
            horizontalLineTo(120f)
            curveTo(109f, 145f, 100f, 136f, 100f, 125f)
            close()
            for (left in listOf(0f, 296f)) {
                moveTo(left, 150f)
                curveTo(left, 133.4f, left + 13.4f, 120f, left + 30f, 120f)
                curveTo(left + 46.6f, 120f, left + 60f, 133.4f, left + 60f, 150f)
                verticalLineTo(220f)
                curveTo(left + 60f, 236.6f, left + 46.6f, 250f, left + 30f, 250f)
                curveTo(left + 13.4f, 250f, left, 236.6f, left, 220f)
                close()
            }
        }
    }
}.build()

@Composable
fun BotLogo(modifier: Modifier = Modifier) {
    Icon(
        imageVector = botMark,
        contentDescription = null,
        modifier = modifier,
        tint = if (LocalIsDarkTheme.current) Color.White else MaterialTheme.colorScheme.onSurface,
    )
}
