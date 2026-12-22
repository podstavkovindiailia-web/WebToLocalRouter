package webtolocalrouter.agent

import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletionException
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.slf4j.LoggerFactory
import webtolocalrouter.tunnel.Frame
import webtolocalrouter.tunnel.FrameTransport
import webtolocalrouter.tunnel.TunnelConnection
import webtolocalrouter.tunnel.TunnelStream

/** Keeps a tunnel to the server open and connects its streams to local containers. */
class Agent(
    private val serverUrl: URI,
    private val token: String,
    private val policy: TargetPolicy,
) : AutoCloseable {

    private val log = LoggerFactory.getLogger(javaClass)
    private val http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()

    @Volatile
    private var stopped = false

    @Volatile
    private var connection: TunnelConnection? = null

    /** Blocks until [close], reconnecting whenever the tunnel drops. */
    fun run() {
        var delay = MIN_DELAY_MS
        while (!stopped) {
            try {
                val opened = connect()
                log.info("Connected to {}", serverUrl)
                delay = MIN_DELAY_MS
                opened.closed.join()
                if (!stopped) log.warn("Tunnel closed, reconnecting")
            } catch (e: CompletionException) {
                val cause = e.cause
                if (cause is WebSocketHandshakeException && cause.response.statusCode() == 401) {
                    log.error("The server rejected the token. Check W2L_AGENT_TOKEN")
                } else {
                    log.warn("Cannot connect to {}: {}", serverUrl, cause ?: e)
                }
            }
            if (stopped) return
            // Jitter keeps many agents from reconnecting at the same moment after a server restart.
            Thread.sleep(delay + Random.nextLong(delay / 2))
            delay = minOf(delay * 2, MAX_DELAY_MS)
        }
    }

    override fun close() {
        stopped = true
        connection?.close()
    }

    private fun connect(): TunnelConnection {
        val listener = Listener()
        val socket = http.newWebSocketBuilder()
            .header("Authorization", "Bearer $token")
            .connectTimeout(CONNECT_TIMEOUT)
            .buildAsync(serverUrl, listener)
            .join()
        val opened = TunnelConnection(WebSocketTransport(socket), onOpen = ::serve)
        connection = opened
        opened.start()
        listener.attach(opened, socket)
        if (stopped) opened.close()
        return opened
    }

    private fun serve(stream: TunnelStream, target: String) {
        val host = target.substringBeforeLast(':')
        val port = target.substringAfterLast(':').toInt()
        if (!policy.allows(host, port)) {
            log.warn("Refused {}: not in W2L_ALLOWED_TARGETS", target)
            throw IOException("Agent does not allow $target")
        }
        Socket().use { socket ->
            try {
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT.toMillis().toInt())
            } catch (e: IOException) {
                log.warn("Cannot reach {}: {}", target, e.toString())
                throw IOException("Agent cannot reach $target")
            }
            socket.tcpNoDelay = true
            val download = Thread.ofVirtual().start {
                try {
                    socket.getInputStream().copyTo(stream.output)
                    stream.finish()
                } catch (e: IOException) {
                    stream.reset("Connection to $target broke")
                }
            }
            try {
                stream.input.copyTo(socket.getOutputStream())
                socket.shutdownOutput()
            } catch (e: IOException) {
                if (stream.isFailed) return
                // The container stopped reading the request, but its response may still be on the way.
                // The server resets the stream once it has the response, and that ends this read.
                stream.input.copyTo(OutputStream.nullOutputStream())
            }
            download.join()
        }
    }

    private class WebSocketTransport(private val socket: WebSocket) : FrameTransport {
        override fun send(message: ByteBuffer) {
            socket.sendBinary(message, true).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        }

        override fun close() = socket.abort()
    }

    /** Asks for messages only after [attach], so none arrives before the tunnel exists. */
    private class Listener : WebSocket.Listener {
        @Volatile
        private var tunnel: TunnelConnection? = null
        private val partial = ByteBuffer.allocate(Frame.MAX_SIZE)

        fun attach(connection: TunnelConnection, socket: WebSocket) {
            tunnel = connection
            socket.request(1)
        }

        override fun onOpen(webSocket: WebSocket) = Unit

        override fun onBinary(webSocket: WebSocket, data: ByteBuffer, last: Boolean): CompletionStage<*>? {
            if (data.remaining() > partial.remaining()) {
                tunnel?.close()
                return null
            }
            partial.put(data)
            if (last) {
                tunnel?.receive(partial.flip())
                partial.clear()
            }
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            tunnel?.close()
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            tunnel?.close()
        }
    }

    private companion object {
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        const val SEND_TIMEOUT_SECONDS = 60L
        const val MIN_DELAY_MS = 1_000L
        const val MAX_DELAY_MS = 30_000L
    }
}
