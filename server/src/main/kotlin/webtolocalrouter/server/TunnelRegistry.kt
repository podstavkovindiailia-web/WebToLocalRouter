package webtolocalrouter.server

import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component
import webtolocalrouter.tunnel.TunnelConnection

/**
 * Live tunnels by agent id. An agent may hold several at once, for example while it reconnects
 * before the server notices that the old connection is dead. The newest one is used.
 */
@Component
class TunnelRegistry {

    private val tunnels = ConcurrentHashMap<Long, List<TunnelConnection>>()

    fun add(agentId: Long, tunnel: TunnelConnection) {
        tunnels.merge(agentId, listOf(tunnel)) { old, new -> old + new }
        tunnel.closed.thenRun {
            tunnels.computeIfPresent(agentId) { _, list -> (list - tunnel).ifEmpty { null } }
        }
    }

    fun find(agentId: Long): TunnelConnection? = tunnels[agentId]?.lastOrNull()

    fun isOnline(agentId: Long): Boolean = tunnels.containsKey(agentId)

    fun disconnect(agentId: Long) {
        tunnels[agentId]?.forEach { it.close() }
    }
}
