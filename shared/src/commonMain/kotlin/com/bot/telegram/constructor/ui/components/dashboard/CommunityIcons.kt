package com.bot.telegram.constructor.ui.components.dashboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Redrawn from the Github and Send silhouettes in Figma Simple Design System.
// Use the existing settings badge and its current foreground color.
internal object CommunityIcons {
    private fun outline(name: String, commands: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                commands()
            }
        }.build()

    val Telegram = outline("Community.Telegram") {
        moveTo(22f, 2f)
        lineTo(2f, 10f)
        lineTo(10f, 14f)
        lineTo(14f, 22f)
        close()
        moveTo(10f, 14f)
        lineTo(22f, 2f)
    }

    val GitHub = outline("Community.GitHub") {
        moveTo(9f, 22f)
        lineTo(9f, 18.6f)
        curveTo(9f, 17.45f, 9.3f, 16.65f, 10f, 16f)
        curveTo(5.4f, 15.45f, 3.2f, 13.35f, 3.2f, 9.4f)
        curveTo(3.2f, 7.8f, 3.8f, 6.6f, 4.8f, 5.55f)
        curveTo(4.4f, 4.5f, 4.4f, 3.3f, 4.9f, 2f)
        curveTo(6.6f, 2.1f, 8f, 2.85f, 9f, 3.55f)
        curveTo(11f, 3f, 13f, 3f, 15f, 3.55f)
        curveTo(16f, 2.85f, 17.4f, 2.1f, 19.1f, 2f)
        curveTo(19.6f, 3.3f, 19.6f, 4.5f, 19.2f, 5.55f)
        curveTo(20.2f, 6.6f, 20.8f, 7.8f, 20.8f, 9.4f)
        curveTo(20.8f, 13.35f, 18.6f, 15.45f, 14f, 16f)
        curveTo(14.7f, 16.65f, 15f, 17.45f, 15f, 18.6f)
        lineTo(15f, 22f)
        moveTo(9f, 19.6f)
        curveTo(4.5f, 21.1f, 4.6f, 16.9f, 2.1f, 16.55f)
    }
}
