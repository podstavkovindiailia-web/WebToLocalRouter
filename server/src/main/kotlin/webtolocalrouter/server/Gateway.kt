package webtolocalrouter.server

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import org.slf4j.LoggerFactory
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component
import webtolocalrouter.tunnel.TunnelStream

/**
 * Accepts project traffic from nginx and passes it through the tunnel of the agent that serves the subdomain.
 *
 * It works on the byte level and reads only the HTTP heads, so uploads, server-sent events and WebSockets
 * need no special handling. The route is chosen once per TCP connection. A connection must therefore never be
 * reused for another request, which could belong to another project: both heads are rewritten to say
 * `Connection: close`, whatever nginx or the container would prefer.
 */
@Component
class Gateway(
    private val properties: RouterProperties,
    private val routes: RouteRepository,
    private val tunnels: TunnelRegistry,
) : SmartLifecycle {

    private val log = LoggerFactory.getLogger(javaClass)
    private val hostSuffix = "." + properties.baseDomain.lowercase()

    @Volatile
    private var serverSocket: ServerSocket? = null

    val port: Int get() = checkNotNull(serverSocket).localPort

    override fun start() {
        val socket = ServerSocket(properties.gatewayPort, 1024)
        serverSocket = socket
        Thread.ofPlatform().name("gateway-accept").start { acceptLoop(socket) }
        log.info("Gateway for *{} listens on port {}", hostSuffix, socket.localPort)
    }

    override fun stop() {
        serverSocket?.close()
        serverSocket = null
    }

    override fun isRunning(): Boolean = serverSocket != null

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            try {
                val client = server.accept()
                Thread.ofVirtual().name("gateway").start { serve(client) }
            } catch (e: IOException) {
                if (server.isClosed) return
                // For example, out of file descriptors: give running requests a chance to finish.
                log.warn("Cannot accept a connection", e)
                Thread.sleep(100)
            }
        }
    }

    private fun serve(client: Socket): Unit = client.use {
        try {
            client.tcpNoDelay = true
            client.soTimeout = HEAD_TIMEOUT_MS
            val input = BufferedInputStream(client.getInputStream())
            val request = HttpHead.read(input) ?: return@use
            client.soTimeout = 0
            val error = forward(request, input, client.getOutputStream())
            if (error != null) client.getOutputStream().write(error.toResponse())
        } catch (e: IOException) {
            log.debug("Request aborted: {}", e.message)
        } catch (e: Exception) {
            log.error("Request failed", e)
            runCatching { client.getOutputStream().write(GatewayError.INTERNAL.toResponse()) }
        }
    }

    /** Returns an error if nothing has been sent to the client yet. */
    private fun forward(request: HttpHead, input: InputStream, output: OutputStream): GatewayError? {
        val route = subdomain(request)?.let(routes::findEnabled) ?: return GatewayError.UNKNOWN_PROJECT
        val tunnel = tunnels.find(route.agentId) ?: return GatewayError.AGENT_OFFLINE
        val stream = try {
            tunnel.open("${route.targetHost}:${route.targetPort}")
        } catch (e: IOException) {
            log.warn("{}: {}", route.subdomain, e.message)
            return GatewayError.AGENT_OFFLINE
        }
        try {
            Thread.ofVirtual().name("gateway-upload").start { upload(request, input, stream) }
            val responseInput = BufferedInputStream(stream.input)
            var response: HttpHead
            try {
                response = readResponseHead(responseInput)
                while (response.status in 100..199 && response.status != SWITCHING_PROTOCOLS) {
                    response = readResponseHead(responseInput)
                }
            } catch (e: IOException) {
                log.warn("{}: no response: {}", route.subdomain, e.message)
                return GatewayError.CONTAINER_UNAVAILABLE
            }
            if (response.status != SWITCHING_PROTOCOLS) response = response.withHeader("Connection", "close")
            response.writeTo(output)
            responseInput.copyTo(output)
            return null
        } finally {
            stream.reset("Request finished")
        }
    }

    private fun upload(request: HttpHead, input: InputStream, stream: TunnelStream) {
        try {
            val head = if (request.header("Upgrade") != null) request else request.withHeader("Connection", "close")
            head.writeTo(stream.output)
            input.copyTo(stream.output)
        } catch (_: IOException) {
            // Either side went away; the reset below covers both cases.
        }
        // nginx does not half-close connections, so the end of its input means that the visitor has left.
        stream.reset("Client disconnected")
    }

    private fun readResponseHead(input: InputStream): HttpHead =
        HttpHead.read(input) ?: throw IOException("Container closed the connection")

    private fun subdomain(request: HttpHead): String? {
        val host = request.header("Host")?.substringBefore(':')?.lowercase() ?: return null
        return host.removeSuffix(hostSuffix).takeIf { host.endsWith(hostSuffix) && it.isNotEmpty() }
    }

    private companion object {
        const val HEAD_TIMEOUT_MS = 30_000
        const val SWITCHING_PROTOCOLS = 101
    }
}

private enum class GatewayError(private val status: String, private val title: String, private val hint: String) {
    UNKNOWN_PROJECT("404 Not Found", "Проект не найден", "К этому адресу не привязан ни один контейнер."),
    AGENT_OFFLINE("502 Bad Gateway", "Проект не в сети", "Агент на локальной машине сейчас не подключён."),
    CONTAINER_UNAVAILABLE("502 Bad Gateway", "Контейнер не отвечает", "Агент подключён, но не получил ответ от контейнера."),
    INTERNAL("500 Internal Server Error", "Внутренняя ошибка", "Подробности записаны в журнал сервера."),
    ;

    fun toResponse(): ByteArray {
        val body = """
            <!doctype html>
            <html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <title>$title</title>
            <body style="font:17px/1.6 system-ui;max-width:34rem;margin:22vh auto;padding:0 1.2rem;color:#c9cdc9;background:#0a0a0a">
            <p style="margin:0;font-weight:700;color:#76b900">${status.take(3)}</p>
            <h1 style="margin:.2em 0 .4em;font-size:2.4rem;line-height:1.15;color:#f5f6f5">$title</h1><p>$hint</p></body></html>
        """.trimIndent().toByteArray()
        val head = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        return head.toByteArray() + body
    }
}
