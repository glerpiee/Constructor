package com.bot.telegram.constructor.ui.studio.assistant

import com.bot.telegram.constructor.model.BotProject

internal interface AssistantStorage {
    fun load(): AssistantLibrary
    fun save(library: AssistantLibrary)
    fun backup(project: BotProject)
    fun previous(id: String): BotProject?
    fun clearUndo(id: String)
    /** Persists an API key encrypted with a device-local secret so it survives reloads and crashes. */
    fun saveKey(profileId: String, token: String) {}
    fun loadKey(profileId: String): String? = null
    fun removeKey(profileId: String) {}
}

internal expect object ModelKey {
    fun seal(token: String, pass: String, profile: ModelProfile): String
    fun open(profile: ModelProfile, pass: String): String
}

internal class ModelTimeout(cause: Throwable) : Exception(cause)
internal class ModelConnectionError(cause: Throwable) : Exception(cause)
internal class ModelServiceUnavailable(val status: Int, cause: Throwable? = null) : Exception(cause)
internal expect fun validateModelUrl(base: String)
internal expect fun secureButtonUrl(url: String): Boolean
internal expect suspend fun sendModelRequest(profile: ModelProfile, key: String, input: ModelInput): String
