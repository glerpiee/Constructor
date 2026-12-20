package com.bot.telegram.constructor.ui

import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.importer.DesktopDirectory
import com.bot.telegram.constructor.importer.readProject
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.ui.studio.assistant.*
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*

class ProjectWorkspaceTest {
    @Test fun directoryAndZipPreserveTheSameSourcesAndBinaryData() = runBlocking {
        val work = Files.createTempDirectory("constructor-project").toFile()
        try {
            val folder = File(work, "Example").apply { mkdir() }
            val zip = File(work, "Example.ZIP")
            val entries = mapOf(
                "main.py" to "from helper import welcome\nprint(welcome())\n".toByteArray(),
                "helper.py" to "def welcome(): return 'Привет'\n".toByteArray(),
                "media/icon.png" to byteArrayOf(0, 1, 2, 3),
                "build/excluded.txt" to "ignored".toByteArray(),
                ".venv/excluded.py" to "ignored".toByteArray(),
            )
            ZipOutputStream(zip.outputStream()).use { archive ->
                for ((path, bytes) in entries) {
                    File(folder, path).apply { parentFile.mkdirs(); writeBytes(bytes) }
                    archive.putNextEntry(ZipEntry("Example/$path"))
                    archive.write(bytes)
                    archive.closeEntry()
                }
            }
            val project = readProject(DesktopDirectory(folder))
            val packed = readProject(DesktopDirectory(zip))
            assertEquals(project.customFiles, packed.customFiles)
            assertTrue(project.hasCustomCode && project.isImported)
            assertEquals(1, project.resolvedBotAccounts().size)
            assertEquals("data:base64,AAECAw==", project.customFiles["media/icon.png"])
            assertEquals(entries.getValue("helper.py").decodeToString(), project.customFiles["helper.py"])
            assertTrue(project.customFiles.keys.none { "excluded" in it })
            assertEquals(project.customFiles, CodeGenerator.getSourceFiles(project))
        } finally {
            work.deleteRecursively()
        }
    }

    @Test fun ordinaryBlocksNeverEnableBridgeFromTheirText() {
        val ordinary = BotBlock(title = "Стоимость моста • Bridge", command = "price",
            category = BlockCategory.MESSAGE, callbackDataTrigger = "bridge_price", messageText = "100")
        for (template in listOf("python_basic", "aiogram")) {
            val project = BotProject(name = "Price", templateId = template, blocks = listOf(ordinary))
            val files = CodeGenerator.getAllProjectFiles(project)
            assertEquals(1, project.resolvedBotAccounts().size)
            for (marker in listOf("BOT2_TOKEN", "BRIDGE_TARGET_CHAT_ID", "bridge_bots", "relay_bot")) {
                assertFalse(files.values.any { marker in it }, "$template included $marker")
            }
            captureSources(template, "plain", files)
            for (flagged in listOf(ordinary.copy(isBridge = true), ordinary.copy(actionKind = BlockActionKind.BRIDGE_SEND))) {
                val connected = project.copy(blocks = listOf(flagged))
                assertEquals(2, connected.resolvedBotAccounts().size)
                val connectedFiles = CodeGenerator.getAllProjectFiles(connected)
                assertContains(connectedFiles.getValue(".env"), "BOT2_TOKEN=")
                assertTrue(connectedFiles.filterKeys { it.endsWith(".py") }.values.any { "BRIDGE_TARGET_CHAT_ID" in it })
                captureSources(template, "bridge", connectedFiles)
            }
            assertEquals(files, CodeGenerator.getAllProjectFiles(project))
        }
    }

    private fun captureSources(template: String, name: String, files: Map<String, String>) {
        files.filterKeys { it.endsWith(".py") }.forEach { (path, content) ->
            File("build/reports/sources/$template/$name/$path").apply { parentFile.mkdirs(); writeText(content) }
        }
    }

    private object InMemoryStore : AssistantStorage {
        override fun load() = AssistantLibrary()
        override fun save(library: AssistantLibrary) = Unit
        override fun backup(project: BotProject) = Unit
        override fun previous(id: String): BotProject? = null
        override fun clearUndo(id: String) = Unit
    }

    @Test fun attachmentLimitIsAtomicAndAProjectStaysBoundToItsEditor() = runBlocking {
        val controller = AssistantController(this, InMemoryStore, desktop = true)
        controller.load()
        val project = BotProject.createDefault("Atlas")
        controller.openEditor(project, AssistantTask.ASK)
        controller.draft = "Черновик"
        controller.selectReasoning(Reasoning.HIGH)
        controller.saveProfile(ModelProfile(model = "offline"), "", "", false)
        val batch = List(20) { ChatAttachment("part$it.txt", "text/plain", byteArrayOf(65)) }
        controller.attach { batch }
        withTimeout(5000) { while (controller.busy) yield() }
        assertEquals(batch, controller.files)
        controller.attach { listOf(ChatAttachment("extra.txt", "text/plain", byteArrayOf(66))) }
        withTimeout(5000) { while (controller.busy) yield() }
        assertEquals(ChatFiles.limitMessage, controller.notice)
        assertEquals(batch, controller.files)
        assertEquals(Reasoning.HIGH, controller.chat.reasoning)
        assertEquals(project.id, controller.chat.projectId)
        controller.closeEditor()
        assertFalse(controller.editorPanel)
        assertEquals("Черновик", controller.draft)
    }

    @Test fun nativeChatUsesSingleLocalPost() = runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val requests = java.util.concurrent.ConcurrentLinkedQueue<String>()
        server.createContext("/v1/chat/completions") { exchange ->
            requests.add(exchange.requestMethod + " " + exchange.requestBody.bufferedReader().readText())
            val data = """{"choices":[{"message":{"content":"Local reply"}}]}""".toByteArray()
            exchange.sendResponseHeaders(200, data.size.toLong())
            exchange.responseBody.use { it.write(data) }
        }
        server.start()
        try {
            val ai = AssistantController(this, InMemoryStore, true)
            ai.load()
            ai.saveProfile(ModelProfile(baseUrl = "http://127.0.0.1:${server.address.port}/v1", model = "test"), "", "", false)
            ai.draft = "Test request"
            ai.send(null, false)
            ai.send(null, false)
            withTimeout(5000) { while (ai.sending) delay(5) }
            assertTrue(requests.single().startsWith("POST "))
            assertEquals("Local reply", ai.chat.turns.last().text)
        } finally { server.stop(0) }
    }

    @Test fun timeoutAndExplicitRetryCreateOnePair() = runBlocking {
        val firstRequest = CompletableDeferred<Unit>()
        val failFirst = CompletableDeferred<Unit>()
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val inputs = java.util.concurrent.CopyOnWriteArrayList<ModelInput>()
        val ai = AssistantController(this, InMemoryStore, true) { _, _, input ->
            inputs += input
            val call = calls.incrementAndGet()
            if (call == 1) {
                firstRequest.complete(Unit)
                failFirst.await()
                throw ModelTimeout(Exception())
            }
            "OK"
        }
        ai.load()
        ai.saveProfile(ModelProfile(model = "offline"), "", "", false)
        ai.draft = "Test"
        ai.send(null, false)
        // The second tap must happen during the request, before the timeout restores the draft.
        withTimeout(5000) { firstRequest.await() }
        ai.send(null, false)
        failFirst.complete(Unit)
        suspend fun idle() = withTimeout(5000) { while (ai.sending) yield() }
        idle()
        assertEquals(1, calls.get())
        assertTrue(inputs.all { it.history.isEmpty() })
        assertEquals("Test", ai.draft)
        assertTrue(ai.chat.turns.isEmpty())
        ai.send(null, false)
        idle()
        assertEquals(listOf("Test", "OK"), ai.chat.turns.map { it.text })
        ai.toggleContext()
        ai.draft = "Test"
        ai.send(null, false)
        idle()
        assertEquals(3, calls.get())
        assertTrue(inputs.all { it.history.isEmpty() })
        assertEquals(4, ai.chat.turns.size)
    }

    @Test fun repeatedIdsDoNotDuplicateHistory() = runBlocking {
        val turn = ChatMessage(true, "Same")
        val item = Conversation(turns = listOf(turn, turn, ChatMessage(true, "Same")))
        val store = object : AssistantStorage by InMemoryStore {
            override fun load() = AssistantLibrary(current = item.id, conversations = listOf(item, item))
        }
        val ai = AssistantController(this, store, true)
        ai.load()
        assertEquals(1, ai.library.conversations.size)
        assertEquals(2, ai.chat.turns.size)
    }

    @Test fun dragAlignsToGridAcrossZero() {
        val start = androidx.compose.ui.geometry.Offset(80f, 80f)
        val delta = com.bot.telegram.constructor.ui.studio.gridDelta(start, androidx.compose.ui.geometry.Offset(-108f, 18f), 26f)
        assertEquals(androidx.compose.ui.geometry.Offset(-26f, 104f), start + delta)
    }

    @Test fun coffeeBotPluginImportsAndActivatesCleanly() {
        val file = File(System.getenv("CONSTRUCTOR_COFFEE") ?: "src/desktopTest/fixtures/coffee_loyalty_club.botplugin")
        org.junit.Assume.assumeTrue(file.isFile)
        val plugin = com.bot.telegram.constructor.plugins.BotPluginPackager.importPluginFromBytes(file.readBytes()).getOrThrow()
        assertEquals("Кофейня и Бонусы (Coffee Loyalty)", plugin.name)
        assertEquals(5, plugin.blockTemplates.size)
        val distinct = com.bot.telegram.constructor.plugins.BotPluginEngine.distinctCatalog(listOf(plugin))
        assertEquals(1, distinct.size)
        val activeBlocks = com.bot.telegram.constructor.plugins.BotPluginEngine.getActivePluginBlocks(distinct)
        assertEquals(5, activeBlocks.size)
        assertTrue(activeBlocks.all { it.title.isNotBlank() })
        val startBlock = BotBlock(title = "Старт", command = "start", category = BlockCategory.TRIGGER, triggerType = TriggerType.COMMAND, messageText = "Привет!")
        val project = BotProject.createDefault("CoffeeTest").copy(blocks = listOf(startBlock) + activeBlocks)
        val generated = CodeGenerator.getAllProjectFiles(project)
        assertTrue(generated.containsKey("main.py"))
        val report = com.bot.telegram.constructor.validator.ProjectValidator.validate(project, true)
        assertTrue(report.isExportReady, "Expected export-ready coffee plugin, issues: ${report.issues}")
    }
}
