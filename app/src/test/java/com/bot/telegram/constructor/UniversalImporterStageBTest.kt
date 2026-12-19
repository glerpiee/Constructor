package com.bot.telegram.constructor

import com.bot.telegram.constructor.importer.ImportSource
import com.bot.telegram.constructor.importer.UniversalImporter
import com.bot.telegram.constructor.upm.UpmRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UniversalImporterStageBTest {

    private fun createZip(zipFile: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            entries.forEach { (name, data) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
    }

    @Test
    fun testNormalZipNestedDirsNonStandardNamesAndConfirmImport() {
        val tmp = Files.createTempDirectory("imp_zip_ok").toFile()
        try {
            val zip = File(tmp, "bot_proj.zip")
            createZip(
                zip,
                mapOf(
                    "pkg/sub/модуль с пробелом.py" to "def greet():\n    return 'hi'\n".toByteArray(),
                    "main.py" to "import nonexistent_lib\nif __name__ == '__main__':\n    print(1)\n".toByteArray(),
                    "requirements.txt" to "aiogram>=3.4\n".toByteArray()
                )
            )
            val preview = UniversalImporter.analyzeForPreview(ImportSource.ZipArchive(zip)).getOrThrow()
            assertEquals(3, preview.fileCount)
            assertTrue("python" in preview.detectedLanguages)
            assertTrue("main.py" in preview.entryPoints)
            assertTrue("nonexistent_lib" in preview.missingDependencies)
            assertTrue(preview.directoryStructure.any { it.contains("модуль с пробелом.py") })

            val targetRoot = File(tmp, "imported_out")
            val selected = setOf("main.py", "requirements.txt")
            val bundle = UniversalImporter.confirmImport(preview, targetProjectsRoot = targetRoot, selectedRelativePaths = selected).getOrThrow()

            assertTrue(bundle.upmSnapshotFile.exists())
            assertTrue(bundle.manifestFile.exists())
            assertTrue(File(bundle.workspaceDir, "main.py").exists())
            assertFalse(File(bundle.workspaceDir, "pkg/sub/модуль с пробелом.py").exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testCorruptedZipAndOversizedZipAndZipSlip() {
        val tmp = Files.createTempDirectory("imp_zip_sec").toFile()
        try {
            // 1. Corrupted / non-zip bytes
            val badZip = File(tmp, "corrupt.zip").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val badRes = UniversalImporter.analyzeForPreview(ImportSource.ZipArchive(badZip)).getOrThrow()
            assertTrue(badRes.potentialIssues.any { "пустой" in it.lowercase() || "повреждён" in it.lowercase() })

            // 2. Oversized archive limit
            val bigZip = File(tmp, "big.zip")
            createZip(bigZip, mapOf("data.txt" to ByteArray(2048) { 'A'.code.toByte() }))
            val bigRes = UniversalImporter.analyzeForPreview(ImportSource.ZipArchive(bigZip), maxZipTotalBytes = 512L)
            assertTrue(bigRes.isFailure)
            assertTrue(bigRes.exceptionOrNull()?.message?.contains("лимит") == true)

            // 3. ZIP Slip attack
            val slipZip = File(tmp, "slip.zip")
            createZip(slipZip, mapOf("../../evil.txt" to "pwned".toByteArray()))
            val slipRes = UniversalImporter.analyzeForPreview(ImportSource.ZipArchive(slipZip))
            assertTrue(slipRes.isFailure)
            assertTrue(slipRes.exceptionOrNull()?.message?.contains("ZIP Slip") == true)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testSymlinkProtectionAndNonPythonProjectAndSecretScan() {
        val tmp = Files.createTempDirectory("imp_sym_nonpy").toFile()
        try {
            val outside = File(tmp, "secret_outside.txt").apply { writeText("TOP_SECRET") }
            val projDir = File(tmp, "js_proj").apply { mkdirs() }
            File(projDir, "index.js").writeText("console.log('hello');\n")
            File(projDir, ".env").writeText("BOT_TOKEN=123456789:ABCDEFGHIJKLMNOPQRSTUVWXYZ123456789\n")
            runCatching {
                Files.createSymbolicLink(File(projDir, "escape_link.txt").toPath(), outside.toPath())
            }

            val preview = UniversalImporter.analyzeForPreview(ImportSource.LocalDirectory(projDir)).getOrThrow()
            assertFalse("python" in preview.detectedLanguages)
            assertTrue(preview.detectedSecrets.isNotEmpty())
            assertTrue(preview.detectedSecrets.first().maskedValue.contains("****"))
            assertFalse(preview.directoryStructure.contains("escape_link.txt"))
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testGitRepositoryImportWithoutModifyingOriginal() {
        val tmp = Files.createTempDirectory("imp_git").toFile()
        try {
            val repoDir = File(tmp, "orig_repo").apply { mkdirs() }
            File(repoDir, "bot.py").writeText("def start():\n    return 'ok'\n")

            val initOk = ProcessBuilder("git", "init").directory(repoDir).start().waitFor()
            if (initOk != 0) return
            ProcessBuilder("git", "config", "user.email", "test@example.com").directory(repoDir).start().waitFor()
            ProcessBuilder("git", "config", "user.name", "Test").directory(repoDir).start().waitFor()
            ProcessBuilder("git", "add", ".").directory(repoDir).start().waitFor()
            ProcessBuilder("git", "commit", "-m", "init").directory(repoDir).start().waitFor()

            val beforeSha = UpmRepository.computeSha256(File(repoDir, "bot.py").readBytes())
            val preview = UniversalImporter.analyzeForPreview(ImportSource.GitRepository(repoDir.absolutePath)).getOrThrow()
            assertTrue("bot.py" in preview.directoryStructure)
            val afterSha = UpmRepository.computeSha256(File(repoDir, "bot.py").readBytes())
            assertEquals(beforeSha, afterSha)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun testImportRealQuBotPreservesOriginals() {
        val quBot = File(System.getenv("CONSTRUCTOR_QUBOT") ?: "src/test/fixtures/qu_bot")
        org.junit.Assume.assumeTrue(quBot.isDirectory)
        val beforeRunSha = UpmRepository.computeSha256(File(quBot, "run.py").readBytes())
        val preview = UniversalImporter.analyzeForPreview(ImportSource.LocalDirectory(quBot)).getOrThrow()
        assertTrue("python" in preview.detectedLanguages)
        assertTrue(preview.functionsCount > 10)
        assertEquals(beforeRunSha, UpmRepository.computeSha256(File(quBot, "run.py").readBytes()))
    }
}
