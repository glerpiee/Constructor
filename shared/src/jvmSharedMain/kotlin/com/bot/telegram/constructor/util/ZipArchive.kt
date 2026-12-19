package com.bot.telegram.constructor.util

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Единый безопасный распаковщик ZIP: защита от ZIP Slip и от распаковочных бомб.
 *
 * Все места импорта архивов обязаны ходить сюда, а не читать ZipInputStream напрямую.
 */
object ZipArchive {

    const val DEFAULT_MAX_ENTRIES = 5000
    const val DEFAULT_MAX_ENTRY_BYTES = 10L * 1024L * 1024L
    const val DEFAULT_MAX_TOTAL_BYTES = 256L * 1024L * 1024L

    /**
     * Распаковывает архив в [targetDir].
     *
     * - Каждый путь проверяется по каноническому корню (ZIP Slip).
     * - Ограничивается число записей, размер каждой и суммарный.
     * - Список нарушений пишется в [issues] и прерывает распаковку исключением.
     *
     * @return число записанных файлов.
     */
    fun extractSafely(
        zipFile: File,
        targetDir: File,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxEntryBytes: Long = DEFAULT_MAX_ENTRY_BYTES,
        maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
        issues: MutableList<String>? = null
    ): Int = extractSafely(
        stream = FileInputStream(zipFile),
        targetDir = targetDir,
        maxEntries = maxEntries,
        maxEntryBytes = maxEntryBytes,
        maxTotalBytes = maxTotalBytes,
        issues = issues
    )

    fun extractSafely(
        stream: InputStream,
        targetDir: File,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxEntryBytes: Long = DEFAULT_MAX_ENTRY_BYTES,
        maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
        issues: MutableList<String>? = null,
        entryFilter: (String) -> Boolean = { true },
        maxPreviewBytes: Int = 0,
        onPreview: (String, ByteArray) -> Unit = { _, _ -> }
    ): Int {
        val dstRoot = targetDir.canonicalFile
        if (!dstRoot.exists() && !dstRoot.mkdirs()) {
            error("Не удалось создать каталог распаковки: ${dstRoot.absolutePath}")
        }

        var entryCount = 0
        var written = 0
        var totalBytes = 0L
        val buffer = ByteArray(65536)

        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) {
                    error("Превышен лимит файлов в архиве ($maxEntries).")
                }

                val entryName = normalizeEntryName(entry.name)
                val outFile = resolveInside(dstRoot, entryName)

                if (!entryFilter(entryName)) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    var entryBytes = 0L
                    val preview = if (maxPreviewBytes > 0) {
                        java.io.ByteArrayOutputStream(minOf(maxPreviewBytes, 64 * 1024))
                    } else {
                        null
                    }

                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > maxEntryBytes) {
                                error("Файл '$entryName' превышает лимит размера ($maxEntryBytes байт).")
                            }
                            if (totalBytes > maxTotalBytes) {
                                error("Суммарный размер распаковки превышает лимит ($maxTotalBytes байт).")
                            }
                            fos.write(buffer, 0, read)
                            if (preview != null && preview.size() < maxPreviewBytes) {
                                val room = maxPreviewBytes - preview.size()
                                preview.write(buffer, 0, minOf(read, room))
                            }
                        }
                    }
                    if (preview != null) {
                        onPreview(entryName, preview.toByteArray())
                    }
                    written++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (entryCount == 0) {
            issues?.add("ZIP-архив пустой или поврежден.")
        }
        return written
    }

    /**
     * Проверяет имя для использования как отдельный файл внутри каталога.
     * Возвращает безопасное имя или null, если имя недопустимо.
     */
    fun safeFileName(rawName: String) = com.bot.telegram.constructor.platform.safeFileName(rawName)

    /** Резолвит путь записи внутри канонического корня либо бросает исключение. */
    fun resolveInside(root: File, relativePath: String): File {
        val canonicalRoot = root.canonicalFile
        val candidate = File(canonicalRoot, relativePath).canonicalFile
        if (candidate.path != canonicalRoot.path &&
            !candidate.path.startsWith(canonicalRoot.path + File.separator)
        ) {
            error("Обнаружена попытка ZIP Slip: '$relativePath'")
        }
        return candidate
    }

    private fun normalizeEntryName(name: String): String =
        name.replace('\\', '/').trimStart('/')
}
