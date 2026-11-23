package com.autopi.autopieapp.data

/** Tracks user edits so shell refreshes cannot overwrite the inputs of a realtime run. */
internal class RealtimeExtraRefreshTracker {
    private var editRevision = 0L
    private val lastEditById = mutableMapOf<String, Long>()
    private val pendingEdits = mutableSetOf<String>()

    private val pendingWrites = mutableMapOf<String, Pair<String, String>>()

    fun edited(extraId: String, variableName: String? = null, value: String = "") {
        if (variableName != null) pendingWrites[variableName] = extraId to value
        lastEditById[extraId] = ++editRevision
        pendingEdits += extraId
    }

    fun editRevision(extraId: String): Long = lastEditById[extraId] ?: 0L

    fun startRun(): Run = Run(editRevision, pendingEdits.toSet(), pendingWrites.toMap()).also {
        pendingEdits.clear()
        pendingWrites.clear()
    }

    fun canRefresh(extraId: String, run: Run): Boolean =
        (extraId !in run.editedIds || run.writes.values.any { it.first == extraId }) &&
            editRevision(extraId) <= run.editRevision

    class Run internal constructor(
        internal val editRevision: Long,
        internal val editedIds: Set<String>,
        internal val writes: Map<String, Pair<String, String>>
    ) {
        val environmentWrites: Map<String, String> get() = writes.mapValues { it.value.second }
    }
}
