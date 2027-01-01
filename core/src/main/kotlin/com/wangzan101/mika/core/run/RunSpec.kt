package com.wangzan101.mika.core.run

@JvmInline value class RunId(val value: String) {
    init { require(value.isNotBlank()) }
    override fun toString(): String = value
}

/** Immutable opening info for one Direct Control session. */
data class RunSpec(
    val id: RunId,
    val goal: String,
    val threadId: String,
    val provenance: RunProvenance = RunProvenance(),
    val capabilities: Set<String>? = null,
    val readOnly: Boolean = false,
) {
    init { require(goal.isNotBlank() && threadId.isNotBlank()) }
}

const val SKIPPED_FOR_NEW_MESSAGE = "skipped_for_new_message"
