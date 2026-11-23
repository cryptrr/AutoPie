package com.autopi.autopieapp.data

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Carries the edited bindings through the run's Flow to the shell that executes it. */
internal class RealtimeShellRun(
    val processId: Int,
    private val writes: Map<String, String>,
    private val shellOwnedInputs: Set<String>
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<RealtimeShellRun>

    fun applyTo(environment: MutableMap<String, String>) {
        shellOwnedInputs.forEach(environment::remove)
        environment.putAll(writes)
    }
}
