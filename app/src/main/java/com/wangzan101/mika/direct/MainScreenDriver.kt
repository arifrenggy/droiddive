package com.wangzan101.mika.direct

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.cap.phone.a11y.OverlayPlacement
import com.wangzan101.mika.cap.phone.a11y.OverlayWindow
import com.wangzan101.mika.cap.phone.a11y.ScreenAccessibility
import com.wangzan101.mika.cap.phone.a11y.ScreenReader
import com.wangzan101.mika.core.remote.DirectResult
import com.wangzan101.mika.core.remote.RemoteToolError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream

/**
 * DroidDive main-screen mode (fork addition): drives the user's own screen live,
 * like Reflex, through the existing Accessibility service. This is a deliberately
 * minimal path (upstream AndroidScreen is bound to the virtual display): observe,
 * screenshot, tap, scroll, swipe, type, clear, back/home/recents and launch app.
 * Other phone_* tools return main_mode_unsupported; use background mode for them.
 *
 * Safeguards: a visible non-touchable indicator chip while the session is open, and
 * a touch guard — if the user interacts with the main screen between our actions,
 * the session pauses and every further call fails with user_took_over until the
 * client closes and explicitly reopens main mode. Forbidden-apps policy is checked
 * against the foreground package before reading or acting.
 */
class MainScreenDriver(private val app: MikaApp) {

    @Volatile private var paused = false
    @Volatile private var interactionBaseline: Long = ScreenAccessibility.mainInteractionCount()
    private var indicator: OverlayWindow? = null
    private var lastElements: List<com.wangzan101.mika.core.screen.uistate.UiElement> = emptyList()

    private val metrics: DisplayMetrics
        get() = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            app.getSystemService(android.view.WindowManager::class.java).defaultDisplay.getRealMetrics(it)
        }
    private val width: Int get() = metrics.widthPixels
    private val height: Int get() = metrics.heightPixels

    fun start() {
        interactionBaseline = ScreenAccessibility.mainInteractionCount()
        Handler(Looper.getMainLooper()).post {
            val service = ScreenAccessibility.instance.value ?: return@post
            val top = service.overlays().area().insetTop + (8 * metrics.density).toInt()
            indicator = service.overlays().open(
                OverlayPlacement(Gravity.TOP or Gravity.CENTER_HORIZONTAL, y = top),
                touchable = false,
            ) {
                BasicText(
                    "DroidDive · layar utama dikendalikan agen · sentuh untuk berhenti",
                    style = TextStyle(color = Color.White, fontSize = 12.sp),
                    modifier = Modifier
                        .background(Color(0xCC111111), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }

    private var pill: OverlayWindow? = null
    private fun showPill(text: String) {
        Handler(Looper.getMainLooper()).post {
            val service = ScreenAccessibility.instance.value ?: return@post
            pill?.close()
            val top = service.overlays().area().insetTop + (56 * metrics.density).toInt()
            val w = service.overlays().open(
                OverlayPlacement(Gravity.TOP or Gravity.CENTER_HORIZONTAL, y = top), touchable = false,
            ) {
                BasicText(text.take(120), style = TextStyle(color = Color.White, fontSize = 13.sp),
                    modifier = Modifier.background(Color(0xE6111111), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp))
            }
            pill = w
            Handler(Looper.getMainLooper()).postDelayed({ if (pill === w) { w?.close(); pill = null } }, 4000)
        }
    }
    fun say(text: String): JsonObject { showPill(text); return ok("subtitle shown") }

    private var panelWin: OverlayWindow? = null

    /** Reflex Study/Panel pattern: a click-through info card pinned near the bottom. */
    fun panel(action: String, title: String, body: String): JsonObject {
        if (action == "hide") {
            Handler(Looper.getMainLooper()).post { panelWin?.close(); panelWin = null }
            return ok("panel hidden")
        }
        Handler(Looper.getMainLooper()).post {
            val service = ScreenAccessibility.instance.value ?: return@post
            panelWin?.close()
            val bottom = (96 * metrics.density).toInt()
            panelWin = service.overlays().open(
                OverlayPlacement(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, y = bottom),
                touchable = false,
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier
                        .background(Color(0xF2111111), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF333333), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (title.isNotBlank()) BasicText(
                        title.take(80),
                        style = TextStyle(color = Color.White, fontSize = 15.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    )
                    if (body.isNotBlank()) BasicText(
                        body.take(600),
                        style = TextStyle(color = Color(0xFFDDDDDD), fontSize = 13.sp),
                    )
                }
            }
        }
        return ok("panel shown")
    }

    private var inkMarker: OverlayWindow? = null
    private var inkLabel: OverlayWindow? = null
    private var ripple: OverlayWindow? = null

    /**
     * Freefall-style ink: two click-through windows — a box marker centered exactly on
     * the normalized point, and its label offset above it. Neither takes touch.
     */
    fun annotate(label: String, x: Int, y: Int): JsonObject {
        val nx = x.coerceIn(0, 999); val ny = y.coerceIn(0, 999)
        Handler(Looper.getMainLooper()).post {
            val service = ScreenAccessibility.instance.value ?: return@post
            inkMarker?.close(); inkLabel?.close()
            val cx = px(nx, width).toInt(); val cy = px(ny, height).toInt()
            val boxPx = (44 * metrics.density).toInt()
            val marker = service.overlays().open(
                OverlayPlacement(Gravity.TOP or Gravity.START, x = cx - boxPx / 2, y = cy - boxPx / 2),
                touchable = false,
            ) {
                Box(Modifier.size(44.dp).border(3.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp))) {
                    Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(8.dp)
                        .background(Color(0xFF00E5FF), RoundedCornerShape(50)))
                }
            }
            inkMarker = marker
            val labelWin = service.overlays().open(
                OverlayPlacement(Gravity.TOP or Gravity.START,
                    x = (cx - boxPx).coerceAtLeast(0), y = (cy - boxPx - (36 * metrics.density).toInt()).coerceAtLeast(0)),
                touchable = false,
            ) {
                BasicText(label.take(60), style = TextStyle(color = Color.Black, fontSize = 13.sp),
                    modifier = Modifier.background(Color(0xFF00E5FF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp))
            }
            inkLabel = labelWin
            Handler(Looper.getMainLooper()).postDelayed({
                if (inkMarker === marker) { marker?.close(); inkMarker = null }
                if (inkLabel === labelWin) { labelWin?.close(); inkLabel = null }
            }, 4000)
        }
        return ok("annotation shown")
    }

    /** Ripple ring exactly at the agent tap point (click-through). */
    private fun showRipple(x: Int, y: Int) {
        Handler(Looper.getMainLooper()).post {
            val service = ScreenAccessibility.instance.value ?: return@post
            ripple?.close()
            val cx = px(x, width).toInt(); val cy = px(y, height).toInt()
            val ringPx = (56 * metrics.density).toInt()
            val win = service.overlays().open(
                OverlayPlacement(Gravity.TOP or Gravity.START, x = cx - ringPx / 2, y = cy - ringPx / 2),
                touchable = false,
            ) {
                Box(Modifier.size(56.dp).border(3.dp, Color.White, RoundedCornerShape(50))) {
                    Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(10.dp)
                        .background(Color.White, RoundedCornerShape(50)))
                }
            }
            ripple = win
            Handler(Looper.getMainLooper()).postDelayed(
                { if (ripple === win) { win?.close(); ripple = null } }, 900)
        }
    }

    fun close() {
        Handler(Looper.getMainLooper()).post {
            indicator?.close(); indicator = null
            pill?.close(); pill = null
            inkMarker?.close(); inkMarker = null
            inkLabel?.close(); inkLabel = null
            ripple?.close(); ripple = null
            panelWin?.close(); panelWin = null
        }
    }

    suspend fun callTool(name: String, args: JsonObject): DirectResult {
        if (paused) {
            throw RemoteToolError(
                "user_took_over: the user touched the main screen, so main mode paused. " +
                    "Call direct_close, ask the user, then direct_open with mode=main to resume."
            )
        }
        checkUserTouch()
        checkForegroundAllowed()
        val result = when (name) {
            "phone_observe", "phone_list_elements" -> DirectResult(observe())
            "phone_screenshot" -> screenshot()
            "phone_tap" -> DirectResult(tap(args))
            "phone_scroll" -> DirectResult(scroll(args))
            "phone_swipe" -> DirectResult(swipe(args))
            "phone_type_text" -> DirectResult(typeText(args, clear = false))
            "phone_clear_text" -> DirectResult(typeText(args, clear = true))
            "phone_back" -> DirectResult(global(AccessibilityService.GLOBAL_ACTION_BACK, "back"))
            "phone_press_key" -> DirectResult(pressKey(args))
            "phone_launch_app" -> DirectResult(launchApp(args))
            "phone_list_apps" -> DirectResult(listApps())
            "phone_wait" -> { delay((args.int("seconds") ?: 1).coerceIn(1, 30) * 1000L); DirectResult(ok("waited")) }
            else -> DirectResult(buildJsonObject {
                put("ok", false); put("error", "main_mode_unsupported")
                put("message", "$name is not available in main-screen mode; it needs a permitted background session.")
            })
        }
        settleBaseline()
        return result
    }

    // ---------- safeguards ----------

    private fun checkUserTouch() {
        if (ScreenAccessibility.mainInteractionCount() > interactionBaseline) {
            paused = true
            throw RemoteToolError(
                "user_took_over: the user touched the main screen, so main mode paused. " +
                    "Call direct_close, ask the user, then direct_open with mode=main to resume."
            )
        }
    }

    /** Our own gestures generate accessibility events too; re-baseline after each action. */
    private suspend fun settleBaseline() {
        delay(SETTLE_MS)
        interactionBaseline = ScreenAccessibility.mainInteractionCount()
    }

    private fun service(): ScreenAccessibility = ScreenAccessibility.instance.value
        ?: throw RemoteToolError(
            "phone_unavailable: the accessibility service is not running. Ask the user to enable " +
                "DroidDive in Android Accessibility settings, then retry."
        )

    private fun topPackage(): String? =
        ScreenReader.topPackage(service().windowsOn(Display.DEFAULT_DISPLAY))

    private fun checkForegroundAllowed() {
        val pkg = topPackage() ?: return
        app.appAccess.current().denial(pkg)?.let {
            throw RemoteToolError("app_forbidden: $pkg is on the user's forbidden-apps list.")
        }
    }

    // ---------- read ----------

    private fun observe(): JsonObject {
        val windows = service().windowsOn(Display.DEFAULT_DISPLAY)
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val read = ScreenReader.read(windows, width, height)
        lastElements = read.entries.map { it.element }
        return buildJsonObject {
            put("ok", true)
            put("mode", "main")
            put("currentApp", read.topPackage ?: "")
            put("elements", buildJsonArray {
                lastElements.forEach { e ->
                    add(buildJsonObject {
                        put("ref", e.ref); put("role", e.role); put("name", e.name)
                        put("center", buildJsonObject { put("x", e.centerX); put("y", e.centerY) })
                        put("bounds", buildJsonArray { e.bounds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                        e.resourceId?.let { put("resourceId", it) }
                        put("clickable", e.clickable); put("editable", e.editable); put("scrollable", e.scrollable)
                    })
                }
            })
        }
    }

    private suspend fun screenshot(): DirectResult {
        val shot = service().takeMainScreenshot()
        val png = (shot as? ScreenAccessibility.MainShot.Ok)?.bitmap?.let { bmp ->
            ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        return DirectResult(buildJsonObject {
            put("ok", png != null); put("mode", "main"); put("currentApp", topPackage() ?: "")
            if (png == null) put("error", "screenshot_unavailable")
        }, png)
    }

    // ---------- act ----------

    private fun px(normalized: Int, size: Int): Float = normalized.coerceIn(0, 999) / 999f * size

    private suspend fun gesture(points: List<Pair<Float, Float>>, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(points.first().first, points.first().second)
            points.drop(1).forEach { lineTo(it.first, it.second) }
        }
        return service().gesture(Display.DEFAULT_DISPLAY, path, durationMs)
    }

    private suspend fun tap(args: JsonObject): JsonObject {
        val ref = args.str("ref")
        val element = ref?.let { r -> lastElements.firstOrNull { it.ref == r } }
        val x = element?.centerX ?: args.int("x")
            ?: throw RemoteToolError("phone_tap in main mode needs a ref from phone_observe, or x/y.")
        val y = element?.centerY ?: args.int("y")
            ?: throw RemoteToolError("phone_tap in main mode needs a ref from phone_observe, or x/y.")
        showRipple(x, y)
        val sent = gesture(listOf(px(x, width) to px(y, height)), 90)
        return buildJsonObject { put("ok", sent); put("mode", "main"); put("x", x); put("y", y) }
    }

    private suspend fun scroll(args: JsonObject): JsonObject {
        val direction = args.str("direction") ?: "down"
        val amount = (args.int("amount") ?: 3).coerceIn(1, 20)
        val cx = px(args.int("x") ?: 500, width)
        val cy = px(args.int("y") ?: 500, height)
        val distY = height * 0.08f * amount
        val distX = width * 0.08f * amount
        val (sx, sy, ex, ey) = when (direction) {
            "up" -> listOf(cx, cy - distY / 2, cx, cy + distY / 2)
            "left" -> listOf(cx - distX / 2, cy, cx + distX / 2, cy)
            "right" -> listOf(cx + distX / 2, cy, cx - distX / 2, cy)
            else -> listOf(cx, cy + distY / 2, cx, cy - distY / 2) // down: reveal content below
        }
        val sent = gesture(listOf(sx to sy, ex to ey), 350)
        return buildJsonObject { put("ok", sent); put("mode", "main"); put("direction", direction) }
    }

    private suspend fun swipe(args: JsonObject): JsonObject {
        val sx = args.int("startX") ?: throw RemoteToolError("phone_swipe needs startX/startY/endX/endY.")
        val sy = args.int("startY") ?: throw RemoteToolError("phone_swipe needs startX/startY/endX/endY.")
        val ex = args.int("endX") ?: throw RemoteToolError("phone_swipe needs startX/startY/endX/endY.")
        val ey = args.int("endY") ?: throw RemoteToolError("phone_swipe needs startX/startY/endX/endY.")
        val sent = gesture(listOf(px(sx, width) to px(sy, height), px(ex, width) to px(ey, height)), 350)
        return buildJsonObject { put("ok", sent); put("mode", "main") }
    }

    private fun focusedEditable(): AccessibilityNodeInfo? {
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.isEditable && node.isFocused) return node
            for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
            return null
        }
        return service().windowsOn(Display.DEFAULT_DISPLAY)
            .firstNotNullOfOrNull { find(it.root) }
    }

    private fun typeText(args: JsonObject, clear: Boolean): JsonObject {
        val node = focusedEditable()
            ?: return buildJsonObject {
                put("ok", false); put("error", "no_focused_field")
                put("message", "No editable field is focused on the main screen. Tap the field first.")
            }
        if (node.isPassword) {
            return buildJsonObject { put("ok", false); put("error", "password_field_refused") }
        }
        val text = if (clear) "" else args.str("text") ?: ""
        val value = if (clear || args.str("mode") == "replace") text
            else (node.text?.toString().orEmpty() + text)
        val bundle = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        val done = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        return buildJsonObject { put("ok", done); put("mode", "main") }
    }

    private fun global(action: Int, label: String): JsonObject {
        // Main mode only: the focused display is the user's screen by design here.
        val done = service().performGlobalAction(action)
        return buildJsonObject { put("ok", done); put("mode", "main"); put("action", label) }
    }

    private fun pressKey(args: JsonObject): JsonObject {
        val key = (args.str("key") ?: args.str("name") ?: "").lowercase()
        return when (key) {
            "back" -> global(AccessibilityService.GLOBAL_ACTION_BACK, "back")
            "home" -> global(AccessibilityService.GLOBAL_ACTION_HOME, "home")
            "recents", "recent", "overview" -> global(AccessibilityService.GLOBAL_ACTION_RECENTS, "recents")
            "notifications" -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "notifications")
            "quick_settings" -> global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "quick_settings")
            else -> buildJsonObject {
                put("ok", false); put("error", "main_mode_unsupported")
                put("message", "Key '$key' is not available in main-screen mode (back/home/recents/notifications/quick_settings only).")
            }
        }
    }

    private suspend fun launchApp(args: JsonObject): JsonObject {
        val pkg = args.str("package") ?: throw RemoteToolError("phone_launch_app needs a package.")
        app.appAccess.current().denial(pkg)?.let {
            throw RemoteToolError("app_forbidden: $pkg is on the user's forbidden-apps list.")
        }
        val intent = app.packageManager.getLaunchIntentForPackage(pkg)
            ?: return buildJsonObject { put("ok", false); put("error", "app_not_found"); put("package", pkg) }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { app.startActivity(intent) }
        delay(LAUNCH_WAIT_MS)
        return buildJsonObject {
            put("ok", topPackage() == pkg); put("mode", "main")
            put("currentApp", topPackage() ?: ""); put("package", pkg)
        }
    }

    private fun listApps(): JsonObject = buildJsonObject {
        put("ok", true); put("mode", "main")
        put("apps", buildJsonArray {
            com.wangzan101.mika.cap.phone.a11y.launchableApps(app.packageManager, app.packageName)
                .forEach { (pkg, label) ->
                    add(buildJsonObject { put("package", pkg); put("label", label) })
                }
        })
    }

    private fun ok(note: String): JsonObject = buildJsonObject {
        put("ok", true); put("mode", "main"); put("note", note)
    }

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    companion object {
        private const val SETTLE_MS = 350L
        private const val LAUNCH_WAIT_MS = 1_200L
    }
}
