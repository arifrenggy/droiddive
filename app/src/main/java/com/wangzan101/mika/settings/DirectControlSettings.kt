package com.wangzan101.mika.settings

import com.wangzan101.mika.core.workspace.AtomicFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * DroidDive Direct Control switches. [enabled] exposes the direct_*/phone_* MCP
 * tools to a connected external agent (default off). [backgroundAllowed] is the
 * separate user permission for background-display tasks (default off): the main
 * screen is the primary mode and needs only Accessibility, while background
 * mode additionally needs the phone helper (wireless debugging pairing), so it
 * is only requested when the user turns this on.
 */
class DirectControlSettings(private val dir: File) {
    private val file = File(dir, "direct-control.json")
    private val _enabled: MutableStateFlow<Boolean>
    private val _backgroundAllowed: MutableStateFlow<Boolean>

    init {
        val o = runCatching { Json.parseToJsonElement(file.readText()) as? JsonObject }.getOrNull()
        _enabled = MutableStateFlow((o?.get("enabled") as? JsonPrimitive)?.booleanOrNull ?: false)
        _backgroundAllowed = MutableStateFlow(
            (o?.get("background_allowed") as? JsonPrimitive)?.booleanOrNull ?: false)
    }

    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    val backgroundAllowed: StateFlow<Boolean> = _backgroundAllowed.asStateFlow()

    @Synchronized fun setEnabled(on: Boolean) {
        if (_enabled.value == on) return
        _enabled.value = on
        save()
    }

    @Synchronized fun setBackgroundAllowed(on: Boolean) {
        if (_backgroundAllowed.value == on) return
        _backgroundAllowed.value = on
        save()
    }

    private fun save() {
        dir.mkdirs()
        AtomicFiles.write(file, buildJsonObject {
            put("enabled", _enabled.value)
            put("background_allowed", _backgroundAllowed.value)
        }.toString(), durable = false)
    }
}
