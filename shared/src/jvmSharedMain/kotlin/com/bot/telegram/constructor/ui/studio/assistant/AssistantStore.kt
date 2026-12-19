package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.WorkspaceFiles
import com.google.gson.Gson
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import androidx.compose.runtime.*
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal actual object ModelKey {
    private val random = SecureRandom()
    private fun key(pass: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(pass.toCharArray(), salt, 210_000, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword() }
    }
    private fun aad(profile: ModelProfile) = (profile.id + "|" + profile.protocol.name + "|" + profile.baseUrl.trim()).toByteArray()
    actual fun seal(token: String, pass: String, profile: ModelProfile): String {
        require(pass.length >= 8) { "Пароль должен содержать хотя бы 8 символов" }
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128,iv))
        cipher.updateAAD(aad(profile))
        return Base64.getEncoder().encodeToString(salt + iv + cipher.doFinal(token.toByteArray()))
    }
    actual fun open(profile: ModelProfile, pass: String): String {
        val data = Base64.getDecoder().decode(profile.encryptedKey)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(pass, data.copyOfRange(0,16)), GCMParameterSpec(128, data.copyOfRange(16,28)))
        cipher.updateAAD(aad(profile))
        return String(cipher.doFinal(data.copyOfRange(28,data.size)), Charsets.UTF_8)
    }
}

internal class AssistantStore(private val directory: File) : AssistantStorage {
    private val data = File(directory, "assistant.json")
    private val keyData = File(directory, "session-keys.json")
    private val deviceSecret = File(directory, ".device-secret")
    private val gson = Gson()
    private val random = SecureRandom()
    override fun load(): AssistantLibrary {
        if (!data.exists()) return AssistantLibrary()
        return requireNotNull(gson.fromJson(data.readText(), AssistantLibrary::class.java))
    }
    override fun save(library: AssistantLibrary) = WorkspaceFiles.replace(data, gson.toJson(library))
    private fun checkpoint(id: String) = File(directory, "undo-" + UUID.nameUUIDFromBytes(id.toByteArray()) + ".json")
    override fun backup(project: BotProject) = WorkspaceFiles.replace(checkpoint(project.id), WorkspaceFiles.gson.toJson(project))
    override fun previous(id: String): BotProject? = checkpoint(id).takeIf { it.isFile }?.let {
        WorkspaceFiles.gson.fromJson(it.readText(), BotProject::class.java)?.takeIf { item -> item.id == id }
    }
    override fun clearUndo(id: String) { checkpoint(id).delete() }

    private fun secretKey(): SecretKeySpec {
        if (!deviceSecret.exists()) {
            directory.mkdirs()
            val bytes = ByteArray(32).also(random::nextBytes)
            runCatching {
                deviceSecret.outputStream().use { it.write(bytes); it.fd.sync() }
                deviceSecret.setReadable(false, false)
                deviceSecret.setReadable(true, true)
                deviceSecret.setWritable(false, false)
                deviceSecret.setWritable(true, true)
            }
        }
        val raw = if (deviceSecret.exists()) deviceSecret.readBytes() else ByteArray(32)
        // Derive a fixed-length AES key from the device secret.
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(raw)
        return SecretKeySpec(digest, "AES")
    }
    private fun encrypt(text: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
    }
    private fun decrypt(encoded: String): String? = runCatching {
        val all = Base64.getDecoder().decode(encoded)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
        String(cipher.doFinal(all.copyOfRange(12, all.size)), Charsets.UTF_8)
    }.getOrNull()
    private fun readKeys(): MutableMap<String, String> {
        if (!keyData.exists()) return mutableMapOf()
        return runCatching {
            val type = object : com.google.gson.reflect.TypeToken<MutableMap<String, String>>() {}.type
            gson.fromJson<MutableMap<String, String>>(keyData.readText(), type) ?: mutableMapOf()
        }.getOrDefault(mutableMapOf())
    }
    private fun writeKeys(map: Map<String, String>) {
        runCatching { WorkspaceFiles.replace(keyData, gson.toJson(map)) }
    }
    override fun saveKey(profileId: String, token: String) {
        if (token.isBlank()) return
        val map = readKeys()
        map[profileId] = encrypt(token)
        writeKeys(map)
    }
    override fun loadKey(profileId: String): String? {
        val encoded = readKeys()[profileId] ?: return null
        return decrypt(encoded)?.takeIf { it.isNotBlank() }
    }
    override fun removeKey(profileId: String) {
        val map = readKeys()
        if (map.remove(profileId) != null) writeKeys(map)
    }
}

fun createAssistant(scope: kotlinx.coroutines.CoroutineScope, directory: File, desktop: Boolean) =
    AssistantController(scope, AssistantStore(directory), desktop)

@Composable
fun rememberAssistant(directory: File, desktop: Boolean): AssistantController {
    val scope = rememberCoroutineScope()
    val assistant = remember(directory, desktop) { createAssistant(scope, directory, desktop) }
    LaunchedEffect(assistant) { assistant.load() }
    return assistant
}

fun AssistantController.attachFiles(items: List<File>) = attach {
    require(items.size <= ChatFiles.MAX_FILES) { ChatFiles.limitMessage }
    var bytes = 0
    items.map { file ->
        val part = if (file.isDirectory) ChatFiles.folder(file) else file.inputStream().use { ChatFiles.read(file.name,it) }
        bytes += part.bytes.size
        require(bytes <= ChatFiles.TOTAL_LIMIT) { ChatFiles.limitMessage }
        part
    }
}
