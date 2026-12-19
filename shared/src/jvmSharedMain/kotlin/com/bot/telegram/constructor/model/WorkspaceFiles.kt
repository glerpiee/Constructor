package com.bot.telegram.constructor.model

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException

/** Unplaced graph nodes use NaN in memory. Never emit a non-JSON numeric literal. */
object WorkspaceFiles {
    private val coordinate = object : TypeAdapter<Float>() {
        override fun write(out: JsonWriter, value: Float?) {
            if (value == null) out.nullValue() else if (value.isFinite()) out.value(value) else out.value("NaN")
        }
        override fun read(input: JsonReader): Float {
            if (input.peek() == JsonToken.NULL) { input.nextNull(); return Float.NaN }
            return input.nextString().toFloatOrNull() ?: Float.NaN
        }
    }
    val gson: Gson = GsonBuilder().registerTypeAdapter(Float::class.javaPrimitiveType, coordinate)
        .registerTypeAdapter(Float::class.javaObjectType, coordinate).setPrettyPrinting().create()

    fun replace(file: File, text: String) {
        val directory = requireNotNull(file.absoluteFile.parentFile)
        check(directory.isDirectory || directory.mkdirs()) { "Не удалось создать каталог" }
        val staging = File.createTempFile("workspace-", ".tmp", directory)
        try {
            staging.outputStream().use { it.write(text.toByteArray()); it.fd.sync() }
            try {
                Files.move(staging.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(staging.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally { staging.delete() }
    }
}
