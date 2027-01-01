package com.wangzan101.mika.core.remote

import kotlinx.serialization.json.JsonObject

/** One tool offered to a connected agent: name, description, JSON Schema, read-only flag. */
data class RemoteTool(val name: String, val description: String, val schema: JsonObject, val readOnly: Boolean)

/** Bad tool arguments: MCP reports a tool error. */
class RemoteToolError(message: String) : Exception(message)

/**
 * DroidDive is Skydive-only: the only tools a connected agent gets are the Direct Control
 * session tools and the allowlisted phone_* tools. No internal agent, no chat, no tasks.
 */
class PhoneTools(
    /** Direct Control port; null or disabled means no tools are listed. */
    direct: DirectPort? = null,
) {
    val directTools: DirectTools? = direct?.takeIf { it.enabled }?.let(::DirectTools)

    val tools: List<RemoteTool> = directTools?.tools.orEmpty()

    fun has(name: String) = tools.any { it.name == name }

    suspend fun call(name: String, args: JsonObject): JsonObject =
        directTools?.takeIf { it.has(name) }?.call(name, args)
            ?: throw RemoteToolError("Unknown tool: $name")
}
