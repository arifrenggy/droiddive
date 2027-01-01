package com.wangzan101.mika.core.remote

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** DroidDive Direct Control: allowlist bridging, session tools, switch gating. */
class DirectToolsTest {

    private class FakePort(override val enabled: Boolean = true) : DirectPort {
        var opened = false
        val calls = mutableListOf<String>()
        var mode = "background"
        override suspend fun open(mode: String): JsonObject {
            opened = true; this.mode = mode
            return buildJsonObject { put("ok", true); put("mode", mode) }
        }
        override suspend fun close(): JsonObject { opened = false; return buildJsonObject { put("ok", true) } }
        override fun status(): JsonObject = buildJsonObject { put("ok", true); put("session_open", opened) }
        var voiceReply: String? = null
        override suspend fun nextVoiceTurn(waitSeconds: Int): JsonObject = buildJsonObject {
            put("ok", true); put("session_active", true)
            put("turn", buildJsonObject { put("id", "t1"); put("text", "halo, apa kabar?") })
        }
        override fun replyVoiceTurn(turnId: String?, text: String): JsonObject {
            voiceReply = text
            return buildJsonObject { put("ok", true); put("turn_id", turnId ?: "") }
        }
        override suspend fun callTool(name: String, args: JsonObject): DirectResult {
            calls += name
            val ok = args["fail"] == null
            return DirectResult(buildJsonObject { put("ok", ok); put("tool", name) }, byteArrayOf(1, 2, 3))
        }
    }

    @Test fun exposesSessionAndAllowlistedPhoneToolsOnly() {
        val tools = DirectTools(FakePort())
        val names = tools.tools.map { it.name }
        assertEquals(47, names.size)
        assertTrue(names.containsAll(listOf("direct_open", "direct_close", "direct_status", "direct_batch")))
        assertTrue(names.containsAll(listOf("direct_voice_wait", "direct_voice_reply")))
        assertTrue(names.containsAll(listOf("phone_observe", "phone_launch_app", "phone_run", "phone_tap", "phone_screenshot")))
        // Brain-role, vision-model and root tools stay out.
        for (banned in listOf("direct_inbox", "direct_reply", "direct_wait", "direct_webhook_set",
            "direct_webhook_clear", "mika_send", "mika_read", "mika_file",
            "do_each", "spawn_agent", "ask_user", "hand_to_user", "end_not_done",
            "phone_describe", "phone_find_visually", "root_run_command", "sms_send")) {
            assertFalse("$banned must not be exposed", names.contains(banned))
        }
        // Every exposed phone tool is on the allowlist, with a real schema.
        val phone = tools.tools.filter { it.name.startsWith("phone_") }
        assertTrue(phone.all { it.name in DirectTools.ALLOWLIST })
        assertTrue(phone.all { it.schema["type"] == JsonPrimitive("object") })
        assertTrue(phone.all { it.description.isNotBlank() })
    }

    @Test fun switchOffHidesTools() {
        val phone = PhoneTools(direct = FakePort(enabled = false))
        assertFalse(phone.has("direct_open"))
        assertEquals(0, phone.tools.size)
    }

    @Test fun sessionAndBridgedCallsRouteToPort() = runTest {
        val port = FakePort()
        val tools = DirectTools(port)
        tools.call("direct_open", JsonObject(emptyMap()))
        assertTrue(port.opened)
        val result = tools.callDirect("phone_observe", JsonObject(emptyMap()))
        assertEquals(JsonPrimitive("phone_observe"), result.structured["tool"])
        assertEquals(3, result.imagePng?.size)
        tools.call("direct_close", JsonObject(emptyMap()))
        assertFalse(port.opened)
        try {
            tools.call("do_each", JsonObject(emptyMap()))
            fail("non-allowlisted tool must be rejected")
        } catch (expected: RemoteToolError) {
            // expected
        }
    }

    @Test fun voiceSessionToolsRouteToPort() = runTest {
        val port = FakePort()
        val tools = DirectTools(port)
        val wait = tools.call("direct_voice_wait", buildJsonObject { put("wait_seconds", 1) })
        assertEquals(JsonPrimitive(true), wait["session_active"])
        val reply = tools.call("direct_voice_reply", buildJsonObject {
            put("turn_id", "t1"); put("text", "Kabar baik!")
        })
        assertEquals(JsonPrimitive(true), reply["ok"])
        assertEquals("Kabar baik!", port.voiceReply)
    }

    @Test fun batchRunsStepsAndStopsOnError() = runTest {
        val port = FakePort()
        val tools = DirectTools(port)
        val args = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"steps":[{"tool":"phone_observe"},{"tool":"phone_tap","arguments":{"fail":true}},{"tool":"phone_back"}]}"""
        ) as JsonObject
        val result = tools.callDirect("direct_batch", args)
        assertEquals(JsonPrimitive(false), result.structured["ok"])
        assertEquals(JsonPrimitive(2), result.structured["steps_run"])
        assertEquals(listOf("phone_observe", "phone_tap"), port.calls)
    }
}
