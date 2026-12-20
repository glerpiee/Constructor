package com.bot.telegram.constructor.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.ui.components.WorkspaceNavigation
import com.bot.telegram.constructor.ui.components.TerminalTabs
import com.bot.telegram.constructor.ui.components.dashboard.StudioSettings
import com.bot.telegram.constructor.ui.components.controls.BotSegmentedControl
import com.bot.telegram.constructor.ui.studio.SourceEditor
import com.bot.telegram.constructor.ui.studio.assistant.*
import com.bot.telegram.constructor.ui.theme.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class MaterialWorkspaceTest {
    private class MemoryStore : AssistantStorage {
        override fun load() = AssistantLibrary()
        override fun save(library: AssistantLibrary) = Unit
        override fun backup(project: BotProject) = Unit
        override fun previous(id: String): BotProject? = null
        override fun clearUndo(id: String) = Unit
    }

    private fun ComposeUiTest.capture(name: String) {
        val file = File("build/reports/previews/$name.png")
        file.parentFile.mkdirs()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test fun desktopChatKeepsInputAndHistoryVisible() = runDesktopComposeUiTest(1440, 920) {
        val projects = listOf(BotProject.createDefault("Доставка"), BotProject.createDefault("Поддержка"))
        setContent {
            val scope = rememberCoroutineScope()
            val controller = remember { AssistantController(scope, MemoryStore(), desktop = true) }
            LaunchedEffect(controller) { controller.load() }
            BotConstructorTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    WorkspaceNavigation(DockModuleTab.DASHBOARD, true, {}) {
                        ChatScreen(controller, projects, true, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodes(hasTestTag("chat-input") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chat-input").assertIsFocused()
        onNodeWithText("Проекты").assertIsDisplayed()
        onNodeWithText("Что будем создавать?").assertIsDisplayed()
        capture("desktop-chat")
        onNodeWithTag("choose-model").performClick()
        onNodeWithTag("model-card").assertIsDisplayed()
        onNodeWithTag("save-model").assertIsNotEnabled()
        val card = onNodeWithTag("model-card").fetchSemanticsNode().boundsInRoot
        val composer = onNodeWithTag("composer").fetchSemanticsNode().boundsInRoot
        val history = onNodeWithTag("empty-chat").fetchSemanticsNode().boundsInRoot
        assertTrue(history.height > 0 && history.bottom <= card.top && card.bottom <= composer.top)
        val name = onNodeWithTag("profile-model").fetchSemanticsNode().boundsInRoot
        val key = onNodeWithTag("profile-key").fetchSemanticsNode().boundsInRoot
        assertTrue(name.right < key.left && name.top == key.top)
        capture("desktop-connect")
        onNodeWithTag("profile-model").performTextInput("demo")
        onNodeWithTag("save-model").assertIsEnabled().performClick()
        onNodeWithTag("model-card").assertDoesNotExist()
        onNodeWithText("demo").assertIsDisplayed()
        onNodeWithTag("reasoning").performClick()
        onNodeWithText("Высокое").performClick()
        onNodeWithText("Высокое").assertIsDisplayed()
        onNodeWithContentDescription("Меню чата").performClick()
        onNodeWithContentDescription("Меню чата").assertExists()
        onNodeWithText("Модели и агенты").assertIsDisplayed()
    }

    @Test fun compactDestinationsAreIndependentAndOrdered() = runDesktopComposeUiTest(390, 790) {
        setContent {
            var active by remember { mutableStateOf(DockModuleTab.BOTS) }
            BotConstructorTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalCompactWindow provides true) {
                    WorkspaceNavigation(active, true, { active = it }) { }
                }
            }
        }
        val tabs = listOf("bots", "dashboard", "plugins", "settings")
        var last = -1f
        for (tab in tabs) {
            val node = onNodeWithTag("bar-$tab").assertIsDisplayed()
            val x = node.fetchSemanticsNode().boundsInRoot.center.x
            assertTrue(x > last)
            last = x
            node.performClick().assertIsSelected()
        }
        onNodeWithTag("nav-bots").assertDoesNotExist()
    }

    @Test fun twoChoicesKeepKeyboardFocusAndSelection() = runDesktopComposeUiTest(400, 140) {
        setContent {
            var selected by remember { mutableIntStateOf(0) }
            BotConstructorTheme {
                BotSegmentedControl(listOf("RU", "EN"), selected, { selected = it })
            }
        }
        onNodeWithText("RU").assertIsSelected().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        onNodeWithText("RU").assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        onNodeWithText("EN").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("EN").assertIsSelected().assertIsFocused()
        onNodeWithText("RU").assertIsDisplayed().assertIsNotSelected()
    }

    @Test fun fileTabsKeepEditsSeparate() = runDesktopComposeUiTest(980, 740) {
        val project = BotProject.createDefault("Notes").copy(hasCustomCode = true,
            customFiles = mapOf("main.py" to "print(1)", "notes.py" to "print(2)"))
        setContent {
            BotConstructorTheme(darkTheme = true) {
                SourceEditor(project, true, {}, {}, picker = { _, _ -> {} })
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithTag("source-main.py").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("source-main.py").performTextReplacement("print(42)")
        onNodeWithText("notes.py").performClick()
        onNodeWithTag("source-notes.py").assertTextEquals("print(2)")
        onNodeWithText("• main.py").performClick()
        onNodeWithTag("source-main.py").assertTextEquals("print(42)")
        onNodeWithContentDescription("Отменить").performClick()
        onNodeWithTag("source-main.py").assertTextEquals("print(1)")
    }

    @Test fun narrowWindowKeepsSettingsAndEditorLabelsOnOneLine() = runDesktopComposeUiTest(324, 668) {
        setContent {
            var selected by remember { mutableStateOf(DockModuleTab.SETTINGS) }
            BotConstructorTheme(darkTheme = false, textScale = 1.3f) {
                CompositionLocalProvider(LocalCompactWindow provides true) {
                    Surface(Modifier.fillMaxSize()) {
                        WorkspaceNavigation(selected, true, { selected = it }) { route ->
                            if (route == DockModuleTab.SETTINGS) {
                                StudioSettings(true, {}, {}, {}, {}, {}, {}, {}, {})
                            } else {
                                BotSegmentedControl(listOf("Чат", "Нейросеть", "Симулятор"), 0, {}, Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
        fun checkSingleLine(label: String) {
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed().performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult,
            ) { it(results) }
            assertEquals(1, results.single().lineCount, label)
            val layout = results.single()
            // Centered, non-wrapping paragraphs can report an unbounded layout box on Skia.
            // Compare the actual glyph run at the chosen scale to the measured pixel width.
            val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            assertTrue(needed <= layout.size.width + 1f && !layout.isLineEllipsized(0),
                "$label (${layout.layoutInput.style.fontSize}) needs $needed px, available ${layout.size.width} px")
        }
        for (label in listOf("Интеграции", "Общие", "Данные", "Тема", "Светлая", "Тёмная")) {
            onNodeWithText(label).assertDoesNotExist()
        }
        onNodeWithText("Оформление Material You").assertIsDisplayed()
        onNodeWithText("Модели и агенты").assertIsDisplayed()
        capture("compact-light")
        onAllNodesWithText("Создать резервную копию").assertCountEquals(1)
        onNodeWithText("Создать резервную копию").performScrollTo().assertIsDisplayed()
        onNodeWithText("Версия 1.2.1", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithTag("bar-bots").performClick()
        capture("compact-tools")
        for (label in listOf("Настройки", "Нейросеть", "Симулятор")) checkSingleLine(label)
    }

    @Test fun terminalTabsKeepActionsAvailable() = runDesktopComposeUiTest(320, 80) {
        setContent {
            var count by remember { mutableIntStateOf(1) }
            var active by remember { mutableIntStateOf(0) }
            BotConstructorTheme {
                TerminalTabs(List(count) { "Терминал ${it + 1}" }, active, true, { active = it },
                    { count++; active = count - 1 }, { count--; active = active.coerceAtMost(count - 1) })
            }
        }
        onNodeWithContentDescription("Закрыть вкладку").assertIsDisplayed().assertIsNotEnabled()
        repeat(3) { onNodeWithContentDescription("Новая вкладка").performClick() }
        onNodeWithText("Терминал 4").assertIsSelected().assertIsDisplayed()
        onNodeWithContentDescription("Закрыть вкладку").performClick()
        onNodeWithText("Терминал 3").assertIsSelected().assertIsDisplayed()
    }

    @Test fun systemColorsAndCustomSchemesPreserveTheirRoles() {
        val system = darkColorScheme()
        assertSame(system, botColorScheme(true, "dynamic", system))
        for (preset in listOf("dynamic", "blue", "pink", "purple", "teal", "green", "orange", "amber", "ruby", "graphite", "vanilla")) {
            for (dark in listOf(true, false)) {
                val palette = botColorScheme(dark, preset)
                assertNotEquals(palette.primary, palette.onPrimary)
                assertNotEquals(palette.surface, palette.onSurface)
                assertNotEquals(palette.surfaceContainerLow, palette.surfaceContainerHigh)
            }
        }
    }

    @Test fun materialYouEngineGeneratesDistinctTonalSchemesFromSeeds() {
        val seeds = listOf(0xFF6750A4L, 0xFF006A65L, 0xFF1B6EF3L, 0xFFB3261EL, 0xFF2E7D32L)
        for (seedHex in seeds) {
            val seed = androidx.compose.ui.graphics.Color(seedHex.toInt())
            for (dark in listOf(true, false)) {
                val scheme = MaterialYouColorEngine.fromSeed(seed, dark)
                assertNotEquals(scheme.primary, scheme.onPrimary)
                assertNotEquals(scheme.primaryContainer, scheme.onPrimaryContainer)
                assertNotEquals(scheme.secondaryContainer, scheme.onSecondaryContainer)
                assertNotEquals(scheme.tertiaryContainer, scheme.onTertiaryContainer)
                assertNotEquals(scheme.surfaceContainerLowest, scheme.surfaceContainerHighest)
            }
        }
        val gradSeed = MaterialYouColorEngine.seedFromGradient(0xFF0E2942L, 0xFF0A1424L)
        val fromCustom = botColorScheme(dark = true, preset = "custom", customSeed = gradSeed)
        assertNotEquals(fromCustom.primary, fromCustom.surface)
    }

    @Test fun tabletSettingsScroll() = runDesktopComposeUiTest(800, 700) {
        setContent {
            BotConstructorTheme(darkTheme = true, reduceMotion = true) {
                Surface(Modifier.fillMaxSize()) {
                    StudioSettings(false, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        onNodeWithText("Models and agents").assertIsDisplayed()
        onNodeWithText("Restore workspace").performScrollTo().assertIsDisplayed()
        capture("tablet-dark")
    }

    @Test fun desktopWideSettingsShowsAllSectionsWithoutTabs() = runDesktopComposeUiTest(1180, 820) {
        setContent {
            BotConstructorTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    StudioSettings(true, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        onNodeWithText("Оформление Material You").assertIsDisplayed()
        onNodeWithText("Модели и агенты").assertIsDisplayed()
        onNodeWithText("Создать резервную копию").assertIsDisplayed()
        capture("desktop-settings-wide")
    }
}
