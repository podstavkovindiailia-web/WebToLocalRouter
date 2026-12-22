package webtolocalrouter.tunnel

import java.io.IOException
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import org.junit.jupiter.api.Timeout

@Timeout(20)
class TunnelConnectionTest {

    private val connections = mutableListOf<TunnelConnection>()

    @AfterTest
    fun closeAll() = connections.forEach { it.close() }

    @Test
    fun `carries data larger than the window in both directions`() {
        val client = connect { stream, _ ->
            stream.input.copyTo(stream.output)
            stream.finish()
        }
        val data = Random(1).nextBytes(5 * TunnelStream.WINDOW + 17)
        val stream = client.open("echo:1")
        Thread.ofVirtual().start {
            stream.output.write(data)
            stream.finish()
        }
        assertContentEquals(data, stream.input.readAllBytes())
    }

    @Test
    fun `a stream nobody reads does not block the others`() {
        val release = CountDownLatch(1)
        val client = connect { stream, target ->
            if (target == "stuck:1") release.await()
            stream.input.copyTo(stream.output)
            stream.finish()
        }
        val stuck = client.open("stuck:1")
        val writer = Thread.ofVirtual().start {
            runCatching { stuck.output.write(ByteArray(TunnelStream.WINDOW * 2)) }
        }
        assertFalse(writer.join(Duration.ofMillis(300)), "the writer must wait for the reader")

        val healthy = client.open("echo:1")
        healthy.output.write("ping".toByteArray())
        healthy.finish()
        assertEquals("ping", String(healthy.input.readAllBytes()))
        release.countDown()
    }

    @Test
    fun `a handler failure reaches the opener as the reason`() {
        val client = connect { _, target -> throw IOException("no route to $target") }
        val error = assertFailsWith<IOException> { client.open("app:80").input.read() }
        assertEquals("no route to app:80", error.message)
    }

    @Test
    fun `closing the connection wakes up readers and refuses new streams`() {
        val client = connect { stream, _ -> stream.input.read() }
        val stream = client.open("app:80")
        val outcome = CompletableFuture<Throwable?>()
        Thread.ofVirtual().start { outcome.complete(runCatching { stream.input.read() }.exceptionOrNull()) }
        client.close()
        assertEquals("Tunnel closed", outcome.get(5, TimeUnit.SECONDS)?.message)
        assertFailsWith<IOException> { client.open("app:80") }
    }

    @Test
    fun `closes itself when the other side goes silent`() {
        val silent = object : FrameTransport {
            override fun send(message: ByteBuffer) = Unit
            override fun close() = Unit
        }
        val connection = TunnelConnection(silent, heartbeat = Duration.ofMillis(50)).also { it.start() }
        connection.closed.get(5, TimeUnit.SECONDS)
    }

    private fun connect(onOpen: (TunnelStream, String) -> Unit): TunnelConnection {
        lateinit var client: TunnelConnection
        lateinit var server: TunnelConnection
        client = TunnelConnection(pipeTo { server })
        server = TunnelConnection(pipeTo { client }, onOpen = onOpen)
        connections += listOf(client, server)
        connections.forEach { it.start() }
        return client
    }

    private fun pipeTo(peer: () -> TunnelConnection) = object : FrameTransport {
        override fun send(message: ByteBuffer) = peer().receive(message)
        override fun close() = peer().close()
    }
}
