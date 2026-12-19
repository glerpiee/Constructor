package com.bot.telegram.constructor

import com.bot.telegram.constructor.editing.PatchOrigin
import com.bot.telegram.constructor.editing.SafeEditingEngine
import com.bot.telegram.constructor.intelligence.ProjectIntelligenceEngine
import com.bot.telegram.constructor.upm.UpmRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SafeEditingStageCTest {

    @Test
    fun testFunctionMethodAddDeleteAndPreserveCommentsUnicodeFormatting() {
        val tmp = Files.createTempDirectory("safe_edit_1").toFile()
        try {
            val untouched = File(tmp, "untouched.py").apply { writeText("CONST = 42\n") }
            val untouchedSha = UpmRepository.computeSha256(untouched.readBytes())

            val mainFile = File(tmp, "app.py")
            mainFile.writeText(
                """
                # Заголовок с комментарием и Unicode 🚀
                def keep_top():
                    # Внутренний комментарий
                    if True:
                        return "сохранить"

                class Service:
                    def greet(self, name: str) -> str:
                        return f"Привет, {name}"

                def target_fn(x):
                    return x + 1
                """.trimIndent() + "\n"
            )

            val engine = ProjectIntelligenceEngine()
            var upm = engine.analyzeDirectory(tmp, projectId = "se1")

            // 1. Edit single function (target_fn)
            val targetSym = SafeEditingEngine.findFunctionsAndMethods(upm, "app.py").first { it.name == "target_fn" }
            val p1 = SafeEditingEngine.buildReplaceSymbolPatch(
                tmp, targetSym, "def target_fn(x):\n    return x * 10", PatchOrigin.USER_CODE
            ).getOrThrow()
            val prev1 = SafeEditingEngine.previewPatch(tmp, p1, upm)
            assertTrue(prev1.canApply)
            assertTrue(prev1.unifiedDiff.contains("-    return x + 1"))
            assertTrue(prev1.unifiedDiff.contains("+    return x * 10"))
            val res1 = SafeEditingEngine.applyPatch(tmp, p1, upm, confirmedByUser = true)
            assertTrue(res1.applied)
            upm = res1.updatedUpm!!

            val textAfter1 = mainFile.readText()
            assertTrue(textAfter1.contains("# Заголовок с комментарием и Unicode 🚀"))
            assertTrue(textAfter1.contains("return \"сохранить\""))

            // 2. Edit class method (Service.greet)
            val greetSym = SafeEditingEngine.findFunctionsAndMethods(upm, "app.py").first { it.name == "greet" }
            val p2 = SafeEditingEngine.buildUpdateFunctionBodyPatch(
                tmp, greetSym, "return f\"Здравствуйте, {name}!\"", PatchOrigin.USER_CODE
            ).getOrThrow()
            val res2 = SafeEditingEngine.applyPatch(tmp, p2, upm, confirmedByUser = true)
            assertTrue(res2.applied)
            upm = res2.updatedUpm!!
            assertTrue(mainFile.readText().contains("Здравствуйте"))

            // 3. Add function
            val p3 = SafeEditingEngine.buildAddFunctionOrMethodPatch(
                tmp, "app.py", "def added_fn():\n    return 99"
            ).getOrThrow()
            val res3 = SafeEditingEngine.applyPatch(tmp, p3, upm, confirmedByUser = true)
            assertTrue(res3.applied)
            upm = res3.updatedUpm!!
            assertTrue(SafeEditingEngine.findFunctionsAndMethods(upm, "app.py").any { it.name == "added_fn" })

            // 4. Delete function (added_fn)
            val addedSym = SafeEditingEngine.findFunctionsAndMethods(upm, "app.py").first { it.name == "added_fn" }
            val p4 = SafeEditingEngine.buildDeleteSymbolPatch(tmp, addedSym).getOrThrow()
            val res4 = SafeEditingEngine.applyPatch(tmp, p4, upm, confirmedByUser = true)
            assertTrue(res4.applied)
            assertFalse(mainFile.readText().contains("def added_fn"))

            // 5. Sequential Rollback (undo p4 -> p3 -> p2 -> p1)
            assertTrue(SafeEditingEngine.rollbackLast(tmp))
            assertTrue(mainFile.readText().contains("def added_fn"))
            assertTrue(SafeEditingEngine.rollbackLast(tmp))
            assertFalse(mainFile.readText().contains("def added_fn"))

            // 6. Untouched file SHA-256 unchanged
            assertEquals(untouchedSha, UpmRepository.computeSha256(untouched.readBytes()))
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testConflictDetectionSyntaxGuardRenameAndNonPythonRestriction() {
        val tmp = Files.createTempDirectory("safe_edit_2").toFile()
        try {
            val f = File(tmp, "mod.py")
            f.writeText("def calc(a):\n    return a + 1\n\ndef caller():\n    return calc(5)\n")
            val md = File(tmp, "README.md").apply { writeText("# Docs\n") }

            val engine = ProjectIntelligenceEngine()
            val upm = engine.analyzeDirectory(tmp, projectId = "se2")
            val calcSym = SafeEditingEngine.findFunctionsAndMethods(upm, "mod.py").first { it.name == "calc" }

            // 1. Rename symbol patches
            val renamePatches = SafeEditingEngine.buildRenameSymbolPatches(tmp, upm, calcSym, "compute").getOrThrow()
            assertEquals(2, renamePatches.size)

            // 2. Broken syntax rejected before writing
            val badPatch = SafeEditingEngine.buildReplaceSymbolPatch(tmp, calcSym, "def calc(a:\n    return").getOrThrow()
            val badRes = SafeEditingEngine.applyPatch(tmp, badPatch, upm, confirmedByUser = true)
            assertFalse(badRes.applied)
            assertFalse(badRes.syntaxValid)
            assertTrue(f.readText().contains("return a + 1"))

            // 3. Conflict detection when file changes externally
            val validPatch = SafeEditingEngine.buildReplaceSymbolPatch(tmp, calcSym, "def calc(a):\n    return a + 2").getOrThrow()
            f.writeText("def calc(a):\n    return a + 999\n\ndef caller():\n    return calc(5)\n")
            val conflictPrev = SafeEditingEngine.previewPatch(tmp, validPatch, upm)
            assertTrue(conflictPrev.conflictDetected)
            assertFalse(conflictPrev.canApply)

            // 4. Non-Python structural edit blocked
            val mdRes = SafeEditingEngine.previewPatch(
                tmp,
                com.bot.telegram.constructor.editing.CodePatch(
                    targetFile = "README.md",
                    originalRange = com.bot.telegram.constructor.editing.LineRange(1, 1),
                    modifiedRange = com.bot.telegram.constructor.editing.LineRange(1, 1),
                    originalSnippet = "# Docs",
                    replacementSnippet = "# Changed",
                    reason = "test"
                )
            )
            assertFalse(mdRes.canApply)
            assertTrue(mdRes.syntaxErrors.first().contains("Неподдерживаемый"))
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testSafeEditOnCopiedQuBotPreservesOtherFilesSha256() {
        val quBot = File(System.getenv("CONSTRUCTOR_QUBOT") ?: "src/test/fixtures/qu_bot")
        org.junit.Assume.assumeTrue(quBot.isDirectory)
        val tmp = Files.createTempDirectory("safe_edit_qubot").toFile()
        try {
            listOf("run.py", "states.py").forEach { name ->
                File(quBot, name).copyTo(File(tmp, name), overwrite = true)
            }
            File(quBot, "bot_bridger/telegram/fsm.py").copyTo(File(tmp, "fsm.py"), overwrite = true)
            val runShaBefore = UpmRepository.computeSha256(File(tmp, "run.py").readBytes())
            val statesShaBefore = UpmRepository.computeSha256(File(tmp, "states.py").readBytes())

            val engine = ProjectIntelligenceEngine()
            val upm = engine.analyzeDirectory(tmp, projectId = "qu_copy")
            val fn = SafeEditingEngine.findFunctionsAndMethods(upm, "fsm.py").first { it.name == "get_context" }
            val patch = SafeEditingEngine.buildUpdateFunctionParamsPatch(
                tmp, fn, "bot: Bot, dp: Dispatcher, chat_id: int, user_id: int | None = None"
            ).getOrThrow()
            val res = SafeEditingEngine.applyPatch(tmp, patch, upm, confirmedByUser = true)
            assertTrue(res.applied)
            assertEquals(runShaBefore, UpmRepository.computeSha256(File(tmp, "run.py").readBytes()))
            assertEquals(statesShaBefore, UpmRepository.computeSha256(File(tmp, "states.py").readBytes()))
        } finally {
            tmp.deleteRecursively()
        }
    }
}
