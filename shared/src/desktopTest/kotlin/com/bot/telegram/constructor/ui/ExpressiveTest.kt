package com.bot.telegram.constructor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.dashboard.*
import com.bot.telegram.constructor.ui.theme.*
import com.bot.telegram.constructor.ui.studio.ProjectDialog
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ExpressiveTest {
    private fun ComposeUiTest.capture(label: String) {
        val dest = File("build/reports/previews/$label.png")
        dest.parentFile.mkdirs()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", dest)
    }

    @Composable private fun Home() {
        val bots = remember { listOf("Кофейня", "Поддержка", "Уведомления").map { BotProject.createDefault(it) } }
        var mode by remember { mutableIntStateOf(0) }
        BotConstructorTheme(darkTheme = false) {
            Surface(Modifier.fillMaxSize()) {
                Box {
                    StudioDashboard(true, bots, {}, {}, {}, { mode = 1 }, { mode = 2 }, {}, {}, { null }) { bot ->
                        StudioProjectRow(bot, if (bot == bots.first()) StudioStatus.RUNNING else StudioStatus.STOPPED,
                            true, null, {}, {}, {}, {}, {}, {}, {})
                    }
                    if (mode != 0) ProjectDialog(true, mode == 2, { mode = 0 }, {}, { _, _ -> })
                }
            }
        }
    }

    @Test fun compactHome() = runDesktopComposeUiTest(390, 844) {
        setContent { Home() }
        waitForIdle()
        capture("home")
    }
}
