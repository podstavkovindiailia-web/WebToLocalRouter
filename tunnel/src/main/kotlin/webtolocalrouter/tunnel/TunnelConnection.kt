package webtolocalrouter.tunnel

import java.io.IOException
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger

/** Sends whole messages to the other side. [send] may block and is only called from one thread. */
interface FrameTransport {
    fun send(message: ByteBuffer)
    fun close()
}

/**
 * Carries many independent byte streams over one message transport.
 *
 * The transport's receiving thread calls [receive], which never blocks: outgoing frames go through a queue
 * drained by one writer thread. If the receiver could block on sending, both sides might wait on each other forever.
 * The queue stays bounded because each stream may only have [TunnelStream.WINDOW] unacknowledged bytes.
 *
 * @param onOpen handles a stream opened by the other side, on its own virtual thread.
 */
class TunnelConnection(
    private val transport: FrameTransport,
    private val heartbeat: Duration = Duration.ofSeconds(15),
    private val onOpen: ((stream: TunnelStream, target: String) -> Unit)? = null,
) : AutoCloseable {

    private val streams = ConcurrentHashMap<Int, TunnelStream>()
    private val nextStreamId = AtomicInteger(1)
    private val outgoing = LinkedBlockingQueue<Frame>()

    @Volatile
    private var lastReceivedNanos = System.nanoTime()

    /** Completes when the connection is closed by either side. */
    val closed = CompletableFuture<Unit>()

    fun start() {
        Thread.ofPlatform().daemon().name("tunnel-writer").start(::writeLoop)
        Thread.ofVirtual().name("tunnel-heartbeat").start(::heartbeatLoop)
    }

    fun open(target: String): TunnelStream {
        if (streams.size >= MAX_STREAMS) throw IOException("Too many open streams")
        val stream = TunnelStream(nextStreamId.getAndIncrement(), this)
        streams[stream.id] = stream
        enqueue(Frame(FrameType.OPEN, stream.id, target.toByteArray()))
        // close() may have swept the map just before this stream was added.
        if (closed.isDone) {
            stream.fail(CLOSED)
            throw IOException(CLOSED)
        }
        return stream
    }

    fun receive(message: ByteBuffer) {
        val frame = try {
            Frame.decode(message)
        } catch (e: IllegalArgumentException) {
            close()
            return
        }
        lastReceivedNanos = System.nanoTime()
        when (frame.type) {
            FrameType.PING -> enqueue(Frame(FrameType.PONG, 0))
            FrameType.PONG -> Unit
            FrameType.OPEN -> accept(frame)
            // Frames for an unknown stream are normal: the other side sent them before it saw our RESET.
            else -> streams[frame.streamId]?.onFrame(frame)
        }
    }

    override fun close() {
        if (!closed.complete(Unit)) return
        streams.values.forEach { it.fail(CLOSED) }
        streams.clear()
        outgoing.clear()
        outgoing.add(STOP)
        transport.close()
    }

    internal fun enqueue(frame: Frame) {
        if (!closed.isDone) outgoing.add(frame)
    }

    internal fun remove(stream: TunnelStream) {
        streams.remove(stream.id)
    }

    private fun accept(frame: Frame) {
        val handler = onOpen
        if (handler == null || streams.size >= MAX_STREAMS) {
            enqueue(Frame(FrameType.RESET, frame.streamId, "Stream refused".toByteArray()))
            return
        }
        val stream = TunnelStream(frame.streamId, this)
        if (streams.putIfAbsent(stream.id, stream) != null) {
            close()
            return
        }
        Thread.ofVirtual().name("tunnel-stream-${stream.id}").start {
            try {
                handler(stream, String(frame.payload))
            } catch (e: Exception) {
                stream.reset(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun writeLoop() {
        try {
            while (true) {
                val frame = outgoing.take()
                if (frame === STOP) return
                transport.send(frame.encode())
            }
        } catch (e: Exception) {
            close()
        }
    }

    private fun heartbeatLoop() {
        while (!closed.isDone) {
            Thread.sleep(heartbeat)
            if (System.nanoTime() - lastReceivedNanos > heartbeat.toNanos() * MISSED_HEARTBEATS) {
                close()
            } else {
                enqueue(Frame(FrameType.PING, 0))
            }
        }
    }

    private companion object {
        const val MAX_STREAMS = 1000
        const val MISSED_HEARTBEATS = 3
        const val CLOSED = "Tunnel closed"
        val STOP = Frame(FrameType.PING, -1)
    }
}
