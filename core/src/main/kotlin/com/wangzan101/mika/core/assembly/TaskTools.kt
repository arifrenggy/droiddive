package com.wangzan101.mika.core.assembly

import com.wangzan101.mika.core.cap.phone.AppPacing
import com.wangzan101.mika.core.cap.phone.AppTempo
import com.wangzan101.mika.core.cap.phone.PHONE
import com.wangzan101.mika.core.cap.phone.PhoneCapability
import com.wangzan101.mika.core.run.RunId
import com.wangzan101.mika.core.run.RunSpec
import com.wangzan101.mika.core.screen.uistate.IdleScroll
import com.wangzan101.mika.core.screen.uistate.ScreenPort
import com.wangzan101.mika.core.tool.AgentTool
import com.wangzan101.mika.core.tool.LegacyNames
import com.wangzan101.mika.core.tool.ToolConfig
import com.wangzan101.mika.core.tool.ToolDispatcher
import com.wangzan101.mika.core.tool.ToolIndex

/**
 * Skydive-only assembly: the phone capability is the only capability.
 * An external agent drives it over MCP Direct Control; there is no internal
 * model, chat, web, sandbox, memory, skills, mini-app, or channel tool here.
 */
fun toolDispatcher(
    screen: ScreenPort,
    visionEnabled: Boolean = false,
    recordFrames: Boolean = false,
    appPacing: () -> AppPacing = { AppPacing.Off },
    appTempo: (String) -> AppTempo = { AppTempo.NORMAL },
    appCapped: (String) -> Boolean = { false },
    appIdleScroll: () -> IdleScroll? = { null },
    stableRefs: Boolean = false,
    inlineScreen: Boolean = false,
    adaptiveVision: Boolean = false,
    deepLinks: Boolean = true,
    runSpec: RunSpec = RunSpec(RunId("direct-control"), "direct-control", "direct-control"),
    splashClock: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic,
): ToolDispatcher {
    val config = ToolConfig(
        visionEnabled = visionEnabled,
        recordFrames = recordFrames,
        inlineScreen = inlineScreen,
        adaptiveVision = adaptiveVision,
        imageOps = null,
        runSpec = runSpec,
    )
    val providers: List<CapabilityProvider> = listOf(
        object : CapabilityProvider {
            override val id = PHONE
            override fun open(spec: RunSpec) =
                PhoneCapability(screen, deepLinks, appPacing(), appTempo, appCapped, appIdleScroll(), splashClock)
        },
    )
    return RunAssembler(providers).assemble(runSpec, config, stableRefs, FORMER_PREFIX, RENAMED, RETIRED, MOVED)
}

private val FORMER_PREFIX = mapOf(PHONE to "")
private val SCREEN_VERBS_MOVED = mapOf(
    "dump_elements" to "list_elements", "locate_on_screen" to "find_visually",
    "screen_description" to "describe", "check_screen" to "diagnose",
)
private val RENAMED: Map<String, String> =
    SCREEN_VERBS_MOVED.entries.associate { (old, now) -> "${PHONE}_$now" to old }
private val MOVED: Map<String, List<String>> =
    SCREEN_VERBS_MOVED.entries.associate { (old, now) -> "${PHONE}_$old" to listOf("${PHONE}_$now") }
private val RETIRED = mapOf(
    "finish" to "reply to the user with your answer as text, without calling any tool",
    "phone_ask_app_ai" to "read the app's own screens yourself (asking an app's built-in AI assistant is not available)",
)

fun legacyNames(): LegacyNames = LegacyNames(knownTools(), FORMER_PREFIX, RENAMED, retired = RETIRED, moved = MOVED)
fun recordedTools(): ToolIndex = legacyNames().let { legacy -> ToolIndex(allTools()) { legacy.resolve(it) } }
internal fun allTools(): List<AgentTool> = PhoneCapability.tools()
fun knownTools(): ToolIndex = ToolIndex(allTools())
fun knownToolNames(): Set<String> = knownTools().names
