package com.bot.telegram.constructor

import com.bot.telegram.constructor.intelligence.ProjectIntelligenceEngine
import com.bot.telegram.constructor.upm.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UpmStageATest {

    @Test
    fun testAnalyzeRealQuBotWithoutModifyingSources() {
        val quBotDir = File(System.getenv("CONSTRUCTOR_QUBOT") ?: "src/test/fixtures/qu_bot")
        org.junit.Assume.assumeTrue(quBotDir.isDirectory)

        val engine = ProjectIntelligenceEngine()
        val beforeHashes = engine.collectProjectFiles(quBotDir).associate {
            it.absolutePath to UpmRepository.computeSha256(it.readBytes())
        }

        val upm = engine.analyzeDirectory(quBotDir, projectId = "qu_bot_test", projectName = "qu_bot")

        assertEquals(UPM_FORMAT_VERSION, upm.schemaVersion)
        assertTrue("python" in upm.detectedLanguages)
        assertEquals("python_telegram_bot", upm.projectType)
        assertTrue("run.py" in upm.entryPoints)
        assertTrue("aiogram" in upm.dependencies)
        assertTrue(upm.symbols.any { it.kind == "class" && it.name == "BotBridgerApp" })
        assertTrue(upm.edges.any { it.kind == "reads_db" })
        assertTrue(upm.edges.any { it.kind == "calls_api" })

        // Verify original files are 100% untouched
        val afterHashes = engine.collectProjectFiles(quBotDir).associate {
            it.absolutePath to UpmRepository.computeSha256(it.readBytes())
        }
        assertEquals(beforeHashes, afterHashes)
    }

    @Test
    fun testNestedPackagesCyclesDynamicCallsMissingDepsAndSyntaxError() {
        val tmpDir = Files.createTempDirectory("upm_stage_a_test").toFile()
        try {
            File(tmpDir, "requirements.txt").writeText("aiogram>=3.4\n")
            val pkg = File(tmpDir, "pkg").apply { mkdirs() }
            File(pkg, "__init__.py").writeText("")
            File(pkg, "a.py").writeText(
                """
                from . import b
                import nonexistent_pkg

                raise RuntimeError("MUST_NOT_EXECUTE")

                class BaseService:
                    pass

                class ChildService(BaseService):
                    def run(self, obj):
                        return getattr(obj, "dynamic_attr")
                """.trimIndent()
            )
            File(pkg, "b.py").writeText(
                """
                from . import a
                def helper():
                    return 42
                """.trimIndent()
            )
            File(tmpDir, "broken.py").writeText("def oops(:\n    pass\n")

            val engine = ProjectIntelligenceEngine()
            val upm = engine.analyzeDirectory(tmpDir, projectId = "test_complex")

            assertTrue(upm.circularDependencies.isNotEmpty())
            assertTrue("nonexistent_pkg" in upm.missingDependencies)
            assertTrue(upm.unresolvedConstructs.any {
                it.name == "getattr" && it.confidence == AnalysisConfidence.DYNAMIC_UNKNOWN && it.status == AnalysisStatus.UNRESOLVED
            })
            assertTrue(upm.files.any { it.relativePath == "broken.py" && it.status == AnalysisStatus.SYNTAX_ERROR })
            assertTrue(upm.symbols.any { it.kind == "class" && it.name == "ChildService" && "BaseService" in it.bases })
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testUpmVersioningMigrationAndChangeDetection() {
        val tmpDir = Files.createTempDirectory("upm_version_test").toFile()
        try {
            val f1 = File(tmpDir, "main.py").apply { writeText("def hello():\n    return 1\n") }
            val engine = ProjectIntelligenceEngine()
            val upm1 = engine.analyzeDirectory(tmpDir, projectId = "v_test")

            val snapFile = File(tmpDir, "upm_snapshot.json")
            UpmRepository.saveSnapshot(upm1, snapFile)
            val loaded = UpmRepository.loadSnapshot(snapFile)
            assertEquals(UPM_FORMAT_VERSION, loaded.schemaVersion)
            assertEquals(upm1.symbols.size, loaded.symbols.size)

            // Migration from legacy schemaVersion=0 JSON
            val legacyJson = """{"schemaVersion":0,"projectId":"old","projectName":"Old","rootPath":"/tmp"}"""
            val migrated = UpmRepository.fromJson(legacyJson)
            assertEquals(UPM_FORMAT_VERSION, migrated.schemaVersion)

            // Detect source changes after modifying main.py and adding extra.py
            f1.writeText("def hello():\n    return 2\n")
            val f2 = File(tmpDir, "extra.py").apply { writeText("x = 1\n") }
            val diff = UpmRepository.detectSourceChanges(upm1, tmpDir, listOf(f1, f2))
            assertTrue(diff.hasChanges)
            assertEquals(listOf("extra.py"), diff.addedFiles)
            assertEquals(listOf("main.py"), diff.modifiedFiles)
            assertTrue(diff.removedFiles.isEmpty())
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
