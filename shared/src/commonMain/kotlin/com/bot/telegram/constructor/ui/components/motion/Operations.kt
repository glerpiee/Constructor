package com.bot.telegram.constructor.ui.components.motion

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext

data class Operation(val title: String, val state: State, val cancel: Job? = null) {
    enum class State { ACTIVE, DONE, FAILED, CANCELLED }
}

// UI dispatcher only. Never retain exception details, project data or completed jobs.
object Operations {
    private val entries = mutableStateMapOf<Long, Operation>()
    private var next = 0L
    val recent get() = entries.toList().sortedByDescending { it.first }.map { it.second }

    suspend fun <T> track(title: String, cancellable: Boolean = false, block: suspend () -> T): T {
        val key = ++next
        val job = if (cancellable) currentCoroutineContext()[Job] else null
        entries[key] = Operation(title, Operation.State.ACTIVE, job)
        var state = Operation.State.FAILED
        try {
            val value = block()
            state = Operation.State.DONE
            return value
        } catch (cancel: CancellationException) {
            state = Operation.State.CANCELLED
            throw cancel
        } finally {
            entries[key] = Operation(title, state)
            entries.filterValues { it.state != Operation.State.ACTIVE }.keys.sortedDescending()
                .drop(20).forEach { entries.remove(it) }
        }
    }
}
