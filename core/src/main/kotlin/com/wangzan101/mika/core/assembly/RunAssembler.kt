package com.wangzan101.mika.core.assembly

import com.wangzan101.mika.core.capability.Capability
import com.wangzan101.mika.core.run.RunSpec
import com.wangzan101.mika.core.screen.uistate.Interfaces
import com.wangzan101.mika.core.tool.NoSurfaces
import com.wangzan101.mika.core.tool.Risk
import com.wangzan101.mika.core.tool.ToolConfig
import com.wangzan101.mika.core.tool.ToolDispatcher

internal interface CapabilityProvider {
    val id: String
    fun open(spec: RunSpec): Capability?
}

/** Phone-only assembly for Direct Control. */
internal class RunAssembler(private val providers: List<CapabilityProvider>) {
    fun assemble(
        spec: RunSpec, config: ToolConfig, stableRefs: Boolean,
        formerPrefix: Map<String, String>, renamed: Map<String, String>,
        retired: Map<String, String>, moved: Map<String, List<String>>,
    ): ToolDispatcher {
        check(providers.map { it.id }.distinct().size == providers.size) { "duplicate capability provider ids" }
        val capabilities = providers
            .filter { spec.capabilities == null || it.id in spec.capabilities }
            .mapNotNull { it.open(spec) }
        val tools = capabilities.flatMap { it.tools() }
            .filter { !spec.readOnly || it.risk == Risk.Read }
        return ToolDispatcher(
            capabilities, tools, capabilities, config,
            { ctx -> capabilities.mapNotNull { it.surface }.takeIf { it.isNotEmpty() }?.let { Interfaces.attach(ctx, it, stableRefs) } ?: NoSurfaces },
            formerPrefix, renamed, retired, moved,
            dynamicCapabilities = capabilities.filter { it.dynamicAvailability }.map { it.id }.toSet(),
        )
    }
}
