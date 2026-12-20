package com.bot.telegram.constructor.platform

import com.bot.telegram.constructor.bridger.BridgerGraphDefinition
import kotlin.uuid.Uuid

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

@OptIn(kotlin.time.ExperimentalTime::class)
fun currentMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
private val epoch = kotlin.time.TimeSource.Monotonic.markNow()
internal fun monotonicNanos() = epoch.elapsedNow().inWholeNanoseconds
/** Displayed in Settings along with the application logo. */
fun botAppVersion(): String = "1.2.1"
expect fun botAppArchitecture(): String
/** Target operating system shown in Settings. */
expect fun botAppOs(): String
internal expect fun localTimestamp(): String
internal expect fun encodeJson(value: Any): String
internal expect fun decodeBridge(json: String): BridgerGraphDefinition
internal expect fun loadTemplate(path: String): String
