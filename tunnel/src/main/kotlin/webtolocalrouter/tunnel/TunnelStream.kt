package webtolocalrouter.tunnel

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * One bidirectional byte stream inside a [TunnelConnection].
 *
 * Each direction has its own flow control: a sender may have at most [WINDOW] bytes the reader has not consumed yet.
 * A slow reader therefore stalls only its own stream, not its neighbours.
 */
class TunnelStream internal constructor(val id: Int, private val connection: TunnelConnection) {

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    private val received = ArrayDeque<ByteBuffer>()
    private var receivedBytes = 0
    private var consumedBytes = 0
    private var receivedFin = false

    private var sendCredit = WINDOW
    private var sentFin = false
    private var failure: String? = null

    val isFailed: Boolean get() = lock.withLock { failure != null }

    val input: InputStream = object : InputStream() {
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(target: ByteArray, offset: Int, length: Int): Int = this@TunnelStream.read(target, offset, length)
    }

    val output: OutputStream = object : OutputStream() {
        override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)

        override fun write(source: ByteArray, offset: Int, length: Int) = this@TunnelStream.write(source, offset, length)
    }

    /** Tells the other side that no more data follows. Reading still works. */
    fun finish() = lock.withLock {
        if (failure == null && !sentFin) {
            sentFin = true
            connection.enqueue(Frame(FrameType.FIN, id))
        }
    }

    /** Ends the stream in both directions and frees it on both sides. Safe to call more than once. */
    fun reset(reason: String) {
        if (fail(reason)) {
            connection.remove(this)
            connection.enqueue(Frame(FrameType.RESET, id, reason.toByteArray().let { it.copyOf(minOf(it.size, 1024)) }))
        }
    }

    internal fun onFrame(frame: Frame) {
        when (frame.type) {
            FrameType.DATA -> {
                val overflow = lock.withLock {
                    if (failure != null) return
                    received.addLast(ByteBuffer.wrap(frame.payload))
                    receivedBytes += frame.payload.size
                    changed.signalAll()
                    receivedBytes > WINDOW
                }
                if (overflow) reset("Flow control violated")
            }
            FrameType.FIN -> lock.withLock {
                receivedFin = true
                changed.signalAll()
            }
            FrameType.WINDOW -> lock.withLock {
                sendCredit += ByteBuffer.wrap(frame.payload).getInt()
                changed.signalAll()
            }
            FrameType.RESET -> {
                fail(String(frame.payload))
                connection.remove(this)
            }
            else -> Unit
        }
    }

    internal fun fail(reason: String): Boolean = lock.withLock {
        if (failure != null) return false
        failure = reason
        received.clear()
        changed.signalAll()
        true
    }

    private fun read(target: ByteArray, offset: Int, length: Int): Int = lock.withLock {
        if (length == 0) return 0
        while (received.isEmpty()) {
            failure?.let { throw IOException(it) }
            if (receivedFin) return -1
            changed.await()
        }
        val chunk = received.first()
        val count = minOf(length, chunk.remaining())
        chunk.get(target, offset, count)
        if (!chunk.hasRemaining()) received.removeFirst()
        receivedBytes -= count
        consumedBytes += count
        if (consumedBytes >= WINDOW / 2) {
            connection.enqueue(Frame(FrameType.WINDOW, id, ByteBuffer.allocate(Int.SIZE_BYTES).putInt(consumedBytes).array()))
            consumedBytes = 0
        }
        count
    }

    private fun write(source: ByteArray, offset: Int, length: Int) {
        var position = offset
        val end = offset + length
        while (position < end) {
            lock.withLock {
                var remaining = TimeUnit.SECONDS.toNanos(STALL_TIMEOUT_SECONDS)
                while (sendCredit <= 0 && failure == null) {
                    if (remaining <= 0) throw IOException("The other side stopped reading")
                    remaining = changed.awaitNanos(remaining)
                }
                failure?.let { throw IOException(it) }
                if (sentFin) throw IOException("Stream output is finished")
                val count = minOf(end - position, sendCredit, Frame.MAX_PAYLOAD)
                sendCredit -= count
                connection.enqueue(Frame(FrameType.DATA, id, source.copyOfRange(position, position + count)))
                position += count
            }
        }
    }

    companion object {
        const val WINDOW = 256 * 1024
        private const val STALL_TIMEOUT_SECONDS = 300L
    }
}
