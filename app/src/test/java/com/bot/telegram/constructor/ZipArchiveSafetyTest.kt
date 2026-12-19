package com.bot.telegram.constructor

import com.bot.telegram.constructor.util.ZipArchive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveSafetyTest {

    private fun tempDir(): File = Files.createTempDirectory("zip-test").toFile()

    private fun buildZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            entries.forEach { (name, data) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    @Test
    fun `rejects zip slip with dot segments`() {
        val root = tempDir()
        val zip = buildZip("../escape.txt" to "bad".toByteArray())
        val failed = runCatching {
            ZipArchive.extractSafely(zip.inputStream(), root)
        }.isFailure
        assertTrue("Ожидался отказ на zip-slip", failed)
        assertFalse(File(root.parentFile, "escape.txt").exists())
    }

    @Test
    fun `rejects nested dot segments`() {
        val root = tempDir()
        val zip = buildZip("media/../../escape.txt" to "bad".toByteArray())
        val failed = runCatching {
            ZipArchive.extractSafely(zip.inputStream(), root)
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun `extracts normal entries`() {
        val root = tempDir()
        val zip = buildZip(
            "project.json" to "{}".toByteArray(),
            "media/logo.png" to byteArrayOf(1, 2, 3)
        )
        val count = ZipArchive.extractSafely(zip.inputStream(), root)
        assertEquals(2, count)
        assertTrue(File(root, "project.json").isFile)
        assertTrue(File(root, "media/logo.png").isFile)
    }

    @Test
    fun `enforces entry count limit`() {
        val root = tempDir()
        val entries = (1..5).map { "f$it.txt" to "x".toByteArray() }.toTypedArray()
        val zip = buildZip(*entries)
        val failed = runCatching {
            ZipArchive.extractSafely(zip.inputStream(), root, maxEntries = 3)
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun `enforces per-entry size limit`() {
        val root = tempDir()
        val zip = buildZip("big.bin" to ByteArray(2048) { 1 })
        val failed = runCatching {
            ZipArchive.extractSafely(zip.inputStream(), root, maxEntryBytes = 1024)
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun `enforces total size limit`() {
        val root = tempDir()
        val zip = buildZip(
            "a.bin" to ByteArray(800) { 1 },
            "b.bin" to ByteArray(800) { 2 }
        )
        val failed = runCatching {
            ZipArchive.extractSafely(
                zip.inputStream(), root,
                maxEntryBytes = 4096,
                maxTotalBytes = 1000
            )
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun `safeFileName rejects traversal and reserved names`() {
        assertNull(ZipArchive.safeFileName(".."))
        assertNull(ZipArchive.safeFileName("."))
        assertNull(ZipArchive.safeFileName("   "))
        assertNull(ZipArchive.safeFileName("CON.txt"))
        assertEquals("logo.png", ZipArchive.safeFileName("media/logo.png"))
        assertEquals("logo.png", ZipArchive.safeFileName("../logo.png"))
    }

    @Test
    fun `resolveInside keeps files in root`() {
        val root = tempDir()
        val inside = ZipArchive.resolveInside(root, "a/b.txt")
        assertTrue(inside.canonicalPath.startsWith(root.canonicalPath))
        val failed = runCatching { ZipArchive.resolveInside(root, "../x.txt") }.isFailure
        assertTrue(failed)
    }
}
