package webtolocalrouter.server

import java.io.IOException
import java.nio.ByteBuffer
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.socket.BinaryMessage
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry
import org.springframework.web.socket.handler.BinaryWebSocketHandler
import org.springframework.web.socket.server.HandshakeInterceptor
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean
import webtolocalrouter.tunnel.Frame
import webtolocalrouter.tunnel.FrameTransport
import webtolocalrouter.tunnel.TunnelConnection

@Configuration
@EnableWebSocket
class TunnelEndpointConfig(
    private val handler: TunnelHandler,
    private val auth: AgentAuthInterceptor,
) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        registry.addHandler(handler, "/tunnel").addInterceptors(auth)
    }
}

@Configuration
class WebSocketContainerConfig {
    @Bean
    fun webSocketContainer() = ServletServerContainerFactoryBean().apply { setMaxBinaryMessageBufferSize(Frame.MAX_SIZE) }
}

@Component
class AgentAuthInterceptor(private val agents: AgentRepository) : HandshakeInterceptor {

    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: MutableMap<String, Any>,
    ): Boolean {
        val token = request.headers.getFirst(HttpHeaders.AUTHORIZATION)?.takeIf { it.startsWith("Bearer ") }?.substring(7)
        val agentId = token?.let(agents::findIdByToken)
        if (agentId == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
            return false
        }
        attributes[AGENT_ID] = agentId
        return true
    }

    override fun afterHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        exception: Exception?,
    ) = Unit
}

@Component
class TunnelHandler(
    private val registry: TunnelRegistry,
    private val agents: AgentRepository,
) : BinaryWebSocketHandler() {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun afterConnectionEstablished(session: WebSocketSession) {
        val agentId = session.attributes[AGENT_ID] as Long
        val tunnel = TunnelConnection(SessionTransport(session))
        session.attributes[TUNNEL] = tunnel
        tunnel.start()
        registry.add(agentId, tunnel)
        agents.touch(agentId)
        log.info("Agent {} connected", agentId)
    }

    override fun handleBinaryMessage(session: WebSocketSession, message: BinaryMessage) {
        tunnel(session)?.receive(message.payload)
    }

    override fun handleTransportError(session: WebSocketSession, exception: Throwable) {
        tunnel(session)?.close()
    }

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        val agentId = session.attributes[AGENT_ID] as Long
        tunnel(session)?.close()
        log.info("Agent {} disconnected: {}", agentId, status)
        try {
            agents.touch(agentId)
        } catch (e: DataAccessException) {
            // Expected when the server itself is shutting down.
            log.debug("Cannot save the last seen time of agent {}", agentId, e)
        }
    }

    private fun tunnel(session: WebSocketSession) = session.attributes[TUNNEL] as TunnelConnection?

    private class SessionTransport(private val session: WebSocketSession) : FrameTransport {
        override fun send(message: ByteBuffer) = session.sendMessage(BinaryMessage(message))

        override fun close() {
            try {
                session.close()
            } catch (_: IOException) {
                // The connection is already gone.
            }
        }
    }
}

private const val AGENT_ID = "agentId"
private const val TUNNEL = "tunnel"
