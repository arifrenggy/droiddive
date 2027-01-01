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
        override suspend fun callTool(name: String, args: JsonObject): DirectResult {
            calls += name
            val ok = args["fail"] == null
            return DirectResult(buildJsonObject { put("ok", ok); put("tool", name) }, byteArrayOf(1, 2, 3))
        }
        override suspend fun inbox(args: JsonObject): JsonObject =
            buildJsonObject { put("ok", true); put("pending", 1) }
        override suspend fun waitInbox(args: JsonObject): JsonObject =
            buildJsonObject { put("ok", true); put("pending", 1); put("timed_out", false) }
        override suspend fun webhookSet(args: JsonObject): JsonObject =
            buildJsonObject { put("ok", true); put("webhook_registered", true) }
        override suspend fun webhookClear(): JsonObject =
            buildJsonObject { put("ok", true); put("webhook_registered", false) }
        override suspend fun reply(args: JsonObject): JsonObject =
            buildJsonObject { put("ok", true); put("id", args["id"] ?: JsonPrimitive("")) }
    }

    @Test fun exposesSessionAndAllowlistedPhoneToolsOnly() {
        val tools = DirectTools(FakePort())
        val names = tools.tools.map { it.name }
        assertTrue(names.containsAll(listOf("direct_open", "direct_close", "direct_status",
            "direct_batch", "direct_inbox", "direct_reply", "direct_wait",
            "direct_webhook_set", "direct_webhook_clear")))
        assertTrue(names.containsAll(listOf("phone_observe", "phone_launch_app", "phone_run", "phone_tap", "phone_screenshot")))
        // Brain-role, vision-model and root tools stay out.
        for (banned in listOf("do_each", "spawn_agent", "ask_user", "hand_to_user", "end_not_done",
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
        val inbox = tools.call("direct_inbox", JsonObject(emptyMap()))
        assertEquals(JsonPrimitive(1), inbox["pending"])
    }
}
