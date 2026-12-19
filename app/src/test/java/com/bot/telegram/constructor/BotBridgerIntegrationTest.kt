package com.bot.telegram.constructor

import com.bot.telegram.constructor.bridger.BotBridgerDebugger
import com.bot.telegram.constructor.bridger.BotBridgerGraphCodec
import com.bot.telegram.constructor.bridger.BotBridgerNodeRegistry
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.sandbox.BotSandboxEngine
import org.junit.Assert.*
import org.junit.Test

class BotBridgerIntegrationTest {

    @Test
    fun testGraphCodecRoundtripAndDemoImport() {
        val demoJson = BotBridgerGraphCodec.demoSupportIntakeJson()
        val imported = BotBridgerGraphCodec.importGraphJsonToProject(demoJson).getOrThrow()

        assertEquals(5, imported.blocks.size)
        assertEquals("n_start", imported.blocks.first().id)
        assertTrue(imported.customFiles.containsKey("graph_definition.json"))

        val validation = BotBridgerGraphCodec.validateGraphDefinition(imported)
        assertTrue(validation.valid)

        val reExported = BotBridgerGraphCodec.exportProjectToGraphJson(imported)
        assertTrue(reExported.contains("commands.command_trigger"))
        assertTrue(reExported.contains("flow.wait_for_input"))
        assertTrue(reExported.contains("database.create_ticket"))
    }

    @Test
    fun testNodeRegistryDocCardGeneration() {
        val blk = BotBlock(
            id = "b1",
            title = "Отправить ответ",
            category = BlockCategory.MESSAGE,
            messageText = "Привет!",
            yesTargetId = "b2"
        )
        val card = BotBridgerNodeRegistry.describeBlock(blk, isRu = true)
        assertEquals("messages.send_client", card.nodeType)
        assertTrue(card.purpose.isNotBlank())
        assertTrue(card.outputs.isNotEmpty())
        assertTrue(card.example.contains("Отправить ответ"))
    }

    @Test
    fun testDebuggerTraceAndBranchingAndLoopGuard() {
        val bStart = BotBlock(
            id = "s",
            title = "Start",
            category = BlockCategory.TRIGGER,
            triggerType = TriggerType.COMMAND,
            command = "go",
            yesTargetId = "c"
        )
        val bCond = BotBlock(
            id = "c",
            title = "Check role",
            category = BlockCategory.LOGIC,
            conditionVar = "role",
            conditionOperator = "==",
            conditionExpectedValue = "vip",
            yesTargetId = "m_vip",
            noTargetId = "m_std"
        )
        val bVip = BotBlock(id = "m_vip", title = "VIP", category = BlockCategory.MESSAGE, messageText = "Welcome VIP!")
        val bStd = BotBlock(id = "m_std", title = "Std", category = BlockCategory.MESSAGE, messageText = "Hello!")
        val proj = BotProject(name = "Test", blocks = listOf(bStart, bCond, bVip, bStd))

        val trVip = BotBridgerDebugger.runTrace(proj, "/go", initialVars = mapOf("role" to "vip"))
        assertEquals("completed", trVip.status)
        assertEquals("m_vip", trVip.activeNodeId)
        assertEquals("Welcome VIP!", trVip.steps.last().outputs["sent_text"])

        // Loop protection test
        val loopA = BotBlock(id = "a", title = "A", category = BlockCategory.TRIGGER, command = "loop", yesTargetId = "b")
        val loopB = BotBlock(id = "b", title = "B", category = BlockCategory.MESSAGE, messageText = "x", yesTargetId = "a")
        val loopProj = BotProject(name = "Loop", blocks = listOf(loopA, loopB))
        val trLoop = BotBridgerDebugger.runTrace(loopProj, "/loop", maxSteps = 6)
        assertEquals("error", trLoop.status)
        assertTrue(trLoop.steps.last().error?.contains("maxSteps") == true)
    }

    @Test
    fun testSandboxEngineRecordsBridgerTrace() {
        val bStart = BotBlock(id = "s", title = "Start", category = BlockCategory.TRIGGER, command = "start", yesTargetId = "m")
        val bMsg = BotBlock(id = "m", title = "Msg", category = BlockCategory.MESSAGE, messageText = "Привет из Constructor!")
        val proj = BotProject(name = "SandboxTrace", blocks = listOf(bStart, bMsg))

        val s0 = BotSandboxEngine.createInitialSession(proj)
        val s1 = BotSandboxEngine.sendUserText(proj, s0, "/start")
        assertNotNull(s1.lastTrace)
        assertEquals("completed", s1.lastTrace?.status)
        assertEquals(2, s1.lastTrace?.steps?.size)
    }
}
