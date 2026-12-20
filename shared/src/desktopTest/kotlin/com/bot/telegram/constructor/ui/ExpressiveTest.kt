package com.bot.telegram.constructor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.test.*
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.components.dashboard.*
import com.bot.telegram.constructor.ui.theme.*
import com.bot.telegram.constructor.ui.studio.*
import com.bot.telegram.constructor.ui.components.motion.*
import com.bot.telegram.constructor.importer.BotImporter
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
                    StudioDashboard(true, bots, {}, {}, {}, { mode = 1 }, { mode = 2 }, {}, {}, { null }, activeIds = setOf(bots.first().id)) { bot ->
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

    @Test fun roundTrip() = runDesktopComposeUiTest(390, 844) {
        setContent { Home() }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("create-tile").performClick()
        repeat(16) {
            mainClock.advanceTimeBy(32)
            capture("motion/$it")
            if (it == 5) assertTrue(onNodeWithTag("transform-surface", true)
                .fetchSemanticsNode().boundsInRoot.height in 105f..843f)
        }
        capture("create")
        onNodeWithText("Отмена").performClick()
        repeat(14) {
            mainClock.advanceTimeBy(32)
            capture("motion/" + (16 + it))
        }
        onNodeWithTag("project-dialog").assertDoesNotExist()
    }

    @Test fun cancelDuringExpansion() = runDesktopComposeUiTest(390, 844) {
        setContent { Home() }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("create-tile").performClick()
        mainClock.advanceTimeBy(128)
        // The form is still clipped. Tap the exposed scrim below the growing tile.
        onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(180f, 780f)) }
        mainClock.advanceTimeBy(416)
        onNodeWithTag("project-dialog").assertDoesNotExist()
        onNodeWithTag("operations").performClick()
        mainClock.advanceTimeBy(512)
        onNodeWithText("Операции").assertExists()
    }

    @Test fun reviewImport() = runDesktopComposeUiTest(390, 844) {
        setContent { Home() }
        onNodeWithTag("import-tile").performClick()
        onNodeWithText("Вставить код").performClick()
        onNodeWithTag("paste-source").performTextInput("@bot.message_handler(commands=['hello'])\ndef greet(message):\n    bot.reply_to(message, 'Hello')")
        onNodeWithTag("confirm-project").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Блоков: ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        capture("import")
    }

    @Test fun unknownCodeIsPreserved() {
        for ((path, code) in mapOf("main.py" to "print(42)", "main.cpp" to "int main() {return 0;}")) {
            val bot = BotImporter.importFiles(mapOf(path to code))
            assertTrue(bot.blocks.any { it.customFields["sourcePath"] == path })
            assertFalse(bot.blocks.any { it.command == "start" })
        }
    }

    @Test fun releaseSelection() {
        val rows = stableHistory("""[
            {"tag_name":"v1.2.9","draft":false,"prerelease":false},
            {"tag_name":"1.2.10","draft":false,"prerelease":false},
            {"tag_name":"4.0","draft":true,"prerelease":false},
            {"tag_name":"5.0","draft":false,"prerelease":true}
        ]""")
        assertEquals(listOf("1.2.10", "v1.2.9"), rows.map { it.tag })
        assertNull(versionParts("1.2.3-beta"))
        assertEquals(-1, compareRelease("release-1.2.0", "1.2.1"))
        assertEquals(0, compareRelease("release-1.2.1", "1.2.1"))
        assertEquals(1, compareRelease("release-1.2.10", "1.2.9"))
    }

    @Test fun wiring() {
        val a = BotBlock(id = "a", yesTargetId = "b", noTargetId = "c")
        val n = BotBlock(id = "n")
        val nodes = listOf(a, BotBlock(id = "b"), BotBlock(id = "c"))
        assertFalse(canWire(a,a))
        assertFalse(canWire(a,n.copy(statusOverride = PuzzleNodeStatus.DISABLED)))
        assertFalse(canWire(a.copy(targetBotId = "x"),n.copy(targetBotId = "y")))
        val updated = splice(nodes,"a",true,n)
        assertEquals("b",updated.first().yesTargetId)
        assertEquals("n",updated.first().noTargetId)
        assertEquals("c",updated.last().yesTargetId)
        assertNull(splice(updated,"a",false,null).first().yesTargetId)
    }

    @Test fun editor() = runDesktopComposeUiTest(900, 640) {
        val nodes = listOf(BotBlock(id="a",title="Начало",yesTargetId="b",posX=80f,posY=70f),
            BotBlock(id="b",title="Приветствие",category=BlockCategory.MESSAGE,
                command="",triggerType=TriggerType.TEXT_EXACT,messageText="Добро пожаловать!",posX=480f,posY=340f))
        setContent {
            BotConstructorTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    PuzzleFlowCanvas(blocks=nodes,botAccounts=emptyList(),selectedBlockIds=setOf("a"),
                        activeSimBlockIds=emptySet(),validationErrors=emptyMap(),cameraCtrl=remember { CameraController() },
                        isMultiSelectMode=false,isRu=true,onSelectBlocks={},onUpdateBlocks={_,_->},
                        onDuplicateBlock={},onDeleteBlock={})
                }
            }
        }
        waitForIdle()
        capture("editor")
    }

    @Test fun dragKeepsDropUntilParentPublishes() = runDesktopComposeUiTest(900, 640) {
        val original = listOf(BotBlock(id="drag", title="Перенос", posX=80f, posY=70f))
        var shown by mutableStateOf(original)
        var pending: List<BotBlock>? = null
        setContent {
            BotConstructorTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    PuzzleFlowCanvas(blocks=shown, botAccounts=emptyList(), selectedBlockIds=setOf("drag"),
                        activeSimBlockIds=emptySet(), validationErrors=emptyMap(),
                        cameraCtrl=remember { CameraController(initialX=1f) },
                        isMultiSelectMode=false, isRu=true, onSelectBlocks={},
                        onUpdateBlocks={ nodes, _ -> pending = nodes }, onDuplicateBlock={}, onDeleteBlock={})
                }
            }
        }
        fun left() = onNodeWithText("Перенос", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val before = left()
        onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(180f, 140f), androidx.compose.ui.geometry.Offset(350f, 218f), 400)
        }
        waitForIdle()
        val dropped = left()
        val committed = assertNotNull(pending)
        assertTrue(dropped > before + 50f)
        runOnIdle { shown = committed }
        waitForIdle()
        assertEquals(dropped, left(), 1f)
        runOnIdle { shown = original }
        waitForIdle()
        assertEquals(before, left(), 1f)
    }

    @Test fun fullSimulator() = runDesktopComposeUiTest(540, 960) {
        val project = BotProject.createDefault("Поддержка")
        setContent {
            BotConstructorTheme(darkTheme = true) {
                InteractiveSandboxDialog(project, true, {}, null, onDismiss = {})
            }
        }
        waitForIdle()
        val bounds = onNodeWithTag("simulator-screen").fetchSemanticsNode().boundsInRoot
        assertEquals(540f, bounds.width)
        assertEquals(960f, bounds.height)
        onNodeWithContentDescription("Свернуть чат").assertDoesNotExist()
        capture("simulator")
    }

    @Test fun runtimeAndThinking() = runDesktopComposeUiTest(390, 198) {
        var state by mutableIntStateOf(0)
        var clicks = 0
        setContent {
            BotConstructorTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(androidx.compose.ui.unit.Dp(18f)),
                        verticalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.Dp(16f))) {
                        com.bot.telegram.constructor.ui.components.controls.BotRunButton(
                            state == 2, { clicks++ }, "Run", starting = state == 1)
                        if (state == 1) com.bot.telegram.constructor.ui.studio.assistant.ChatProgressCard(true, {})
                    }
                }
            }
        }
        mainClock.autoAdvance = false
        repeat(64) {
            state = when { it < 5 -> 0; it < 53 -> 1; else -> 2 }
            mainClock.advanceTimeBy(32)
            if (it == 20) onNodeWithContentDescription("Run").assertIsNotEnabled()
            capture("power/$it")
        }
        onNodeWithText("Обдумываю ответ").assertDoesNotExist()
        onNodeWithContentDescription("Run").assertIsEnabled().performClick()
        assertEquals(1, clicks)
    }

    @Test fun transparentStatusIcon() = runDesktopComposeUiTest(48, 48) {
        setContent {
            androidx.compose.foundation.Image(
                androidx.compose.ui.graphics.vector.rememberVectorPainter(
                    com.bot.telegram.constructor.ui.components.ConstructorMark),
                null, Modifier.fillMaxSize()
            )
        }
        waitForIdle()
        val pixels = onRoot().captureToImage().toAwtImage()
        assertEquals(0, pixels.getRGB(0, 0) ushr 24)
        assertEquals(0, pixels.getRGB(24, 16) ushr 24)
        assertEquals(255, pixels.getRGB(24, 30) ushr 24)
        capture("status-mark")
    }

    @Test fun communityIcons() = runDesktopComposeUiTest(460, 310) {
        var dark by mutableStateOf(false)
        setContent {
            BotConstructorTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(androidx.compose.ui.unit.Dp(16f))) {
                        for ((title, icon) in listOf("Канал в Telegram" to CommunityIcons.Telegram,
                            "Constructor на GitHub" to CommunityIcons.GitHub)) {
                            ListItem(headlineContent = { Text(title) }, leadingContent = {
                                Icon(icon, null, Modifier.size(androidx.compose.ui.unit.Dp(20f)))
                            })
                        }
                        Row {
                            Icon(CommunityIcons.Telegram, null, Modifier.size(androidx.compose.ui.unit.Dp(112f)))
                            Icon(CommunityIcons.GitHub, null, Modifier.size(androidx.compose.ui.unit.Dp(112f)))
                        }
                    }
                }
            }
        }
        waitForIdle()
        capture("icons-light")
        runOnIdle { dark = true }
        waitForIdle()
        capture("icons-dark")
    }

    @Test fun wallpaperReplacement() = runDesktopComposeUiTest(460, 300) {
        fun sample(name: String, argb: Int): String {
            val image = java.awt.image.BufferedImage(120, 80, java.awt.image.BufferedImage.TYPE_INT_RGB)
            for (x in 0 until 120) for (y in 0 until 80) {
                image.setRGB(x, y, when { x < 20 -> 0; x > 99 -> 0xffffff; else -> argb })
            }
            val path = File("build/reports/wallpapers/$name.png")
            path.parentFile.mkdirs()
            ImageIO.write(image, "png", path)
            return path.absolutePath
        }
        val teal = sample("teal", 0x008577)
        val coral = sample("coral", 0xdc485e)
        var selected by mutableStateOf(teal)
        var loaded by mutableStateOf("")
        var primary = androidx.compose.ui.graphics.Color.Unspecified
        setContent {
            val appearance = AppAppearanceState(backgroundMode = AppBackgroundMode.CUSTOM_PHOTO,
                customPhotoPath = selected, photoDimmer = .15f)
            BotConstructorTheme(darkTheme = false, appearanceState = appearance, reduceMotion = false) {
                val path = LocalWallpaper.current?.path
                val color = MaterialTheme.colorScheme.primary
                SideEffect { primary = color; loaded = path.orEmpty() }
                com.bot.telegram.constructor.ui.appearance.BackgroundCustomizerLayer(appearance = appearance) {
                    Column(Modifier.fillMaxSize().padding(androidx.compose.ui.unit.Dp(20f)),
                        verticalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.Dp(18f))) {
                        Text("Constructor", style = MaterialTheme.typography.headlineMedium)
                        Text("Мои проекты", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button({}) { Text("Новый бот") }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { loaded == teal }
        // The image loads on IO before the 380 ms palette animation completes.
        mainClock.advanceTimeBy(500)
        val first = runOnIdle { primary }
        capture("wallpaper-teal")
        runOnIdle { selected = coral }
        waitUntil(timeoutMillis = 5000) { loaded == coral }
        mainClock.advanceTimeBy(500)
        assertNotEquals(first, runOnIdle { primary })
        capture("wallpaper-coral")
    }

    @Test fun photoContrast() {
        for (dark in listOf(false, true)) for (seed in listOf(0xff673ab7, 0xff00897b, 0xffffb000)) {
            val scheme = MaterialYouColorEngine.fromSeed(androidx.compose.ui.graphics.Color(seed.toInt()), dark)
            val veil = photoVeil(scheme, .15f)
            for (bg in listOf(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color.Black)) {
                val surface = veil.compositeOver(bg)
                assertTrue(textContrast(surface, scheme.onSurface) >= 4.5f)
                assertTrue(textContrast(surface, scheme.onSurfaceVariant) >= 4.5f)
            }
        }
    }

    @Test fun loading() = runDesktopComposeUiTest(390, 180) {
        setContent {
            BotConstructorTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(androidx.compose.ui.unit.Dp(22f))) {
                        Working("Анализ файлов")
                        FileSkeleton()
                    }
                }
            }
        }
        mainClock.autoAdvance = false
        repeat(40) {
            mainClock.advanceTimeBy(32)
            capture("loading/$it")
        }
    }
}
