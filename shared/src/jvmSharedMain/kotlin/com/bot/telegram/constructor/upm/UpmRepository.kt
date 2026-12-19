package com.bot.telegram.constructor.upm

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest

/**
 * Хранилище и версионирование UPM-снимков без изменения оригинальных исходников проекта.
 */
object UpmRepository {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun toJson(upm: UniversalProjectModel): String = gson.toJson(upm)

    fun saveSnapshot(upm: UniversalProjectModel, targetFile: File): File {
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(toJson(upm), Charsets.UTF_8)
        return targetFile
    }

    fun fromJson(json: String): UniversalProjectModel {
        val obj = JsonParser.parseString(json).asJsonObject
        val version = obj.get("schemaVersion")?.asInt ?: 0
        if (version < UPM_FORMAT_VERSION) {
            obj.addProperty("schemaVersion", UPM_FORMAT_VERSION)
            if (!obj.has("circularDependencies")) obj.add("circularDependencies", gson.toJsonTree(emptyList<List<String>>()))
            if (!obj.has("missingDependencies")) obj.add("missingDependencies", gson.toJsonTree(emptyList<String>()))
        }
        return gson.fromJson(obj, UniversalProjectModel::class.java)
    }

    fun loadSnapshot(file: File): UniversalProjectModel = fromJson(file.readText(Charsets.UTF_8))

    fun detectSourceChanges(
        previous: UniversalProjectModel,
        rootDir: File,
        candidateFiles: List<File>
    ): UpmDiffReport {
        val prevByPath = previous.files.associateBy { it.relativePath }
        val rootNorm = rootDir.canonicalFile
        val currentMap = linkedMapOf<String, String>()
        candidateFiles.filter { it.isFile }.forEach { f ->
            val rel = f.canonicalFile.relativeTo(rootNorm).invariantSeparatorsPath
            currentMap[rel] = computeSha256(f.readBytes())
        }
        val added = currentMap.keys.filter { it !in prevByPath }.sorted()
        val removed = prevByPath.keys.filter { it !in currentMap }.sorted()
        val modified = currentMap.entries
            .filter { (rel, sha) -> prevByPath[rel]?.sha256 != null && prevByPath[rel]?.sha256 != sha }
            .map { it.key }
            .sorted()
        return UpmDiffReport(addedFiles = added, modifiedFiles = modified, removedFiles = removed)
    }
}
