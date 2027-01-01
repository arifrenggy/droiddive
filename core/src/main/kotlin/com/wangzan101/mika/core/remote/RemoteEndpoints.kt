package com.wangzan101.mika.core.remote

import com.wangzan101.mika.core.self.AccessOrigin
import com.wangzan101.mika.core.self.OriginAccessPolicy
import com.wangzan101.mika.core.self.OriginCapabilitySet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A protocol entry point behind the same authenticated door (MCP, implemented in core/mcp). */
interface ProtocolEndpoint {
    val path: String
    fun rejected(status: Int, message: String, headers: Map<String, String>): HttpResponse
    /** [onClient]: the client name the agent reported, recorded in recent connections. */
    fun handle(
        req: HttpRequest, phone: PhoneTools, serverVersion: String, onClient: (String?) -> Unit,
    ): HttpResponse
}

/**
 * DroidDive is Skydive-only: the single authenticated entry point serves the MCP protocol
 * path and nothing else. There is no task API, no companion API, no chat.
 */
class RemoteEndpoints(
    private val serverVersion: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val protocol: ProtocolEndpoint? = null,
    private val tokenClients: TokenClients? = null,
    private val access: () -> OriginCapabilitySet = { OriginAccessPolicy.DEFAULTS.getValue(AccessOrigin.ExternalMcp) },
    /** Direct Control port per request; null while the switch is off, so no tools appear. */
    private val direct: () -> DirectPort? = { null },
) {
    private val clients = LinkedHashMap<String, Long>()
    private val names = LinkedHashMap<String, String>()
    private val mutable = MutableStateFlow(RemoteActivity())
    val activity = mutable.asStateFlow()

    fun handle(req: HttpRequest, deviceAccess: Boolean = true): HttpResponse {
        val grants = access()
        val controlled = deviceAccess && grants.phoneControl
        val phone = PhoneTools(direct = if (controlled) direct() else null)
        if (protocol != null && req.path == protocol.path)
            return protocol.handle(req, phone, serverVersion) { seen(req, it) }
        return HttpResponse.json(404, """{"error":"not_found","message":"No such endpoint"}""")
    }

    private fun seen(req: HttpRequest, name: String?) {
        val now = clock()
        val known = synchronized(this) {
            val conn = req.connection
            if (name != null) { names.remove(conn); names[conn] = name; if (names.size > 256) names.keys.firstOrNull()?.let(names::remove) }
            val known = name ?: names[conn]
            val key = req.grantKey ?: "$conn|${known.orEmpty()}"
            clients.remove(key); clients[key] = now
            clients.entries.removeAll { now - it.value > RemoteHost.RECENT_MS }
            mutable.value = RemoteActivity(clients.size, now)
            known
        }
        if (req.accessClient == null && req.accessOwner != null)
            tokenClients?.seen(if (req.accessGrant != null) name else known, if (req.accessOwner == RemoteOwnership.USB) RemoteTransport.Usb else RemoteTransport.Network, req.accessGrant,
                usb = req.accessOwner == RemoteOwnership.USB)
    }
}
